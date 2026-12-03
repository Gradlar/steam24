package fr.gradlar.projet.service;

import fr.gradlar.projet.SteamApp;
import fr.gradlar.projet.SteamAppListResponse;
import fr.gradlar.projet.SteamPlayersResponse;
import fr.gradlar.projet.SteamProperties;
import org.springframework.data.domain.Range;
import org.springframework.data.redis.connection.Limit;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

@Service
public class SteamService {

    private static final String REDIS_KEY = "steam:apps";
    private static final String NAMES_KEY = "steam:names";
    private static final String PLAYERS_PREFIX = "steam:players:";
    private static final Duration PLAYERS_TTL = Duration.ofMinutes(5);
    private static final int PAGE_SIZE = 50_000;

    private final RestClient restClient;
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final SteamProperties props;

    public SteamService(StringRedisTemplate redis,
                        ObjectMapper objectMapper,
                        SteamProperties props) {
        this.restClient = RestClient.builder().baseUrl("https://api.steampowered.com").build();
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.props = props;
    }

    // ---------------------------------------------------------------
    // Synchronisation de la liste des apps
    // ---------------------------------------------------------------

    public int syncAllApps() {
        long lastAppid = 0;
        boolean more = true;
        int total = 0;

        while (more) {
            final long cursor = lastAppid;

            SteamAppListResponse body = restClient.get()
                    .uri(uri -> uri.path("/IStoreService/GetAppList/v1/")
                            .queryParam("key", props.apiKey())
                            .queryParam("include_games", true)
                            .queryParam("include_dlc", true)
                            .queryParam("include_software", true)
                            .queryParam("max_results", PAGE_SIZE)
                            .queryParam("last_appid", cursor)
                            .build())
                    .retrieve()
                    .body(SteamAppListResponse.class);

            if (body == null || body.response() == null || body.response().apps() == null) {
                break;
            }

            List<SteamApp> apps = body.response().apps();
            saveBatch(apps);
            total += apps.size();

            more = Boolean.TRUE.equals(body.response().haveMoreResults())
                    && body.response().lastAppid() != null;
            if (more) {
                lastAppid = body.response().lastAppid();
            }
        }
        return total;
    }

    private void saveBatch(List<SteamApp> apps) {
        Map<String, String> batch = new HashMap<>();
        Set<ZSetOperations.TypedTuple<String>> names = new LinkedHashSet<>();

        for (SteamApp app : apps) {
            batch.put(String.valueOf(app.appid()), objectMapper.writeValueAsString(app));

            if (app.name() != null && !app.name().isBlank()) {
                String member = app.name().toLowerCase() + ":" + app.appid();
                names.add(ZSetOperations.TypedTuple.of(member, 0.0));
            }
        }

        redis.opsForHash().putAll(REDIS_KEY, batch);
        if (!names.isEmpty()) {
            redis.opsForZSet().add(NAMES_KEY, names);
        }
    }

    // ---------------------------------------------------------------
    // Lecture dans Redis
    // ---------------------------------------------------------------

    public Optional<SteamApp> findById(long appid) {
        Object json = redis.opsForHash().get(REDIS_KEY, String.valueOf(appid));
        if (json == null) {
            return Optional.empty();
        }
        return Optional.of(objectMapper.readValue(json.toString(), SteamApp.class));
    }

    public long count() {
        return redis.opsForHash().size(REDIS_KEY);
    }

    /** Recherche les jeux dont le nom commence par le texte donné. */
    public List<SteamApp> searchByPrefix(String query, int limit) {
        String prefix = query.toLowerCase().trim();
        if (prefix.isEmpty()) {
            return List.of();
        }

        Set<String> members = redis.opsForZSet().rangeByLex(
                NAMES_KEY,
                Range.closed(prefix, prefix + "\uffff"),
                Limit.limit().count(limit));

        if (members == null || members.isEmpty()) {
            return List.of();
        }

        List<Object> ids = members.stream()
                .map(m -> (Object) m.substring(m.lastIndexOf(':') + 1))
                .toList();

        return redis.opsForHash().multiGet(REDIS_KEY, ids).stream()
                .filter(Objects::nonNull)
                .map(json -> objectMapper.readValue(json.toString(), SteamApp.class))
                .toList();
    }

    public Optional<Integer> getCurrentPlayers(long appid) {
        String key = PLAYERS_PREFIX + appid;

        String cached = redis.opsForValue().get(key);
        if (cached != null) {
            return Optional.of(Integer.parseInt(cached));
        }

        SteamPlayersResponse body;
        try {
            body = restClient.get()
                    .uri(uri -> uri.path("/ISteamUserStats/GetNumberOfCurrentPlayers/v1/")
                            .queryParam("appid", appid)
                            .build())
                    .retrieve()
                    .body(SteamPlayersResponse.class);
        } catch (RestClientException e) {
            return Optional.empty();
        }

        if (body == null || body.response() == null || body.response().playerCount() == null) {
            return Optional.empty();
        }

        int count = body.response().playerCount();
        redis.opsForValue().set(key, String.valueOf(count), PLAYERS_TTL);
        return Optional.of(count);
    }

    public List<SteamApp> getTop100() {
            Map<?, ?> response = restClient.get()
                    .uri("/ISteamChartsService/GetMostPlayedGames/v1/")
                    .retrieve()
                    .body(Map.class);

            if (response == null) {
                return List.of();
            }

            Object rawInner = response.get("response");
            if (!(rawInner instanceof Map<?, ?> innerResponse)) {
                return List.of();
            }

            Object rawRanks = innerResponse.get("ranks");
            if (!(rawRanks instanceof List<?> ranks)) {
                return List.of();
            }

            return ranks.stream()
                    .filter(Map.class::isInstance)
                    .map(entry -> (Map<?, ?>) entry)
                    .map(entry -> {
                        long appid = entry.get("appid") instanceof Number n ? n.longValue() : 0L;
                        return findById(appid)
                                .orElseGet(() -> new SteamApp(appid, "App " + appid, null, null));
                    })
                    .toList();
    }
}
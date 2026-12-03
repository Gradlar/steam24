package fr.gradlar.projet.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Set;

/**
 * Steam ne fournit pas d'historique du nombre de joueurs.
 * Ce service relève donc le chiffre toutes les 5 minutes pour les jeux suivis
 * et le garde 48 h dans Redis (un ZSET par jeu, trié par date).
 */
@Service
public class TrackingService {

    private static final String TRACKED = "steam:tracked";
    private static final String HISTORY = "steam:history:";
    private static final long KEEP_MS = Duration.ofHours(48).toMillis();

    private final StringRedisTemplate redis;
    private final SteamService steam;

    public record PlayerPoint(long t, int players) {
    }

    public TrackingService(StringRedisTemplate redis, SteamService steam) {
        this.redis = redis;
        this.steam = steam;
    }

    /** Ajoute le jeu à la liste suivie et prend un premier relevé tout de suite. */
    public void track(long appid) {
        redis.opsForSet().add(TRACKED, String.valueOf(appid));
        sample(appid);
    }

    @Scheduled(initialDelay = 10_000, fixedRate = 300_000)
    public void sampleAll() {
        Set<String> ids = redis.opsForSet().members(TRACKED);
        if (ids == null) {
            return;
        }
        for (String id : ids) {
            sample(Long.parseLong(id));
        }
    }

    private void sample(long appid) {
        // on vide le cache de 5 min pour obtenir une valeur fraîche
        redis.delete("steam:players:" + appid);

        steam.getCurrentPlayers(appid).ifPresent(count -> {
            long now = System.currentTimeMillis();
            String key = HISTORY + appid;
            redis.opsForZSet().add(key, now + ":" + count, now);
            redis.opsForZSet().removeRangeByScore(key, 0, now - KEEP_MS);
        });
    }

    public List<PlayerPoint> history(long appid, int hours) {
        long now = System.currentTimeMillis();
        long from = now - Duration.ofHours(hours).toMillis();

        Set<String> members = redis.opsForZSet().rangeByScore(HISTORY + appid, from, now);
        if (members == null) {
            return List.of();
        }
        return members.stream()
                .map(m -> {
                    int i = m.indexOf(':');
                    return new PlayerPoint(
                            Long.parseLong(m.substring(0, i)),
                            Integer.parseInt(m.substring(i + 1)));
                })
                .toList();
    }
}
package fr.gradlar.projet;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SteamAppListResponse(Response response) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Response(
            List<SteamApp> apps,
            @JsonProperty("have_more_results") Boolean haveMoreResults,
            @JsonProperty("last_appid") Long lastAppid) {
    }
}
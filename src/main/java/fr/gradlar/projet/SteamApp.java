package fr.gradlar.projet;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SteamApp(
        long appid,
        String name,
        @JsonProperty("last_modified") Long lastModified,
        @JsonProperty("price_change_number") Long priceChangeNumber) {
}
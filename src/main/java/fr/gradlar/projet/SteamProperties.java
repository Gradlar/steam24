package fr.gradlar.projet;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "steam")
public record SteamProperties(String apiKey, String baseUrl) {
}
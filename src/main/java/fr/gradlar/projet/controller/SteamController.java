package fr.gradlar.projet.controller;

import fr.gradlar.projet.SteamApp;
import fr.gradlar.projet.service.SteamService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/steam")
public class SteamController {

    private final SteamService steamService;

    public SteamController(SteamService steamService) {
        this.steamService = steamService;
    }

    @GetMapping("/sync")
    public Map<String, Object> sync() {
        int imported = steamService.syncAllApps();
        return Map.of("imported", imported, "inRedis", steamService.count());
    }

    @GetMapping("/apps/{appid}")
    public ResponseEntity<SteamApp> getApp(@PathVariable long appid) {
        return steamService.findById(appid)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/apps/count")
    public Map<String, Long> count() {
        return Map.of("count", steamService.count());
    }

    @GetMapping("/apps/{appid}/players")
    public ResponseEntity<Map<String, Object>> players(@PathVariable long appid) {
        return steamService.getCurrentPlayers(appid)
                .map(c -> ResponseEntity.ok(Map.<String, Object>of("appid", appid, "players", c)))
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/search")
    public List<SteamApp> search(@RequestParam String q,
                                 @RequestParam(defaultValue = "20") int limit) {
        return steamService.searchByPrefix(q, Math.min(limit, 100));
    }

    @GetMapping("/top100")
    public List<SteamApp> top100() {
        return steamService.getTop100();
    }
}
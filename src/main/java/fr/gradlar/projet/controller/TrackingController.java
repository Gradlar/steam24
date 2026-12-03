package fr.gradlar.projet.controller;

import fr.gradlar.projet.service.TrackingService;
import fr.gradlar.projet.service.TrackingService.PlayerPoint;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/steam")
public class TrackingController {

    private final TrackingService tracking;

    public TrackingController(TrackingService tracking) {
        this.tracking = tracking;
    }

    /** Démarre le suivi d'un jeu (premier relevé immédiat). */
    @PostMapping("/track/{appid}")
    public Map<String, Object> track(@PathVariable long appid) {
        tracking.track(appid);
        return Map.of("tracked", appid);
    }

    /** Historique des relevés : /api/steam/apps/730/history?hours=24 */
    @GetMapping("/apps/{appid}/history")
    public List<PlayerPoint> history(@PathVariable long appid,
                                     @RequestParam(defaultValue = "24") int hours) {
        return tracking.history(appid, Math.max(1, Math.min(hours, 48)));
    }
}
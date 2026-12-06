package com.codeitda.settings;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/members/me/settings")
public class SettingsController {
    public record Update(@NotBlank @Pattern(regexp="all|remaining|completed") String conceptFilter,
            @NotNull Integer statisticsDays) {}
    private final SettingsService service;
    public SettingsController(SettingsService service) { this.service=service; }
    @GetMapping public Map<String,?> get(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("data",service.get(Long.parseLong(jwt.getSubject())));
    }
    @PutMapping public Map<String,?> save(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Update request) {
        return Map.of("data",service.save(Long.parseLong(jwt.getSubject()),request.conceptFilter(),request.statisticsDays()));
    }
}

package com.codeitda.github.repository;

import com.codeitda.github.experiment.PublicCodeCollector;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class GitHubRepositoryController {
    public record Reference(@NotBlank @Size(max=39) String owner,@NotBlank @Size(max=100) String name) {}
    public record Selection(@NotNull @Size(max=2) List<@NotNull @Valid Reference> repositories) {}
    public record Analysis(@NotBlank @Size(max=20) String conceptCode,Boolean refresh) {}
    private final GitHubRepositoryService repositories;
    public GitHubRepositoryController(GitHubRepositoryService repositories) { this.repositories=repositories; }
    @GetMapping("/members/me/github/repositories")
    public Map<String,?> list(@AuthenticationPrincipal Jwt jwt,@RequestParam(defaultValue="1") int page) {
        return Map.of("data",repositories.list(Long.parseLong(jwt.getSubject()),page));
    }
    @GetMapping("/members/me/github/repository-selections")
    public Map<String,?> selected(@AuthenticationPrincipal Jwt jwt) { return Map.of("data",repositories.get(Long.parseLong(jwt.getSubject()))); }
    @PutMapping("/members/me/github/repository-selections")
    public Map<String,?> save(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Selection request) {
        var references=request.repositories().stream().map(r->new PublicCodeCollector.Repository(r.owner(),r.name())).toList();
        return Map.of("data",repositories.save(Long.parseLong(jwt.getSubject()),references));
    }
    @PostMapping("/experiments/github-a/analyze-saved")
    public Map<String,?> analyze(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Analysis request) {
        return Map.of("data",repositories.analyze(Long.parseLong(jwt.getSubject()),request.conceptCode(),Boolean.TRUE.equals(request.refresh())));
    }
}

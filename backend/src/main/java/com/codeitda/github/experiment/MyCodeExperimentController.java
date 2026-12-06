package com.codeitda.github.experiment;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/experiments/github-a")
public class MyCodeExperimentController {
    public record RepositoryInput(@NotBlank @Size(max=39) String owner,@NotBlank @Size(max=100) String name) {}
    public record Analysis(@NotBlank @Size(max=20) String conceptCode,
        @NotNull @Size(min=1,max=2) List<@NotNull @Valid RepositoryInput> repositories,Boolean refresh) {}
    private final MyCodeExperimentService experiment;
    public MyCodeExperimentController(MyCodeExperimentService experiment) { this.experiment=experiment; }
    @PostMapping("/analyze")
    public Map<String,?> analyze(@Valid @RequestBody Analysis request) {
        var repositories=request.repositories().stream().map(r->new PublicCodeCollector.Repository(r.owner(),r.name())).toList();
        return Map.of("data",experiment.analyze(request.conceptCode(),repositories,Boolean.TRUE.equals(request.refresh())));
    }
}

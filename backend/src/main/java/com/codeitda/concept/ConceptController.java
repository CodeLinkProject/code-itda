package com.codeitda.concept;

import com.codeitda.subject.SubjectService;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1")
public class ConceptController {
    private final ConceptService concepts;
    private final SubjectService subjects;
    public ConceptController(ConceptService concepts, SubjectService subjects) { this.concepts = concepts; this.subjects = subjects; }
    @GetMapping("/subjects")
    public Map<String, ?> subjects() { return Map.of("data", subjects.list()); }
    @GetMapping("/subjects/{subjectId}/concept-map")
    public Map<String, ?> map(@PathVariable long subjectId, @AuthenticationPrincipal Jwt jwt) {
        return Map.of("data", concepts.map(subjectId, Long.parseLong(jwt.getSubject())));
    }
    @GetMapping("/concepts/{conceptId}")
    public Map<String, ?> detail(@PathVariable long conceptId, @AuthenticationPrincipal Jwt jwt) {
        return Map.of("data", concepts.detail(conceptId, Long.parseLong(jwt.getSubject())));
    }
    @PutMapping("/concepts/{conceptId}/completion")
    public Map<String, ?> complete(@PathVariable long conceptId, @AuthenticationPrincipal Jwt jwt) {
        return Map.of("data", concepts.complete(conceptId, Long.parseLong(jwt.getSubject())));
    }
}

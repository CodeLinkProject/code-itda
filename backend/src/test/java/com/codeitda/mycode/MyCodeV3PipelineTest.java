package com.codeitda.mycode;

import com.codeitda.github.GithubCollector;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:mycode-v3;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "mycode.v3.enabled=true", "mycode.analysis.timeout-seconds=900"
})
@ActiveProfiles("mycode-test")
@Sql(scripts = "file:../database/mycode-v3.sql")
class MyCodeV3PipelineTest {
    @MockitoBean GithubCollector github;
    @MockitoBean AiProviders ai;
    @Autowired MyCodeService service;

    @Test void summaryEmbeddingsAreReusedAndVerifiedUsingOriginalCode() {
        String source = "class Example { void save() { int value = 1; } }";
        var snapshot = new GithubCollector.Snapshot("demo/repo", "main", "/", "a".repeat(40),
            List.of(new GithubCollector.Source("Example.java", source, "java", "b".repeat(40))), 0, false);
        when(github.collect("demo/repo", "main", "/")).thenReturn(snapshot);
        when(ai.model(true)).thenReturn("openai:test");
        when(ai.summaryModel()).thenReturn("summary-test");
        when(ai.summarize(anyList(), anyString(), eq(true))).thenReturn(List.of("A persistence operation"));
        when(ai.embed(anyString(), eq(true), eq(true))).thenReturn(new double[] {1, 0});
        when(ai.verifyBatch(anyString(), anyList(), eq(true)))
            .thenReturn(List.of(new AiProviders.Verdict(true, "Supported by original code", false)));

        var first = service.analyze("member:123", "demo/repo", "main", "/", true, true);
        var second = service.reanalyze("member:123", first.id(), true, true);
        assertEquals(first.id(), second.id());
        verify(ai, times(1)).summarize(anyList(), anyString(), eq(true));
        verify(ai, times(1)).embed("A persistence operation", true, true);
        var result = service.search("member:123", Set.of(first.id()), null, "persistence", false, true, true);
        assertEquals(1, result.verified().size());
        assertEquals(source, result.verified().get(0).chunk().code());
        verify(ai).verifyBatch(eq("persistence"), eq(List.of(source)), eq(true));
    }
}

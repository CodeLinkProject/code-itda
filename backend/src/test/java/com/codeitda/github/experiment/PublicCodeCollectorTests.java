package com.codeitda.github.experiment;

import com.codeitda.global.ApiException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PublicCodeCollectorTests {
    private final GitHubPublicClient github=mock(GitHubPublicClient.class);
    private final PublicCodeCollector collector=new PublicCodeCollector(github);
    private final PublicCodeCollector.Repository repository=new PublicCodeCollector.Repository("owner","repo");
    private static final String COMMIT="a".repeat(40),TREE="b".repeat(40),BLOB="c".repeat(40);
    @BeforeEach void configure() {
        when(github.get("/repos/{owner}/{repo}","owner","repo")).thenReturn(Map.of("private",false,"default_branch","feature/db"));
        when(github.get("/repos/{owner}/{repo}/commits/{ref}","owner","repo","feature/db"))
            .thenReturn(Map.of("sha",COMMIT,"commit",Map.of("tree",Map.of("sha",TREE))));
        when(github.get("/repos/{owner}/{repo}/git/trees/{sha}?recursive=1","owner","repo",TREE))
            .thenReturn(Map.of("truncated",false,"tree",List.of(entry("src/Entity.java",100))));
        when(github.get("/repos/{owner}/{repo}/git/blobs/{sha}","owner","repo",BLOB)).thenReturn(blob());
    }
    private Map<String,Object> entry(String path,int size) {
        return Map.of("type","blob","mode","100644","path",path,"size",size,"sha",BLOB);
    }
    private Map<String,Object> blob() {
        String source="@Entity\nclass Student {}\nString password = \"example-only\";";
        return Map.of("encoding","base64","content",Base64.getEncoder().encodeToString(source.getBytes(StandardCharsets.UTF_8)));
    }
    private PublicCodeCollector.Loaded load(boolean refresh) { return collector.load(repository,refresh,System.nanoTime()+30_000_000_000L); }
    @Test void cachesPinnedPublicSnapshotAndRefreshFetchesAgain() {
        var first=load(false);
        assertFalse(first.cached());
        assertEquals(COMMIT,first.snapshot().commitSha());
        assertFalse(first.snapshot().files().getFirst().text().contains("example-only"));
        assertTrue(load(false).cached());
        assertFalse(load(true).cached());
        verify(github,times(3)).get("/repos/{owner}/{repo}","owner","repo");
        verify(github,times(2)).get("/repos/{owner}/{repo}/commits/{ref}","owner","repo","feature/db");
    }
    @Test void rechecksPublicVisibilityEvenForCachedResults() {
        load(false);
        when(github.get("/repos/{owner}/{repo}","owner","repo")).thenReturn(Map.of("private",true));
        assertEquals("PUBLIC_REPOSITORIES_ONLY",assertThrows(ApiException.class,()->load(false)).code);
        verify(github,times(1)).get("/repos/{owner}/{repo}/commits/{ref}","owner","repo","feature/db");
    }
    @Test void appliesFileCountSizeAndPathLimitsAndMarksPartialCollection() {
        var entries=new ArrayList<Map<String,Object>>();
        for(int i=0;i<13;i++) entries.add(entry("db/"+i+".sql",100));
        entries.add(entry("db/huge.sql",32769));
        entries.add(entry("src/secret.java",100));
        entries.add(entry("node_modules/a.js",100));
        entries.add(Map.of("type","blob","path","missing-mode.java","size",100,"sha",BLOB));
        when(github.get("/repos/{owner}/{repo}/git/trees/{sha}?recursive=1","owner","repo",TREE))
            .thenReturn(Map.of("truncated",true,"tree",entries));
        var result=load(false);
        assertTrue(result.snapshot().partial());
        assertEquals(14,result.snapshot().eligibleFiles());
        assertEquals(12,result.snapshot().files().size());
        assertTrue(load(false).cached());
        verify(github,times(12)).get("/repos/{owner}/{repo}/git/blobs/{sha}","owner","repo",BLOB);
    }
    @Test void transientFailuresProducePartialResultsAndAreRetried() {
        when(github.get("/repos/{owner}/{repo}/git/blobs/{sha}","owner","repo",BLOB))
            .thenThrow(GitHubPublicClient.error("GITHUB_LIMIT_OR_FORBIDDEN","temporary"))
            .thenReturn(blob());
        var first=load(false);
        assertTrue(first.snapshot().partial());
        assertTrue(first.snapshot().files().isEmpty());
        var next=load(false);
        assertFalse(next.cached());
        assertEquals(1,next.snapshot().files().size());
    }
    @Test void rejectsArbitraryHostsTraversalAndExpiredBudgetBeforeAnyNetworkCall() {
        for(String owner:new String[]{"https://evil.example","../owner","owner?redirect=evil"}) {
            assertThrows(ApiException.class,()->new PublicCodeCollector.Repository(owner,"repo"));
        }
        assertThrows(ApiException.class,()->new PublicCodeCollector.Repository("owner",".."));
        assertEquals("MYCODE_TIME_LIMIT",assertThrows(ApiException.class,()->collector.load(repository,false,System.nanoTime()-1)).code);
        verifyNoInteractions(github);
    }
}

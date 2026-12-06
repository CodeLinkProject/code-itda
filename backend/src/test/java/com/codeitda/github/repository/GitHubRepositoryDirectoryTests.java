package com.codeitda.github.repository;

import com.codeitda.github.experiment.GitHubPublicClient;
import com.codeitda.github.experiment.PublicCodeCollector;
import com.codeitda.global.ApiException;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GitHubRepositoryDirectoryTests {
    private final GitHubPublicClient github=mock(GitHubPublicClient.class);
    private final GitHubRepositoryDirectory directory=new GitHubRepositoryDirectory(github);
    private final GitHubSelectionStore.Account account=new GitHubSelectionStore.Account(1,100,"old-login");
    @Test void missingDurableIdNeverFallsBackToAnOldUsername() {
        when(github.get("/user/{id}",100L)).thenThrow(new ApiException(org.springframework.http.HttpStatus.BAD_GATEWAY,"GITHUB_REPOSITORY_NOT_FOUND","not found"));
        assertEquals("GITHUB_ACCOUNT_UNAVAILABLE",assertThrows(ApiException.class,()->directory.list(account,1)).code);
        verify(github).get("/user/{id}",100L);
        verifyNoMoreInteractions(github);
    }
    private Map<String,Object> repository(long id,long owner,boolean isPrivate) {
        return Map.of("id",id,"owner",Map.of("id",owner,"login","new-login"),"name","repo","private",isPrivate);
    }
    @Test void resolvesDurableUserIdFiltersPrivateAndOtherOwnersAndKeepsPagination() {
        when(github.get("/user/{id}",100L)).thenReturn(Map.of("id",100,"login","new-login"));
        when(github.page("/users/{login}/repos?type=owner&sort=updated&direction=desc&per_page=30&page={page}","new-login",1))
            .thenReturn(new GitHubPublicClient.Page(List.of(repository(10,100,false),repository(11,100,true),repository(12,200,false)),true));
        var result=directory.list(account,1);
        assertEquals("new-login",result.login());
        assertTrue(result.hasNext());
        assertEquals(List.of(10L),result.repositories().stream().map(GitHubRepositoryDirectory.Repository::repositoryId).toList());
    }
    @Test void rejectsTransferredPrivateOrReusedRepositoryNames() {
        var reference=new PublicCodeCollector.Repository("new-login","repo");
        for(var data:List.of(repository(10,200,false),repository(10,100,true),repository(99,100,false))) {
            when(github.get("/repos/{owner}/{repo}","new-login","repo")).thenReturn(data);
            assertEquals("GITHUB_SELECTION_UNAVAILABLE",assertThrows(ApiException.class,()->directory.validate(account,reference,10L)).code);
        }
    }
    @Test void checksPageBoundsAndMarksCapExplicitly() {
        assertThrows(ApiException.class,()->directory.list(account,0));
        assertThrows(ApiException.class,()->directory.list(account,101));
        verifyNoInteractions(github);
        when(github.get("/user/{id}",100L)).thenReturn(Map.of("id",100,"login","new-login"));
        when(github.page("/users/{login}/repos?type=owner&sort=updated&direction=desc&per_page=30&page={page}","new-login",100))
            .thenReturn(new GitHubPublicClient.Page(List.of(),true));
        var page=directory.list(account,100);
        assertFalse(page.hasNext());
        assertTrue(page.limited());
    }
}

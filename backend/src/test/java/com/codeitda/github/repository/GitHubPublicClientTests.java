package com.codeitda.github.repository;

import com.codeitda.global.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class GitHubPublicClientTests {
    @Test void readsListAndReportsNextPageWithoutFollowingLink() {
        var builder=RestClient.builder().baseUrl("https://api.github.com");
        var server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.github.com/users/student/repos?page=1"))
            .andRespond(withSuccess("[{\"id\":1,\"name\":\"repo\"}]",MediaType.APPLICATION_JSON)
                .header("Link","<https://api.github.com/users/student/repos?page=2>; rel=\"next\""));
        var result=new GitHubPublicClient(builder.build()).page("/users/{login}/repos?page={page}","student",1);
        assertTrue(result.hasNext());
        assertEquals("repo",result.items().getFirst().get("name"));
        server.verify();
    }
    @Test void encodesRefAndReadsGithubJson() {
        var builder=RestClient.builder().baseUrl("https://api.github.com");
        var server=MockRestServiceServer.bindTo(builder).build();
        var github=new GitHubPublicClient(builder.build());
        server.expect(requestTo("https://api.github.com/repos/owner/repo/commits/feature%2Fdb"))
            .andRespond(withSuccess("{\"sha\":\"example\"}",MediaType.APPLICATION_JSON));
        assertEquals("example",github.get("/repos/{owner}/{repo}/commits/{ref}","owner","repo","feature/db").get("sha"));
        server.verify();
    }
    @Test void upstreamErrorsUseControlledMessagesAndNeverExposeBody() {
        for(var status:new HttpStatus[]{HttpStatus.FORBIDDEN,HttpStatus.NOT_FOUND,HttpStatus.MOVED_PERMANENTLY,HttpStatus.INTERNAL_SERVER_ERROR}) {
            var builder=RestClient.builder().baseUrl("https://api.github.com");
            var server=MockRestServiceServer.bindTo(builder).build();
            server.expect(requestTo("https://api.github.com/repos/owner/repo"))
                .andRespond(withStatus(status).body("upstream-internal-secret"));
            var github=new GitHubPublicClient(builder.build());
            var error=assertThrows(ApiException.class,()->github.get("/repos/{owner}/{repo}","owner","repo"));
            assertFalse(error.getMessage().contains("upstream-internal-secret"));
            server.verify();
        }
    }
    @Test void malformedJsonIsAControlledError() {
        for(String invalid:new String[]{"not-json","null"}) {
        var builder=RestClient.builder().baseUrl("https://api.github.com");
        var server=MockRestServiceServer.bindTo(builder).build();
        server.expect(anything()).andRespond(withSuccess(invalid,MediaType.APPLICATION_JSON));
        var github=new GitHubPublicClient(builder.build());
        assertEquals("GITHUB_INVALID_RESPONSE",assertThrows(ApiException.class,()->github.get("/repos/owner/repo")).code);
        }
    }
}

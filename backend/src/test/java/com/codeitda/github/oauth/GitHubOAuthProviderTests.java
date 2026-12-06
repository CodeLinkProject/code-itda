package com.codeitda.github.oauth;

import com.codeitda.global.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class GitHubOAuthProviderTests {
    private final GitHubOAuthSettings settings=new GitHubOAuthSettings("test-client","test-secret","http://127.0.0.1:5173/api/v1/auth/github/callback","http://127.0.0.1:5173");
    @Test void authorizationUsesStatePkceAndFixedCallbackWithoutClientSecret() {
        var store=new GitHubOAuthFlowStore();
        var started=store.start(null,null);
        String url=new GitHubOAuthProvider(settings).authorizationUrl(started);
        assertTrue(url.startsWith("https://github.com/login/oauth/authorize?"));
        assertTrue(url.contains("code_challenge_method=S256"));
        assertTrue(url.contains("state="+started.state()));
        assertTrue(url.contains("code_challenge="+started.challenge()));
        assertFalse(url.contains("test-secret"));
        assertFalse(url.contains(store.consume(started.state(),started.browserToken()).verifier()));
    }
    @Test void exchangesCodeWithVerifierThenReadsIdentityAndVerifiedPrimaryEmail() {
        var authBuilder=RestClient.builder().baseUrl("https://github.com");
        var apiBuilder=RestClient.builder().baseUrl("https://api.github.com");
        var auth=MockRestServiceServer.bindTo(authBuilder).build();
        var api=MockRestServiceServer.bindTo(apiBuilder).build();
        auth.expect(requestTo("https://github.com/login/oauth/access_token"))
            .andExpect(content().string(containsString("code_verifier=original-verifier")))
            .andRespond(withSuccess("{\"access_token\":\"test-only-token\"}",MediaType.APPLICATION_JSON));
        api.expect(requestTo("https://api.github.com/user")).andExpect(header("Authorization","Bearer test-only-token"))
            .andRespond(withSuccess("{\"id\":123,\"login\":\"student\"}",MediaType.APPLICATION_JSON));
        api.expect(requestTo("https://api.github.com/user/emails?per_page=100"))
            .andRespond(withSuccess("[{\"email\":\"unverified@example.com\",\"primary\":true,\"verified\":false},{\"email\":\"verified@example.com\",\"primary\":true,\"verified\":true}]",MediaType.APPLICATION_JSON));
        var provider=new GitHubOAuthProvider(settings,authBuilder.build(),apiBuilder.build());
        var authorization=provider.exchange("test-code","original-verifier");
        assertEquals(123,authorization.profile().id());
        assertEquals("verified@example.com",provider.verifiedEmail(authorization.token()));
        assertFalse(authorization.toString().contains("test-only-token"));
        auth.verify();api.verify();
    }
    @Test void missingTokenAndUnverifiedEmailAreRejected() {
        var builder=RestClient.builder().baseUrl("https://github.com");
        var auth=MockRestServiceServer.bindTo(builder).build();
        auth.expect(anything()).andRespond(withSuccess("{\"error\":\"bad_verification_code\"}",MediaType.APPLICATION_JSON));
        var apiBuilder=RestClient.builder().baseUrl("https://api.github.com");
        var api=MockRestServiceServer.bindTo(apiBuilder).build();
        api.expect(anything()).andRespond(withSuccess("[{\"email\":\"unknown@example.com\",\"verified\":false}]",MediaType.APPLICATION_JSON));
        var provider=new GitHubOAuthProvider(settings,builder.build(),apiBuilder.build());
        assertEquals("GITHUB_OAUTH_FAILED",assertThrows(ApiException.class,()->provider.exchange("bad","verifier")).code);
        assertEquals("GITHUB_VERIFIED_EMAIL_REQUIRED",assertThrows(ApiException.class,()->provider.verifiedEmail("test-token")).code);
    }
    @Test void missingConfigurationFailsBeforeNetworkAndRejectsUnsafeConfiguredRedirects() {
        var disabled=new GitHubOAuthSettings("","","http://127.0.0.1/callback","http://127.0.0.1");
        assertFalse(disabled.enabled());
        assertEquals("GITHUB_OAUTH_NOT_CONFIGURED",assertThrows(ApiException.class,disabled::requireEnabled).code);
        assertThrows(IllegalArgumentException.class,()->new GitHubOAuthSettings("a","b","https://user:pass@example.com/callback","https://example.com"));
    }
    @Test void diagnosticsKeepOnlyAllowlistedErrorAndNeverStoreProviderSecrets(@org.junit.jupiter.api.io.TempDir java.nio.file.Path directory) throws Exception {
        var builder=RestClient.builder().baseUrl("https://github.com");
        var server=MockRestServiceServer.bindTo(builder).build();
        server.expect(anything()).andRespond(withSuccess("{\"error\":\"incorrect_client_credentials\",\"error_description\":\"test-secret authorization-code verifier-value\"}",MediaType.APPLICATION_JSON));
        var path=directory.resolve("oauth.json");
        var provider=new GitHubOAuthProvider(settings,builder.build(),RestClient.create(),path.toString());
        var error=assertThrows(ApiException.class,()->provider.exchange("authorization-code","verifier-value"));
        assertEquals("GITHUB_OAUTH_FAILED",error.code);
        String content=java.nio.file.Files.readString(path);
        assertTrue(content.contains("token_exchange")); assertTrue(content.contains("incorrect_client_credentials"));
        for(String secret:new String[]{"test-secret","authorization-code","verifier-value","error_description"}) assertFalse(content.contains(secret));
        server.verify();
    }
    @Test void unknownProviderErrorCannotInjectDiagnosticContent(@org.junit.jupiter.api.io.TempDir java.nio.file.Path directory) throws Exception {
        var builder=RestClient.builder().baseUrl("https://github.com");
        var server=MockRestServiceServer.bindTo(builder).build();
        server.expect(anything()).andRespond(withSuccess("{\"error\":\"sensitive-provider-text\"}",MediaType.APPLICATION_JSON));
        var path=directory.resolve("oauth.json");
        var provider=new GitHubOAuthProvider(settings,builder.build(),RestClient.create(),path.toString());
        assertThrows(ApiException.class,()->provider.exchange("code","verifier"));
        String content=java.nio.file.Files.readString(path);
        assertTrue(content.contains("unknown_provider_error")); assertFalse(content.contains("sensitive-provider-text"));
    }
}

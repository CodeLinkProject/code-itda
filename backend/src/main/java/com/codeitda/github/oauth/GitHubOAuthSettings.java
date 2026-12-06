package com.codeitda.github.oauth;

import com.codeitda.global.ApiException;
import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class GitHubOAuthSettings {
    final String clientId,clientSecret,callback,frontend;
    public GitHubOAuthSettings(@Value("${github.oauth.client-id:}") String clientId,
        @Value("${github.oauth.client-secret:}") String clientSecret,
        @Value("${github.oauth.callback:http://127.0.0.1:5173/api/v1/auth/github/callback}") String callback,
        @Value("${github.oauth.frontend-origin:http://127.0.0.1:5173}") String frontend) {
        this.clientId=clientId.strip(); this.clientSecret=clientSecret.strip();
        validate(callback); validate(frontend);
        this.callback=callback; this.frontend=frontend.replaceAll("/+$","");
    }
    private static void validate(String value) {
        URI uri=URI.create(value);
        if(!java.util.Set.of("http","https").contains(uri.getScheme()) || uri.getHost()==null
            || uri.getUserInfo()!=null || uri.getFragment()!=null || uri.getQuery()!=null) {
            throw new IllegalArgumentException("Invalid GitHub OAuth redirect configuration");
        }
    }
    public boolean enabled() { return !clientId.isEmpty() && !clientSecret.isEmpty(); }
    public void requireEnabled() {
        if(!enabled()) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,"GITHUB_OAUTH_NOT_CONFIGURED","GitHub 로그인 설정이 아직 준비되지 않았습니다.");
    }
}

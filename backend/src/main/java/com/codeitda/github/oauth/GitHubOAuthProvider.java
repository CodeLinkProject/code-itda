package com.codeitda.github.oauth;

import com.codeitda.global.ApiException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.*;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.json.JsonMapper;

@Component
public class GitHubOAuthProvider {
    public record Profile(long id,String login) {}
    public record Authorization(Profile profile,String token) {
        @Override public String toString() { return "GitHubAuthorization[redacted]"; }
    }
    private final GitHubOAuthSettings settings;
    private final RestClient authorization,api;
    private final JsonMapper mapper=new JsonMapper();
    private final String diagnosticsFile;
    private static final org.slf4j.Logger log=org.slf4j.LoggerFactory.getLogger(GitHubOAuthProvider.class);
    private static final Set<String> SAFE_ERRORS=Set.of("incorrect_client_credentials","redirect_uri_mismatch","bad_verification_code",
        "unverified_user_email","bad_refresh_token","unsupported_grant_type");
    @Autowired
    public GitHubOAuthProvider(GitHubOAuthSettings settings,
            @org.springframework.beans.factory.annotation.Value("${github.oauth.diagnostics-file:}") String diagnosticsFile) {
        this(settings,client("https://github.com"),client("https://api.github.com"),diagnosticsFile);
    }
    public GitHubOAuthProvider(GitHubOAuthSettings settings) { this(settings,""); }
    GitHubOAuthProvider(GitHubOAuthSettings settings,RestClient authorization,RestClient api) {
        this(settings,authorization,api,"");
    }
    GitHubOAuthProvider(GitHubOAuthSettings settings,RestClient authorization,RestClient api,String diagnosticsFile) {
        this.settings=settings; this.authorization=authorization; this.api=api; this.diagnosticsFile=diagnosticsFile;
    }
    private static RestClient client(String base) {
        var factory=new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER).build());
        factory.setReadTimeout(Duration.ofSeconds(5));
        return RestClient.builder().baseUrl(base).requestFactory(factory).defaultHeader("Accept","application/json")
            .defaultHeader("User-Agent","CodeItda-GitHub-OAuth").defaultHeader("X-GitHub-Api-Version","2022-11-28").build();
    }
    public String authorizationUrl(GitHubOAuthFlowStore.Started started) {
        settings.requireEnabled();
        return UriComponentsBuilder.fromUriString("https://github.com/login/oauth/authorize")
            .queryParam("client_id",settings.clientId).queryParam("redirect_uri",settings.callback)
            .queryParam("scope","user:email").queryParam("state",started.state())
            .queryParam("code_challenge",started.challenge()).queryParam("code_challenge_method","S256")
            .queryParam("prompt","select_account").build().encode().toUriString();
    }
    public Authorization exchange(String code,String verifier) {
        settings.requireEnabled();
        if(code==null || code.isBlank() || code.length()>1024) throw failure("token_exchange","invalid_callback_code",0);
        var form=new LinkedMultiValueMap<String,String>();
        form.add("client_id",settings.clientId);form.add("client_secret",settings.clientSecret);
        form.add("redirect_uri",settings.callback);form.add("code",code);form.add("code_verifier",verifier);
        var response=object(read(authorization.post().uri("/login/oauth/access_token").contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form),"token_exchange"),"token_exchange");
        if(response.containsKey("error")) {
            String reason=response.get("error") instanceof String error && SAFE_ERRORS.contains(error)?error:"unknown_provider_error";
            throw failure("token_exchange",reason,200);
        }
        if(!(response.get("access_token") instanceof String token) || token.isBlank() || token.length()>2048 || token.chars().anyMatch(Character::isWhitespace)) throw failure("token_exchange","missing_access_token",200);
        var user=object(read(api.get().uri("/user").header("Authorization","Bearer "+token),"identity"),"identity");
        if(!(user.get("id") instanceof Number id) || id.longValue()<1 || !(user.get("login") instanceof String login)
            || !login.matches("[A-Za-z0-9][A-Za-z0-9-]{0,99}")) throw failure("identity","invalid_identity_response",200);
        return new Authorization(new Profile(id.longValue(),login),token);
    }
    public String verifiedEmail(String token) {
        Object response=read(api.get().uri("/user/emails?per_page=100").header("Authorization","Bearer "+token),"verified_emails");
        if(!(response instanceof List<?> emails)) throw failure("verified_emails","invalid_email_response",200);
        return emails.stream().map(e->object(e,"verified_emails")).filter(e->Boolean.TRUE.equals(e.get("verified")))
            .sorted(Comparator.comparing(e->!Boolean.TRUE.equals(e.get("primary"))))
            .map(e->e.get("email")).filter(String.class::isInstance).map(String.class::cast)
            .filter(e->e.length()<=254 && e.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"))
            .findFirst().orElseThrow(()->new ApiException(HttpStatus.BAD_REQUEST,"GITHUB_VERIFIED_EMAIL_REQUIRED","GitHub에서 확인된 이메일이 필요합니다. 기존 서비스 계정으로 로그인한 뒤 연결할 수도 있습니다."));
    }
    private Object read(RestClient.RequestHeadersSpec<?> request,String phase) {
        try {
            return request.exchange((req,response)->{
                if(response.getStatusCode().value()!=200) throw failure(phase,"http_failure",response.getStatusCode().value());
                byte[] bytes=response.getBody().readNBytes(1024*1024+1);
                if(bytes.length>1024*1024) throw failure(phase,"response_too_large",200);
                Object value=mapper.readValue(bytes,Object.class);
                if(value==null) throw failure(phase,"empty_response",200);
                return value;
            });
        } catch(ApiException ex) { throw ex; }
        catch(RestClientException | tools.jackson.core.JacksonException | java.io.UncheckedIOException ex) {
            throw failure(phase,ex instanceof tools.jackson.core.JacksonException?"invalid_json":"network_or_timeout",0);
        }
    }
    @SuppressWarnings("unchecked")
    private Map<String,Object> object(Object value,String phase) {
        if(value instanceof Map<?,?> map) return (Map<String,Object>)map;
        throw failure(phase,"invalid_response_shape",200);
    }
    private ApiException failure(String phase,String reason,int httpStatus) {
        // Fixed local stage/reason identifiers only. Never include provider bodies, URLs, headers or exception text.
        log.warn("GitHub OAuth failure: phase={} reason={} httpStatus={}",phase,reason,httpStatus);
        if(!diagnosticsFile.isBlank()) {
            try {
                var path=java.nio.file.Path.of(diagnosticsFile);
                if(path.getParent()!=null) java.nio.file.Files.createDirectories(path.getParent());
                java.nio.file.Files.writeString(path,mapper.writeValueAsString(Map.of("phase",phase,"reason",reason,"httpStatus",httpStatus,
                    "observedAt",java.time.Instant.now().toString()))+"\n");
            } catch(java.io.IOException | RuntimeException ex) { log.warn("Local OAuth diagnostic file unavailable"); }
        }
        return new ApiException(HttpStatus.BAD_GATEWAY,"GITHUB_OAUTH_FAILED","GitHub 인증을 완료하지 못했습니다. 잠시 후 다시 시작해주세요.");
    }
}

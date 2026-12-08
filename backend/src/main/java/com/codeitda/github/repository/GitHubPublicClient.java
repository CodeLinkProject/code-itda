package com.codeitda.github.repository;

import com.codeitda.global.ApiException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.json.JsonMapper;

@Component
public class GitHubPublicClient {
    private static final int MAX_RESPONSE_BYTES=8*1024*1024;
    private final RestClient client;
    private final JsonMapper mapper=new JsonMapper();

    @Autowired
    public GitHubPublicClient(@Value("${GITHUB_TOKEN:}") String token) {
        var factory=new JdkClientHttpRequestFactory(HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build());
        factory.setReadTimeout(Duration.ofSeconds(5));
        var builder=RestClient.builder().baseUrl("https://api.github.com").requestFactory(factory)
            .defaultHeader("Accept","application/vnd.github+json")
            .defaultHeader("X-GitHub-Api-Version","2022-11-28")
            .defaultHeader("User-Agent","CodeItda-RepositoryDirectory");
        if(!token.isBlank()) builder.defaultHeader("Authorization","Bearer "+token.strip());
        client=builder.build();
    }
    GitHubPublicClient(RestClient client) { this.client=client; }

    public record Page(List<Map<String,Object>> items,boolean hasNext) {}
    private record Payload(Object value,String link) {}
    @SuppressWarnings("unchecked")
    public Map<String,Object> get(String template,Object... variables) {
        Object value=read(template,variables).value();
        if(value instanceof Map<?,?> map) return (Map<String,Object>)map;
        throw error("GITHUB_INVALID_RESPONSE","GitHub 응답 구조가 올바르지 않습니다.");
    }
    @SuppressWarnings("unchecked")
    public Page page(String template,Object... variables) {
        Payload response=read(template,variables);
        if(!(response.value() instanceof List<?> list)) throw error("GITHUB_INVALID_RESPONSE","GitHub 목록 응답이 올바르지 않습니다.");
        var items=list.stream().map(value->{
            if(value instanceof Map<?,?> map) return (Map<String,Object>)map;
            throw error("GITHUB_INVALID_RESPONSE","GitHub 목록 항목이 올바르지 않습니다.");
        }).toList();
        boolean next=response.link()!=null && response.link().matches("(?s).*;\\s*rel=\"next\".*");
        return new Page(items,next);
    }
    private Payload read(String template,Object... variables) {
        try {
            return client.get().uri(template,variables).exchange((request,response)->{
                int status=response.getStatusCode().value();
                if(status==404) throw error("GITHUB_REPOSITORY_NOT_FOUND","공개 저장소를 찾을 수 없습니다. 이름과 공개 여부를 확인해주세요.");
                if(status==403 || status==429) throw error("GITHUB_LIMIT_OR_FORBIDDEN","GitHub 요청 한도 또는 접근 제한에 도달했습니다. 잠시 후 다시 시도해주세요.");
                if(status==301 || status==302 || status==307 || status==308) throw error("GITHUB_REPOSITORY_MOVED","이름이 바뀐 저장소입니다. 현재 owner/repository로 다시 입력해주세요.");
                if(status!=200) throw error("GITHUB_UNAVAILABLE","GitHub에서 코드를 읽지 못했습니다. 빈 저장소인지도 확인해주세요.");
                byte[] bytes=response.getBody().readNBytes(MAX_RESPONSE_BYTES+1);
                if(bytes.length>MAX_RESPONSE_BYTES) throw error("GITHUB_RESPONSE_TOO_LARGE","저장소 목록이 분석 가능한 크기를 초과했습니다.");
                var parsed=mapper.readValue(bytes,Object.class);
                if(parsed==null) throw error("GITHUB_INVALID_RESPONSE","GitHub 응답이 비어 있습니다.");
                return new Payload(parsed,response.getHeaders().getFirst("Link"));
            });
        } catch(ApiException ex) { throw ex; }
        catch(RestClientException | java.io.UncheckedIOException ex) { throw error("GITHUB_UNAVAILABLE","GitHub 연결에 실패했습니다. 잠시 후 다시 시도해주세요."); }
        catch(tools.jackson.core.JacksonException ex) { throw error("GITHUB_INVALID_RESPONSE","GitHub 응답을 해석하지 못했습니다."); }
    }
    static ApiException error(String code,String message) { return new ApiException(HttpStatus.BAD_GATEWAY,code,message); }
}

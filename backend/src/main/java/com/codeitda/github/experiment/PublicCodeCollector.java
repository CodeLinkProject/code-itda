package com.codeitda.github.experiment;

import com.codeitda.global.ApiException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class PublicCodeCollector {
    public static final int MAX_FILES=12;
    private static final int MAX_FILE_BYTES=32768;
    public record Repository(String owner,String name) {
        public Repository {
            if(owner==null || name==null || !owner.matches("[A-Za-z0-9][A-Za-z0-9-]{0,38}")
                || !name.matches("[A-Za-z0-9_.-]{1,100}") || name.equals(".") || name.equals("..")) {
                throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_REPOSITORY","GitHub의 owner/repository 형식으로 입력해주세요.");
            }
        }
        public String fullName() { return owner+"/"+name; }
    }
    public record SourceFile(String path,String text) {}
    public record Snapshot(String repository,String commitSha,Instant analyzedAt,int eligibleFiles,
                           List<SourceFile> files,boolean partial,String warning) {}
    public record Loaded(Snapshot snapshot,boolean cached) {}
    private final GitHubPublicClient github;
    private final Map<String,Snapshot> cache=new HashMap<>();
    public PublicCodeCollector(GitHubPublicClient github) { this.github=github; }

    public Loaded load(Repository repository,boolean refresh,long deadline) {
        requireTime(deadline);
        var metadata=github.get("/repos/{owner}/{repo}",repository.owner(),repository.name());
        if(!Boolean.FALSE.equals(metadata.get("private"))) {
            throw new ApiException(HttpStatus.BAD_REQUEST,"PUBLIC_REPOSITORIES_ONLY","이 실험은 공개 저장소만 지원합니다.");
        }
        String key=repository.fullName().toLowerCase(Locale.ROOT);
        synchronized(cache) {
            cache.values().removeIf(s->s.analyzedAt().isBefore(Instant.now().minusSeconds(600)));
            var previous=cache.get(key);
            if(!refresh && previous!=null) return new Loaded(previous,true);
            if(refresh) cache.remove(key);
        }
        String branch=text(metadata,"default_branch");
        requireTime(deadline);
        var commit=github.get("/repos/{owner}/{repo}/commits/{ref}",repository.owner(),repository.name(),branch);
        String commitSha=sha(commit,"sha");
        String treeSha=sha(map(map(commit.get("commit")).get("tree")),"sha");
        requireTime(deadline);
        var tree=github.get("/repos/{owner}/{repo}/git/trees/{sha}?recursive=1",repository.owner(),repository.name(),treeSha);
        if(!(tree.get("tree") instanceof List<?> items)) throw GitHubPublicClient.error("GITHUB_INVALID_RESPONSE","저장소 파일 목록이 올바르지 않습니다.");
        var eligible=items.stream().map(PublicCodeCollector::map)
            .filter(e->"blob".equals(e.get("type")))
            .filter(e->"100644".equals(e.get("mode")) || "100755".equals(e.get("mode")))
            .filter(e->eligible(text(e,"path"))).toList();
        var candidates=eligible.stream()
            .filter(e->e.get("size") instanceof Number size && size.longValue()>=0 && size.longValue()<=MAX_FILE_BYTES)
            .sorted(Comparator.<Map<String,Object>>comparingInt(e->priority(text(e,"path"))).thenComparing(e->text(e,"path")))
            .toList();
        boolean partial=Boolean.TRUE.equals(tree.get("truncated")) || candidates.size()>MAX_FILES || candidates.size()<eligible.size();
        boolean cacheable=true;
        String warning=partial ? "파일 수 또는 GitHub 목록 제한으로 일부 코드만 분석했습니다. 결과가 없더라도 저장소 전체에 관련 코드가 없다는 뜻은 아닙니다." : "";
        var files=new ArrayList<SourceFile>();
        for(var entry:candidates.stream().limit(MAX_FILES).toList()) {
            try {
                requireTime(deadline);
                var blob=github.get("/repos/{owner}/{repo}/git/blobs/{sha}",repository.owner(),repository.name(),sha(entry,"sha"));
                if(!"base64".equals(blob.get("encoding"))) { partial=true; warning="지원하지 않는 파일 인코딩을 제외했습니다."; continue; }
                byte[] bytes=Base64.getDecoder().decode(text(blob,"content").replaceAll("\\s",""));
                if(bytes.length>MAX_FILE_BYTES) { partial=true; warning="크기 제한을 초과한 파일을 제외했습니다."; continue; }
                String source=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
                if(source.indexOf('\0')>=0) { partial=true; warning="바이너리 파일을 제외했습니다."; continue; }
                files.add(new SourceFile(text(entry,"path"),CodeMatcher.sanitize(source)));
            } catch(java.nio.charset.CharacterCodingException | IllegalArgumentException ex) {
                partial=true; warning="UTF-8 텍스트로 읽을 수 없는 파일을 제외했습니다.";
            } catch(ApiException ex) {
                partial=true; cacheable=false; warning=ex.getMessage()+" 수집한 파일까지만 분석했습니다."; break;
            }
        }
        var snapshot=new Snapshot(repository.fullName(),commitSha,Instant.now(),eligible.size(),List.copyOf(files),partial,warning);
        // Reuse deterministic file limits; transient HTTP failures must be recoverable on retry.
        if(cacheable) synchronized(cache) {
            if(cache.size()>=16) cache.entrySet().stream().min(Comparator.comparing(e->e.getValue().analyzedAt()))
                .ifPresent(e->cache.remove(e.getKey()));
            cache.put(key,snapshot);
        }
        return new Loaded(snapshot,false);
    }
    static boolean eligible(String path) {
        String value=path.toLowerCase(Locale.ROOT);
        if(value.startsWith("/") || value.contains("\\") || value.chars().anyMatch(Character::isISOControl)) return false;
        if(Arrays.stream(value.split("/")).anyMatch(p->Set.of("..",".git","node_modules","vendor","dist","build","target",".next","coverage","test","tests").contains(p))) return false;
        String filename=value.substring(value.lastIndexOf('/')+1);
        if(filename.startsWith(".") || filename.matches(".*(?:secret|credential|password|token|private.?key).*")) return false;
        if(value.contains(".test.") || value.contains(".spec.") || value.endsWith(".min.js") || value.endsWith(".d.ts")) return false;
        return value.matches(".*\\.(?:sql|java|kt|js|ts|py|rb|go|cs|php|rs|xml|prisma)$");
    }
    private static int priority(String path) {
        String value=path.toLowerCase(Locale.ROOT);
        if(value.endsWith(".sql")) return 0;
        if(value.matches(".*(?:schema|migration|repository|entity|dao).*")) return 1;
        return value.matches(".*(?:service|model).*") ? 2 : 3;
    }
    static void requireTime(long deadline) {
        if(System.nanoTime()>=deadline) throw new ApiException(HttpStatus.GATEWAY_TIMEOUT,"MYCODE_TIME_LIMIT","분석 시간 제한에 도달했습니다.");
    }
    @SuppressWarnings("unchecked")
    private static Map<String,Object> map(Object value) {
        if(value instanceof Map<?,?> map) return (Map<String,Object>)map;
        throw GitHubPublicClient.error("GITHUB_INVALID_RESPONSE","GitHub 응답 구조가 올바르지 않습니다.");
    }
    private static String text(Map<String,Object> value,String name) {
        if(value.get(name) instanceof String text) return text;
        throw GitHubPublicClient.error("GITHUB_INVALID_RESPONSE","GitHub 응답 필드가 올바르지 않습니다.");
    }
    private static String sha(Map<String,Object> value,String name) {
        String sha=text(value,name);
        if(!sha.matches("(?:[0-9a-f]{40}|[0-9a-f]{64})")) throw GitHubPublicClient.error("GITHUB_INVALID_RESPONSE","GitHub 커밋 식별자가 올바르지 않습니다.");
        return sha;
    }
}

package com.codeitda.github;

import com.codeitda.mycode.MyCodeProblem;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Reads public snapshots via a fixed API origin. */
@Component
public class GithubCollector {
    private static final Pattern REPO = Pattern.compile("[A-Za-z0-9-]{1,39}/[A-Za-z0-9_.-]{1,100}");
    private static final Pattern SHA = Pattern.compile("[0-9a-f]{40}");
    private static final Set<String> EXT = Set.of("java", "kt", "py", "js", "ts", "tsx", "jsx", "go", "rs", "c", "h", "cpp", "cs", "sql", "rb", "php", "swift");
    private static final Pattern EXCLUDED = Pattern.compile("(^|.*/)(node_modules|vendor|build|dist|target|generated|coverage|third_party|testdata|fixtures|mycode-benchmark)(/.*)?");
    private static final Pattern SENSITIVE_PATH = Pattern.compile(".*(secret|credential|password|private|token|\\.min\\.).*");
    private static final int MAX_BYTES = 50_000;
    private final int maxBlobRequests;
    private final int maxFiles;
    private final Duration collectionTimeout;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    private final ObjectMapper json = new ObjectMapper();
    private final String origin;
    private final String token;

    @Autowired
    public GithubCollector(@Value("${mycode.github.token:}") String token,
                           @Value("${mycode.github.max-files:15}") int maxFiles,
                           @Value("${mycode.github.max-blob-requests:20}") int maxBlobRequests,
                           @Value("${mycode.github.collection-timeout-seconds:65}") int collectionTimeoutSeconds) {
        this("https://api.github.com", token, maxFiles, maxBlobRequests, collectionTimeoutSeconds);
    }

    GithubCollector(String origin, String token) {
        this(origin, token, 15, 20, 65);
    }

    GithubCollector(String origin, String token, int maxFiles, int maxBlobRequests, int collectionTimeoutSeconds) {
        if (maxFiles < 1 || maxFiles > 200 || maxBlobRequests < maxFiles || maxBlobRequests > 400
                || collectionTimeoutSeconds < 1 || collectionTimeoutSeconds > 300) {
            throw new IllegalArgumentException("Invalid GitHub collection limits");
        }
        this.maxFiles = maxFiles;
        this.collectionTimeout = Duration.ofSeconds(collectionTimeoutSeconds);
        this.maxBlobRequests = maxBlobRequests;
        this.origin = origin;
        this.token = token;
    }

    public int maxFiles() { return maxFiles; }
    public long collectionTimeoutSeconds() { return collectionTimeout.toSeconds(); }

    public record Source(String path, String code, String language, String blob) {}
    public record Snapshot(String repository, String branch, String root, String commit, List<Source> files,
                           int skipped, boolean collectionLimited) {}
    public record RepositoryBranches(String repository, String defaultBranch, List<String> branches, Integer nextPage) {}
    public record Directories(String root, List<String> directories) {}
    private record CommitTree(String branch, String commit, String tree) {}

    public static String repositoryName(String input) {
        if (input == null || input.length() > 250) throw invalidRepository();
        String repository = input.strip();
        if (repository.regionMatches(true, 0, "https://github.com/", 0, 19)) repository = repository.substring(19);
        if (repository.endsWith("/")) repository = repository.substring(0, repository.length() - 1);
        repository = repository.toLowerCase(Locale.ROOT);
        if (repository.endsWith(".git")) repository = repository.substring(0, repository.length() - 4);
        if (!REPO.matcher(repository).matches() || repository.endsWith("/.") || repository.endsWith("/..")) {
            throw invalidRepository();
        }
        return repository;
    }

    private static IllegalArgumentException invalidRepository() {
        return new IllegalArgumentException("공개 GitHub 저장소 URL 또는 owner/repository를 입력하세요.");
    }

    private String defaultBranch(String prefix, long deadline) {
        JsonNode repo = get(prefix, deadline);
        if (!repo.path("private").isBoolean() || repo.path("private").asBoolean()
                || !"public".equals(repo.path("visibility").asString())) {
            throw new MyCodeProblem(HttpStatus.BAD_REQUEST, "GITHUB_NOT_PUBLIC", "공개 저장소만 분석할 수 있습니다.");
        }
        String branch = repo.path("default_branch").asString();
        if (branch.isBlank() || branch.length() > 255) throw invalidResponse();
        return branch;
    }

    public RepositoryBranches branches(String input, int page) {
        if (page < 1 || page == Integer.MAX_VALUE) throw new IllegalArgumentException("올바른 브랜치 목록 페이지를 지정하세요.");
        String repository = repositoryName(input);
        String prefix = "/repos/" + repository;
        long deadline = deadline();
        String defaultBranch = defaultBranch(prefix, deadline);
        var response = fetch(prefix + "/branches?per_page=100&page=" + page, deadline, false);
        JsonNode body = parse(response);
        if (!body.isArray()) throw invalidResponse();
        List<String> branches = new ArrayList<>();
        for (JsonNode item : body) {
            String name = item.path("name").asString();
            if (name.isBlank() || name.length() > 255) throw invalidResponse();
            branches.add(name);
        }
        boolean hasNext = response.headers().allValues("link").stream()
            .anyMatch(link -> link.contains("rel=\"next\""));
        return new RepositoryBranches(repository, defaultBranch, List.copyOf(branches), hasNext ? page + 1 : null);
    }

    public Directories directories(String repository, String branch, String path) {
        String root = rootPath(path);
        String prefix = "/repos/" + repositoryName(repository);
        long deadline = deadline();
        var commit = resolveBranch(prefix, branch, deadline);
        JsonNode entries = tree(prefix, subtree(prefix, commit.tree(), root, deadline), false, deadline);
        List<String> directories = new ArrayList<>();
        for (JsonNode entry : entries) {
            if ("tree".equals(entry.path("type").asString())) {
                String name = entry.path("path").asString();
                if (!validSegment(name)) throw invalidResponse();
                directories.add(name);
            }
        }
        directories.sort(String::compareTo);
        return new Directories(root, List.copyOf(directories));
    }

    private CommitTree resolveBranch(String prefix, String requestedBranch, long deadline) {
        String defaultBranch = defaultBranch(prefix, deadline);
        String branch = requestedBranch == null ? defaultBranch : requestedBranch;
        if (branch.isBlank() || branch.length() > 255 || branch.chars().anyMatch(Character::isISOControl)
                || branch.equals(".") || branch.equals("..")) {
            throw new IllegalArgumentException("올바른 브랜치 이름을 지정하세요.");
        }
        String encoded = URLEncoder.encode(branch, StandardCharsets.UTF_8).replace("+", "%20");
        JsonNode ref = parse(fetch(prefix + "/branches/" + encoded, deadline, true));
        if (!branch.equals(ref.path("name").asString())) throw branchNotFound();
        JsonNode commit = ref.path("commit");
        String sha = commit.path("sha").asString();
        String treeSha = commit.path("commit").path("tree").path("sha").asString();
        if (!SHA.matcher(sha).matches() || !SHA.matcher(treeSha).matches()) throw invalidResponse();
        return new CommitTree(branch, sha, treeSha);
    }

    private static String rootPath(String path) {
        if (path == null || path.equals("/")) return "/";
        if (path.length() > 1024 || !path.startsWith("/") || !validRelativePath(path.substring(1))) {
            throw new MyCodeProblem(HttpStatus.BAD_REQUEST, "GITHUB_INVALID_ROOT", "저장소 루트 경로가 올바르지 않습니다.");
        }
        return path;
    }

    private static boolean validSegment(String segment) {
        return !segment.isEmpty() && !segment.equals(".") && !segment.equals("..")
            && segment.indexOf('/') < 0 && segment.chars().noneMatch(Character::isISOControl);
    }

    private static boolean validRelativePath(String path) {
        return Arrays.stream(path.split("/", -1)).allMatch(GithubCollector::validSegment);
    }

    private String subtree(String prefix, String treeSha, String root, long deadline) {
        if (root.equals("/")) return treeSha;
        for (String part : root.substring(1).split("/")) {
            String child = null;
            for (JsonNode entry : tree(prefix, treeSha, false, deadline)) {
                if ("tree".equals(entry.path("type").asString()) && part.equals(entry.path("path").asString())) {
                    child = entry.path("sha").asString();
                    break;
                }
            }
            if (child == null) throw new MyCodeProblem(HttpStatus.NOT_FOUND, "GITHUB_ROOT_NOT_FOUND", "선택한 브랜치에 해당 디렉터리가 없습니다.");
            if (!SHA.matcher(child).matches()) throw invalidResponse();
            treeSha = child;
        }
        return treeSha;
    }

    private JsonNode tree(String prefix, String treeSha, boolean recursive, long deadline) {
        JsonNode tree = get(prefix + "/git/trees/" + treeSha + (recursive ? "?recursive=1" : ""), deadline);
        if (!tree.path("tree").isArray() || !tree.path("truncated").isBoolean()) throw invalidResponse();
        if (tree.path("truncated").asBoolean()) {
            throw new MyCodeProblem(HttpStatus.UNPROCESSABLE_ENTITY, "GITHUB_TREE_TRUNCATED", "파일 트리가 잘린 저장소는 분석할 수 없습니다.");
        }
        return tree.path("tree");
    }

    public Snapshot collect(String repository, String branch, String path) {
        String root = rootPath(path);
        String prefix = "/repos/" + repositoryName(repository);
        long deadline = System.nanoTime() + collectionTimeout.toNanos();
        var commit = resolveBranch(prefix, branch, deadline);
        JsonNode entries = tree(prefix, subtree(prefix, commit.tree(), root, deadline), true, deadline);
        List<JsonNode> blobs = new ArrayList<>();
        for (JsonNode node : entries) {
            if (!"tree".equals(node.path("type").asString())) blobs.add(node);
        }
        blobs.sort(Comparator.comparingInt((JsonNode node) ->
            node.path("path").asString().toLowerCase(Locale.ROOT).endsWith(".sql") ? 0 : 1)
            .thenComparing(node -> node.path("path").asString()));
        List<Source> files = new ArrayList<>();
        int requests = 0;
        for (JsonNode node : blobs) {
            if (files.size() >= maxFiles || requests >= maxBlobRequests) break;
            String relative = node.path("path").asString();
            String filePath = root.equals("/") ? relative : root.substring(1) + "/" + relative;
            long size = node.path("size").asLong(0);
            String blob = node.path("sha").asString();
            String mode = node.path("mode").asString();
            if (!"blob".equals(node.path("type").asString()) || !("100644".equals(mode) || "100755".equals(mode))
                    || !validRelativePath(relative) || !allowed(filePath)
                    || size <= 0 || size > MAX_BYTES || !SHA.matcher(blob).matches()) continue;
            requests++;
            JsonNode content = get(prefix + "/git/blobs/" + blob, deadline);
            if (!"base64".equals(content.path("encoding").asString()) || !blob.equals(content.path("sha").asString())) {
                throw invalidResponse();
            }
            byte[] bytes;
            try {
                bytes = Base64.getDecoder().decode(content.path("content").asString().replace("\n", "").replace("\r", ""));
            } catch (IllegalArgumentException e) {
                throw invalidResponse();
            }
            if (bytes.length != size) throw invalidResponse();
            String code = new String(bytes, StandardCharsets.UTF_8);
            if (code.indexOf('\0') >= 0 || code.indexOf('\uFFFD') >= 0 || SourceSafety.hasSecret(code)
                    || code.lines().anyMatch(line -> line.length() > 4000)) continue;
            files.add(new Source(filePath, code, filePath.substring(filePath.lastIndexOf('.') + 1), blob));
        }
        return new Snapshot(repository, commit.branch(), root, commit.commit(), List.copyOf(files),
            blobs.size() - files.size(), files.size() >= maxFiles || requests >= maxBlobRequests);
    }

    public static boolean allowed(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        if (path.length() > 1024 || lower.startsWith(".") || lower.contains("/.") || SourceSafety.hasSecret(path)
                || EXCLUDED.matcher(lower).matches() || SENSITIVE_PATH.matcher(lower).matches()) return false;
        int dot = lower.lastIndexOf('.');
        return dot >= 0 && EXT.contains(lower.substring(dot + 1));
    }

    private JsonNode get(String path, long deadline) {
        return parse(fetch(path, deadline, false));
    }

    private static long deadline() {
        return System.nanoTime() + Duration.ofSeconds(65).toNanos();
    }

    private HttpResponse<byte[]> fetch(String path, long deadline, boolean branchLookup) {
        for (int attempt = 0; ; attempt++) {
            try {
                return fetchOnce(path, deadline, branchLookup);
            } catch (MyCodeProblem problem) {
                if (!problem.code().equals("GITHUB_UNAVAILABLE") || attempt >= 2
                        || Thread.currentThread().isInterrupted() || System.nanoTime() >= deadline) throw problem;
            }
        }
    }

    private HttpResponse<byte[]> fetchOnce(String path, long deadline, boolean branchLookup) {
        long remaining = deadline - System.nanoTime();
        if (remaining <= 0) throw unavailable();
        try {
            var builder = HttpRequest.newBuilder(URI.create(origin + path))
                .timeout(Duration.ofNanos(Math.min(remaining, Duration.ofSeconds(10).toNanos())))
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "CodeItda-MyCode");
            if (!token.isBlank()) builder.header("Authorization", "Bearer " + token);
            var response = BoundedHttp.send(client, builder.GET().build(), 8_000_000);
            int status = response.statusCode();
            if (status == 429 || status == 403 && (response.headers().firstValue("x-ratelimit-remaining").orElse("").equals("0")
                    || response.headers().firstValue("retry-after").isPresent())) {
                throw new MyCodeProblem(HttpStatus.TOO_MANY_REQUESTS, "GITHUB_RATE_LIMIT", "GitHub 요청 한도에 도달했습니다. 잠시 후 다시 시도하세요.");
            }
            if ((status == 404 || status == 301) && branchLookup) throw branchNotFound();
            if (status == 404 || status == 403 || status == 301) {
                throw new MyCodeProblem(HttpStatus.NOT_FOUND, "GITHUB_REPOSITORY_UNAVAILABLE", "저장소에 접근할 수 없습니다. 공개 여부와 주소를 확인하세요.");
            }
            if (status == 409) {
                throw new MyCodeProblem(HttpStatus.UNPROCESSABLE_ENTITY, "GITHUB_EMPTY", "저장소에 분석할 커밋이 없습니다.");
            }
            if (status != 200) throw unavailable();
            return response;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw unavailable();
        } catch (IOException e) {
            throw unavailable();
        }
    }

    private JsonNode parse(HttpResponse<byte[]> response) {
        try {
            return json.readTree(response.body());
        } catch (tools.jackson.core.JacksonException e) {
            throw invalidResponse();
        }
    }

    private static MyCodeProblem branchNotFound() {
        return new MyCodeProblem(HttpStatus.NOT_FOUND, "GITHUB_BRANCH_NOT_FOUND", "선택한 GitHub 브랜치가 없거나 삭제되었습니다.");
    }

    private static MyCodeProblem invalidResponse() {
        return new MyCodeProblem(HttpStatus.BAD_GATEWAY, "GITHUB_INVALID_RESPONSE", "GitHub 응답 형식이 올바르지 않습니다.");
    }
    private static MyCodeProblem unavailable() {
        return new MyCodeProblem(HttpStatus.BAD_GATEWAY, "GITHUB_UNAVAILABLE", "GitHub 요청에 실패했습니다. 연결을 확인하고 다시 시도하세요.");
    }
}

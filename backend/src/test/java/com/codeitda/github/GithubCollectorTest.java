package com.codeitda.github;

import com.codeitda.mycode.MyCodeProblem;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GithubCollectorTest {
    @Test void acceptsExpandedStandardLimitsAndRejectsOutOfRangeValues() {
        var collector = new GithubCollector("http://127.0.0.1", "", 200, 400, 300);
        assertEquals(200, collector.maxFiles());
        assertEquals(300, collector.collectionTimeoutSeconds());
        assertThrows(IllegalArgumentException.class,
            () -> new GithubCollector("http://127.0.0.1", "", 201, 400, 300));
        assertThrows(IllegalArgumentException.class,
            () -> new GithubCollector("http://127.0.0.1", "", 200, 401, 300));
        assertThrows(IllegalArgumentException.class,
            () -> new GithubCollector("http://127.0.0.1", "", 200, 400, 301));
    }

    @Test void collectsPinnedTreeAndFiltersSecretsAndSymlinks() throws Exception {
        var commit = "1".repeat(40);
        var tree = "2".repeat(40);
        var regular = "3".repeat(40);
        var secret = "4".repeat(40);
        var safeCode = "SELECT * FROM customers;";
        var unsafeCode = "const password = 'test-placeholder';";
        var seen = new ArrayList<String>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getRawPath();
            seen.add(path);
            String body = switch (path.substring("/repos/demo/example".length())) {
                case "" -> """
                    {"private":false,"visibility":"public","default_branch":"release/main"}
                    """;
                case "/branches/release%2Fmain" -> """
                    {"name":"release/main","commit":{"sha":"%s","commit":{"tree":{"sha":"%s"}}}}
                    """.formatted(commit, tree);
                default -> {
                    if (path.endsWith(tree)) yield """
                        {"truncated":false,"tree":[
                          {"path":"symlink.sql","size":22,"type":"blob","mode":"120000","sha":"%s"},
                          {"path":"schema.sql","size":%d,"type":"blob","mode":"100644","sha":"%s"},
                          {"path":"config.js","size":%d,"type":"blob","mode":"100644","sha":"%s"}]}
                        """.formatted(regular, safeCode.length(), regular, unsafeCode.length(), secret);
                    String code = path.endsWith(regular) ? safeCode : unsafeCode;
                    yield """
                        {"sha":"%s","encoding":"base64","content":"%s"}
                        """.formatted(path.substring(path.lastIndexOf('/') + 1),
                            Base64.getEncoder().encodeToString(code.getBytes(StandardCharsets.UTF_8)));
                }
            };
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            try (var response = exchange.getResponseBody()) { response.write(bytes); }
        });
        server.start();
        try {
            var collector = new GithubCollector("http://127.0.0.1:" + server.getAddress().getPort(), "");
            var snapshot = collector.collect("https://github.com/Demo/Example.git/", null, null);
            assertEquals(commit, snapshot.commit());
            assertEquals("release/main", snapshot.branch());
            assertEquals(List.of("schema.sql"), snapshot.files().stream().map(GithubCollector.Source::path).toList());
            assertEquals(2, snapshot.skipped());
            assertEquals(5, seen.size());
        } finally { server.stop(0); }
    }

    @Test void pagesBranchesAndCollectsOnlyTheChosenSubtree() throws Exception {
        String top = "1".repeat(40);
        String src = "2".repeat(40);
        String nested = "3".repeat(40);
        String branchCommit = "4".repeat(40);
        String code = "SELECT * FROM customers;";
        String blob = "5".repeat(40);
        String outside = "6".repeat(40);
        List<String> blobRequests = new ArrayList<>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/repos/demo/example", exchange -> {
            var uri = exchange.getRequestURI();
            String path = uri.getRawPath().substring("/repos/demo/example".length());
            boolean recursive = "recursive=1".equals(uri.getRawQuery());
            String body = switch (path) {
                case "" -> "{\"visibility\":\"public\",\"private\":false,\"default_branch\":\"main\"}";
                case "/branches" -> {
                    if ("per_page=100&page=1".equals(uri.getRawQuery())) {
                        exchange.getResponseHeaders().add("Link", "<https://api.github.com/repositories/1/branches?page=2>; rel=\"next\"");
                        yield "[{\"name\":\"release/db\"}]";
                    }
                    yield "[{\"name\":\"main\"}]";
                }
                case "/branches/release%2Fdb" -> """
                    {"name":"release/db","commit":{"sha":"%s","commit":{"tree":{"sha":"%s"}}}}
                    """.formatted(branchCommit, top);
                default -> {
                    String sha = path.substring(path.lastIndexOf('/') + 1);
                    if (path.startsWith("/git/blobs/")) {
                        blobRequests.add(sha);
                        yield """
                            {"sha":"%s","encoding":"base64","content":"%s"}
                            """.formatted(sha, Base64.getEncoder().encodeToString(code.getBytes(StandardCharsets.UTF_8)));
                    }
                    String outsideFile = blobEntry("outside.sql", outside, code.length());
                    String inScopeFile = blobEntry("query.sql", blob, code.length());
                    if (path.startsWith("/git/trees/") && sha.equals(top)) {
                        yield treeResponse(recursive
                            ? outsideFile + "," + blobEntry("src/nested/query.sql", blob, code.length())
                            : treeEntry("src", src) + "," + outsideFile);
                    }
                    if (path.startsWith("/git/trees/") && sha.equals(src)) {
                        yield treeResponse(recursive ? blobEntry("nested/query.sql", blob, code.length()) : treeEntry("nested", nested));
                    }
                    if (path.startsWith("/git/trees/") && sha.equals(nested)) yield treeResponse(inScopeFile);
                    yield null;
                }
            };
            byte[] bytes = (body == null ? "{}" : body).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(body == null ? 404 : 200, bytes.length);
            try (var response = exchange.getResponseBody()) { response.write(bytes); }
        });
        server.start();
        try {
            var collector = new GithubCollector("http://127.0.0.1:" + server.getAddress().getPort(), "");
            String repository = "demo/example";
            var page = collector.branches(repository, 1);
            assertEquals("main", page.defaultBranch());
            assertEquals(List.of("release/db"), page.branches());
            assertEquals(2, page.nextPage());
            assertNull(collector.branches(repository, 2).nextPage());
            assertEquals(List.of("src"), collector.directories(repository, "release/db", "/").directories());
            assertEquals(List.of("nested"), collector.directories(repository, "release/db", "/src").directories());

            var scoped = collector.collect(repository, "release/db", "/src/nested");
            assertEquals(branchCommit, scoped.commit());
            assertEquals("/src/nested", scoped.root());
            assertEquals(List.of("src/nested/query.sql"), scoped.files().stream().map(GithubCollector.Source::path).toList());
            assertEquals(0, scoped.skipped());
            assertEquals(List.of(blob), blobRequests);
            assertEquals(1, collector.collect(repository, "release/db", "/src").files().size());
            assertEquals(2, collector.collect(repository, "release/db", "/").files().size());
            assertTrue(blobRequests.contains(outside));

            assertEquals("선택한 GitHub 브랜치가 없거나 삭제되었습니다.", assertThrows(MyCodeProblem.class,
                () -> collector.collect(repository, "deleted", "/")).getMessage());
            assertEquals("선택한 브랜치에 해당 디렉터리가 없습니다.", assertThrows(MyCodeProblem.class,
                () -> collector.collect(repository, "release/db", "/src/missing")).getMessage());
            assertEquals("선택한 브랜치에 해당 디렉터리가 없습니다.", assertThrows(MyCodeProblem.class,
                () -> collector.directories(repository, "release/db", "/outside.sql")).getMessage());
            assertEquals("저장소 루트 경로가 올바르지 않습니다.", assertThrows(MyCodeProblem.class,
                () -> collector.collect(repository, "release/db", "/src/../")).getMessage());
        } finally { server.stop(0); }
    }

    private static String treeResponse(String entries) {
        return "{\"truncated\":false,\"tree\":[" + entries + "]}";
    }

    private static String treeEntry(String path, String sha) {
        return "{\"path\":\"%s\",\"type\":\"tree\",\"sha\":\"%s\"}".formatted(path, sha);
    }

    private static String blobEntry(String path, String sha, int size) {
        return "{\"path\":\"%s\",\"type\":\"blob\",\"sha\":\"%s\",\"mode\":\"100644\",\"size\":%d}"
            .formatted(path, sha, size);
    }

    @Test void classifiesRateLimitAndRejectsForeignOrigins() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> GithubCollector.repositoryName("https://github.com.example/a/b"));
        assertThrows(IllegalArgumentException.class, () -> GithubCollector.repositoryName("demo/.."));
        assertFalse(GithubCollector.allowed("src/.env"));
        assertFalse(GithubCollector.allowed("node_modules/a.js"));
        assertFalse(GithubCollector.allowed("src/credentials.java"));
        assertFalse(GithubCollector.allowed("dist/a.js"));
        assertTrue(GithubCollector.allowed("src/User.java"));
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            exchange.getResponseHeaders().set("x-ratelimit-remaining", "0");
            exchange.sendResponseHeaders(403, -1);
            exchange.close();
        });
        server.start();
        try {
            var collector = new GithubCollector("http://127.0.0.1:" + server.getAddress().getPort(), "");
            assertEquals("GitHub 요청 한도에 도달했습니다. 잠시 후 다시 시도하세요.",
                assertThrows(MyCodeProblem.class, () -> collector.collect("demo/example", null, null)).getMessage());
        } finally { server.stop(0); }
    }
}

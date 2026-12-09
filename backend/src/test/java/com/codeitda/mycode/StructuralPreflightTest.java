package com.codeitda.mycode;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

class StructuralPreflightTest {
    @Test
    @EnabledIfEnvironmentVariable(named = "MYCODE_PREFLIGHT_DIR", matches = ".+")
    void countLocalSnapshot() throws Exception {
        Path root = Path.of(System.getenv("MYCODE_PREFLIGHT_DIR"));
        var extensions = Set.of("java", "kt", "py", "js", "ts", "tsx", "jsx", "go", "rs", "c", "h", "cpp", "cs", "sql", "rb", "php", "swift");
        int files = 0, chunks = 0, omitted = 0;
        try (var paths = Files.walk(root)) {
            for (Path file : paths.filter(Files::isRegularFile).toList()) {
                String path = root.relativize(file).toString().replace('\\', '/').toLowerCase();
                String[] segments = path.split("/");
                if (java.util.Arrays.stream(segments).anyMatch(segment -> segment.startsWith(".")
                        || Set.of("node_modules", "vendor", "build", "dist", "target", "generated", "coverage", "third_party", "testdata", "fixtures", "mycode-benchmark").contains(segment))) continue;
                if (path.matches(".*(secret|credential|password|private|token|\\.min\\.).*")) continue;
                int dot = path.lastIndexOf('.');
                if (dot < 0 || !extensions.contains(path.substring(dot + 1)) || Files.size(file) > 50000) continue;
                String code = Files.readString(file);
                if (com.codeitda.github.SourceSafety.hasSecret(code)) continue;
                var parts = new StructuralChunker().split("test", "repo", path, code);
                files++;
                chunks += parts.stream().filter(part -> !ExternalSafety.rejected(part.chunk().code())).count();
                omitted += parts.stream().filter(part -> ExternalSafety.rejected(part.chunk().code())).count();
            }
        }
        System.out.printf("V3_PREFLIGHT files=%d chunks=%d omitted=%d%n", files, chunks, omitted);
    }
}

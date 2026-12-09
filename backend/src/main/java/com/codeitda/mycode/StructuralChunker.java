package com.codeitda.mycode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.treesitter.*;

/** Partitions source lines without overlap while preferring AST declaration boundaries. */
public final class StructuralChunker {
    static final String VERSION = "tree-sitter-v3.1";
    private static final int MAX_LINES = 40;
    private static final int MAX_CHARS = 6000;
    private static final Set<String> STRUCTURES = Set.of(
        "class_declaration", "interface_declaration", "enum_declaration", "record_declaration",
        "method_declaration", "constructor_declaration", "function_definition", "function_declaration",
        "class_definition", "function_item", "impl_item", "method_definition", "lexical_declaration",
        "type_declaration", "struct_item", "trait_item", "function_declarator", "declaration",
        "method", "singleton_method", "class", "module", "function", "namespace_definition");

    public record Part(CodeSearch.Chunk chunk, String language, String nodeType, String symbol, String version) {}
    private record Range(int start, int end, String type, String symbol) {}

    public List<Part> split(String owner, String repository, String path, String source) {
        String extension = path.contains(".") ? path.substring(path.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT) : "";
        try {
            TSLanguage language = language(extension);
            if (language == null) return fallback(owner, repository, path, source, extension);
            String[] lines = source.split("\\r\\n|\\n|\\r", -1);
            var ranges = new ArrayList<Range>();
            try (var parser = new TSParser()) {
                if (!parser.setLanguage(language)) return fallback(owner, repository, path, source, extension);
                try (var tree = parser.parseString(null, source)) {
                    var root = tree.getRootNode();
                    if (root.hasError()) return fallback(owner, repository, path, source, extension);
                    collect(root, source.getBytes(java.nio.charset.StandardCharsets.UTF_8), ranges);
                }
            }
            ranges.sort(Comparator.comparingInt(Range::start).thenComparingInt(Range::end));
            var parts = new ArrayList<Part>();
            int cursor = 0;
            for (Range range : ranges) {
                if (range.start() < cursor || range.start() >= lines.length) continue;
                add(parts, owner, repository, path, extension, lines, cursor, range.start(), "module", "");
                int end = Math.min(lines.length, range.end());
                add(parts, owner, repository, path, extension, lines, range.start(), end, range.type(), range.symbol());
                cursor = end;
            }
            add(parts, owner, repository, path, extension, lines, cursor, lines.length, "module", "");
            return mergeSmall(parts, lines);
        } catch (RuntimeException | LinkageError failure) {
            return fallback(owner, repository, path, source, extension);
        }
    }

    private List<Part> mergeSmall(List<Part> parts, String[] lines) {
        var merged = new ArrayList<Part>();
        for (Part current : parts) {
            if (merged.isEmpty()) { merged.add(current); continue; }
            Part previous = merged.get(merged.size() - 1);
            int start = previous.chunk().startLine() - 1;
            int end = current.chunk().endLine();
            int gap = current.chunk().startLine() - previous.chunk().endLine() - 1;
            boolean small = previous.chunk().endLine() - start < 8
                || current.chunk().endLine() - current.chunk().startLine() + 1 < 8;
            if (!small || gap > 2 || end - start > MAX_LINES) { merged.add(current); continue; }
            String code = String.join("\n", Arrays.copyOfRange(lines, start, end));
            if (code.length() > MAX_CHARS) { merged.add(current); continue; }
            Part metadata = previous.nodeType().equals("module") ? current : previous;
            var chunk = new CodeSearch.Chunk(previous.chunk().owner(), previous.chunk().repository(),
                previous.chunk().path(), start + 1, end, code, CodeSearch.sha256(code), null);
            merged.set(merged.size() - 1, new Part(chunk, metadata.language(), metadata.nodeType(),
                metadata.symbol(), VERSION));
        }
        return List.copyOf(merged);
    }

    private void collect(TSNode node, byte[] bytes, List<Range> ranges) {
        int start = node.getStartPoint().getRow();
        int end = node.getEndPoint().getRow() + (node.getEndPoint().getColumn() == 0 ? 0 : 1);
        if (STRUCTURES.contains(node.getType()) && end - start <= MAX_LINES) {
            var name = node.getChildByFieldName("name");
            String symbol = name == null || name.isNull() ? "" :
                new String(bytes, name.getStartByte(), name.getEndByte() - name.getStartByte(), java.nio.charset.StandardCharsets.UTF_8);
            if (symbol.length() > 255) symbol = symbol.substring(0, 255);
            ranges.add(new Range(start, end, node.getType(), symbol));
            return;
        }
        for (int i = 0; i < node.getNamedChildCount(); i++) collect(node.getNamedChild(i), bytes, ranges);
    }

    private void add(List<Part> parts, String owner, String repository, String path, String language,
                     String[] lines, int start, int end, String type, String symbol) {
        while (start < end) {
            int stop = start + 1;
            int chars = lines[start].length();
            while (stop < end && stop - start < MAX_LINES && chars + 1 + lines[stop].length() <= MAX_CHARS) {
                chars += 1 + lines[stop++].length();
            }
            String code = String.join("\n", Arrays.copyOfRange(lines, start, stop));
            if (!code.isBlank()) {
                var chunk = new CodeSearch.Chunk(owner, repository, path, start + 1, stop, code, CodeSearch.sha256(code), null);
                parts.add(new Part(chunk, language, type, symbol, VERSION));
            }
            start = stop;
        }
    }

    private List<Part> fallback(String owner, String repository, String path, String source, String language) {
        return CodeSearch.split(owner, repository, path, source, MAX_LINES).stream()
            .map(chunk -> new Part(chunk, language, "fallback", "", "lines-40-v1")).toList();
    }

    private TSLanguage language(String extension) {
        return switch (extension) {
            case "java" -> new TreeSitterJava();
            case "py" -> new TreeSitterPython();
            case "js", "jsx" -> new TreeSitterJavascript();
            case "ts" -> new TreeSitterTypescript();
            case "tsx" -> new TreeSitterTsx();
            case "go" -> new TreeSitterGo();
            case "rs" -> new TreeSitterRust();
            case "c", "h" -> new TreeSitterC();
            case "cpp" -> new TreeSitterCpp();
            case "cs" -> new TreeSitterCSharp();
            case "rb" -> new TreeSitterRuby();
            case "php" -> new TreeSitterPhp();
            case "kt" -> new TreeSitterKotlin();
            case "swift" -> new TreeSitterSwift();
            default -> null;
        };
    }
}

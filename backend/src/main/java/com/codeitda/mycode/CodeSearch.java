package com.codeitda.mycode;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.regex.Pattern;

/** Chunking and the keyword baseline for comparison with vector search. */
public final class CodeSearch {
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}_]+", Pattern.UNICODE_CHARACTER_CLASS);
    private CodeSearch() {}
    public record Chunk(String owner, String repository, String path, int startLine, int endLine, String code, String hash, String commit) {}
    public record Result(Chunk chunk, double score) {}
    public static List<Chunk> split(String owner, String repository, String path, String source, int linesPerChunk) {
        if (linesPerChunk < 1) throw new IllegalArgumentException("linesPerChunk must be positive");
        String[] lines = source.split("\\r\\n|\\n|\\r", -1);
        List<Chunk> chunks = new ArrayList<>();
        for (int i = 0; i < lines.length;) {
            int end = i + 1;
            int chars = lines[i].length();
            while (end < lines.length && end - i < linesPerChunk && chars + 1 + lines[end].length() <= 6000) {
                chars += 1 + lines[end++].length();
            }
            String code = String.join("\n", Arrays.copyOfRange(lines, i, end));
            if (!code.isBlank()) chunks.add(new Chunk(owner, repository, path, i + 1, end, code, sha256(code), null));
            i = end;
        }
        return List.copyOf(chunks);
    }
    public static List<Result> search(List<Chunk> chunks, String owner, Set<String> repositories, String query, int limit, double threshold) {
        if (limit < 1 || threshold < 0 || threshold > 1) throw new IllegalArgumentException("Invalid search parameters");
        Map<String, Integer> q = terms(query);
        Set<String> seen = new HashSet<>();
        return chunks.stream().filter(c -> Objects.equals(owner, c.owner()) && repositories.contains(c.repository()))
            .map(c -> new Result(c, cosine(q, terms(c.path() + " " + c.code()))))
            .filter(r -> r.score() > 0 && r.score() >= threshold)
            .sorted(Comparator.comparingDouble(Result::score).reversed().thenComparing(r -> r.chunk().path()).thenComparingInt(r -> r.chunk().startLine()))
            .filter(r -> seen.add(r.chunk().hash())).limit(limit).toList();
    }
    private static Map<String, Integer> terms(String value) {
        Map<String, Integer> counts = new HashMap<>();
        var m = WORD.matcher(value.toLowerCase(Locale.ROOT));
        while (m.find()) counts.merge(m.group(), 1, Integer::sum);
        return counts;
    }
    private static double cosine(Map<String, Integer> a, Map<String, Integer> b) {
        double dot = 0, x = 0, y = 0;
        for (var e : a.entrySet()) { dot += e.getValue() * b.getOrDefault(e.getKey(), 0); x += e.getValue() * e.getValue(); }
        for (int v : b.values()) y += v * v;
        return x == 0 || y == 0 ? 0 : dot / Math.sqrt(x * y);
    }
    static String sha256(String s) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}

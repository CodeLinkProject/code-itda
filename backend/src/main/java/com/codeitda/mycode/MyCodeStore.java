package com.codeitda.mycode;

import com.codeitda.github.GithubCollector.Source;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Repository
@ConditionalOnProperty(name = "mycode.enabled", havingValue = "true")
public class MyCodeStore {
    public record Analysis(long id, String repository, String source, String modelKey, String branch,
                           String root, String commit, int files, int chunks, int skipped, Boolean collectionLimited,
                           Instant analyzedAt) {
    }
    record Embedding(long id, double[] vector) {}
    record Indexed(CodeSearch.Chunk chunk, long embeddingId, double[] vector, StructuralChunker.Part part, Long summaryId) {
        Indexed(CodeSearch.Chunk chunk, long embeddingId, double[] vector) { this(chunk, embeddingId, vector, null, null); }
    }
    record Summary(long id, String text) {}
    record IndexedFile(Source source, List<Indexed> chunks) {}
    private static final String ANALYSES = """
        SELECT id, repository, source_kind, model_key, branch_name, root_directory, commit_sha,
               file_count, chunk_count, skipped_count, collection_limited, analyzed_at_ms
        FROM mycode_analysis WHERE account_key = ?
        """;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    MyCodeStore(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public List<Analysis> analyses(String account) {
        return jdbc.query(ANALYSES + " ORDER BY analyzed_at_ms DESC, id DESC", (row, index) ->
            new Analysis(row.getLong("id"), row.getString("repository"), row.getString("source_kind"),
                row.getString("model_key"), row.getString("branch_name"), row.getString("root_directory"),
                row.getString("commit_sha"),
                row.getInt("file_count"), row.getInt("chunk_count"), row.getInt("skipped_count"),
                row.getObject("collection_limited", Boolean.class),
                Instant.ofEpochMilli(row.getLong("analyzed_at_ms"))), account);
    }

    Optional<Embedding> embedding(String account, String model, String hash) {
        return jdbc.query("""
            SELECT id, vector_json FROM mycode_embedding
            WHERE account_key = ? AND model_key = ? AND content_hash = ?
            """, (row, index) -> new Embedding(row.getLong(1), json.readValue(row.getString(2), double[].class)),
            account, model, hash).stream().findFirst();
    }

    Embedding saveEmbedding(String account, String model, String hash, double[] vector) {
        jdbc.update("""
            INSERT INTO mycode_embedding (account_key, model_key, content_hash, vector_json)
            VALUES (?, ?, ?, ?) ON DUPLICATE KEY UPDATE id = id
            """, account, model, hash, json.writeValueAsString(vector));
        return embedding(account, model, hash).orElseThrow();
    }

    Optional<Summary> summary(String account, String codeHash, String model, String prompt) {
        return jdbc.query("""
            SELECT id, summary_text FROM mycode_v3_summary
            WHERE account_key = ? AND code_hash = ? AND summary_model = ? AND prompt_version = ?
            """, (row, index) -> new Summary(row.getLong(1), row.getString(2)), account, codeHash, model, prompt)
            .stream().findFirst();
    }

    Summary saveSummary(String account, String codeHash, String model, String prompt, String text) {
        jdbc.update("""
            INSERT INTO mycode_v3_summary (account_key, code_hash, summary_model, prompt_version, summary_text)
            VALUES (?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE id = id
            """, account, codeHash, model, prompt, text);
        return summary(account, codeHash, model, prompt).orElseThrow();
    }

    @Transactional
    public Analysis publish(String account, Analysis analysis, List<IndexedFile> files) {
        String scope = scopeKey(analysis.branch(), analysis.root());
        jdbc.update("""
            INSERT INTO mycode_analysis
                (account_key, repository, source_kind, model_key, branch_name, root_directory, scope_key, commit_sha,
                 file_count, chunk_count, skipped_count, collection_limited, analyzed_at_ms)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE id = id
            """, account, analysis.repository(), analysis.source(), analysis.modelKey(), analysis.branch(), analysis.root(), scope,
            analysis.commit(), analysis.files(), analysis.chunks(), analysis.skipped(), analysis.collectionLimited(),
            analysis.analyzedAt().toEpochMilli());
        var current = jdbc.queryForObject("""
            SELECT id, analyzed_at_ms FROM mycode_analysis
            WHERE account_key = ? AND repository = ? AND source_kind = ? AND model_key = ? AND scope_key = ?
            FOR UPDATE
            """, (row, index) -> new long[] {row.getLong(1), row.getLong(2)},
            account, analysis.repository(), analysis.source(), analysis.modelKey(), scope);
        long id = current[0];
        if (current[1] > analysis.analyzedAt().toEpochMilli()) {
            throw new MyCodeProblem(HttpStatus.CONFLICT, "ANALYSIS_SUPERSEDED", "더 최근에 요청한 분석이 이미 저장되었습니다.");
        }
        jdbc.update("""
            UPDATE mycode_analysis SET commit_sha = ?, file_count = ?, chunk_count = ?, skipped_count = ?,
                collection_limited = ?, analyzed_at_ms = ? WHERE id = ?
            """, analysis.commit(), analysis.files(), analysis.chunks(), analysis.skipped(),
            analysis.collectionLimited(), analysis.analyzedAt().toEpochMilli(), id);
        jdbc.update("DELETE FROM mycode_file WHERE analysis_id = ?", id);
        for (IndexedFile file : files) {
            var source = file.source();
            var key = new org.springframework.jdbc.support.GeneratedKeyHolder();
            jdbc.update(connection -> {
                var statement = connection.prepareStatement(
                    "INSERT INTO mycode_file (analysis_id, file_path, language_name, blob_sha) VALUES (?, ?, ?, ?)",
                    java.sql.Statement.RETURN_GENERATED_KEYS);
                statement.setLong(1, id);
                statement.setString(2, source.path());
                statement.setString(3, source.language());
                statement.setString(4, source.blob());
                return statement;
            }, key);
            long fileId = key.getKey().longValue();
            for (Indexed item : file.chunks()) {
                var chunkKey = new org.springframework.jdbc.support.GeneratedKeyHolder();
                jdbc.update(connection -> {
                    var statement = connection.prepareStatement(
                        "INSERT INTO mycode_chunk (file_id, embedding_id, start_line, end_line, code_text) VALUES (?, ?, ?, ?, ?)",
                        java.sql.Statement.RETURN_GENERATED_KEYS);
                    statement.setLong(1, fileId);
                    statement.setLong(2, item.embeddingId());
                    statement.setInt(3, item.chunk().startLine());
                    statement.setInt(4, item.chunk().endLine());
                    statement.setString(5, item.chunk().code());
                    return statement;
                }, chunkKey);
                if (item.part() != null) {
                    jdbc.update("""
                        INSERT INTO mycode_v3_chunk (chunk_id, code_hash, node_type, symbol_name, chunk_version, pipeline_version, summary_id)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        """, chunkKey.getKey().longValue(), item.chunk().hash(), item.part().nodeType(),
                        item.part().symbol(), item.part().version(), "summary-v3.3", item.summaryId());
                }
            }
        }
        return new Analysis(id, analysis.repository(), analysis.source(), analysis.modelKey(), analysis.branch(),
            analysis.root(), analysis.commit(), analysis.files(), analysis.chunks(), analysis.skipped(),
            analysis.collectionLimited(), analysis.analyzedAt());
    }

    static String scopeKey(String branch, String root) { return CodeSearch.sha256(branch + '\0' + root); }

    List<Indexed> chunks(String account, Analysis analysis) {
        return jdbc.query("""
            SELECT a.repository, f.file_path, c.start_line, c.end_line, c.code_text,
                   e.content_hash, e.id, e.vector_json, a.commit_sha
            FROM mycode_analysis a
            JOIN mycode_file f ON f.analysis_id = a.id
            JOIN mycode_chunk c ON c.file_id = f.id
            JOIN mycode_embedding e ON e.id = c.embedding_id AND e.account_key = a.account_key
                AND e.model_key = a.model_key
            WHERE a.account_key = ? AND a.id = ?
            """, (row, index) -> new Indexed(new CodeSearch.Chunk(account, row.getString(1), row.getString(2),
                row.getInt(3), row.getInt(4), row.getString(5), CodeSearch.sha256(row.getString(5)), row.getString(9)),
                row.getLong(7), json.readValue(row.getString(8), double[].class)), account, analysis.id());
    }

    @Transactional
    public boolean reserveAiCall(int dailyLimit) {
        var day = LocalDate.now(ZoneOffset.UTC);
        jdbc.update("""
            INSERT INTO mycode_ai_quota (utc_day, calls_used) VALUES (?, 0)
            ON DUPLICATE KEY UPDATE id = id
            """, day);
        return jdbc.update("""
            UPDATE mycode_ai_quota SET calls_used = calls_used + 1
            WHERE utc_day = ? AND calls_used < ?
            """, day, dailyLimit) == 1;
    }
}

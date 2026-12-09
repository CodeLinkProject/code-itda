package com.codeitda.mycode;

import com.codeitda.github.GithubCollector;
import com.codeitda.github.SourceSafety;
import com.codeitda.concept.ConceptService;
import com.codeitda.mycode.MyCodeStore.Analysis;
import com.codeitda.mycode.MyCodeStore.Indexed;
import com.codeitda.mycode.MyCodeStore.IndexedFile;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.IntStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "mycode.enabled", havingValue = "true")
public class MyCodeService {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(MyCodeService.class);
    private static final int MAX_CHUNKS = 300;
    private static final int REPOSITORY_LIMIT = 10;
    private static final String GITHUB = "github";

    public record SourceExcerpt(String repository, String commit, String path, int startLine, int endLine, String code) {}
    public record Match(SourceExcerpt chunk, double score, AiProviders.Verdict verdict) {}
    public record SearchResult(List<Match> candidates, List<Match> verified, List<Match> keywordCandidates,
                               long elapsedMs, String model, String mode) {}
    public record Capabilities(boolean externalAvailable, String mockModel, String externalModel,
                               int maxFiles, int realChunkLimit, int mockChunkLimit) {}

    private final GithubCollector github;
    private final AiProviders ai;
    private final MyCodeStore store;
    private final ConceptService concepts;
    private final int realChunkLimit;
    private final int topK;
    private final boolean v3;
    private final Duration analysisTimeout;
    private final Semaphore analysisSlots;
    private final ReentrantLock[] analysisLocks = IntStream.range(0, 64)
        .mapToObj(i -> new ReentrantLock()).toArray(ReentrantLock[]::new);

    MyCodeService(GithubCollector github, AiProviders ai, MyCodeStore store, ConceptService concepts,
                  @Value("${mycode.analysis.real-max-chunks:20}") int realChunkLimit,
                  @Value("${mycode.analysis.parallel:2}") int parallelAnalyses,
                  @Value("${mycode.analysis.timeout-seconds:120}") int analysisTimeoutSeconds,
                  @Value("${mycode.search.top-k:5}") int topK,
                  @Value("${mycode.v3.enabled:false}") boolean v3) {
        this.github = github;
        this.ai = ai;
        this.store = store;
        this.concepts = concepts;
        if (realChunkLimit < 1 || realChunkLimit > MAX_CHUNKS || parallelAnalyses < 1 || parallelAnalyses > 8
                || analysisTimeoutSeconds < 1 || analysisTimeoutSeconds > 1800
                || analysisTimeoutSeconds < github.collectionTimeoutSeconds() || (topK != 3 && topK != 5)) {
            throw new IllegalArgumentException("Invalid MyCode analysis limits");
        }
        this.realChunkLimit = realChunkLimit;
        this.topK = topK;
        this.v3 = v3;
        this.analysisTimeout = Duration.ofSeconds(analysisTimeoutSeconds);
        this.analysisSlots = new Semaphore(parallelAnalyses);
    }

    public Capabilities capabilities() {
        return new Capabilities(ai.configured(), ai.model(false), model(true),
            github.maxFiles(), realChunkLimit, MAX_CHUNKS);
    }

    public Analysis analyze(String account, String repositoryInput, String branch, String root, boolean external, boolean consent) {
        ai.requireMode(external, consent);
        String repository = GithubCollector.repositoryName(repositoryInput);
        String owner = accountKey(account);
        var lock = analysisLocks[Math.floorMod(owner.hashCode(), analysisLocks.length)];
        if (!lock.tryLock()) throw new MyCodeProblem(HttpStatus.CONFLICT, "ANALYSIS_BUSY", "분석이 이미 진행 중입니다. 완료 후 다시 시도하세요.");
        try {
            if (!analysisSlots.tryAcquire()) {
                throw new MyCodeProblem(HttpStatus.TOO_MANY_REQUESTS, "ANALYSIS_CAPACITY", "서버에서 다른 분석을 처리 중입니다. 잠시 후 다시 시도하세요.");
            }
            try {
                return index(owner, repository, branch, root, external, consent);
            } finally {
                analysisSlots.release();
            }
        } finally {
            lock.unlock();
        }
    }

    public Analysis reanalyze(String account, long id, boolean external, boolean consent) {
        Analysis previous = analyses(account).stream().filter(item -> item.id() == id).findFirst()
            .orElseThrow(() -> new MyCodeProblem(HttpStatus.NOT_FOUND, "ANALYSIS_NOT_FOUND", "선택한 분석을 찾을 수 없습니다."));
        if (!model(external).equals(previous.modelKey())) {
            throw new IllegalArgumentException("현재 모드와 모델로 분석된 저장소를 선택하세요.");
        }
        return analyze(account, previous.repository(), previous.branch(), previous.root(), external, consent);
    }

    private int chunkLimit(boolean external) { return external ? realChunkLimit : MAX_CHUNKS; }
    private String model(boolean external) {
        return external && v3 ? ai.model(true) + "|v3|" + ai.summaryModel() + "|" + AiProviders.SUMMARY_PROMPT_VERSION : ai.model(external);
    }

    private Analysis index(String account, String repository, String branch, String root,
                           boolean external, boolean consent) {
        Instant startedAt = Instant.now();
        long startedNanos = System.nanoTime();
        long deadline = System.nanoTime() + analysisTimeout.toNanos();
        String model = model(external);
        Set<String> repositories = new HashSet<>();
        for (Analysis analysis : store.analyses(account)) repositories.add(analysis.source() + "/" + analysis.repository());
        if (repositories.size() >= REPOSITORY_LIMIT && !repositories.contains(GITHUB + "/" + repository)) {
            throw new IllegalArgumentException("계정당 저장소는 최대 10개입니다.");
        }
        var snapshot = github.collect(repository, branch, root);
        long collectedNanos = System.nanoTime();
        // Split once, and validate the work size before any billable request.
        boolean structural = external && v3;
        String curriculum = structural ? concepts.searchableConcepts().stream().filter(item -> item.code().startsWith("DB-"))
            .map(item -> item.code() + " " + item.label() + " " + item.description())
            .collect(java.util.stream.Collectors.joining("\n")) : "";
        var chunker = new StructuralChunker();
        var chunksByFile = snapshot.files().stream().map(file -> structural
            ? chunker.split(account, repository, file.path(), file.code()).stream()
                .filter(part -> !ExternalSafety.rejected(part.chunk().code())).toList()
            : CodeSearch.split(account, repository, file.path(), file.code(), 40).stream()
                .map(chunk -> new StructuralChunker.Part(chunk, file.language(), "fallback", "", "lines-40-v1")).toList()).toList();
        int count = chunksByFile.stream().mapToInt(List::size).sum();
        long chunkedNanos = System.nanoTime();
        if (structural && count == 0) {
            throw new MyCodeProblem(HttpStatus.UNPROCESSABLE_ENTITY, "NO_SAFE_CHUNKS", "분석할 수 있는 코드 조각이 없습니다.");
        }
        if (count > chunkLimit(external)) {
            throw new MyCodeProblem(HttpStatus.UNPROCESSABLE_ENTITY, "CHUNK_LIMIT", "코드 조각 한도를 초과했습니다. 더 작은 디렉터리를 선택하세요.");
        }
        List<IndexedFile> files = new ArrayList<>();
        for (int i = 0; i < snapshot.files().size(); i++) {
            List<Indexed> chunks = new ArrayList<>();
            var fileParts = chunksByFile.get(i);
            var summaries = new java.util.HashMap<String, MyCodeStore.Summary>();
            if (structural) {
                var missing = new ArrayList<StructuralChunker.Part>();
                for (var part : fileParts) {
                    var existing = store.summary(account, part.chunk().hash(), ai.summaryModel(), AiProviders.SUMMARY_PROMPT_VERSION);
                    if (existing.isPresent()) summaries.put(part.chunk().hash(), existing.get());
                    else if (missing.stream().noneMatch(item -> item.chunk().hash().equals(part.chunk().hash()))) missing.add(part);
                }
                for (int offset = 0; offset < missing.size(); offset += 4) {
                    checkDeadline(deadline);
                    var batch = missing.subList(offset, Math.min(offset + 4, missing.size()));
                    var texts = ai.summarize(batch.stream().map(part -> part.chunk().code()).toList(), curriculum, consent);
                    for (int j = 0; j < batch.size(); j++) {
                        String hash = batch.get(j).chunk().hash();
                        summaries.put(hash, store.saveSummary(account, hash, ai.summaryModel(), AiProviders.SUMMARY_PROMPT_VERSION, texts.get(j)));
                    }
                }
            }
            for (var part : fileParts) {
                var chunk = part.chunk();
                var summary = structural ? summaries.get(chunk.hash()) : null;
                String embeddingInput = structural ? summary.text() : chunk.code();
                String embeddingHash = structural ? CodeSearch.sha256(embeddingInput) : chunk.hash();
                var embedding = store.embedding(account, model, embeddingHash).orElseGet(() -> {
                    checkDeadline(deadline);
                    return store.saveEmbedding(account, model, embeddingHash, ai.embed(embeddingInput, external, consent));
                });
                chunks.add(structural ? new Indexed(chunk, embedding.id(), embedding.vector(), part, summary.id())
                    : new Indexed(chunk, embedding.id(), embedding.vector()));
            }
            files.add(new IndexedFile(snapshot.files().get(i), chunks));
        }
        var summary = new Analysis(0, repository, GITHUB, model, snapshot.branch(), snapshot.root(), snapshot.commit(),
            files.size(), count, snapshot.skipped(), snapshot.collectionLimited(), startedAt);
        checkDeadline(deadline);
        var published = store.publish(account, summary, files);
        if (structural) LOG.info("MyCode V3 analysis files={} chunks={} collect_ms={} chunk_ms={} total_ms={}",
            files.size(), count, (collectedNanos - startedNanos) / 1_000_000,
            (chunkedNanos - collectedNanos) / 1_000_000, elapsed(startedNanos));
        return published;
    }

    public List<Analysis> analyses(String account) { return store.analyses(accountKey(account)); }

    public SearchResult search(String account, Set<Long> analysisIds, String conceptCode, String conceptText,
                               boolean includeDescription, boolean external, boolean consent) {
        long start = System.nanoTime();
        long deadline = start + Duration.ofSeconds(70).toNanos();
        if (analysisIds == null || analysisIds.isEmpty() || analysisIds.size() > 10 || analysisIds.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new IllegalArgumentException("분석한 저장소를 1~10개 선택하세요.");
        }
        String text = conceptText == null ? "" : conceptText.strip();
        var concept = conceptCode == null || conceptCode.isBlank() ? null : MyCodeConcepts.find(conceptCode);
        String query = concept == null ? text : concept.concept().label() + " " + concept.concept().code().replace('_', ' ')
            + (includeDescription ? " " + concept.concept().description() : "") + (text.isEmpty() ? "" : " " + text);
        if (query.isBlank() || query.length() > 2000 || SourceSafety.hasSecret(query) || (v3 && external && ExternalSafety.rejected(query))) {
            throw new IllegalArgumentException("검색어 길이와 비밀정보 포함 여부를 확인하세요.");
        }

        String owner = accountKey(account);
        String model = model(external);
        var selected = store.analyses(owner).stream().filter(item -> analysisIds.contains(item.id())).toList();
        if (selected.size() != analysisIds.size()) {
            throw new MyCodeProblem(HttpStatus.NOT_FOUND, "ANALYSIS_NOT_FOUND", "선택한 분석을 찾을 수 없습니다.");
        }
        if (selected.stream().anyMatch(item -> !model.equals(item.modelKey()) || external && !GITHUB.equals(item.source()))) {
            throw new IllegalArgumentException("현재 모드와 모델로 분석된 저장소를 선택하세요.");
        }
        ai.requireMode(external, consent);
        var indexed = selected.stream().flatMap(item -> store.chunks(owner, item).stream())
            .filter(item -> !SourceSafety.hasSecret(item.chunk().code()) && (!v3 || !ExternalSafety.rejected(item.chunk().code()))).toList();
        String mode = external ? "real" : "mock";
        if (indexed.isEmpty()) return new SearchResult(List.of(), List.of(), List.of(), elapsed(start), model, mode);
        var keyword = CodeSearch.search(indexed.stream().map(Indexed::chunk).toList(), owner,
            selected.stream().map(Analysis::repository).collect(java.util.stream.Collectors.toSet()), query, topK, 0)
            .stream().map(item -> new Match(excerpt(item.chunk()), item.score(), null)).toList();

        long embeddingStarted = System.nanoTime();
        double[] queryVector = ai.embed(query, external, consent);
        long cosineStarted = System.nanoTime();
        Set<String> seen = new HashSet<>();
        var ranked = indexed.stream().map(item -> new CodeSearch.Result(item.chunk(), cosine(queryVector, item.vector())))
            .filter(item -> item.score() >= (external ? 0.15 : 0.07))
            .sorted(Comparator.comparingDouble(CodeSearch.Result::score).reversed()
                .thenComparing(item -> item.chunk().repository()).thenComparing(item -> item.chunk().path())
                .thenComparingInt(item -> item.chunk().startLine()))
            .filter(item -> seen.add(item.chunk().hash())).limit(v3 && external ? 5 : topK).toList();
        long verificationStarted = System.nanoTime();
        List<Match> candidates = new ArrayList<>();
        List<AiProviders.Verdict> verdicts = List.of();
        if (external && !ranked.isEmpty()) {
            checkDeadline(deadline);
            verdicts = ai.verifyBatch(query, ranked.stream().map(item -> item.chunk().code()).toList(), consent);
        }
        for (int i = 0; i < ranked.size(); i++) {
            var item = ranked.get(i);
            var verdict = external ? verdicts.get(i) : MyCodeConcepts.mock(concept, item.chunk());
            candidates.add(new Match(excerpt(item.chunk()), item.score(), verdict));
        }
        var verified = candidates.stream().filter(item -> item.verdict().relevant() && !item.verdict().uncertain()).toList();
        if (v3 && external) LOG.info("MyCode V3 search candidates={} embedding_ms={} cosine_ms={} verification_ms={} total_ms={}",
            ranked.size(), (cosineStarted - embeddingStarted) / 1_000_000,
            (verificationStarted - cosineStarted) / 1_000_000, elapsed(verificationStarted), elapsed(start));
        // V3 responses expose only code that passed the final original-code verification.
        // The legacy V1 response remains unchanged.
        return new SearchResult(v3 && external ? verified : List.copyOf(candidates), verified,
            v3 && external ? List.of() : keyword, elapsed(start), model, mode);
    }

    private static String accountKey(String account) {
        if (account == null || account.isBlank()) throw new MyCodeProblem(HttpStatus.FORBIDDEN, "ACCOUNT_UNAVAILABLE", "MyCode 계정을 확인할 수 없습니다.");
        return CodeSearch.sha256(account);
    }

    private static long elapsed(long start) { return (System.nanoTime() - start) / 1_000_000; }

    private static void checkDeadline(long deadline) {
        if (System.nanoTime() >= deadline) throw new MyCodeProblem(HttpStatus.GATEWAY_TIMEOUT, "MYCODE_TIMEOUT", "요청 시간이 초과되었습니다. 다시 시도하세요.");
    }

    private static SourceExcerpt excerpt(CodeSearch.Chunk chunk) {
        return new SourceExcerpt(chunk.repository(), chunk.commit(), chunk.path(), chunk.startLine(), chunk.endLine(), chunk.code());
    }

    static double cosine(double[] a, double[] b) {
        if (a.length != b.length) {
            throw new MyCodeProblem(HttpStatus.CONFLICT, "MODEL_DIMENSIONS_CHANGED", "임베딩 차원이 변경되었습니다. 새 모델 식별자로 분석하세요.");
        }
        double dot = 0;
        double x = 0;
        double y = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            x += a[i] * a[i];
            y += b[i] * b[i];
        }
        return x == 0 || y == 0 ? 0 : dot / Math.sqrt(x * y);
    }
}

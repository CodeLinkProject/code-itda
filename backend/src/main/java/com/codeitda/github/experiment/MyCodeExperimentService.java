package com.codeitda.github.experiment;

import com.codeitda.concept.ConceptService;
import com.codeitda.global.ApiException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.Semaphore;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class MyCodeExperimentService {
    public record Finding(CodeMatcher.Match code,String url) {}
    public record Report(String repository,String commitSha,Instant analyzedAt,int scannedFiles,int eligibleFiles,
                         boolean partial,boolean cached,String warning,String errorCode,String errorMessage,List<Finding> matches) {}
    public record Result(String conceptCode,String conceptTitle,String method,long elapsedMillis,List<Report> repositories) {}
    private final ConceptService concepts;
    private final PublicCodeCollector collector;
    private final CodeMatcher matcher;
    private final Semaphore slots=new Semaphore(2);
    public MyCodeExperimentService(ConceptService concepts,PublicCodeCollector collector,CodeMatcher matcher) {
        this.concepts=concepts; this.collector=collector; this.matcher=matcher;
    }
    public Result analyze(String conceptCode,List<PublicCodeCollector.Repository> repositories,boolean refresh) {
        var concept=concepts.getByCode(conceptCode);
        if(repositories.isEmpty() || repositories.size()>2 || repositories.stream().map(r->r.fullName().toLowerCase(Locale.ROOT)).distinct().count()!=repositories.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_REPOSITORY","서로 다른 공개 저장소를 1~2개 선택해주세요.");
        }
        if(!slots.tryAcquire()) throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,"MYCODE_BUSY","다른 분석이 진행 중입니다. 잠시 후 다시 시도해주세요.");
        long started=System.nanoTime(),deadline=started+30_000_000_000L;
        try {
            var reports=new ArrayList<Report>();
            for(var repository:repositories) {
                try {
                    var loaded=collector.load(repository,refresh,deadline);
                    var snapshot=loaded.snapshot();
                    var matches=snapshot.files().stream().map(f->matcher.match(conceptCode,f.path(),f.text()))
                        .flatMap(Optional::stream)
                        .sorted(Comparator.comparingInt(CodeMatcher.Match::signalCount).reversed().thenComparing(CodeMatcher.Match::path))
                        .limit(5).map(m->new Finding(m,sourceUrl(snapshot,m))).toList();
                    reports.add(new Report(snapshot.repository(),snapshot.commitSha(),snapshot.analyzedAt(),snapshot.files().size(),snapshot.eligibleFiles(),
                        snapshot.partial(),loaded.cached(),snapshot.warning(),null,null,matches));
                } catch(ApiException ex) {
                    reports.add(new Report(repository.fullName(),null,null,0,0,false,false,"",ex.code,ex.getMessage(),List.of()));
                }
            }
            return new Result(conceptCode,concept.title(),"KEYWORD_EVIDENCE",(System.nanoTime()-started)/1_000_000,List.copyOf(reports));
        } finally { slots.release(); }
    }
    private static String sourceUrl(PublicCodeCollector.Snapshot snapshot,CodeMatcher.Match match) {
        String path=Arrays.stream(match.path().split("/")).map(s->URLEncoder.encode(s,StandardCharsets.UTF_8).replace("+","%20")).reduce((a,b)->a+"/"+b).orElse("");
        return "https://github.com/"+snapshot.repository()+"/blob/"+snapshot.commitSha()+"/"+path+"#L"+match.startLine()+"-L"+match.endLine();
    }
}

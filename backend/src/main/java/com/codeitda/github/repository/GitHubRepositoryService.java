package com.codeitda.github.repository;

import com.codeitda.github.experiment.MyCodeExperimentService;
import com.codeitda.github.experiment.PublicCodeCollector;
import com.codeitda.global.ApiException;
import com.codeitda.concept.ConceptService;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class GitHubRepositoryService {
    private final GitHubSelectionStore store;
    private final GitHubRepositoryDirectory directory;
    private final MyCodeExperimentService experiment;
    private final ConceptService concepts;
    public GitHubRepositoryService(GitHubSelectionStore store,GitHubRepositoryDirectory directory,MyCodeExperimentService experiment,ConceptService concepts) {
        this.store=store;this.directory=directory;this.experiment=experiment;
        this.concepts=concepts;
    }
    public GitHubSelectionStore.Saved get(long memberId) { return store.get(memberId); }
    public GitHubRepositoryDirectory.Page list(long memberId,int page) { return directory.list(store.requireAccount(memberId),page); }
    public GitHubSelectionStore.Saved save(long memberId,List<PublicCodeCollector.Repository> references) {
        if(references.size()>2 || references.stream().map(r->r.fullName().toLowerCase(Locale.ROOT)).distinct().count()!=references.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_REPOSITORY_SELECTION","서로 다른 공개 저장소를 최대 2개 선택해주세요.");
        }
        if(references.isEmpty()) return store.clear(memberId);
        var account=store.requireAccount(memberId);
        var verified=references.stream().map(r->directory.validate(account,r,null)).toList();
        // External HTTP calls happen before the short database transaction and identity recheck.
        return store.replace(memberId,account.identityId(),verified);
    }
    public MyCodeExperimentService.Result analyze(long memberId,String conceptCode,boolean refresh) {
        concepts.getByCode(conceptCode);
        var account=store.requireAccount(memberId);
        var saved=store.get(memberId);
        if(saved.repositories().isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST,"REPOSITORIES_NOT_SELECTED","분석할 저장소를 먼저 선택하고 저장해주세요.");
        var references=saved.repositories().stream().map(choice->{
            var verified=directory.validate(account,new PublicCodeCollector.Repository(choice.owner(),choice.name()),choice.repositoryId());
            return new PublicCodeCollector.Repository(verified.owner(),verified.name());
        }).toList();
        store.assertAccount(memberId,account.identityId());
        return experiment.analyze(conceptCode,references,refresh);
    }
}

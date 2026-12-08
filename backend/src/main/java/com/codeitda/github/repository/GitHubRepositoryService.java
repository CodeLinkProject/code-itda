package com.codeitda.github.repository;

import com.codeitda.global.ApiException;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class GitHubRepositoryService {
    private final GitHubSelectionStore store;
    private final GitHubRepositoryDirectory directory;
    public GitHubRepositoryService(GitHubSelectionStore store,GitHubRepositoryDirectory directory) {
        this.store=store;this.directory=directory;
    }
    public GitHubSelectionStore.Saved get(long memberId) { return store.get(memberId); }
    public GitHubRepositoryDirectory.Page list(long memberId,int page) { return directory.list(store.requireAccount(memberId),page); }
    public GitHubSelectionStore.Saved save(long memberId,List<RepositoryReference> references) {
        if(references.size()>2 || references.stream().map(r->r.fullName().toLowerCase(Locale.ROOT)).distinct().count()!=references.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_REPOSITORY_SELECTION","서로 다른 공개 저장소를 최대 2개 선택해주세요.");
        }
        if(references.isEmpty()) return store.clear(memberId);
        var account=store.requireAccount(memberId);
        var verified=references.stream().map(r->directory.validate(account,r,null)).toList();
        // External HTTP calls happen before the short database transaction and identity recheck.
        return store.replace(memberId,account.identityId(),verified);
    }
    public String resolveSaved(long memberId, long repositoryId) {
        var account = store.requireAccount(memberId);
        var choice = store.get(memberId).repositories().stream()
            .filter(item -> item.repositoryId() == repositoryId).findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "REPOSITORY_SELECTION_NOT_FOUND",
                "저장한 공개 저장소를 찾을 수 없습니다."));
        var verified = directory.validate(account, new RepositoryReference(choice.owner(), choice.name()), repositoryId);
        store.assertAccount(memberId, account.identityId());
        return verified.fullName();
    }
}

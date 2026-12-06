package com.codeitda.github.repository;

import com.codeitda.github.oauth.GitHubIdentity;
import com.codeitda.github.oauth.GitHubIdentityRepository;
import com.codeitda.global.ApiException;
import com.codeitda.member.MemberService;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GitHubSelectionStore {
    public record Account(long identityId,long githubUserId,String login) {}
    public record Choice(long repositoryId,String owner,String name,String fullName,String url,Instant selectedAt) {}
    public record Saved(boolean connected,Long githubUserId,String login,List<Choice> repositories) {}
    private final GitHubIdentityRepository identities;
    private final GitHubRepositorySelectionRepository selections;
    private final MemberService members;
    public GitHubSelectionStore(GitHubIdentityRepository identities,GitHubRepositorySelectionRepository selections,MemberService members) {
        this.identities=identities;this.selections=selections;this.members=members;
    }
    @Transactional(readOnly=true)
    public Account requireAccount(long memberId) { return account(requireIdentity(memberId)); }
    @Transactional(readOnly=true)
    public Saved get(long memberId) {
        return identities.findByMemberId(memberId).map(this::saved).orElse(new Saved(false,null,null,List.of()));
    }
    @Transactional
    public Saved clear(long memberId) {
        members.lockForLearning(memberId);
        return identities.findByMemberId(memberId).map(identity->{ selections.clearIdentity(identity.getId());return saved(identity); })
            .orElse(new Saved(false,null,null,List.of()));
    }
    @Transactional
    public Saved replace(long memberId,long expectedIdentityId,List<GitHubRepositoryDirectory.Repository> repositories) {
        members.lockForLearning(memberId);
        var identity=requireIdentity(memberId);
        if(identity.getId()!=expectedIdentityId) throw changed();
        if(repositories.size()>2 || repositories.stream().map(GitHubRepositoryDirectory.Repository::repositoryId).distinct().count()!=repositories.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_REPOSITORY_SELECTION","서로 다른 공개 저장소를 최대 2개 선택해주세요.");
        }
        var existing=selections.findByIdentityIdOrderBySelectedAtAscIdAsc(identity.getId());
        Set<Long> wanted=new HashSet<>(); repositories.forEach(r->wanted.add(r.repositoryId()));
        existing.stream().filter(e->!wanted.contains(e.getRepositoryId())).forEach(selections::delete);
        for(var repository:repositories) {
            var selected=existing.stream().filter(e->e.getRepositoryId()==repository.repositoryId()).findFirst();
            if(selected.isPresent()) selected.get().updateName(repository.owner(),repository.name());
            else selections.save(new GitHubRepositorySelection(identity.getId(),repository));
        }
        selections.flush();
        return saved(identity);
    }
    @Transactional(readOnly=true)
    public void assertAccount(long memberId,long expectedIdentityId) {
        if(requireIdentity(memberId).getId()!=expectedIdentityId) throw changed();
    }
    private GitHubIdentity requireIdentity(long memberId) {
        return identities.findByMemberId(memberId).orElseThrow(()->new ApiException(HttpStatus.CONFLICT,"GITHUB_NOT_CONNECTED","설정에서 GitHub 계정을 먼저 연결해주세요."));
    }
    private Account account(GitHubIdentity identity) { return new Account(identity.getId(),identity.getGithubUserId(),identity.getLogin()); }
    private Saved saved(GitHubIdentity identity) {
        var list=selections.findByIdentityIdOrderBySelectedAtAscIdAsc(identity.getId()).stream().map(s->new Choice(s.getRepositoryId(),s.getOwner(),s.getName(),
            s.getOwner()+"/"+s.getName(),"https://github.com/"+s.getOwner()+"/"+s.getName(),s.getSelectedAt())).toList();
        return new Saved(true,identity.getGithubUserId(),identity.getLogin(),list);
    }
    private static ApiException changed() { return new ApiException(HttpStatus.CONFLICT,"GITHUB_CONNECTION_CHANGED","GitHub 연결이 변경되었습니다. 목록을 다시 불러와주세요."); }
}

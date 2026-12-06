package com.codeitda.github.oauth;

import com.codeitda.auth.SessionService;
import com.codeitda.global.ApiException;
import com.codeitda.member.MemberService;
import com.codeitda.github.repository.GitHubRepositorySelectionRepository;
import java.time.Instant;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GitHubIdentityService {
    public record Status(boolean enabled,boolean connected,Long githubUserId,String login,String profileUrl,Instant linkedAt) {}
    private final GitHubIdentityRepository identities;
    private final MemberService members;
    private final SessionService sessions;
    private final GitHubOAuthSettings settings;
    private final GitHubRepositorySelectionRepository selections;
    public GitHubIdentityService(GitHubIdentityRepository identities,MemberService members,SessionService sessions,GitHubOAuthSettings settings,GitHubRepositorySelectionRepository selections) {
        this.identities=identities;this.members=members;this.sessions=sessions;this.settings=settings;
        this.selections=selections;
    }
    @Transactional(readOnly=true)
    public Status status(long memberId) {
        return identities.findByMemberId(memberId).map(i->new Status(settings.enabled(),true,i.getGithubUserId(),i.getLogin(),
            "https://github.com/"+i.getLogin(),i.getLinkedAt())).orElse(new Status(settings.enabled(),false,null,null,null,null));
    }
    @Transactional
    public void link(long memberId,String sessionId,GitHubOAuthProvider.Profile profile) {
        members.lockForLearning(memberId);
        if(!sessions.active(sessionId,Long.toString(memberId))) throw new ApiException(HttpStatus.UNAUTHORIZED,"GITHUB_LINK_SESSION_EXPIRED","로그인 상태가 변경되었습니다. 다시 로그인하고 연결해주세요.");
        var own=identities.findByMemberId(memberId);
        var other=identities.findByGithubUserId(profile.id());
        if(own.isPresent() && !own.get().getGithubUserId().equals(profile.id()) || other.isPresent() && !other.get().getMemberId().equals(memberId)) throw conflict();
        if(own.isPresent()) own.get().updateLogin(profile.login());
        else save(memberId,profile);
    }
    @Transactional
    public Optional<SessionService.Issued> login(GitHubOAuthProvider.Profile profile,String previousSessionId) {
        var found=identities.findByGithubUserId(profile.id());
        if(found.isEmpty()) return Optional.empty();
        long memberId=found.get().getMemberId();
        members.lockForLearning(memberId);
        var identity=identities.findByGithubUserId(profile.id());
        if(identity.isEmpty() || !identity.get().getMemberId().equals(memberId)) throw conflict();
        identity.get().updateLogin(profile.login());
        sessions.logoutById(previousSessionId);
        return Optional.of(sessions.create(memberId));
    }
    @Transactional
    public SessionService.Issued register(GitHubOAuthFlowStore.Registration registration,String password,String nickname) {
        if(identities.findByGithubUserId(registration.profile().id()).isPresent()) throw conflict();
        var member=members.register(registration.email(),password,nickname);
        save(member.getId(),registration.profile());
        sessions.logoutById(registration.previousSessionId());
        return sessions.create(member.getId());
    }
    @Transactional
    public void unlink(long memberId,String currentPassword) {
        members.requirePassword(memberId,currentPassword);
        identities.findByMemberId(memberId).ifPresent(identity->{ selections.clearIdentity(identity.getId());identities.delete(identity); });
        identities.flush();
        sessions.revokeAll(memberId);
    }
    private void save(long memberId,GitHubOAuthProvider.Profile profile) {
        try { identities.saveAndFlush(new GitHubIdentity(memberId,profile)); }
        catch(DataIntegrityViolationException ex) { throw conflict(); }
    }
    private static ApiException conflict() { return new ApiException(HttpStatus.CONFLICT,"GITHUB_ALREADY_LINKED","이미 연결된 GitHub 계정 또는 서비스 계정입니다. 기존 연결을 확인해주세요."); }
}

package com.codeitda.github.oauth;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name="github_identities",uniqueConstraints={
    @UniqueConstraint(name="uk_github_identity_member",columnNames="member_id"),
    @UniqueConstraint(name="uk_github_identity_user",columnNames="github_user_id")
})
public class GitHubIdentity {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="member_id",nullable=false) private Long memberId;
    @Column(name="github_user_id",nullable=false) private Long githubUserId;
    @Column(name="github_login",nullable=false,length=100) private String login;
    @Column(name="linked_at",nullable=false,updatable=false) private Instant linkedAt;
    protected GitHubIdentity() {}
    GitHubIdentity(long memberId,GitHubOAuthProvider.Profile profile) {
        this.memberId=memberId;this.githubUserId=profile.id();this.login=profile.login();this.linkedAt=Instant.now();
    }
    public Long getId() { return id; }
    public Long getMemberId() { return memberId; }
    public Long getGithubUserId() { return githubUserId; }
    public String getLogin() { return login; }
    public Instant getLinkedAt() { return linkedAt; }
    void updateLogin(String login) { this.login=login; }
}

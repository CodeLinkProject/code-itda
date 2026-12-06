package com.codeitda.github.oauth;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GitHubIdentityRepository extends JpaRepository<GitHubIdentity,Long> {
    Optional<GitHubIdentity> findByMemberId(long memberId);
    Optional<GitHubIdentity> findByGithubUserId(long githubUserId);
}

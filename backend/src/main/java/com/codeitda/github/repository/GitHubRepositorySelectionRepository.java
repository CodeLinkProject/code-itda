package com.codeitda.github.repository;

import java.util.List;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface GitHubRepositorySelectionRepository extends JpaRepository<GitHubRepositorySelection,Long> {
    List<GitHubRepositorySelection> findByIdentityIdOrderBySelectedAtAscIdAsc(long identityId);
    @Modifying
    @Query("delete from GitHubRepositorySelection s where s.identityId = :identityId")
    int clearIdentity(@Param("identityId") long identityId);
}

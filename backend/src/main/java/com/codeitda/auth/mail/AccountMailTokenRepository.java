package com.codeitda.auth.mail;

import java.time.Instant;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface AccountMailTokenRepository extends JpaRepository<AccountMailToken,Long> {
    java.util.Optional<AccountMailToken> findByHash(String hash);
    @Modifying @Query("update AccountMailToken t set t.consumed=true where t.memberId=:id and t.purpose=:purpose and t.consumed=false")
    void invalidate(@Param("id") long id,@Param("purpose") String purpose);
    java.util.List<AccountMailToken> findTop500ByExpiresAtBeforeOrderByExpiresAtAsc(Instant now);
}

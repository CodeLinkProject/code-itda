package com.codeitda.settings;

import org.springframework.data.jpa.repository.JpaRepository;
public interface MemberSettingsRepository extends JpaRepository<MemberSettings,Long> {
    java.util.Optional<MemberSettings> findByMemberId(long memberId);
}

package com.codeitda.member;

import com.codeitda.auth.SessionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MemberAccountService {
    private final MemberService members;
    private final SessionService sessions;
    public MemberAccountService(MemberService members, SessionService sessions) {
        this.members = members;
        this.sessions = sessions;
    }
    @Transactional
    public void changePassword(long memberId, String currentPassword, String newPassword) {
        // Password update and session revocation commit together; validation failures keep sessions intact.
        members.updatePassword(memberId, currentPassword, newPassword);
        sessions.revokeAll(memberId);
    }
}

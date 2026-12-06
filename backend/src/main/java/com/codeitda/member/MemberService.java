package com.codeitda.member;

import com.codeitda.global.ApiException;
import java.util.Locale;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MemberService {
    private final MemberRepository members;
    private final PasswordEncoder passwords;
    private final String dummyHash;
    public MemberService(MemberRepository members, PasswordEncoder passwords) {
        this.members = members;
        this.passwords = passwords;
        this.dummyHash = passwords.encode("dummy-password-for-timing");
    }
    public static String normalizeEmail(String email) { return email.strip().toLowerCase(Locale.ROOT); }
    public record AccountSecurity(long memberId,String email,String credentialDigest) {
        @Override public String toString() { return "AccountSecurity[redacted]"; }
    }
    @Transactional(readOnly=true)
    public AccountSecurity accountSecurity(long id) { return security(get(id)); }
    @Transactional
    public AccountSecurity lockAccount(long id) { return security(locked(id)); }
    @Transactional
    public java.util.Optional<AccountSecurity> lockAccountByEmail(String email) {
        return members.findLockedByEmail(normalizeEmail(email)).map(MemberService::security);
    }
    @Transactional
    public boolean replacePasswordIfCurrent(long id,String expectedDigest,String newPassword) {
        Member member=locked(id);
        if(!java.security.MessageDigest.isEqual(security(member).credentialDigest().getBytes(java.nio.charset.StandardCharsets.US_ASCII),
                expectedDigest.getBytes(java.nio.charset.StandardCharsets.US_ASCII))) return false;
        if(passwords.matches(newPassword,member.getPasswordHash()))
            throw new ApiException(HttpStatus.BAD_REQUEST,"PASSWORD_UNCHANGED","기존 비밀번호와 다른 비밀번호를 입력해주세요.");
        member.changePasswordHash(passwords.encode(newPassword));
        return true;
    }
    private static AccountSecurity security(Member member) {
        try {
            String digest=java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(member.getPasswordHash().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            return new AccountSecurity(member.getId(),member.getEmail(),digest);
        } catch(java.security.NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
    @Transactional(readOnly = true)
    public boolean emailExists(String email) { return members.findByEmail(normalizeEmail(email)).isPresent(); }
    @Transactional
    public void requirePassword(long memberId,String password) {
        if(!passwords.matches(password,locked(memberId).getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST,"INCORRECT_CURRENT_PASSWORD","현재 비밀번호가 올바르지 않습니다.");
        }
    }
    @Transactional
    public Member register(String email, String password, String nickname) {
        try {
            return members.saveAndFlush(new Member(normalizeEmail(email), passwords.encode(password), nickname.strip()));
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_ALREADY_EXISTS", "이미 가입된 이메일입니다.");
        }
    }
    @Transactional(readOnly = true)
    public Member authenticate(String email, String password) {
        return verifyPassword(members.findByEmail(normalizeEmail(email)).orElse(null), password);
    }
    @Transactional
    public Member authenticateForSession(String email, String password) {
        return verifyPassword(members.findLockedByEmail(normalizeEmail(email)).orElse(null), password);
    }
    private Member verifyPassword(Member member, String password) {
        boolean matches = passwords.matches(password, member == null ? dummyHash : member.getPasswordHash());
        if (member == null || !matches) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "이메일 또는 비밀번호가 올바르지 않습니다.");
        }
        return member;
    }
    @Transactional
    public Member updateNickname(long id, String nickname) {
        Member member = locked(id);
        member.changeNickname(nickname.strip());
        return member;
    }
    @Transactional
    public void updatePassword(long id, String currentPassword, String newPassword) {
        Member member = locked(id);
        if (!passwords.matches(currentPassword, member.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INCORRECT_CURRENT_PASSWORD", "현재 비밀번호가 올바르지 않습니다.");
        }
        if (currentPassword.equals(newPassword)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_UNCHANGED", "현재 비밀번호와 다른 새 비밀번호를 입력해주세요.");
        }
        member.changePasswordHash(passwords.encode(newPassword));
    }
    private Member locked(long id) {
        return members.findLocked(id).orElseThrow(() ->
            new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_MEMBER", "인증 정보를 확인해주세요."));
    }
    @Transactional(readOnly = true)
    public Member get(long id) {
        return members.findById(id).orElseThrow(() ->
            new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_MEMBER", "인증 정보를 확인해주세요."));
    }
    @Transactional
    public void lockForLearning(long id) {
        locked(id);
    }
}

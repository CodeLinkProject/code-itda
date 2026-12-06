package com.codeitda.auth.mail;

import com.codeitda.auth.SessionService;
import com.codeitda.global.ApiException;
import com.codeitda.member.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountMailService {
    private final MemberService members;
    private final AccountMailTokenRepository tokens;
    private final EmailVerificationRepository verifications;
    private final SessionService sessions;
    private final AccountMailDelivery delivery;
    private final String origin;
    public AccountMailService(MemberService members,AccountMailTokenRepository tokens,
            EmailVerificationRepository verifications,SessionService sessions,
            AccountMailDelivery delivery,@Value("${github.oauth.frontend-origin}") String origin) {
        this.members=members; this.tokens=tokens; this.verifications=verifications;
        this.sessions=sessions; this.delivery=delivery;
        URI uri=URI.create(origin);
        if(!Set.of("http","https").contains(uri.getScheme()) || uri.getHost()==null || uri.getUserInfo()!=null || uri.getQuery()!=null || uri.getFragment()!=null || !(uri.getPath().isEmpty()||uri.getPath().equals("/")))
            throw new IllegalArgumentException("FRONTEND_ORIGIN must be an HTTP origin");
        if(uri.getScheme().equals("http") && !Set.of("localhost","127.0.0.1","::1","[::1]").contains(uri.getHost()))
            throw new IllegalArgumentException("Mail action links require HTTPS outside localhost");
        this.origin=origin.replaceAll("/$","");
    }
    public record Status(boolean verified,Instant verifiedAt,boolean deliveryEnabled,String deliveryMode) {}
    @Transactional(readOnly=true)
    public Status status(long id) {
        var member=members.accountSecurity(id);
        var verification=verifications.findByMemberId(id).filter(v->v.email.equals(member.email())).orElse(null);
        return new Status(verification!=null,verification==null?null:verification.verifiedAt,delivery.enabled(),delivery.mode());
    }
    @Transactional
    public void requestVerification(long id) {
        delivery.requireEnabled();
        var member=members.lockAccount(id);
        if(verifications.findByMemberId(id).filter(v->v.email.equals(member.email())).isPresent()) return;
        issue(member,"VERIFY_EMAIL",1800,"verify-email");
    }
    @Transactional
    public void requestReset(String email) {
        delivery.requireEnabled();
        members.lockAccountByEmail(email).ifPresent(m->issue(m,"RESET_PASSWORD",900,"reset-password"));
    }
    private void issue(MemberService.AccountSecurity member,String purpose,long ttl,String page) {
        byte[] bytes=new byte[32]; new SecureRandom().nextBytes(bytes);
        String raw=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        // SMTP timeouts bound this transaction. A failure rolls back invalidation of previous links.
        tokens.invalidate(member.memberId(),purpose);
        tokens.save(new AccountMailToken(hash(raw),member.memberId(),purpose,member.email(),member.credentialDigest(),Instant.now().plusSeconds(ttl)));
        delivery.send(member.email(),purpose,origin+"/"+page+"#token="+raw);
    }
    @Transactional
    public void verify(String raw) {
        var token=lockedToken(raw,"VERIFY_EMAIL");
        verifications.findByMemberId(token.memberId).ifPresentOrElse(v->v.verify(token.email),
            ()->verifications.save(new EmailVerification(token.memberId,token.email)));
        tokens.invalidate(token.memberId,"VERIFY_EMAIL");
    }
    @Transactional
    public void reset(String raw,String password) {
        var token=lockedToken(raw,"RESET_PASSWORD");
        if(!members.replacePasswordIfCurrent(token.memberId,token.credentialDigest,password)) throw invalid();
        tokens.invalidate(token.memberId,"RESET_PASSWORD");
        tokens.invalidate(token.memberId,"VERIFY_EMAIL");
        sessions.revokeAll(token.memberId);
    }
    private AccountMailToken lockedToken(String raw,String purpose) {
        if(raw==null || !raw.matches("[A-Za-z0-9_-]{43}")) throw invalid();
        String hash=hash(raw);
        // Read only the owner first, then acquire the same member lock as login/password changes.
        Long owner=tokens.findByHash(hash).map(t->t.memberId).orElseThrow(AccountMailService::invalid);
        var member=members.lockAccount(owner);
        // Refresh is needed after waiting for another confirmation transaction's member lock.
        var token=tokens.findByHash(hash).orElseThrow(AccountMailService::invalid);
        entityManager.refresh(token);
        if(token.consumed || !token.purpose.equals(purpose) || !token.expiresAt.isAfter(Instant.now())
                || !token.email.equals(member.email()) || !token.credentialDigest.equals(member.credentialDigest())) throw invalid();
        return token;
    }
    @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager entityManager;
    static ApiException invalid() { return new ApiException(HttpStatus.BAD_REQUEST,"INVALID_MAIL_TOKEN","링크가 만료되었거나 이미 사용되었습니다. 새 링크를 요청해주세요."); }
    static String hash(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch(NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
}

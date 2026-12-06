package com.codeitda.auth.mail;

import com.codeitda.global.ApiException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
public class AccountMailDelivery {
    private final String mode,from,host;
    private final ObjectProvider<JavaMailSender> sender;
    private final LocalMailInbox inbox;
    public AccountMailDelivery(@Value("${auth.mail.mode:disabled}") String mode,
            @Value("${auth.mail.from:}") String from,@Value("${spring.mail.host:}") String host,ObjectProvider<JavaMailSender> sender,LocalMailInbox inbox) {
        if(!java.util.Set.of("disabled","local","smtp").contains(mode)) throw new IllegalArgumentException("Invalid MAIL_MODE");
        this.mode=mode; this.from=from; this.host=host; this.sender=sender; this.inbox=inbox;
    }
    public boolean enabled() { return mode.equals("local") ? inbox.enabled() : mode.equals("smtp") && !from.isBlank() && !host.isBlank() && sender.getIfAvailable()!=null; }
    public String mode() { return enabled()?mode:"disabled"; }
    public void requireEnabled() {
        if(!enabled()) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,"MAIL_UNAVAILABLE","메일 발송 설정을 준비 중입니다.");
    }
    public void send(String email,String purpose,String link) {
        requireEnabled();
        if(mode.equals("local")) { inbox.deliver(email,purpose,link); return; }
        SimpleMailMessage message=new SimpleMailMessage();
        message.setFrom(from); message.setTo(email);
        message.setSubject(purpose.equals("VERIFY_EMAIL")?"[코드잇다] 이메일 인증":"[코드잇다] 비밀번호 재설정");
        message.setText("아래 링크를 열어 요청을 완료해주세요. 본인이 요청하지 않았다면 무시해주세요.\n\n"+link);
        try { sender.getObject().send(message); }
        catch(org.springframework.mail.MailException ex) {
            // Provider errors can contain addresses and message content. Do not expose them.
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,"MAIL_DELIVERY_FAILED","메일을 보내지 못했습니다. 잠시 후 다시 시도해주세요.");
        }
    }
}

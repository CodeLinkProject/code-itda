package com.codeitda.auth.mail;

import com.sun.net.httpserver.HttpServer;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Explicit development mode only. No endpoint on the application server exposes action links. */
@Component
public class LocalMailInbox {
    private record Message(String email,String purpose,String link,Instant createdAt) {
        @Override public String toString() { return "LocalMailMessage[redacted]"; }
    }
    private final boolean enabled;
    private final int port;
    private final String key;
    private final Deque<Message> messages=new ArrayDeque<>();
    private HttpServer server;
    public LocalMailInbox(@Value("${auth.mail.mode:disabled}") String mode,
            @Value("${auth.mail.local-preview:false}") boolean preview,
            @Value("${auth.mail.local-port:8025}") int port,
            @Value("${auth.mail.local-key:}") String configuredKey) {
        this.enabled=mode.equals("local") && preview; this.port=port;
        if(configuredKey.isBlank()) { byte[] bytes=new byte[32]; new SecureRandom().nextBytes(bytes); key=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes); }
        else { if(configuredKey.length()<32) throw new IllegalArgumentException("Local inbox key requires at least 32 characters"); key=configuredKey; }
    }
    public boolean enabled() { return enabled; }
    public synchronized void deliver(String email,String purpose,String link) {
        prune(); while(messages.size()>=100) messages.removeFirst();
        messages.addLast(new Message(email,purpose,link,Instant.now()));
    }
    private void prune() { messages.removeIf(m->m.createdAt.plusSeconds(3600).isBefore(Instant.now())); }
    @PostConstruct void start() throws java.io.IOException {
        if(!enabled) return;
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",port),0);
        server.createContext("/",exchange->{
            String supplied=exchange.getRequestHeaders().getFirst("X-CodeItda-Local-Mail-Key");
            String query=exchange.getRequestURI().getRawQuery();
            if(supplied==null && query!=null && query.startsWith("key=")) supplied=query.substring(4);
            boolean allowed=supplied!=null && MessageDigest.isEqual(key.getBytes(StandardCharsets.UTF_8),supplied.getBytes(StandardCharsets.UTF_8));
            exchange.getResponseHeaders().set("Cache-Control","no-store");
            exchange.getResponseHeaders().set("Referrer-Policy","no-referrer");
            exchange.getResponseHeaders().set("Content-Security-Policy","default-src 'none'; base-uri 'none'; frame-ancestors 'none'");
            exchange.getResponseHeaders().set("Content-Type","text/html; charset=UTF-8");
            int status=allowed && exchange.getRequestMethod().equals("GET")?200:403;
            String body=status==200?html():"Local mail inbox: access key required.";
            byte[] bytes=body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status,bytes.length);
            try(var output=exchange.getResponseBody()) { output.write(bytes); }
            exchange.close();
        });
        server.start();
        System.out.println("LOCAL DEVELOPMENT MAIL INBOX (links expire): http://127.0.0.1:"+localPort()+"/?key="+key);
    }
    private synchronized String html() {
        prune(); StringBuilder html=new StringBuilder("<!doctype html><meta charset='utf-8'><title>CodeItda local mail</title><h1>로컬 개발 메일함</h1><p>실제 이메일은 발송되지 않습니다. 새로고침해서 확인하세요. 재시작 시 삭제됩니다.</p>");
        for(var m:messages.reversed()) html.append("<article><h2>").append(escape(m.purpose)).append("</h2><p>").append(escape(m.email)).append(" · ").append(m.createdAt).append("</p><a rel='noreferrer' href=\"").append(escape(m.link)).append("\">링크 열기</a></article>");
        return html.toString();
    }
    private static String escape(String value) { return value.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&#39;"); }
    @PreDestroy void stop() { if(server!=null) server.stop(0); }
    int localPort() { return server==null?-1:server.getAddress().getPort(); }
}

package com.codeitda.auth.mail;

import com.codeitda.global.ApiException;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Single-instance limit shared by existing and unknown addresses. Never trust forwarded IP headers. */
@Component
public class MailRequestLimiter {
    public static class Limited extends ApiException {
        public final long retryAfterSeconds;
        Limited(long seconds) { super(HttpStatus.TOO_MANY_REQUESTS,"MAIL_RATE_LIMITED","요청이 많습니다. 잠시 후 다시 시도해주세요."); retryAfterSeconds=Math.max(1,seconds); }
    }
    private record Window(Instant start,int count) {}
    private final Map<String,Window> windows=new HashMap<>();
    private final Map<String,Instant> recent=new HashMap<>();
    private final Clock clock;
    public MailRequestLimiter() { this(Clock.systemUTC()); }
    MailRequestLimiter(Clock clock) { this.clock=clock; }
    public synchronized void acquire(String ip,String email,String purpose) {
        Instant now=clock.instant();
        windows.entrySet().removeIf(e->!e.getValue().start.plusSeconds(900).isAfter(now));
        recent.entrySet().removeIf(e->!e.getValue().plusSeconds(60).isAfter(now));
        String address="email:"+purpose+":"+AccountMailService.hash(email), peer="ip:"+ip;
        Instant previous=recent.get(address);
        if(previous!=null) throw new Limited(Duration.between(now,previous.plusSeconds(60)).toSeconds()+1);
        for(String key:List.of(address,peer)) {
            Window window=windows.get(key);
            if(window!=null && window.count >= (key.equals(peer)?20:5))
                throw new Limited(Duration.between(now,window.start.plusSeconds(900)).toSeconds()+1);
        }
        if(windows.size()+2>20000) throw new Limited(60);
        for(String key:List.of(address,peer)) windows.compute(key,(k,v)->v==null?new Window(now,1):new Window(v.start,v.count+1));
        recent.put(address,now);
    }
}

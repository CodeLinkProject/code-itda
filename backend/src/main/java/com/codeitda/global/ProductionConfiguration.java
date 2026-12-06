package com.codeitda.global;

import jakarta.annotation.PostConstruct;
import java.net.URI;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;

/** Fail early when a local-only configuration is accidentally used for an HTTPS deployment. */
@Configuration @Profile("prod")
public class ProductionConfiguration {
    private final Environment env;
    public ProductionConfiguration(Environment env) { this.env=env; }
    @PostConstruct public void validate() {
        if(!env.getProperty("auth.cookie-secure",Boolean.class,false)) fail("Secure cookies are required");
        String origin=env.getProperty("github.oauth.frontend-origin","");
        URI frontend=https(origin);
        if(!frontend.getPath().isEmpty() && !frontend.getPath().equals("/")) fail("FRONTEND_ORIGIN must be an origin");
        if(env.getProperty("auth.mail.mode","disabled").equals("local")) fail("Local mail preview is not allowed");
        if(env.getProperty("auth.mail.mode","disabled").equals("smtp") && (!env.getProperty("spring.mail.properties.mail.smtp.starttls.required",Boolean.class,true)
                || !env.getProperty("spring.mail.properties.mail.smtp.starttls.enable",Boolean.class,true)
                || env.getProperty("spring.mail.host","").isBlank() || env.getProperty("auth.mail.from","").isBlank())) fail("SMTP requires a host, sender and required STARTTLS");
        boolean id=!env.getProperty("github.oauth.client-id","").isBlank(), secret=!env.getProperty("github.oauth.client-secret","").isBlank();
        if(id!=secret) fail("Both GitHub OAuth credentials are required");
        if(id) {
            URI callback=https(env.getProperty("github.oauth.callback",""));
            if(!frontend.getAuthority().equals(callback.getAuthority()) || !callback.getPath().equals("/api/v1/auth/github/callback")) fail("OAuth callback must use the frontend origin and callback path");
        }
        if(env.getProperty("JWT_SECRET","").equals("MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")) fail("Test JWT key is not allowed");
    }
    private static URI https(String value) {
        URI uri;
        try { uri=URI.create(value); } catch(IllegalArgumentException ex) { throw new IllegalStateException("Production requires a valid HTTPS URL"); }
        if(!"https".equals(uri.getScheme()) || uri.getHost()==null || uri.getUserInfo()!=null || uri.getFragment()!=null || uri.getQuery()!=null)
            fail("Production requires a valid HTTPS URL");
        return uri;
    }
    private static void fail(String message) { throw new IllegalStateException("Production configuration: "+message); }
}

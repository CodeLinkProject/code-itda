package com.codeitda.auth.mail;

import java.net.URI;
import java.net.http.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LocalMailInboxTests {
    private static final String KEY="local-test-access-key-at-least-32-characters";
    @Test void inboxRequiresExplicitModeAndOptIn() throws Exception {
        for(var inbox:new LocalMailInbox[]{new LocalMailInbox("disabled",true,0,KEY),new LocalMailInbox("local",false,0,KEY)}) {
            try { inbox.start(); assertFalse(inbox.enabled()); assertEquals(-1,inbox.localPort()); }
            finally { inbox.stop(); }
        }
    }
    @Test void loopbackInboxRequiresKeyEscapesContentAndDisablesCaching() throws Exception {
        var inbox=new LocalMailInbox("local",true,0,KEY);
        try {
            inbox.start(); inbox.deliver("<script>alert(1)</script>@example.invalid","VERIFY_EMAIL","http://127.0.0.1:5173/verify-email#token=test");
            var client=HttpClient.newHttpClient(); URI url=URI.create("http://127.0.0.1:"+inbox.localPort()+"/");
            var denied=client.send(HttpRequest.newBuilder(url).GET().build(),HttpResponse.BodyHandlers.ofString());
            assertEquals(403,denied.statusCode()); assertFalse(denied.body().contains("token=test"));
            var allowed=client.send(HttpRequest.newBuilder(url).header("X-CodeItda-Local-Mail-Key",KEY).GET().build(),HttpResponse.BodyHandlers.ofString());
            assertEquals(200,allowed.statusCode()); assertTrue(allowed.body().contains("#token=test"));
            assertFalse(allowed.body().contains("<script>")); assertTrue(allowed.body().contains("&lt;script&gt;"));
            assertEquals("no-store",allowed.headers().firstValue("Cache-Control").orElseThrow());
            assertEquals("no-referrer",allowed.headers().firstValue("Referrer-Policy").orElseThrow());
            assertTrue(allowed.headers().firstValue("Access-Control-Allow-Origin").isEmpty());
        } finally { inbox.stop(); }
    }
}

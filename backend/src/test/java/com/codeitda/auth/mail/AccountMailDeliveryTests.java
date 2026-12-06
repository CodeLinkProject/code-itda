package com.codeitda.auth.mail;

import com.codeitda.global.ApiException;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AccountMailDeliveryTests {
    AccountMailDelivery delivery(JavaMailSender sender,String host) {
        var beans=new StaticListableBeanFactory(); beans.addBean("sender",sender);
        return new AccountMailDelivery("smtp","sender@example.invalid",host,beans.getBeanProvider(JavaMailSender.class),new LocalMailInbox("disabled",false,0,""));
    }
    @Test void transmitsARealSmtpMessageOnlyToLoopbackTestServer() throws Exception {
        var executor=Executors.newSingleThreadExecutor();
        try(var server=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))) {
            server.setSoTimeout(5000);
            Future<String> captured=executor.submit(()->{
                try(var socket=server.accept()) {
                    socket.setSoTimeout(5000);
                    var reader=new BufferedReader(new InputStreamReader(socket.getInputStream(),StandardCharsets.UTF_8));
                    var writer=new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(),StandardCharsets.UTF_8));
                    writer.write("220 localhost test SMTP\r\n"); writer.flush();
                    StringBuilder body=new StringBuilder(); boolean data=false; String line;
                    while((line=reader.readLine())!=null) {
                        if(data && !line.equals(".")) { body.append(line).append("\r\n"); continue; }
                        if(data) { data=false; writer.write("250 accepted\r\n"); }
                        else if(line.startsWith("EHLO") || line.startsWith("HELO")) writer.write("250 localhost\r\n");
                        else if(line.equals("DATA")) { data=true; writer.write("354 send data\r\n"); }
                        else if(line.equals("QUIT")) { writer.write("221 bye\r\n"); writer.flush(); break; }
                        else writer.write("250 ok\r\n");
                        writer.flush();
                    }
                    return body.toString();
                }
            });
            var sender=new JavaMailSenderImpl(); sender.setHost("127.0.0.1"); sender.setPort(server.getLocalPort()); sender.setDefaultEncoding("UTF-8");
            var properties=new Properties(); properties.setProperty("mail.smtp.connectiontimeout","3000"); properties.setProperty("mail.smtp.timeout","3000"); sender.setJavaMailProperties(properties);
            String link="https://learn.example.invalid/reset-password#token="+"a".repeat(43);
            delivery(sender,"127.0.0.1").send("recipient@example.invalid","RESET_PASSWORD",link);
            var message=new jakarta.mail.internet.MimeMessage(jakarta.mail.Session.getInstance(new Properties()),new ByteArrayInputStream(captured.get(5,TimeUnit.SECONDS).getBytes(StandardCharsets.UTF_8)));
            assertTrue(message.getContent().toString().contains(link));
            assertEquals("recipient@example.invalid",message.getAllRecipients()[0].toString());
            assertTrue(message.getSubject().contains("비밀번호"));
        } finally { executor.shutdownNow(); }
    }
    @Test void sanitizesProviderFailuresInsteadOfReturningMessageOrToken() {
        var sender=mock(JavaMailSender.class);
        doThrow(new MailSendException("secret-message-token")).when(sender).send(any(org.springframework.mail.SimpleMailMessage.class));
        var failure=assertThrows(ApiException.class,()->delivery(sender,"smtp.example.invalid").send("test@example.invalid","VERIFY_EMAIL","secret-message-token"));
        assertEquals("MAIL_DELIVERY_FAILED",failure.code); assertFalse(failure.getMessage().contains("secret-message-token")); assertNull(failure.getCause());
    }
    @Test void missingHostDisablesDeliveryWithoutOpeningConnection() {
        var sender=mock(JavaMailSender.class); var delivery=delivery(sender,"");
        assertFalse(delivery.enabled()); assertThrows(ApiException.class,delivery::requireEnabled); verifyNoInteractions(sender);
    }
}

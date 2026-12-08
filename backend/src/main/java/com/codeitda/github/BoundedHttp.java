package com.codeitda.github;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public final class BoundedHttp {
    private BoundedHttp() {}

    public static HttpResponse<byte[]> send(HttpClient client, HttpRequest request, int limit)
            throws IOException, InterruptedException {
        var response = client.sendAsync(request, info -> new LimitedBody(limit));
        try {
            return response.get(request.timeout().orElseThrow().toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            response.cancel(true);
            throw e;
        } catch (TimeoutException e) {
            response.cancel(true);
            throw new IOException("Upstream timed out", e);
        } catch (ExecutionException e) {
            throw new IOException("Upstream request failed", e);
        }
    }

    private static final class LimitedBody implements HttpResponse.BodySubscriber<byte[]> {
        private final CompletableFuture<byte[]> body = new CompletableFuture<>();
        private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        private final int limit;
        private Flow.Subscription subscription;

        LimitedBody(int limit) { this.limit = limit; }
        public CompletableFuture<byte[]> getBody() { return body; }
        public void onSubscribe(Flow.Subscription value) {
            subscription = value;
            subscription.request(1);
        }
        public void onNext(List<ByteBuffer> bytes) {
            for (ByteBuffer part : bytes) {
                if (part.remaining() > limit - buffer.size()) {
                    subscription.cancel();
                    body.completeExceptionally(new IOException("Upstream response too large"));
                    return;
                }
                byte[] data = new byte[part.remaining()];
                part.get(data);
                buffer.writeBytes(data);
            }
            subscription.request(1);
        }
        public void onError(Throwable error) { body.completeExceptionally(error); }
        public void onComplete() { body.complete(buffer.toByteArray()); }
    }
}

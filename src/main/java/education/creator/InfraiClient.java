package education.creator;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

public final class InfraiClient implements CreatorInfrastructure {
    private final ServiceConfig config;
    private final HttpClient http;

    public InfraiClient(ServiceConfig config) {
        this.config = config;
        this.http = HttpClient.newBuilder().connectTimeout(config.requestTimeout()).build();
    }

    @Override
    public void createBucket(String name) {
        call("POST", "/v1/storage/bucket/create", Map.of("name", name));
    }

    @Override
    public SignedAsset presignDownload(String bucket, String key, String disposition) {
        Map<String, Object> data = call("POST", "/v1/storage/object/presign/" + segment(bucket) + "/" + segment(key),
                Map.of("op", "get", "expires_seconds", 900, "response_disposition", disposition));
        return new SignedAsset(required(data, "url"), key);
    }

    @Override
    public TenantCredential createTenantCredential(String tenantId, String requestId) {
        Map<String, Object> data = call("POST", "/v1/account/keys/create",
                Map.of("name", "course-tenant-" + tenantId,
                        "scopes", java.util.List.of("storage"),
                        "idempotency_key", requestId));
        return new TenantCredential(required(data, "key_id"), required(data, "key_secret"));
    }

    @Override
    public void deleteBucket(String bucket) {
        call("DELETE", "/v1/storage/bucket/delete/" + segment(bucket), null);
    }

    @Override
    public void revokeCredential(String credentialId) {
        call("DELETE", "/v1/account/keys/revoke/" + segment(credentialId), null);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> call(String method, String path, Object body) {
        for (int attempt = 0; attempt < 4; attempt++) {
            try {
                HttpRequest.Builder request = HttpRequest.newBuilder(config.baseUrl().resolve(path))
                        .timeout(config.requestTimeout())
                        .header("Authorization", "Bearer " + config.apiKey())
                        .header("Accept", "application/json");
                if (body == null) request.method(method, HttpRequest.BodyPublishers.noBody());
                else request.header("Content-Type", "application/json")
                        .method(method, HttpRequest.BodyPublishers.ofString(Json.write(body)));

                HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
                Object decoded = Json.parse(response.body());
                if (!(decoded instanceof Map<?, ?> rawEnvelope)) throw new InfraiException("INVALID_ENVELOPE", response.statusCode());
                Map<String, Object> envelope = (Map<String, Object>) rawEnvelope;
                if (!Boolean.TRUE.equals(envelope.get("ok"))) {
                    Map<String, Object> error = envelope.get("error") instanceof Map<?, ?> rawError
                            ? (Map<String, Object>) rawError : Map.of();
                    String code = String.valueOf(error.getOrDefault("code", "REQUEST_REJECTED"));
                    if (response.statusCode() == 429 && attempt < 3) {
                        pause(response, attempt);
                        continue;
                    }
                    throw new InfraiException(code, response.statusCode());
                }
                if (response.statusCode() >= 500) throw new IOException("Remote service response " + response.statusCode());
                return envelope.get("data") instanceof Map<?, ?> data ? (Map<String, Object>) data : Map.of();
            } catch (IOException e) {
                throw new IllegalStateException("Transport request did not complete", e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Request interrupted", e);
            }
        }
        throw new IllegalStateException("Retry sequence exhausted");
    }

    private static void pause(HttpResponse<?> response, int attempt) throws InterruptedException {
        long seconds = response.headers().firstValue("Retry-After").map(InfraiClient::seconds).orElse(1L << attempt);
        Thread.sleep(Duration.ofSeconds(Math.min(seconds, 8)).toMillis());
    }

    private static long seconds(String value) {
        try { return Long.parseLong(value); }
        catch (NumberFormatException ignored) { return 1L; }
    }

    private static String required(Map<String, Object> data, String field) {
        Object value = data.get(field);
        if (!(value instanceof String text) || text.isBlank()) throw new IllegalStateException("Response omitted " + field);
        return text;
    }

    private static String segment(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    public static final class InfraiException extends RuntimeException {
        private final String code;
        private final int status;

        public InfraiException(String code, int status) {
            super(code);
            this.code = code;
            this.status = status;
        }
        public String code() { return code; }
        public int status() { return status; }
    }
}

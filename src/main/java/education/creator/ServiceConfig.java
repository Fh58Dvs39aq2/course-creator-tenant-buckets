package education.creator;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;

public record ServiceConfig(
        URI baseUrl,
        String apiKey,
        Duration requestTimeout,
        Path credentialDirectory) {

    public static ServiceConfig fromEnvironment() {
        String key = System.getenv("INFRAI_API_KEY");
        if (key == null || key.isBlank()) {
            throw new IllegalStateException("Set INFRAI_API_KEY before starting the example");
        }
        String configuredUrl = System.getenv().getOrDefault("INFRAI_BASE_URL", "https://api.infrai.cc");
        String configuredDirectory = System.getenv().getOrDefault("TENANT_KEY_DIR", ".runtime/tenant-keys");
        return new ServiceConfig(
                URI.create(configuredUrl),
                key,
                Duration.ofSeconds(20),
                Path.of(configuredDirectory));
    }
}

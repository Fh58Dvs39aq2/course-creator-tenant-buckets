package education.creator;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

public final class CourseTenantService {
    private final CreatorInfrastructure infrai;
    private final Path credentialDirectory;

    public CourseTenantService(CreatorInfrastructure infrai, Path credentialDirectory) {
        this.infrai = infrai;
        this.credentialDirectory = credentialDirectory;
    }

    public TenantLaunch openCourseSpace(String tenantId, String courseId) throws IOException {
        String bucket = bucketFor(tenantId);
        infrai.createBucket(bucket);
        TenantCredential credential = infrai.createTenantCredential(tenantId, "onboard-" + tenantId);
        Path savedAt = saveOnce(tenantId, credential.plaintext());

        List<SignedAsset> delivery = List.of(
                infrai.presignDownload(bucket, "courses/" + courseId + "/lesson-01.mp4", "attachment"),
                infrai.presignDownload(bucket, "subscribers/weekly-update.pdf", "attachment"),
                infrai.presignDownload(bucket, "processing/" + courseId + "/transcript.vtt", "inline"));
        return new TenantLaunch(bucket, credential.id(), savedAt, delivery);
    }

    public OffboardingReceipt offboard(String tenantId, String credentialId) throws IOException {
        String bucket = bucketFor(tenantId);
        infrai.deleteBucket(bucket);
        infrai.revokeCredential(credentialId);
        Files.deleteIfExists(credentialDirectory.resolve(tenantId + ".key"));
        return new OffboardingReceipt(bucket, credentialId, true);
    }

    static String bucketFor(String tenantId) {
        String normalized = tenantId.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9-]", "-")
                .replaceAll("-+", "-").replaceAll("^-|-$", "");
        if (normalized.isBlank()) throw new IllegalArgumentException("tenantId must contain a letter or number");
        return "creator-" + normalized + "-assets";
    }

    private Path saveOnce(String tenantId, String plaintext) throws IOException {
        Files.createDirectories(credentialDirectory);
        Path destination = credentialDirectory.resolve(tenantId + ".key");
        Files.writeString(destination, plaintext, StandardCharsets.UTF_8,
                java.nio.file.StandardOpenOption.CREATE_NEW, java.nio.file.StandardOpenOption.WRITE);
        try {
            Files.setPosixFilePermissions(destination, EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE));
        } catch (UnsupportedOperationException ignored) {
            // The file is still created once on filesystems without POSIX permissions.
        }
        return destination;
    }

    public record TenantLaunch(String bucket, String credentialId, Path credentialSavedAt, List<SignedAsset> assets) {}
    public record OffboardingReceipt(String bucket, String credentialId, boolean complete) {}
}

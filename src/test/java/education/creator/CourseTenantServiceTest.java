package education.creator;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class CourseTenantServiceTest {
    public static void main(String[] args) throws Exception {
        Path directory = Files.createTempDirectory("course-tenant-test");
        RecordingInfrastructure infra = new RecordingInfrastructure();
        CourseTenantService service = new CourseTenantService(infra, directory);

        CourseTenantService.TenantLaunch launch = service.openCourseSpace("Math Club 42", "fractions");
        assertEquals("creator-math-club-42-assets", launch.bucket());
        assertEquals(List.of(
                "create:creator-math-club-42-assets",
                "issue:Math Club 42:onboard-Math Club 42",
                "sign:courses/fractions/lesson-01.mp4:attachment",
                "sign:subscribers/weekly-update.pdf:attachment",
                "sign:processing/fractions/transcript.vtt:inline"), infra.events);
        assertEquals("tenant-secret-once", Files.readString(launch.credentialSavedAt()));

        CourseTenantService.OffboardingReceipt receipt = service.offboard("Math Club 42", launch.credentialId());
        assertEquals(true, receipt.complete());
        assertEquals("delete:creator-math-club-42-assets", infra.events.get(5));
        assertEquals("revoke:key-42", infra.events.get(6));
        assertEquals(false, Files.exists(launch.credentialSavedAt()));
        System.out.println("PASS: tenant isolation and paired offboarding decisions");
    }

    private static void assertEquals(Object expected, Object actual) {
        if (!expected.equals(actual)) throw new AssertionError("expected=" + expected + ", actual=" + actual);
    }

    private static final class RecordingInfrastructure implements CreatorInfrastructure {
        private final List<String> events = new ArrayList<>();
        public void createBucket(String name) { events.add("create:" + name); }
        public SignedAsset presignDownload(String bucket, String key, String disposition) {
            events.add("sign:" + key + ":" + disposition);
            return new SignedAsset("https://signed.example/" + key, key);
        }
        public TenantCredential createTenantCredential(String tenantId, String requestId) {
            events.add("issue:" + tenantId + ":" + requestId);
            return new TenantCredential("key-42", "tenant-secret-once");
        }
        public void deleteBucket(String bucket) { events.add("delete:" + bucket); }
        public void revokeCredential(String credentialId) { events.add("revoke:" + credentialId); }
    }
}

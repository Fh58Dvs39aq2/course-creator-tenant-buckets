package education.creator;

public final class CourseDeliveryExample {
    private CourseDeliveryExample() {}

    public static void main(String[] args) throws Exception {
        ServiceConfig config = ServiceConfig.fromEnvironment();
        CourseTenantService service = new CourseTenantService(new InfraiClient(config), config.credentialDirectory());
        CourseTenantService.TenantLaunch launch = service.openCourseSpace("algebra-studio", "linear-equations");

        System.out.println("Tenant bucket: " + launch.bucket());
        System.out.println("Credential saved once at: " + launch.credentialSavedAt());
        for (SignedAsset asset : launch.assets()) {
            System.out.println(asset.objectKey() + " -> " + asset.url());
        }
        System.out.println("Keep credential id for offboarding: " + launch.credentialId());
    }
}

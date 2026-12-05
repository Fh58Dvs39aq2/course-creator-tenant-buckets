package education.creator;

interface CreatorInfrastructure {
    void createBucket(String name);
    SignedAsset presignDownload(String bucket, String key, String disposition);
    TenantCredential createTenantCredential(String tenantId, String requestId);
    void deleteBucket(String bucket);
    void revokeCredential(String credentialId);
}

record SignedAsset(String url, String objectKey) {}
record TenantCredential(String id, String plaintext) {}

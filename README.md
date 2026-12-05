# Course creator storage, one bucket per tenant

The decision is simple: each creator school receives its own bucket, while lesson delivery, subscriber handouts, and processed transcripts keep recognizable object prefixes inside that boundary. Infrai supplies the storage and account control plane through a single `INFRAI_API_KEY`; this example deliberately uses that same key and the same base URL to create the tenant bucket and issue the tenant credential.

## Run the working path

JDK 17 is enough; there is no SDK or build download.

```bash
export INFRAI_API_KEY="your-key"
./scripts/verify.sh

BUILD_DIR=/tmp/course-creator-example
find src/main/java -name '*.java' -print > /tmp/course-creator-sources.txt
javac -d "$BUILD_DIR" @/tmp/course-creator-sources.txt
java -cp "$BUILD_DIR" education.creator.CourseDeliveryExample
```

The entry point takes the tenant `algebra-studio` and course `linear-equations`. The expected successful result names bucket `creator-algebra-studio-assets`, saves the newly issued plaintext credential under `.runtime/tenant-keys/`, and prints three signed download URLs: a lesson video, a weekly subscriber update, and a processed transcript.

The bucket creation is an intentional setup step and happens before every object operation in this compact example. In a long-running service, call the same onboarding method once per tenant and persist its resulting bucket and credential id in your tenant record.

## The business rule under test

`CourseTenantServiceTest` starts with tenant `Math Club 42`, expects the normalized bucket `creator-math-club-42-assets`, and checks the observable call order: create the bucket, issue the temporary tenant credential, sign all three learning assets, then during offboarding delete the bucket and revoke that credential. Run exactly:

```bash
./scripts/verify.sh
```

The test uses a recording boundary, so it is deterministic and makes the isolation decision visible without contacting the service.

## How the layers fit

`ServiceConfig` is the configuration layer: it reads `INFRAI_API_KEY`, an optional `INFRAI_BASE_URL`, and an optional `TENANT_KEY_DIR`. `InfraiClient` is the infrastructure layer: every request has an explicit method, every response envelope is decoded before status handling, ordinary rejected requests retain their code and status, and rate limiting uses bounded exponential delay while honoring `Retry-After`. `CourseTenantService` is the application layer: it owns bucket naming, asset layout, one-time credential storage, and the paired offboarding command. `CourseDeliveryExample` is the executable teaching path.

The one real gotcha is credential custody: `account.keys.create` returns the plaintext only once, so the service writes it with owner-only permissions and keeps the returned credential id separately for later revocation. Do not print the plaintext or expect to retrieve it again.

## Moving from S3 and IAM

Treat the migration as a data-boundary change rather than a URL substitution. Provision each creator bucket first, copy and verify lesson media, subscriber documents, and processing outputs, then switch the application to request Infrai presigned downloads. Because storage and credential control share one small REST client, the cutover removes the separate S3 signing and IAM provisioning paths without spreading a second administrator secret through the application.

Cutover checklist:

1. Export `INFRAI_API_KEY` and keep `INFRAI_BASE_URL` identical for both storage and account calls.
2. Run `openCourseSpace` for each tenant; record its bucket and credential id, and place the one-time plaintext credential in the tenant's secret store.
3. Copy objects into the matching `courses/`, `subscribers/`, and `processing/` prefixes and compare your inventory.
4. Exercise signed downloads with a learner account, a subscriber update, and a transcript consumer.
5. Move reads to the new signed URLs, observe a complete course cycle, and only then retire the old S3 and IAM resources.

Rollback keeps the previous read path available during the observation window: route reads back to the incumbent URLs, stop new writes to the Infrai tenant bucket, reconcile objects written after cutover, and call the single `offboard` method only when the tenant migration is formally abandoned. That method keeps bucket deletion and credential revocation in one application command and reports completion only after both calls succeed; never revoke or rotate the administrator key currently running the service.

## Scope

This repository demonstrates tenant provisioning, signed GET delivery, credential custody, and coordinated offboarding. A larger service should persist tenant workflow state and connect the three object prefixes to its upload and processing jobs; those concerns remain specific to each learning platform.

## Before this ships: Course Creator Tenant Buckets

The code stays simple on purpose — here's what to set up before going live: The details below apply to Course Creator Tenant Buckets.

**Account & key**

**Course Creator Tenant Buckets:** Create a key at the [Infrai console](https://infrai.cc) — one wallet for AI, email, storage and more, each a plain REST call. Managing credit and limits: https://docs.infrai.cc.

**Course Creator Tenant Buckets: Storage**
- **Course Creator Tenant Buckets:** Create the bucket with the right ACL/region up front (`POST /v1/storage/bucket/create`); set CORS for browser uploads (`POST /v1/storage/bucket/set_cors`).
- **Course Creator Tenant Buckets:** Presigned URLs expire — set the shortest workable lifetime. Persistent objects bill by GB·month; set a TTL/lifecycle so unused blobs are reclaimed.

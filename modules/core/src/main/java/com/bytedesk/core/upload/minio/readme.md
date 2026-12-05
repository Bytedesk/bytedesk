# minio (S3-compatible object storage: MinIO / RustFS, community edition)

This package lets bytedesk store images, voice messages, videos, and files in S3-compatible object
storage instead of the application server's local disk. Set `bytedesk.storage.provider=s3` in
`upload.properties` and the unified upload endpoints (`/api/v1/upload`, etc.) switch to object storage.
Nothing changes for end users — they keep sending pictures and files as usual.

> Unlike Tencent Cloud COS in the enterprise edition, this package lives in `modules/core` and is
> available in the **community, enterprise, and platform editions** with no extra license.
> Full walkthrough: docs site → Development → Object Storage (MinIO) and RustFS Object Storage.

## Supported backends

| Backend | Notes | License |
| --- | --- | --- |
| [RustFS](https://github.com/rustfs/rustfs) | Rust implementation, fully S3 compatible, recommended for new deployments | Apache 2.0 |
| [MinIO](https://github.com/minio/minio) | Repository archived and moved to closed source/AGPL; existing deployments keep working | AGPL |

The two are **fully interchangeable** in bytedesk: same upload path, same configuration, same API —
only `endpoint` and credentials differ. Same port layout (API 9000 / Console 19001 host mapping),
so they **cannot run at the same time**.

## Enabling steps

### Step 1: start the storage service

```bash
cd deploy/docker
./start.sh all minio      # or rustfs
# components only: ./start.sh middleware minio
```

Starting the component alone does not switch the app's storage; the next two steps are still required.

### Step 2: configure the connection (pick one)

**Option A: properties file** (`starter/src/main/resources/properties/<profile>/upload.properties`)

```properties
bytedesk.storage.endpoint=http://127.0.0.1:19000
bytedesk.storage.access-key=minioadmin
bytedesk.storage.secret-key=minioadmin123
bytedesk.storage.bucket-name=bytedesk
```

**Option B: Docker environment** (`deploy/docker/.env`)

```dotenv
BYTEDESK_STORAGE_ENDPOINT=http://bytedesk-minio:9000
BYTEDESK_STORAGE_ACCESS_KEY=minioadmin
BYTEDESK_STORAGE_SECRET_KEY=minioadmin123
BYTEDESK_STORAGE_BUCKET_NAME=bytedesk
```

> In Docker use the in-network service name for `endpoint` (`bytedesk-minio:9000` / `bytedesk-rustfs:9000`);
> for a source run use the host address (`127.0.0.1:19000`). App-side keys must **exactly match** the
> server side — they are never inherited automatically.

### Step 3: switch storage

```properties
bytedesk.storage.provider=s3
```

### Step 4: restart bytedesk (properties file only)

Success is indicated by the startup log line "MinIO init complete, bucket: bytedesk, policy: public read".

## Switching via the SuperDisk admin page (no restart)

Unlike Tencent Cloud COS, **every S3 storage setting can be changed in the admin page and takes effect immediately**:

SuperDisk → System Config → Object Storage exposes 8 settings: storage provider, endpoint, access key,
secret key, bucket name, region, HTTPS, and public read. On save, `SystemConfigUploadApplier` writes them
into `BytedeskProperties` and `UploadMinioService` lazily rebuilds the client from a config signature
(endpoint/accessKey/secretKey/bucket) — **no restart needed**. Switch back to local by setting the provider to `local`.

Settings with a **non-empty value** in the admin page take precedence over the properties file; empty ones keep the file value.

> Switching never migrates existing files: new uploads go to the new backend, old files stay where they
> are and need the original service to remain online to stay accessible.

## Configuration

| Key | Description | Default |
| --- | --- | --- |
| `bytedesk.storage.provider` | **The only routing switch**: `local` disk / `s3` object storage | `local` |
| `bytedesk.storage.endpoint` | S3 API address | `http://127.0.0.1:19000` |
| `bytedesk.storage.access-key` | Access key | empty, required |
| `bytedesk.storage.secret-key` | Secret key | empty, required |
| `bytedesk.storage.bucket-name` | Bucket name, created automatically on first use | `bytedesk` |
| `bytedesk.storage.region` | Region identifier | `us-east-1` |
| `bytedesk.storage.secure` | Use HTTPS | `false` |
| `bytedesk.storage.public-read` | Set a public-read bucket policy and use direct links | `true` |
| `bytedesk.storage.presigned-expiry-days` | Presigned URL validity in days, max 7 | `7` |
| `bytedesk.storage.presigned-put-enabled` | Presigned PUT direct upload, off by default | `false` |

**Private bucket mode**: set `public-read=false` to skip the public-read policy; file URLs switch to
presigned links (valid up to 7 days), which suits backends without PutBucketPolicy support. Note that
presigned links in old messages expire once the validity window passes.

## Routing rules

- When several `UploadObjectStorage` implementations coexist (this S3 one + enterprise Tencent COS),
  `UploadRestService` picks the **first whose `isEnabled()` is true**, so `provider` alone decides the backend
- Object keys are server-generated: `{folder}/{yyyyMMddHHmmss}_{safeFileName}`; `folder` by file type
  (`images` / `audios` / `videos` / `documents` / `archives` / `others`)
- `Content-Type` is derived server-side; client-supplied values are not trusted
- Validation (extension policy, size, signature, virus scan) reuses the `UploadRestService` policies,
  so local storage and object storage behave identically
- `tryLoad` only recognizes direct links matching the `{endpoint}/{bucket}/` prefix

## Code map

| Class | Responsibility |
| --- | --- |
| `UploadObjectStorageService` (storage subpackage) | Implements the `UploadObjectStorage` SPI (`upload` / `tryLoad` / `download`); the routing target for unified uploads |
| `UploadMinioService` | S3 client wrapper: lazy rebuild by config signature; upload, download, delete, existence check, presigned URLs, auto bucket creation and public-read policy |
| `UploadMinioRestController` | `/api/v1/minio/**` proxy endpoints: `upload`, `upload/url`, `delete`, `exists`, `download-url`, `upload-url`, and per-type uploads |
| `S3StorageEnabledCondition` | Startup-time static check for `provider=s3`; only for scenarios that need a startup decision such as `UploadMinioRestController` |

## Security notes

- **Presigned PUT direct upload is off by default** (`presigned-put-enabled=false`): within the signing
  window a client can write objects while bypassing server-side validation, virus scanning, and auditing.
  Enabling it requires a private quarantine area plus post-upload server-side verification
- `/api/v1/minio/upload/url` fetches from a remote URL and goes through the core SSRF policy (public
  http/https only) with connect/read timeouts and a byte cap
- `download-url` / `objectPath`-style endpoints should be constrained by org/record permission in
  production so that merely being logged in is not enough to mint a URL for any object
- The default bucket policy is **public read** (anyone with the link can view); set `public-read=false` for confidentiality

## Official docs

- [RustFS](https://github.com/rustfs/rustfs) / [MinIO documentation](https://docs.min.io)

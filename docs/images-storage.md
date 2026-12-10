# Images in Firebase Storage (task 3)

- `ImageStorageUploader.uploadVerified`: validates (<1.5 MiB, real WebP/JPEG/PNG), uploads to `herb_images|blend_images/<sha256>.<ext>`, reads metadata back and checks size + MD5 + content type, then returns the download URL. Only then is a URL used.
- `InlineImageMigrationRunner` (Admin tools -> migrate images): per record decode -> verified upload (3 attempts, backoff) -> compare-and-set of `image_url` in a Firestore transaction. Idempotent (only `data:image` values), resumable (state is the documents), never deletes, reports per-record failures with stage.
- New images chosen in the admin edit screens use the same uploader; if Storage fails the error is logged and the legacy inline data URL is used so saving still works.
- `storage.rules`: public read, admin-only write, 1.5 MiB cap, image types only, two folders, rest closed. Deploy: `firebase deploy --only storage,firestore:rules`.
- `DataUriFetcher` stays for legacy records not yet migrated.

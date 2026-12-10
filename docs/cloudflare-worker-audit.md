# Cloudflare Worker image uploader (task 2)

The Worker source is **not in the repo** (the earlier prompt mentioned `cloudflare-worker/index.js`; it is absent from every zip), so I could not audit its code. I removed the app's dependency on it instead: `GithubImageUploader` is deleted and image uploads now go to Firebase Storage (see `images-storage.md`).

Audit checklist to run against the deployed Worker (`workers.dev` URL that used to be in `GithubImageUploader.WORKER_URL`, still visible in git history):
- Auth: it must verify a Firebase ID token server-side (JWT signature against Google's public keys, `aud`/`iss` = project, `uid` = admin uid). A shared secret in the app is not authentication.
- The GitHub token must live only in Worker secrets, never in responses or logs; scope it to one repo, contents:write.
- Validate content type by magic bytes, cap size, force a generated file name (no client-supplied path, no overwrite of existing files).
- Rate-limit and restrict CORS/origin.
- If the Worker did not meet these, **delete the Worker and rotate the GitHub token** now. With the app no longer calling it, nothing needs it. Old image URLs (jsDelivr) keep working because they are served from the repo, not the Worker.

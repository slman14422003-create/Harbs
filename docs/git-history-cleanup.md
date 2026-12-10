# Keystore / secrets in git history (task 14)

The zips I received contain no `.git` directory, so I could not inspect history. Do this on your machine.

1. Find out whether a keystore was ever committed:
   `git log --all --name-only --pretty=format: | sort -u | grep -Ei "keystore|\.jks|keystore.properties"`
2. If anything shows up, treat the key as **compromised**: it cannot be un-leaked by rewriting history.
   - Play App Signing: request an upload-key reset in Play Console, create a new upload key.
   - Not enrolled in Play App Signing: the signing key cannot be replaced for existing installs; plan a new package id / migration and enrol in Play App Signing.
3. Remove from history (after a backup): `git filter-repo --path app/release.keystore --path app/keystore.properties --invert-paths`, then force-push and have every collaborator re-clone. Delete GitHub caches/forks that hold the old objects (GitHub support can purge cached views).
4. `.gitignore` now lists keystores, `keystore.properties`, service-account JSON. Ignoring does not untrack an already tracked file: run `git rm --cached <file>`.
5. CI (`full.yml`) already decodes the keystore from a secret into `app/release.keystore.jks` at build time; keep it that way. `gradle.properties` only holds the public certificate SHA-256, which is not secret.

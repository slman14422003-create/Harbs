# Deployment order
1. `firebase deploy --only firestore:rules,storage` (new rules: seasons, herb_stats, Storage).
2. Run `scripts/migrate_semo_learned.mjs` dry-run, then `--apply`.
3. Ship the app. Open Admin tools -> migrate images (admin only); then every client does one full catalog sync and uses deltas afterwards.
4. Run emulator tests: `cd tests/rules && npm i && npm run test:emulator`.
5. Enable App Check enforcement per `app-check.md`.

# Firebase App Check (task 13)

Code state (verified in the repo):
- `src/debug/.../FirebaseSecurityProvider.kt` installs `DebugAppCheckProviderFactory`; `debugImplementation("firebase-appcheck-debug")`.
- `src/release/.../FirebaseSecurityProvider.kt` installs `PlayIntegrityAppCheckProviderFactory`; `releaseImplementation("firebase-appcheck-playintegrity")`.
- `FirebaseSecurity.install()` is called before any Firebase data access. Storage and Firestore both honour the same App Check token.

What only you can do in the Firebase console (not possible from code):
1. App Check -> register the Android app with **Play Integrity** (needs the app linked to a Play Console project and the release SHA-256 added).
2. App Check -> Apps -> debug build: *Manage debug tokens*, add the token printed in Logcat by the debug build (tag `DebugAppCheckProvider`).
3. Watch **Metrics** for Firestore, Storage and Auth for several days. Only when "verified requests" is ~100% of traffic, press **Enforce** per product (Storage first, then Firestore).
4. Do not enforce before the release build is on users' phones: old builds without App Check would be rejected.

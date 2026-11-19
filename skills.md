# skills

## composable-invocation-in-lambda
- Error: "@Composable invocations can only happen from the context of a @Composable function"
- Cause: tr() is @Composable; calling it inside onClick, action, or completion callbacks is not allowed.
- Fix: read the string into a val in the composable body, then use the val inside the lambda.
- Applied in: app/src/full/.../ui/screens/tools/AdminToolsScreen.kt, function SemoRadicalWipeCard.
- Check: brace-scan every onClick / onValueChange / callback lambda for tr( calls before pushing.

## build-notes
- Flavor full: gradle :app:assembleFullRelease
- Workflow release-full uses MANUAL_VNAME and VCODE; bump both per release.

## semo-screen-visuals
- New file ui/screens/semo/SemoVisuals.kt: SemoBackdrop, SemoOrb, ShimmerText, WaveDots, bubbleEntrance, rememberRevealedLength, RevealIn, AppearOnce, SemoInputBar.
- Rule: never name a composable parameter "size" when it is used inside a Canvas lambda (shadows DrawScope.size). Use "diameter".
- Read animated State inside draw or graphicsLayer lambdas to avoid per-frame recomposition.
- Continuous animations are disabled when rememberSmoothMotionAllowed() is false.
- ChatMessage.streamed prevents the typewriter reveal after live streaming.

## perf-threading
- LocalAiSettingsSection: availableSpecs() and isInstalled() (file IO) moved into produceState on Dispatchers.IO.
- LocalLlmManager: refresh() calls from init, setEnabled, selectModel, setToken now run in the manager scope (IO), not on the caller thread.
- MainActivity: refresh-rate request and system-bar colors moved from per-recomposition SideEffect to LaunchedEffect keyed on the mode / dark flag.
- HerbalApp image loader uses LocalLlmGate.isWeakDevice for smaller caches and RGB_565.
- Rule: never read files or query ActivityManager inside a composable body without remember or produceState.

## public-apk-size
- app/build.gradle.kts: removed noCompress for db (lexicon 19 MB -> about 6.5 MB inside the APK; DictionaryLexicon uses assets.open so compressed assets work, never use openFd on it).
- androidResources.localeFilters = ar, en (AppLanguage has only these two).
- public flavor ndk abiFilters = arm64-v8a, armeabi-v7a (x86 removed; do not drop armeabi-v7a, weak 32-bit phones are the target audience).
- packaging.jniLibs.useLegacyPackaging = true compresses native libs in the APK (smaller download, slightly larger installed size).
- proguard-rules.pro strips Log.v and Log.d in release; gradle.properties enables parallel and build cache.
- Not done on purpose: per-ABI APK splits (the in-app updater expects one universal APK); AAB from the workflow already splits per ABI/density/language on Play.

## opt-in-glass-top-bar
- Error: "This material API is experimental..." (OPT_IN_USAGE_ERROR) at the GlassTopBar call in LocalAiModelsScreen.kt.
- Cause: GlassTopBar wraps an experimental Material3 API; every screen that calls it needs @OptIn(ExperimentalMaterial3Api::class).
- Fix: annotate the screen composable (done). Check: any new screen using GlassTopBar must copy the annotation from HelpScreen.

## offline-only-semo
- Removed: downloadable local models (data/ai/local/*, LocalLlmDownloadService, LocalAiModelsScreen, LocalAiSettingsSection, litertlm dependency), Semo Online (OnlineAssistant, WebGather, Gemini prefs, AiOnlineDevTools card, baked Gemini key in build.gradle.kts, app/ai.properties).
- Kept: SemoPipeline now only runs the bundled encyclopedia path (HerbAssistant, PopulationSafety, HybridSearch, NameSuggester, SemoReplyPolicy). No network, no model.
- isWeakDevice(context) now lives in ui/theme/DeviceCapability.kt (low-RAM flag or total RAM below 2600 MB). Used by recommendedPerformanceMode and the image loader in HerbalApp.
- SemoPipeline.Request has no ecoMode, priorTurns; Hooks only has onUnanswered.
- Old web-learned herbs (SemoWebHerbRepository, WebHerb) are still stored and reviewable; nothing writes new ones.
- Check after build: no references to data.ai.local, OnlineAssistant, WebGather, aiOnline*.

## admin-panel
- AdminListScreen (full flavor) has summary cards, herbs/categories tabs, search, category filter chips, per-row category label, add/rename/delete category dialogs. Public flavor keeps a stub with the same signature.
- HerbalNavGraph passes categories and the three category callbacks with named arguments. Do not use a trailing lambda for onTools.

## keyboard-covers-text
- Cause: long multi-line fields grew taller than the area above the keyboard, so the caret ended up under it.
- Fix: AdminTextField (ui/screens/admin/AdminFields.kt) caps height with maxLines (8), and brings the field bottom into view on every change while the caret is at the end.
- Containers use .padding(padding).consumeWindowInsets(padding).imePadding(). Applied in AdminEditHerbScreen, AdminEditBlendScreen, AdminToolsScreen list, category dialog.
- Use AdminTextField for any new long text field in admin screens.


## build-fix-unresolved-refs
- Error 1: AdminListScreen.kt (full) line 135 "Unresolved reference 'h'": the second .filter used h.name but only the first filter declares h. Fix: use it.name.
- Error 2: SemoAssistantScreen.kt line 77 "Unresolved reference 'hasActiveInternetConnection'": stale import left from the removed OnlineAssistant. Fix: import deleted, it was never called.
- Check: after removing a feature (see offline-only-semo), grep for leftover imports of its symbols; in chained sequence filters, each lambda needs its own parameter name or it.

## ci-gradle-missing-jars
- Error: "Could not find <artifact>.jar" for many unrelated artifacts (kotlin-gradle-plugin-annotations, commons-codec, guava failureaccess, jna ...) with "Searched in: repo.maven.apache.org", BUILD FAILED in about 6s during plugin resolution.
- Cause: workflows ran "rm -rf ~/.gradle/caches/modules-2/files-2.1/*" in an if: always() step, while actions/cache@v5 saved ~/.gradle/caches in its post step. The cache kept resolution metadata (modules-2/metadata-*) but had no jars, so the next run trusted the metadata and never re-downloaded.
- Fix: removed the Cleanup Gradle cache step and the manual actions/cache@v5 step from full.yml and release.yml. gradle/actions/setup-gradle@v6 already caches Gradle User Home correctly.
- Rule: never delete anything under ~/.gradle/caches/modules-2 in CI and never cache ~/.gradle/caches with actions/cache alongside setup-gradle.
- One-time: delete the old caches in GitHub repo > Actions > Caches (keys starting with "gradle-Linux-") before re-running, otherwise the poisoned restore-key entry can still be restored by older runs.

## catalog-fetch-404
- Symptom: Settings fetch check (FetchDiagnostics.checkGithub) shows HTTP 404 on every raw.githubusercontent.com and jsDelivr URL for harbs-backup.json.
- Cause 1: CatalogCdn.REPO was "Harbs-" (trailing dash typo); that repo does not exist (jsDelivr: Failed to fetch ...@main from GitHub), and the summary line always reported that wrong path. Fixed to "Harbs", duplicate source entry removed.
- Cause 2 (data, not code): jsDelivr reports "Couldn't find the requested file" for Harbs and harbs-images, which means the repos exist but harbs-backup.json was never committed. The project zip contains no such file; it is produced by the admin tool (AdminToolsScreen backup button, shareFile harbs-backup.json).
- Fix steps: export harbs-backup.json from the full flavor admin tools, commit it to the repo root on branch main (exact lowercase name, data/ subfolder also works), then run the fetch check again. raw URLs are case sensitive and have CDN cache of a few minutes; jsDelivr branch cache can take up to 12 hours (purge via purge.jsdelivr.net).
- Order of sources in CatalogCdn.urls: first match with HTTP 200 and parseable JSON wins; a catalog with zero herbs is rejected.

## manual-catalog-import
- Removed: GitHub herb-data fetch (CatalogCdn.kt deleted, GitHub block in AppViewModel.syncCatalogFromServer, checkGithub/checkBoth and their two buttons in AdminToolsScreen). Firebase sync and all image upload/download code untouched.
- Added: data/remote/CatalogFile.kt (parse, inspect, read from Uri), ui/components/ManualCatalogImport.kt (pick JSON, test result dialog, load), AppViewModel.importCatalogFromJson (parses, saves with saveCatalogCache, updates state).
- Shown when the first Firebase fetch fails: splash first-run failure state and HomeScreen ErrorView. Later Firebase syncs overwrite the imported data normally.
- Check: no references to CatalogCdn remain; the JSON file is the harbs-backup.json produced by the admin backup button.

## firebase-storage-panel-and-smoothness
- Added StorageUsage (data/remote) and StorageUsageCard (full AdminToolsScreen): measures real Firestore document sizes per collection from the server using Firestore's documented size formula, flags inline data:image bytes, extrapolates from a 150-doc sample when a collection has over 500 docs (marked with an approx sign), shows % of the 1 GiB free quota plus local Firestore cache and image cache sizes. Reads count toward Firestore quota, so it only runs on tap.
- Smoothness: AppMotion durations shortened (Quick 200, Standard 320, Slow 440), Coil crossfade 150ms, SearchScreen sectionItems filters merged into one partition pass. R8, baseline profile, list keys and eco mode were already in place.
- Not measurable from the client: Firebase Storage bucket (not used), billing usage; Firestore size is an estimate by the documented formula.

## baseline-profile-ci
- Added module :baselineprofile (com.android.test, androidx.baselineprofile 1.5.0 stable, benchmark-macro-junit4 1.5.0) with BaselineProfileGenerator (launch, accept welcome, scroll, tap bottom bar slots); AGP 9.4.0 needs 1.5.0 (1.4.x required newDsl=false).
- app/build.gradle.kts applies androidx.baselineprofile, baselineProfile(project(":baselineprofile")), mergeIntoMain + saveInSrc so one profile in app/src/main/generated/baselineProfiles serves full and public; the hand-written src/main/baseline-prof.txt stays and is merged.
- Workflow .github/workflows/baseline-profile.yml: manual only, API 34 x86_64 emulator, task :app:generateBaselineProfile, uploads artifact and commits the profile. Independent of full.yml and release.yml.
- Limit: the release build uses Play Integrity App Check, which may fail on a plain emulator, so data may not load and the profile then covers startup, welcome and home only. Not compile-tested here (no SDK).
- Check if CI fails: task name for the flavor, Gradle 9.7.1 via setup-gradle, sdkmanager path on the runner, flavor dimension names matching the app (edition: full/public).
- Fix (first CI run): with mergeIntoMain = true the plugin creates only :app:generateBaselineProfile (no per-variant task), so generatePublicReleaseBaselineProfile was "not found". The workflow now runs generateBaselineProfile, which covers both flavors and takes longer.
- Second CI run: build, packaging and emulator boot all passed; the failure is inside :baselineprofile:connectedFullNonMinifiedReleaseAndroidTest (the generator test on the full flavor, reason not in the CI log). Workflow now saves logcat.txt and the androidTest reports as the diagnostics artifact (always). Next step: read that artifact for the real exception before changing the generator.

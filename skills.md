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

## local-ai-background-download
- Files: data/ai/local/LocalLlmDownloadService.kt (foreground service, dataSync), LocalLlmManager.kt (status: partialBytes, speedBytesPerSec; recommendedSpec; startDownload starts service).
- Flow: manager keeps the download job in its own scope; the service only shows the notification and watches LocalLlmManager.status, then stops itself when phase leaves DOWNLOADING.
- Pause = cancelDownload (keeps .part, resume uses HTTP Range). Delete removes .part and model.
- Manifest: service entry with foregroundServiceType dataSync (permissions already declared).
- Notification permission is requested in LocalAiSettingsSection before download starts (Android 13+).

## settings-local-ai-ui
- LocalAiSettingsSection: non-admin sees no model names; model auto-picked by RAM via recommendedSpec.
- Hero states: BLOCKED, IDLE, PARTIAL, DOWNLOADING, READY (AnimatedContent). Steps timeline and FAQ are state-driven.
- Developer options (model chips, token, eval) only when BuildConfig.HAS_ADMIN and isAdmin.

## semo-screen-visuals
- New file ui/screens/semo/SemoVisuals.kt: SemoBackdrop, SemoOrb, ShimmerText, WaveDots, bubbleEntrance, rememberRevealedLength, RevealIn, AppearOnce, SemoInputBar.
- Rule: never name a composable parameter "size" when it is used inside a Canvas lambda (shadows DrawScope.size). Use "diameter".
- Read animated State inside draw or graphicsLayer lambdas to avoid per-frame recomposition.
- Continuous animations are disabled when rememberSmoothMotionAllowed() is false.
- ChatMessage.streamed prevents the typewriter reveal after live streaming.

## qwen-template-error
- Error: "Failed to apply template: tried to use + operator on unsupported types string and sequence".
- Cause: Contents.of(systemPrompt) is sent as a list of parts, but the Qwen chat template concatenates the system content as a plain string.
- Fix: LocalLlmEngine folds the system prompt into the user message for qwen models, and auto-retries folded if any template error appears before output.
- The settings screen shows raw diagnostics only to admin; regular users get a friendly message. The diagnostic is cleared after a successful generation.

## diagnostics-visibility
- LocalLlmEngine now tags generate errors with the mode used: [system], [folded] or [system+folded] with both messages.
- Settings shows a collapsible technical details box with a copy button for any user, since the diagnostic is the only way to see native engine errors on a device.

## local-ai-device-gate
- File: data/ai/local/LocalLlmGate.kt. isWeakDevice() = isLowRamDevice or reported totalMem < 2600 MB (a 3 GB phone reports about 2.7-2.9 GB). isAvailable(context, ecoMode) = not eco, not weak, arm64.
- Downloadable local Semo is hidden when isAvailable is false: Settings entry row not shown, LocalAiModelsScreen pops back, SemoPipeline never uses it (LocalLlmManager.isUsable checks the gate first).
- Eco mode link: MainActivity LaunchedEffect(performanceMode) calls LocalLlmManager.onFeatureUnavailable() which cancels download and releases the engine; the saved enabled flag is cleared only on weak devices.
- DeviceCapability.recommendedPerformanceMode uses the same gate, so weak devices start in ECO automatically.
- Gemma 3 270M minTotalRamMb now follows LocalLlmGate.MIN_RAM_MB so 3 GB phones are not blocked.

## local-ai-models-screen
- Route Screen.LocalAiModels ("settings/local_ai"), file ui/screens/settings/LocalAiModelsScreen.kt wraps LocalAiSettingsSection in its own Scaffold + LazyColumn.
- SettingsScreen only shows a single ActionRow (onLocalAiClick); herbsForEval param was removed from SettingsScreen and is passed to the new screen from HerbalNavGraph.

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

## local-llm-own-thread
- The earlier "memory budget" change (point limits, answer cap, KV cap, shorter prompts) was removed on purpose: it shortened answers. Never cap or shorten local answers again unless asked.
- LocalLlmThread (data/ai/local/LocalLlmThread.kt): 2 daemon threads at nice 9 (below default, above background cgroup at 10). Engine load (LocalLlmManager.loadIfNeeded), the engine flow (flowOn) and the whole LocalRephraser.generate body run on it, so native workers created at load inherit the low priority.
- LocalRephraser.generate: partial text goes from the LLM thread to the caller through a CONFLATED channel (UI always gets only the latest text, no queue); partials are also built at most every 120 ms; generation is serialized by a Mutex.
- Final text returned to the pipeline is the full, untouched model output.

## semo-chat-polish
- SemoBackdrop (ui/screens/semo/SemoVisuals.kt): brushes are cached with drawWithCache and motion is a translate; the phase ticks from a LaunchedEffect delay loop (25 fps idle, 15 fps while thinking, stopped when the window loses focus) and is read only in the draw block, so no recomposition. Rising dots reduced from 14 to 9. Do not go back to rememberInfiniteTransition for the backdrop.
- rememberRevealedLength: 32 ms steps of target/40 characters (was 16 ms, target/80) so long answers are laid out about 4x less during the typing reveal.
- LocalRephraser.SYSTEM_PROMPT now asks for a lead sentence, one bullet per herb with every relevant point in full sentences, warnings in their own sentence, no padding. KNOWLEDGE prompt no longer forces three lines.
- LocalRephraser.polish(): strips markdown marks, normalizes bullets to the bullet sign, removes repeated lines, tidies blank lines. formatFallback now prints herb name then one dash line per field.
- RephraseValidator.validateLocal: limit raised to max(1200, 1.9 x input); new "too_thin" rejection (output under min(30% of input, 320 chars) when input is 240+ chars) so a one-line generic reply falls back to the full encyclopedia text. validateGeneral limit 1100.

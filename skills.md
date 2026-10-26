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

## local-llm-memory-budget
- LocalLlmGate.budget(context) picks LOW (<4500 MB), MID (<7000 MB) or HIGH by reported RAM: maxTokens (KV cache) 2048/3072/4096, grounding points 6/8/10, chars per point 240/300/320, answer cap 900/1300/1800 chars, idle unload 30/45/60 s.
- LiteRtLmEngine.load(path, preferGpu, maxTokens): EngineConfig(maxNumTokens = N) is tried first; if the model rejects it the engine is rebuilt with the model default (0 = default).
- LocalRephraser: one generation at a time (Mutex), partial text pushed to the UI at most every 150 ms (was every token, rebuilding the whole string each time), generation is cancelled once the answer cap is passed and the text is cut at the last line/sentence end. The cap is skipped for stripThinking (Qwen) models because hidden thinking text counts toward length.
- LocalLlmManager.endUse(): unloads immediately when the system reports lowMemory, otherwise after budget().idleUnloadMs.
- If answers look too short on a LOW device, raise LOW.maxAnswerChars first, then LOW.maxTokens (keep points x chars + answer under maxTokens).

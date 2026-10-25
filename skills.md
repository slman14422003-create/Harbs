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

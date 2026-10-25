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

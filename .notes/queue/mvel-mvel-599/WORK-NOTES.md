# mvel/mvel#599 — LambdaCatalog key collision

## Session 23 (2026-12-08)

**Status:** Done. Fix committed, test re-enabled, all 2671 tests pass.

**Root cause:** `DrlNameExpr.toString()` returns empty string because JavaParser's
default printer dispatches through `visitExtensionNode()` which doesn't handle
MVEL extension nodes. `LambdaUtils` used `toString()` for key serialization.

**Fix:** Two changes:
- `LambdaUtils`: `PrintUtil.printNode()` instead of `toString()`
- `VariableNameNormalizerVisitor`: added `visit(DrlNameExpr)` override

**Branch:** `issue-599-lambda-cache-key-collision` (stacked under #594)

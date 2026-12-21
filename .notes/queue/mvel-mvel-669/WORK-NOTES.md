# Work Notes — mvel/mvel#669: Runtime schema version validation

## 2026-12-21 — Complete

**Status:** Done. All implementation complete, tests passing, diary written.

### What was built
- `ShadowSchema.fingerprint()` — canonical string of property names and dimension tags
- `ShadowSchema.validateFingerprints(Map, ShadowRegistry)` — one-time check at evaluator instantiation
- `SchemaVersionMismatchException` — unchecked, with diagnostic showing expected vs live fingerprint
- `TranspilerContext.recordShadowFingerprint()` — collects fingerprints during transpilation
- `MVELTranspiler.emitShadowFingerprintValidation()` — bakes fingerprint map and validation call in generated evaluator constructors

### Key decisions
- One-time fingerprint check, not per-access — the pipeline already handles POJO changes
- Canonical string, not hash — collision would cause silent wrong data, the exact failure mode being prevented
- Uses `Class.getName()` not `getCanonicalName()` — inner classes need `$` separator for `Class.forName()`

### Tests
- 7 unit tests in `ShadowSchemaTest` (fingerprint format, stability, validation match/mismatch/class-not-found/registry)
- 3 TCK tests in `ShadowCompanionTest` (happy path, mismatch detection, dimension change)
- 1161 tests in mvel3-imperfect module all passing

### What's next
Nothing queued after this item.

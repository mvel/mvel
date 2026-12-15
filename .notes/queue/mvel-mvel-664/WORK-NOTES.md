# Work Notes: #664 shadow-schema-caching

## 2026-12-15 — Session 1 (complete)

Both #665 and #664 were completed this session as part of the #658 review findings cleanup.

### #665 shadow-classloader-bug (done)
- Changed `resolveClassByName` in `MVELToJavaRewriter` from `static` to instance method
- Uses `Class.forName(name, false, context.getEvaluatorInfo().classLoader())` instead of system classloader
- Both `Class.forName` calls in the inner-class retry loop also updated

### #664 shadow-schema-caching (done)
- Added `static ConcurrentHashMap<Class<?>, ShadowSchema> CACHE` in `ShadowSchema`
- `fromClass()` delegates to `computeIfAbsent` with extracted `buildFromClass` method
- Covers both transpiler (`MVELToJavaRewriter.tryShadowAccess`) and interpreter (`Mvel3InterpreterVisitor.tryShadowAccessInterpreted`) call sites
- Test `fromClass_returnsCachedInstance` verifies identity caching

### Full suite
3791 tests, 0 failures.

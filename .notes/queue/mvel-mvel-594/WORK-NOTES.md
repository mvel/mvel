# mvel/mvel#594 — External classloader wiring

## Session 23 (2026-12-08)

**Status:** Done. Fix committed, test re-enabled, all 2671 tests pass.

**Root cause 1:** `MemoryFileManager.findClassesInExternalJars()` relies on
`ClassLoader.getResources(packageName)` which needs jar directory entries. The
test jar has none.

**Root cause 2:** `MVELToJavaRewriter.getMethod()` doesn't check for inner types
before trying getter rewriting, so `EventRequest.Status` becomes
`EventRequest.getStatus()`.

**Fix:** Three changes:
- `JavaCompiler`: add URLClassLoader URLs to javac's standard classpath
- `MVELToJavaRewriter`: `hasInternalType()` check before getter rewriting
- Review fix: broaden catch to `URISyntaxException | IllegalArgumentException`

**Branch:** `issue-594-external-classloader-wiring` (stacked on #599)

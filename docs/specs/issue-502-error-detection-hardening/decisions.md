# Decisions — Issue #502: Error Detection Hardening

## D1: Scope

**Choice:** Full scope — error detection, bug fixes (post-increment/decrement), lambda persistence corruption fix, and thorough cross-path consistency exploration.
**Alternatives:**
- Error detection only — faster but leaves bugs and corruption unfixed
- Error detection + bugs — skips lambda fix
**Rationale:** All five streams address production quality gaps that affect users. The lambda corruption in particular causes cascading test failures and obscures real problems.
**Trade-offs:** Larger scope means longer implementation time. The cross-path consistency exploration could surface additional work.
**Sources:** mvel/mvel#502, HANDOFF.md
**Exploration:** quick
**Status:** captured

## D2: Error strategy — detection, not fallback

**Choice:** Early detection of invalid MVEL at the shared parser layer, with parity between compiled and interpreted paths. No auto-fallback from compiled to interpreted.
**Alternatives:**
- Auto-fallback to interpreted — hides information, masks compiled-path bugs
- Detection + configurable fallback — more API surface for no clear benefit
**Rationale:** If the interpreted path handles something correctly and compiled doesn't, that's a compiled-path bug to fix, not an unsupported construct to skip. Both paths should produce the same errors for the same invalid input. When cross-path testing finds something one path accepts and the other rejects, the judgment is: should this be valid MVEL? If yes, fix the rejecting path. If no, fix the accepting path. If making it work is an improvement for users, do it.
**Trade-offs:** Some compiled-path feature gaps may need fixing in this issue if they're straightforward and user-valuable, expanding scope.
**Sources:** User clarification during brainstorming
**Exploration:** quick
**Status:** captured

## D3: Detection site — ANTLR visitor

**Choice:** Add validation in `Mvel3ToJavaParserVisitor` during ANTLR→JavaParser AST conversion.
**Alternatives:**
- Separate `MvelValidator` pass — cleaner separation but extra traversal and needs same semantic context
- JavaParser-level validator — richer AST but loses MVEL-specific position context
**Rationale:** The visitor is the shared layer both paths go through. It already walks every ANTLR node. ANTLR parse tree has original expression positions for error messages. No extra pass needed.
**Trade-offs:** Mixes validation with AST conversion. Validation logic must be careful not to interfere with the conversion.
**Sources:** `src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java`
**Exploration:** quick
**Status:** captured

## D4: Unified exception hierarchy

**Choice:** Hierarchy under common base: `MVELException` (base) → `MVELParseException` (parser), `MVELTranspilerException` (transpiler/rewriter), `MVELCompilationException` (javac). Each carries original MVEL expression and position.
**Alternatives:**
- Single `MVELCompilationException` — simpler but loses ability to distinguish failure stage
- Keep existing + wrapper — minimal change but inconsistent types leak
**Rationale:** Different stages fail for different reasons. Callers may want to catch parser errors differently from javac errors. The existing `MVELTranspilerException` is unused but provides the right idea — now extended into a proper hierarchy.
**Trade-offs:** Existing code that catches `RuntimeException`, `KieMemoryCompilerException`, etc. must be updated. Breaking change for alpha.
**Sources:** Exploration agent findings on exception inventory
**Exploration:** quick
**Depends on:** D3 (detection produces exceptions that need a home in the hierarchy)
**Status:** captured

## D5: Error mapping — javac errors back to MVEL

**Choice:** When javac compilation fails, map generated-code line/column back to the original MVEL expression position.
**Alternatives:**
- No mapping — just early detection eliminates most cases (but not all)
**Rationale:** Early detection catches known patterns, but novel failures will still reach javac. Users should never see references to generated Java source code positions.
**Trade-offs:** Requires maintaining source position mapping through the transpilation pipeline. Complexity.
**Sources:** `KieMemoryCompiler.compileNoLoad()`, `CompilationProblem` toString
**Exploration:** quick
**Depends on:** D4 (mapped errors become MVELCompilationException)
**Status:** captured

## D6: Lambda persistence corruption — delete and rebuild

**Choice:** When `LambdaCatalog.applySnapshot()` encounters a corrupt entry, log a warning, delete the registry file, and start fresh.
**Alternatives:**
- Skip corrupt entries — partial cache preservation but potentially inconsistent state
- Prevent corruption on write path — addresses root cause but doesn't help existing corrupt files
**Rationale:** The registry is a cache — expressions are recompiled on next use. Deleting is safe and simple. Users currently must manually delete the file.
**Trade-offs:** First run after corruption is slower (recompiles everything). But this is the same as the current manual workaround, just automated.
**Sources:** `LambdaCatalog.applySnapshot()`, `LambdaRegistryStore.load()`, HANDOFF.md "Lambda persistence corruption" section
**Exploration:** quick
**Status:** captured

## D7: Cross-path consistency — thorough exploration with fix-forward

**Choice:** Systematically test both paths across division by zero, overflow, type coercion edge cases, Unicode identifiers, recursive expressions, and other speculative areas. When an inconsistency is found and the judgment is "this should work" or "making it work improves things for users," fix it.
**Alternatives:**
- Targeted — only test categories known from #499
- Minimal — only test consistency for changes in this issue
**Rationale:** Alpha is the right time for thorough testing. Inconsistencies found now prevent user-facing surprises later.
**Trade-offs:** Could surface a large number of inconsistencies and expand scope significantly. Mitigation: file separate issues for anything that's a large fix.
**Sources:** mvel/mvel#502 "Speculative areas to explore" section
**Exploration:** quick
**Status:** captured

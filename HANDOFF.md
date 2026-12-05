# HANDOFF — mvel

## Last Session

#515 — Remove MVEL/DRL from ALL_NODE_CLASSES. Branch: `issue-515-remove-mvel-drl-all-node-classes` (mvel) + `spike/511-extension-mode` (javaparser-mvel).

**What was done:**

1. **Removed all 30 MVEL/DRL nodes from `ALL_NODE_CLASSES`** in MetaModelGenerator. Added InfixOperatorExpr and CompactWithExpression to `MVEL_NODE_CLASSES`.

2. **Generated extension metamodels** — `MvelMetaModel.java` and `DrlMetaModel.java` as standalone static-registry classes in `com.github.javaparser.metamodel`. JavaParserMetaModel now has zero MVEL references.

3. **Generated type casting utilities** — `MvelExpressions.java` and `DrlExpressions.java` in `org.mvel3.parser.ast.visitor`. Created `ExtensionTypeCastingGenerator` to produce these.

4. **Cleaned base visitor files** — 4,539 lines removed. CloneVisitor, EqualsVisitor, HashCodeVisitor, ModifierVisitor, all adapters — zero MVEL methods. Expression.java, Statement.java, BodyDeclaration.java — zero MVEL type casting methods. GenericVisitor/VoidVisitor retain only default methods (minimal diff).

5. **Added pluggable visitor factories** — `CloneVisitor.create()`, `EqualsVisitor.setFactory()`, `HashCodeVisitor.setFactory()`. MVEL3 registers MvelCloneVisitor, MvelEqualsVisitor, MvelHashCodeVisitor in MVELCompiler static init. CloneGenerator template updated.

6. **Consumer migration** — TypeResolveTest migrated to MvelExpressions static calls. VariableNameNormalizerVisitor extends MvelModifierVisitor.

7. **Stripped stale generated code** from MVEL node classes — getMetaModel(), notifyPropertyChange, type casting overrides all removed (were referencing fields/enums that no longer exist).

8. **Filed follow-up issues:** #517 (InfixOperatorExpr), #518 (SymbolResolver layering), #519 (extension getMetaModel generator).

**Test state:** 2298 tests → 4 errors + 0 failures. All 4 errors are "Unknown operator" from InfixOperatorExpr operator pipeline (#517).

**This session fixed:**

9. **Fixed InfixOperatorExpr printing** — `MVELTranspiler.transpileContent()` called `unit.toString()` before the rewriter, hitting `DefaultPrettyPrinterVisitor` which throws on `InfixOperatorExpr`. Switched to `PrintUtil.printNode(unit)` which uses `MVELPrintVisitor`. Also guarded `MVELPrintVisitor.visit(ArrayAccessExpr)` with try-catch around `calculateResolvedType()` for pre-resolver usage. Fixed 8 errors + 1 failure.

10. **Fixed SymbolResolver MVEL node crashes (#518)** — `GenericVisitorWithDefaults` and `VoidVisitorWithDefaults` overrode all standard Java node visit methods to call `defaultAction()` but did NOT override the 29 MVEL/DRL extension node defaults (which threw). Added 29 overrides to each adapter in javaparser-mvel fork (commit `61cc24d23` on `spike/511-extension-mode`). Fixed 2 errors (`testNegativeArraySizeBug`, `testCompiledLiteralsMatchVariables`).

**Remaining work on this branch:**

1. **Cast-vs-infix grammar ambiguity (#520)** — 4 tests fail because `(TypeName) var["key"]` is misparsed as an InfixOperatorExpr. The ANTLR4 `primary` rule matches `(TypeName)` as a parenthesized expression before the cast rule fires, then the InfixOperatorExpression rule matches `(TypeName) var ["key"]`. Moving cast before primary causes 14 regressions. Needs semantic predicate or post-parse AST rewrite.

2. **Extension node generators (#519)** — PropertyGenerator, GetMetaModelGenerator, RemoveMethodGenerator, etc. don't process MVEL nodes. The generated methods were stripped. Need extension equivalents. Also: GenericVisitorAdapter and VoidVisitorAdapter need generated child-traversal overrides for MVEL nodes (currently still throw, but no test hits them yet).

3. **InfixOperatorExpr `@AllFieldsConstructor` was added** but it needs full generator treatment — the setters are still simple (no notifyPropertyChange), no getMetaModel().

## Things to Watch Out For

**javaparser-mvel fork branch:** `spike/511-extension-mode`. The fork is at `/Users/mdproctor/dev/javaparser-mvel`. Must be rebuilt and installed (`mvn clean install -DskipTests`) before MVEL3 can compile.

**Bootstrap order matters.** Run `run_core_metamodel_generator.sh` BEFORE wiring CoreGenerator to MvelMetaModel/DrlMetaModel imports. The initial build in the script will fail if CoreGenerator references classes that don't exist yet.

**Stale generated files.** If you regenerate, delete `MvelMetaModel.java`/`DrlMetaModel.java` first — stale files from previous runs can have bad imports that prevent the initial build.

**CloneVisitor.create() on MVEL nodes.** All MVEL node `clone()` methods were updated to use `CloneVisitor.create()`. If you re-run generators, the base nodes will have `CloneVisitor.create()` (from CloneGenerator) but MVEL nodes won't be touched (they're not in the base metamodel). Check that MVEL node clone() methods still use `create()`.

**MVELCompiler static init is the factory registration point.** Tests that don't go through MVELCompiler (direct transpiler use) may hit UnsupportedOperationException on clone/equals. The init must run before any JavaParser operation on MVEL trees.

**Spotless formatter broken on JDK 26.** `run_core_generators.sh` ends with `mvn spotless:apply` which fails with `NoSuchMethodError` on JDK 26. The generators run successfully before this step — ignore the spotless failure.

## Key Files

Design:
- `docs/specs/issue-515-remove-mvel-drl-all-node-classes/2026-12-04-remove-mvel-drl-all-node-classes-design.md`
- `docs/specs/issue-515-remove-mvel-drl-all-node-classes/decisions.md`
- `docs/plans/2026-12-04-remove-mvel-drl-all-node-classes.md`

New generator infrastructure (javaparser-mvel fork):
- `javaparser-core-metamodel-generator/.../MetaModelGenerator.java` — `generateExtensionMetaModel()` method
- `javaparser-core-generators/.../node/ExtensionTypeCastingGenerator.java` — MvelExpressions/DrlExpressions generator
- `javaparser-core/src/.../visitor/CloneVisitor.java` — `create()` factory
- `javaparser-core/src/.../visitor/EqualsVisitor.java` — `setFactory()`
- `javaparser-core/src/.../visitor/HashCodeVisitor.java` — `setFactory()`

Generated files (javaparser-mvel fork):
- `javaparser-core/src/.../metamodel/MvelMetaModel.java` — MVEL node registry
- `javaparser-core/src/.../metamodel/DrlMetaModel.java` — DRL node registry
- `javaparser-core/src/.../visitor/MvelExpressions.java` — static isX/asX
- `javaparser-core/src/.../visitor/DrlExpressions.java` — static isX/asX

MVEL3 changes:
- `src/main/java/org/mvel3/MVELCompiler.java` — factory registration
- `src/main/java/org/mvel3/lambdaextractor/VariableNameNormalizerVisitor.java` — extends MvelModifierVisitor
- `src/test/java/org/mvel3/TypeResolveTest.java` — MvelExpressions calls

## Previous Sessions

### Session 3

#511 — Generator extension mode. Tasks 1-10 completed including bug fixes (#513).
See previous HANDOFF for full details of what was built and the generator infrastructure.

### Session 2

#511 — Brainstorming, design spec, implementation plan, generator infrastructure (Tasks 1-5).

### Session 1

Investigation #507 — ANTLR4/JavaParser AST strategy.

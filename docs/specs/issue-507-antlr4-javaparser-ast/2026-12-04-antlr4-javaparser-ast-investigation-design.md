# Investigation: ANTLR4 Grammar, JavaParser AST, and Fork Strategy

**Issue:** mvel/mvel#507
**Status:** Investigation complete — findings and roadmap
**Date:** 2026-12-04

## Context

MVEL3 uses a dual-grammar architecture inherited from JavaParser:

- **JavaCC grammar** (`mvel.jj`) — generates a parser that constructs JavaParser AST nodes. Present in the javaparser-mvel fork but not used by MVEL3.
- **ANTLR4 grammar** (4 `.g4` files) — the active parser. `Mvel3ToJavaParserVisitor` + ~40 converter classes construct JavaParser AST nodes from ANTLR4 parse trees.
- **JavaParser AST nodes** — the intermediate representation used by the entire transpilation pipeline (`MVELToJavaRewriter`, `CoerceRewriter`, `OverloadRewriter`, `VariableAnalyser`).

The original migration from JavaCC to ANTLR4 was motivated by JavaCC's lack of LSP support and difficulty with modular/layered grammars. This investigation validates that choice and charts a path forward.

## Decision 1: ANTLR4 is the right parser technology

**Confirmed.** ANTLR4 is superior to JavaCC on every essential requirement:

| Requirement | JavaCC | ANTLR4 |
|---|---|---|
| LSP / language tooling (essential) | No ecosystem | First-class; production LSP servers exist (Ballerina, Groovy) |
| Fault-tolerant parsing (essential) | 4 hand-rolled recovery points in 6520 lines | Built-in `DefaultErrorStrategy`; partial parse trees for broken input |
| Grammar modularity (nice to have) | Monolithic 6520-line fork | 246-line MVEL grammar imports 829-line Java grammar |
| Parsing algorithm | LL(k) with 96 manual `LOOKAHEAD` annotations | ALL(*); automatic, no manual disambiguation |
| Tooling | Minimal | IntelliJ plugin, VS Code, ANTLRWorks, profiler |

The LLM era does not change this. LLMs can help author grammars in either technology but cannot add missing infrastructure (error recovery, LSP ecosystem) to JavaCC.

**Note:** ANTLR4's error recovery capability exists but is not yet leveraged in MVEL3. `Antlr4MvelParser` rejects on any parse error — the visitor cannot handle incomplete trees. Enabling fault-tolerant parsing is future work.

**Note:** ANTLR4 development has declined (243 commits in 2023 → 3 in 2026). The runtime is stable and the feature set is mature, but no new features (e.g. incremental parsing) are forthcoming.

## Decision 2: Keep the AST node generation pipeline

The JavaParser project has a two-stage code generation pipeline:

1. **MetaModelGenerator** — reads node class files via reflection from an `ALL_NODE_CLASSES` list, generates `JavaParserMetaModel.java` and per-node `*MetaModel.java` files
2. **CoreGenerator** — iterates the metamodel, reads existing Java source files as templates, generates methods into them: `accept()`, `clone()`, `remove()`, `replace()`, getters/setters with `notifyPropertyChange`, plus all visitor interfaces and adapters (15 files)

This pipeline is **parser-agnostic** — it reads Java class files, not grammar files. It does not need replacement.

The pipeline currently requires the JavaCC grammar to compile (the Maven build compiles everything before generators can run), but the generators themselves never read `.jj`.

**Current process for adding a new MVEL AST node:**
1. Write the node class with fields and `@AllFieldsConstructor`
2. Add to `ALL_NODE_CLASSES` in `MetaModelGenerator.java`
3. Run `run_core_metamodel_generator.sh` then `run_core_generators.sh`
4. The pipeline generates: metamodel entry, property metadata, constructor, accept/clone/remove/replace, visitor methods across all 15 visitor files

**Known issue:** `InfixOperatorExpr` (from #505/#509) was hand-written without going through the generator pipeline. It is missing generated methods, metamodel registration, and proper visitor entries. The manual visitor additions in `GenericVisitor.java` and `VoidVisitor.java` are workarounds. This needs to be corrected.

## Decision 3: Extension model — eliminate fork divergence

### Problem: fork divergence

The javaparser-mvel fork currently modifies **15+ base JavaParser files** when MVEL nodes are registered in `ALL_NODE_CLASSES`:

| Coupling point | Base files modified |
|---|---|
| Visitors | GenericVisitor, VoidVisitor, CloneVisitor, EqualsVisitor, HashCodeVisitor, ModifierVisitor, all adapters (15 files) |
| Type casting | Expression.java, Statement.java, BodyDeclaration.java — generated `isX()/asX()/toX()/ifX()` methods |
| MetaModel | MetaModelGenerator.java, JavaParserMetaModel.java |
| Pretty printing | DefaultPrettyPrinterVisitor.java, PrettyPrintVisitor.java |
| ConcreteSyntaxModel | ConcreteSyntaxModel.java (29 entries) |

Every upstream JavaParser release requires rebasing across all these modified files.

### Solution: MVEL as an extension module

**Architecture:**

```
Canonical JavaParser (dependency, unmodified)
  │
  ├─ .jj grammar (compiles as part of JavaParser build; MVEL never touches it)
  ├─ Base AST nodes (Expression, Statement, BinaryExpr, etc.)
  ├─ Base visitors (GenericVisitor, VoidVisitor, CloneVisitor, etc.)
  └─ Base metamodel (JavaParserMetaModel)
  │
  ▼
javaparser-mvel fork (minimal diff)
  │
  ├─ Generator extension infrastructure
  │   └─ MetaModelGenerator/CoreGenerator adapted to produce extension
  │      classes instead of modifying base files
  │
  └─ MVEL module (new, self-contained)
      ├─ MVEL node classes (InfixOperatorExpr, HalfBinaryExpr, etc.)
      │   extending base types (Expression, Statement)
      ├─ Generated MVEL visitors (MvelGenericVisitor extends GenericVisitor, etc.)
      ├─ Generated MVEL metamodel (MvelMetaModel extends JavaParserMetaModel)
      ├─ ANTLR4 grammar (Mvel3Parser.g4 imports JavaParser.g4)
      └─ MVEL pretty printer, concrete syntax model
```

**Key properties:**
- MVEL does **not** maintain `.jj` — it exists in the fork from upstream but is never modified
- MVEL's grammar is **only** the ANTLR4 files
- The fork diff against canonical JavaParser is limited to the generator extension infrastructure
- The Drl visitor layer (`DrlGenericVisitor extends GenericVisitor`, etc.) is the existing proof-of-concept for this pattern
- When upstream JavaParser releases, rebasing only conflicts on the generator infrastructure — a small, well-defined surface area

**If upstream accepts the generator extension infrastructure:** fork diff drops to near zero — just the MVEL module, which is additive.

**If upstream does not accept:** no loss — the fork is still dramatically easier to maintain than the current approach.

## Follow-up work

This investigation identifies the following implementation work:

### Immediate (current codebase)

1. **Fix InfixOperatorExpr generation** — register in `ALL_NODE_CLASSES`, run generators. Once the extension visitor infrastructure exists (item 3), migrate the visit methods from base `GenericVisitor`/`VoidVisitor` into the MVEL extension visitors. The #509 additions to base interfaces were correct for the current architecture but should move to the extension layer.

### Generator extension infrastructure (javaparser-mvel fork)

2. **Extension mode for MetaModelGenerator** — support generating an extension metamodel (`MvelMetaModel`) that registers MVEL nodes separately from the base metamodel.

3. **Extension mode for CoreGenerator** — support generating extension visitor classes (e.g. `MvelGenericVisitor extends GenericVisitor`) instead of modifying base visitor files. The Drl visitor layer is the blueprint.

4. **TypeCastingGenerator alternative** — the `isX()/asX()/toX()/ifX()` methods currently generated into `Expression.java` need an alternative pattern for extension nodes (utility class, extension methods, or instanceof directly).

5. **Pluggable ConcreteSyntaxModel and PrettyPrinter** — extension points for MVEL syntax handling without modifying base files.

### MVEL module restructuring

6. **Separate MVEL AST module** — move MVEL node classes, generated visitors, and metamodel into a self-contained module within the fork.

7. **Remove JavaCC dependency from MVEL3** — in the MVEL3 repo, remove `JavaParserMvelParser`, `StaticMvelParser`, `ParseStart` (GeneratedMvelParser references), and JavaCC support classes. `MvelParser.Factory` simplifies to always returning `Antlr4MvelParser`.

### Optional upstream contribution

8. **Propose ANTLR4 path to JavaParser** — if the generator extension infrastructure is clean and general-purpose, propose it upstream. The ANTLR4 parser path and extension module support benefit any project that extends Java syntax.

## References

- `src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4` — MVEL ANTLR4 grammar (246 lines, imports JavaParser.g4)
- `src/main/javacc/mvel.jj` — legacy JavaCC grammar (6520 lines, not used by MVEL3)
- `javaparser-mvel:javaparser-core-generators/` — CoreGenerator and node generators
- `javaparser-mvel:javaparser-core-metamodel-generator/` — MetaModelGenerator with ALL_NODE_CLASSES
- `javaparser-mvel:run_core_generators.sh` / `run_core_metamodel_generator.sh` — generator scripts
- `org.mvel3.parser.ast.visitor.DrlGenericVisitor` — existing extension visitor pattern (proof of concept)
- `org.mvel3.parser.MvelParser.Factory` — USE_ANTLR=true, comment about eventual JavaCC removal
- mvel/mvel#505 — InfixOperatorExpr design (surfaced this investigation)
- mvel/mvel#509 — InfixOperatorExpr visitor integration

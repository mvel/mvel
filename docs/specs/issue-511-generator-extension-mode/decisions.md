# Decisions — #511 Generator Extension Mode

## D1: Scope — all 4 generator items together

**Choice:** Tackle MetaModelGenerator extension, CoreGenerator extension, TypeCastingGenerator alternative, and ConcreteSyntaxModel/PrettyPrinter in a single issue.
**Alternatives:**
- Visitors + MetaModel first, TypeCasting + Pretty later — lower risk per step but leaves MVEL nodes partially in base files
- Only what MVEL3 needs today — skips CloneVisitor, EqualsVisitor extensions but leaves gaps
**Rationale:** The generation pipeline is one system. Splitting means an intermediate state where MVEL nodes are partially in base files, partially in extensions. Clean cutover is safer.
**Trade-offs:** Larger scope, more work in one pass.
**Sources:** Issue #511 body, design doc from #507 investigation
**Exploration:** quick
**Status:** captured

## D2: Node partition — separate EXTENSION_NODE_CLASSES list

**Choice:** MetaModelGenerator gets a second list (MVEL_NODE_CLASSES) separate from ALL_NODE_CLASSES. Base JavaParser list stays pristine.
**Alternatives:**
- Annotation-based (@ExtensionNode on each class) — more declarative but requires touching every MVEL node class
- Package-based detection — implicit and fragile, not enforced by compiler
**Rationale:** Clean separation, easy to reason about. CoreGenerator checks which list a node came from and routes output accordingly.
**Trade-offs:** Two lists to maintain instead of one.
**Sources:** MetaModelGenerator.java lines 58-231
**Exploration:** quick
**Status:** captured

## D3: Visitor scope — full parallel hierarchy

**Choice:** Generate all ~15 extension visitors (MvelGenericVisitor, MvelVoidVisitor, MvelCloneVisitor, MvelEqualsVisitor, MvelHashCodeVisitor, MvelModifierVisitor, all adapters).
**Alternatives:**
- Only consumed visitors (MvelVoidVisitor, MvelVoidVisitorAdapter, MvelGenericVisitor) — smaller but requires follow-up if needs expand
**Rationale:** The generator already knows how to produce each visitor. Generating all gives complete coverage for free.
**Trade-offs:** More generated files, some may not be used immediately.
**Sources:** CoreGenerator.java (lists all visitor generators), DrlGenericVisitor/DrlVoidVisitor (existing pattern)
**Exploration:** quick
**Status:** captured

## D4: TypeCasting — static utility class

**Choice:** Generate MvelExpressions.isInlineCastExpr(Expression), MvelExpressions.asInlineCastExpr(Expression) etc. as static methods.
**Alternatives:**
- instanceof directly — simplest but loses convenience API
- Default methods on a marker interface — Java generics make this awkward
**Rationale:** Clean, no base modification, discoverable via IDE. The generator produces the utility class automatically.
**Trade-offs:** Callers change from expr.isInlineCastExpr() to MvelExpressions.isInlineCastExpr(expr).
**Sources:** TypeCastingGenerator.java, Expression.java (current isX/asX methods)
**Exploration:** quick
**Status:** captured

## D5: Output package — same as existing Drl visitors

**Choice:** Generated extension classes go in org.mvel3.parser.ast.visitor (inside javaparser-core). Replaces existing hand-written Drl visitors in-place.
**Alternatives:**
- New sub-package (org.mvel3.parser.ast.visitor.generated) — clear separation but splits hierarchy
- Separate Maven module — full decoupling but adds build complexity
**Rationale:** Consumers don't change imports. Consistent with where the Drl layer already lives.
**Trade-offs:** Generated and hand-written code in the same package (but generated files replace hand-written ones).
**Sources:** DrlGenericVisitor.java, DrlVoidVisitor.java location
**Exploration:** quick
**Status:** captured

## D6: Naming prefix — Mvel (not Drl)

**Choice:** Generated classes use Mvel prefix: MvelGenericVisitor, MvelVoidVisitor, etc.
**Alternatives:**
- Keep Drl prefix — established but legacy naming from Drools heritage
- Configurable prefix in generator — flexible but over-engineered for now
**Rationale:** Part of the problem is the DRL "rule" parts were never properly layered. Using Mvel prefix enables a standalone MVEL layer that can be extended further with a DRL layer.
**Trade-offs:** Existing consumers (VariableAnalyser, MVELPrintVisitor) need import changes.
**Sources:** User direction
**Exploration:** quick
**Status:** captured

## D7: Three-layer architecture — Base → MVEL → DRL

**Choice:** Design the generator extension mode to support chaining. First invocation: prefix=Mvel, parent=GenericVisitor, nodes=MVEL_NODE_CLASSES. Second: prefix=Drl, parent=MvelGenericVisitor, nodes=DRL_NODE_CLASSES.
**Alternatives:**
- Single combined layer (all MVEL+DRL nodes) — simpler but DRL nodes become part of MVEL visitor contract
**Rationale:** Standalone MVEL3 shouldn't carry DRL baggage. Chainable layers cost almost nothing extra and solve the historical DRL layering problem.
**Trade-offs:** Node partitioning (which nodes are MVEL vs DRL) needs careful analysis.
**Sources:** Existing DrlGenericVisitor extends GenericVisitor pattern, ANTLR4 transitive import research
**Exploration:** quick
**Status:** captured

## D8: ANTLR grammar layering — included in scope

**Choice:** Research and design for ANTLR4 grammar layering (3-level import chain) is part of this issue.
**Alternatives:**
- Generator only, ANTLR research separate — simpler scope but misses the full picture
- Design both, implement generator only — covers conceptual design without committing to grammar changes
**Rationale:** The three-layer architecture needs both generator and grammar layering to be coherent. ANTLR4 supports transitive imports (confirmed by research).
**Trade-offs:** Larger design scope.
**Sources:** ANTLR4 documentation — transitive imports confirmed, grammar options don't propagate between layers
**Exploration:** quick
**Status:** captured

## D9: accept() dispatch — default methods on base visitor interfaces

**Choice:** MVEL visit methods on GenericVisitor/VoidVisitor become default methods (throwing UnsupportedOperationException). Base implementations inherit the defaults. Extension implementations override with real logic.
**Alternatives:**
- Casting in accept() — hack, breaks the visitor pattern at runtime
- Separate accept method (acceptMvel) — changes visitor pattern usage, breaks uniform tree traversal
- Keep abstract methods (monolithic) — the current approach, causes fork divergence
**Rationale:** Spike confirmed this compiles and works. Default methods satisfy the interface contract for accept(). Java virtual dispatch handles the runtime correctly. Base implementations (CloneVisitor, EqualsVisitor, etc.) need zero modifications.
**Trade-offs:** GenericVisitor/VoidVisitor still import MVEL types and have default method declarations. This is a small diff (imports + one-line defaults) compared to the current 19-file, 9000-line diff.
**Sources:** Spike branch spike/511-extension-mode in javaparser-mvel (commit 03c281ec3). Full project compiled successfully.
**Exploration:** deep-analysis (spike)
**Status:** captured
**Depends on:** D2 (separate node list drives which methods become defaults)

## D1: Package location for moved visitors

**Choice:** Keep `org.mvel3.parser.ast.visitor` — same package as in the fork
**Alternatives:**
- New package (e.g. `org.mvel3.visitor`) — avoids sharing `org.mvel3.parser.ast` parent across JARs, but creates import churn for no benefit
**Rationale:** No package split occurs — the entire `visitor` package empties from the fork and lands in MVEL3. Node classes in `org.mvel3.parser.ast.expr` stay in the fork as a separate package. Zero import changes needed.
**Trade-offs:** None — different packages in different JARs is standard.
**Sources:** Fork directory listing, MVEL3 Maven dependency on fork
**Exploration:** quick
**Status:** captured

## D2: No Java/MVEL visitor layer split

**Choice:** Move all 20 visitor files together as MVEL visitors, no sub-layering
**Alternatives:**
- Split into "Java extension" and "MVEL-specific" visitor layers — unnecessary because all extension nodes are MVEL concepts. The only potential upstream contribution is the ANTLR grammar + Java-subset converter, not AST nodes or visitors.
**Rationale:** The ANTLR parser reuses existing JavaParser AST nodes for Java constructs. No new Java AST nodes are generated, so there's nothing to layer or push upstream on the visitor side.
**Trade-offs:** None — the existing Mvel/Drl layering (DrlGenericVisitor extends MvelGenericVisitor) already provides the right separation.
**Sources:** Mvel3ToJavaParserVisitor.java, MvelGenericVisitor.java, DrlGenericVisitor.java
**Exploration:** quick
**Status:** captured

## D3: Drop VoidVisitorBridge

**Choice:** Delete VoidVisitorBridge from the fork, do not move to MVEL3
**Alternatives:**
- Move it with the rest — adds dead code to MVEL3
**Rationale:** Empty scaffold with a single unused field. No references.
**Trade-offs:** If it's needed later, it can be recreated trivially.
**Sources:** VoidVisitorBridge.java (9 lines, only holds an unused `VoidVisitor` field)
**Exploration:** quick
**Status:** captured

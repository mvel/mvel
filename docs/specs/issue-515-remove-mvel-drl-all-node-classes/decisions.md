# Decisions — #515 Remove MVEL/DRL from ALL_NODE_CLASSES

## D1: Extension metamodel generation approach

**Choice:** Extend MetaModelGenerator to generate MvelMetaModel and DrlMetaModel as extension classes
**Alternatives:**
- Static node lists in CoreGenerator, skip extension metamodels — simpler but loses runtime metamodel as registry for extension nodes; property metadata and type hierarchy info become unavailable
**Rationale:** The metamodel is load-bearing — it carries property metadata, constructor parameters, and type hierarchy info that the generators use. Extension metamodels complete the three-layer architecture from #511.
**Trade-offs:** MetaModelGenerator grows in complexity; extension metamodels must be generated and compiled before CoreGenerator can reference them
**Sources:** MetaModelGenerator.java, CoreGenerator.java, #511 design spec
**Exploration:** quick
**Status:** captured

## D2: TypeCasting scope

**Choice:** Handle TypeCasting changes (MvelExpressions utility class) in #515, not #514
**Alternatives:**
- Defer to #514 — but removing from ALL_NODE_CLASSES breaks TypeCastingGenerator output immediately; can't defer without leaving compilation broken
- Minimal stub in #515, full migration in #514 — adds an intermediate broken state
**Rationale:** Removing nodes from ALL_NODE_CLASSES mechanically removes their isX/asX methods from Expression.java. The replacement (MvelExpressions) must exist in the same change.
**Trade-offs:** #514 becomes smaller (may become redundant)
**Sources:** TypeCastingGenerator.java, Expression.java, #511 design spec decisions.md D3
**Exploration:** quick
**Status:** captured

## D3: Missing node inclusion (InfixOperatorExpr + CompactWithExpression)

**Choice:** Add InfixOperatorExpr and CompactWithExpression to MVEL_NODE_CLASSES — full generator treatment (metamodel, visitors, type casting)
**Alternatives:**
- Leave as hand-coded — but inconsistency with other nodes creates maintenance burden and missing generated code (clone, equals, hashCode)
**Rationale:** Both are MVEL nodes that were added outside the generator pipeline. InfixOperatorExpr was added to visitors manually in #510. CompactWithExpression exists as a node with a MetaModel but was never added to any node list. Both are oversights, not design choices.
**Trade-offs:** None significant — this is a correctness fix
**Sources:** GenericVisitor.java (manual InfixOperatorExpr default method), CompactWithExpressionMetaModel.java (exists but unregistered)
**Exploration:** quick
**Status:** captured

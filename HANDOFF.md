# HANDOFF — mvel

## Last Session

Completed #622 (array type `[T]` and unified creation literal). 3096 tests green, 0 regressions.

### What Was Built

**#622 — Array type `[T]`, `var[]`, and target-typed collection literals**

Five batches, all landed on branch `issue-622-array-type-unified-literal`:

1. **Grammar+Visitor** — `mvelArrayType` rule in `typeType`, `var[]` in `localVariableDeclaration`, `convertMvelArrayType` in TypeConverter, `var[]` branch in VariableConverter
2. **Rewriter Arrays** — `declaredVars` migrated from `Set<String>` to `Map<String, Type>` for target-type tracking. Array literal guard intercepts `ListCreationLiteralExpression` before `rewriteNode` converts it to ArrayList
3. **var[] Inference** — `inferElementType` with JLS primitive widening (byte→short→int→long→float→double, char→int crossover), reference LUB, empty→Object
4. **Collection Mapping** — Set→LinkedHashSet, SortedSet/NavigableSet→TreeSet, Queue/Deque→ArrayDeque, Collection/Iterable→ArrayList. AssignExpr array interception via declaredVars lookup
5. **Inline Cast+E2E** — `processInlineCastExpr` intercepts list literals before rewriteNode. 5 E2E compile-and-execute tests (compiled mode only, interpreter deferred to #632)

### Pre-existing: Generator regeneration needed

The branch started with a build failure — `MVELPrintVisitor` had name clashes because the extension generators hadn't been re-run after `TupleType` was added. Fixed by rebuilding `mvel3-ast` + `mvel3-generators` and regenerating. Not an #622 issue — pre-existing on the branch.

### Queue

#622 done → #623 (collection-methods-primitives) ← next

### Next Session

Work end will land #622. Next session starts #623 (collection methods on primitives). The diary entry "Brackets That Know What They Are" was revised with implementation details and a verified three-tier execution architecture section (GraalVM native + JVM tiered compilation).

### Key Files

- Grammar: `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4` (mvelArrayType, var[])
- TypeConverter: `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/TypeConverter.java` (convertMvelArrayType)
- VariableConverter: `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/VariableConverter.java` (var[] branch)
- Rewriter: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java` (declaredVars migration, array/collection guards, var[] inference, inline cast interception)
- Parser tests: `mvel3-core/src/test/java/org/mvel3/parser/antlr4/Antlr4MvelParserJavaParserASTTest.java` (14 new tests)
- Transpiler tests: `mvel3-core/src/test/java/org/mvel3/MVELTranspilerTest.java` (11 new tests)
- E2E tests: `mvel3-core/src/test/java/org/mvel3/tck/CollectionTest.java` (5 new tests)
- Design spec: `docs/specs/issue-622-array-type-unified-literal/2026-12-11-array-type-unified-literal-design.md`

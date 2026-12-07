# Work Notes — mvel/mvel#558 lambda type inference

## Session 1 — 2026-12-07

### What was done

Core lambda type inference for MVEL3 compiled mode — 24 of 39 previously-skipped
LambdaTest tests now run in COMPILED mode.

**Changes:**
- `MVEL.inferGenerics()` — runtime generic inference from collection first element
- `MVELToJavaRewriter` — LambdaExpr case to track lambda params in declaredVars
- `VariableAnalyser` — lambda-aware to skip shadowed params
- `containsBlockSemicolon()` — paren depth tracking for block-body lambdas
- Removed redundant type override loops in `compileExpression` that destroyed generics
- Null value handling in `getTypeMap` (Object.class instead of null)

**Tests enabled:** expression lambdas (7), block-body lambdas (12), method references (3), typed params (2)

### What's next

4 issues filed for remaining 15 skipped tests:
- #563 — void forEach return (~4 tests)
- #564 — overloaded method reference resolution (~3 tests)
- #565 — lambda body type resolution NPE (~3 tests)
- #566 — implicit variable creation in lambda body (~3 tests)

### Key context for next session

- Map generic inference deliberately skipped — Maps are typically heterogeneous
- `inferGenerics` samples only first element — heterogeneous collections may infer wrong type
- The containsBlockSemicolon fix uses parenthesis depth (not brace depth) because
  lambda block bodies appear inside method call parentheses
- The javaparser-mvel fork's symbol solver does the actual lambda param type resolution —
  no custom inference was needed beyond getting generics onto variable declarations

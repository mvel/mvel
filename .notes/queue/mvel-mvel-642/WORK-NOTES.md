# Work Notes — mvel/mvel#642 Interpreter Signature Key Interning

## 2026-12-12 — Session 1 (complete)

### What was done

- Cherry-picked #641 (visitTupleExpression) onto this branch
- Modified visitTupleExpression to build signature keys from runtime component types via `TupleTypeRegistry.buildKey()`
- Null components default to `Object.class`
- 5 new tests in InterpreterSignatureKeyTest, all passing
- Full suite: 3196 tests, 0 failures

### What's NOT done

- **Static path** (declared tuple types like `(String, Integer) pair = ...`) doesn't work in interpreter mode — parser ambiguity. Filed as #644.
- **Collection reification in interpreter** — `visitListCreationLiteral` still creates plain `ArrayList`, not `ReifiableArrayList`. Needs the same target-type awareness the transpiler has.

### What's next

- #644 — interpreter tuple type disambiguation (grammar fix)
- Then collection reification in interpreter can follow

### Key context

- The parser ambiguity: `(String, Integer)` matches as a tuple expression (two name references) before `blockStatement` can try `localVariableDeclaration → tupleType`. ANTLR4's `mvelStart` tries `mvelExpression` first.
- Three possible fixes listed in #644: reorder alternatives, semantic predicate, or grammar restructuring.

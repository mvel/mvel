# HANDOFF — mvel

## Last Session

Design session for #609 (type-safe tuples) and broader MVEL3 language evolution. No implementation — design decisions only. Branch not yet created.

### Design Decisions (Pizza Principle)

Core constraint: Java syntax keeps Java semantics. MVEL adds syntax only where Java has gaps.

**Tuples:**
- `(a, b, c)` syntax, `var (a, b, _) = tuple` destructuring
- Generic TupleN with interned signature key, lazy reification via registry
- No arity-1 tuples

**Collections:**
- `[a, b, c]` unified creation literal — target type decides representation
- `var x = [a, b]` → `List<T>` (default)
- `var[] x = [a, b]` → `T[]` (array)
- `[T]` is MVEL's cleaner array type syntax (same as `T[]`)
- `[k:v]` map literals unchanged
- Existing `listCreationLiteral` rule in Mvel3Parser.g4:42 needs repurposing

**Null safety:**
- Switch `!.` → `?.` and add `?:` elvis (#620)
- `String?` nullable types with compile-time enforcement (#621)
- Flow typing after null checks, platform types for Java interop

**Primitives:**
- Collection methods on `int[]` without autoboxing (#623)
- `42.toString()` → `Integer.toString(42)` — no boxing

**Other:**
- #619 — whole-file `.mvel` compilation (needs Maven plugin)
- #618 — source-mapped error reporting (JSR-45 SMAP)
- #625 — audit public compilation/execution APIs

### Queue

#609 (active) → #622 → #623 → #620 → #621 → #625 → #619 → #618

Done items from prior sessions (#615, #616, #617) still waiting to land.

### Next Session

Create branch `issue-609-type-safe-tuples` and start implementation. Design decisions are captured in `.notes/queue/mvel-mvel-609/WORK-NOTES.md` — read that first.

### Context

- `IDEAS.md` created with Ceylon mining idea
- Diary entry committed: `docs/blog/2026-12-11-mdp01-pizza-principle-mvel3-design.md`
- Key grammar file: `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4`
- Existing list literal at line 42-43 (`listCreationLiteral`), map at line 50-52 (`mapCreationLiteral`)

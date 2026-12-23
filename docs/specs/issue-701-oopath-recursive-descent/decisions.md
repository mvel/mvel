# Decisions — OOPath Graph Pattern Algebra (#701)

## D1: Nested groups to arbitrary depth

**Date:** 2026-12-22
**Status:** Decided (implemented)

`graphPatternAtom` includes `'(' graphPatternAlternation ')'` as an
alternative, which means `graphPatternAlternation` can contain
`graphPatternStep`, which can contain another `graphPatternAtom` with
another group — creating arbitrary nesting: `((A|B)/C)+`,
`(((A|B)/C)/D){2}`.

**Rationale:** Graph structures are naturally recursive, and patterns
over them need to express recursive structural constraints. Limiting
groups to a single level would force users to flatten patterns that
naturally nest — the same argument that justifies nested parentheses
in regular expressions.

**Implementation:** NFA compilation handles nested groups via recursive
`buildGroupFragment` → `buildFragment` dispatch. The interpreter's
`buildAtomStep` delegates to `buildGroupStep` for nested
`graphPatternAlternation` contexts. No depth limit is enforced — the
NFA grows linearly with pattern depth.

## D2: Concatenation is "eventually followed by" (ancestor-descendant)

**Date:** 2026-12-22
**Status:** Decided (implemented)

The `/` separator between graph pattern steps means "eventually
followed by" — `A / B` matches when B appears somewhere below A in
the object graph, not only as a direct child.

**Rationale:** This falls out of the DFS execution model. The NFA
simulation checks transitions at every visited node during traversal.
Non-matching nodes don't consume or kill NFA states — states are
carried through the graph until a matching node advances the NFA or
the sub-graph is exhausted.

The alternative — parent-child semantics — would require explicit
"descend through anything" wildcards (`A / * / B`) for the common
case, making every pattern longer. Graph patterns exist precisely
because the depth of relationships is variable; forcing users to
specify every intermediate step defeats the purpose.

**Direct-child access:** Use a property step to constrain the
relationship: `departments / Employee` navigates the `departments`
property first, then matches Employee only among its elements.
Type-only steps (`Department / Employee`) traverse freely.

## D3: Grammar uses `identifier` not `typeType` for type names

**Date:** 2026-12-22
**Status:** Decided (implemented)

`graphPatternAtom` and `ooPathSegment` use `identifier` for type names,
not `typeType`. The parser doesn't have a `typeType` rule in the
graph pattern context — type resolution happens semantically, not
syntactically.

**Rationale:** `typeType` in the Java grammar includes array brackets,
generics, and annotations — none of which apply to graph pattern type
names. Using `identifier` keeps the grammar simple and avoids
ambiguity with the quantifier syntax (`Type[]` would clash with
`Type{n}` and bracket predicates `Type[pred]`). Fully qualified
type names are not needed because the type solver resolves simple
names against imports and the MetaModel registry.

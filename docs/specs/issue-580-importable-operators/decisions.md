## D1: Soundex implementation source

**Choice:** Port MVEL2's `Soundex` utility class (~50 lines, Knuth's algorithm)
**Alternatives:**
- commons-codec — battle-tested but overkill for a single soundex comparison; adds ~350KB dependency
**Rationale:** MVEL2 already had a working implementation; identical behavior to what MVEL2 users expect; zero new dependencies
**Trade-offs:** Limited to American Soundex (same as MVEL2)
**Sources:** `/Users/mdproctor/dev/workspace/mvel/src/main/java/org/mvel2/util/Soundex.java`
**Exploration:** quick
**Status:** captured

## D2: strsim return type

**Choice:** Return `float` (0.0–1.0 similarity ratio)
**Alternatives:**
- boolean with threshold — `strsim(a, b, threshold)` returns true/false; less flexible
- Both overloads — maximum flexibility but more API surface
**Rationale:** MVEL2's internal implementation returned float; users can compare freely (`strsim(a, b) > 0.8`)
**Trade-offs:** Users must do their own threshold comparison (but this is more explicit)
**Sources:** `/Users/mdproctor/dev/workspace/mvel/src/main/java/org/mvel2/util/ParseTools.java:1962` (similarity method)
**Exploration:** quick
**Status:** captured

## D3: isdef parameter design

**Choice:** Explicit map parameter — `isdef(String varName, Map context)` → `context.containsKey(varName)`
**Alternatives:**
- Context-aware (MAP only) — transpiler injects the context map; more MVEL2-like but requires transpiler changes and only works in MAP context
**Rationale:** Simple static method with no transpiler coupling; works in any context where user has a map; aligns with function-call semantics
**Trade-offs:** Less magical than MVEL2's implicit variable resolver check; user must pass the map explicitly
**Sources:** `/Users/mdproctor/dev/workspace/mvel/src/main/java/org/mvel2/ast/IsDef.java`, mvel/mvel#580
**Exploration:** quick
**Status:** captured

## D4: convertableTo scope

**Choice:** Assignability + primitive widening — `Class.isAssignableFrom` for reference types plus widening primitive conversions
**Alternatives:**
- Assignability only — misses primitive widening (int not convertable to long)
- Port MVEL2's DataConversion — full converter registry; heavy for a single function
**Rationale:** Covers common cases (reference assignability + Java's widening primitive rules) without needing a converter registry
**Trade-offs:** No custom converter registration; doesn't handle MVEL2's special collection converters
**Sources:** `/Users/mdproctor/dev/workspace/mvel/src/main/java/org/mvel2/DataConversion.java:105`
**Exploration:** quick
**Status:** captured

# Trait Prior Art Across Languages

## Prior Art in Casehub

### Neocortex (thing-api, mindmap-intelligence)
- `Thing.as(Interface.class)` → JDK dynamic proxy via `ThingProxyHandler`
- Read-only proxies: method name = property key, coerces string values to return type
- Traits are string labels, assigned by declarative YAML rules (`TraitRule` / `RuleCondition`)
- No nested proxying — returns scalars only
- Schema described by `SchemaField` record (name, type-string, required, collection, enumValues)
- Database is flat: all types in one table, properties stored as JSON

### Platform (rule-language-api)
- `ModelDescriptor` → `TypeDescriptor` + `PropertyDescriptor` + `RelationDescriptor`
- `PropertyDescriptor` has `ValueKind` enum: NUMBER, MONEY, DATE, TIME, TEXT, BOOLEAN, ENUM, ENTITY, LIST, DURATION
- `TypeDescriptor` has optional `javaClass` — designed for non-Java schema sources
- `FactObject` uses `Map<MemberId, Object>` for property storage
- Built from Java classes via `ReflectionModelProvider` but source-agnostic by design
- Full rule tree AST for rule conditions

### Drools
- Original inspiration for Casehub traits
- `don()` / `shed()` API for trait donning/stripping
- Trait proxying via JDK Proxy or bytecode generation
- Multi-trait composition, trait hierarchies

## Prior Art in Other Languages

| Language | Pattern | State? | Dynamic? | Relevant to MVEL |
|---|---|---|---|---|
| Groovy | `withTraits()` runtime proxy | Yes (buggy) | Yes | Closest precedent — learn from failure modes |
| Kotlin | `by` delegation | Via delegate | No (compile-time) | Compiled mode could generate similar forwarding |
| TypeScript | Structural typing | N/A | Static check | Conceptual model — shape-based type satisfaction |
| Python | Protocols (PEP 544) | Yes | `@runtime_checkable` | Static duck typing with optional runtime check |
| Rust | `dyn Trait` | No | No | Trait objects erase type, vtable dispatch |
| Clojure | `extend-type` | No | Yes | Can project protocols over maps |
| Self | Slot-based objects | Yes | Yes | Philosophical ancestor — property bags + delegation |
| Scala | Trait mixins | Yes | No | Linearization for conflict resolution |
| PHP | `use Trait` | Yes | No | `insteadof`/`as` for explicit conflict resolution |
| Haskell | Type classes | No | No | Inspired Rust traits and Clojure protocols |
| Java | Sealed interfaces + pattern matching | Default methods | No | Destructuring without casting, constrained subtypes |

## What's Novel About MVEL3's Approach

No mainstream language combines all three:
1. **Runtime trait projection** (Groovy has this but buggy)
2. **Pluggable meta-model** over heterogeneous backing stores (Map, POJO, JSON, database)
3. **Interpreted mode** that gives Java-like typed syntax over fully dynamic structures with zero code generation

MVEL3 combines Groovy's runtime donning, Kotlin's delegation pattern, TypeScript's structural philosophy, and Self's property-bag model — in a Java-compatible expression language.

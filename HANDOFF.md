# HANDOFF — mvel

## Last Session (2026-12-17 — Trait Meta-Model and Proxy System)

Completed #546 (trait-based Map-to-interface proxy). Branch: `issue-546-trait-map-interface-proxy`.

### What Was Built

**#546 — Trait system: MetaModel + interface proxying + auto-cast**

Full trait system: MetaModel foundation, interface proxying, auto-cast, declaration-time proxying, pure MetaModel compiled mode.

**Core types (`org.mvel3.trait`):**
- `TypeDescriptor`, `PropertyDescriptor`, `Cardinality` — immutable records for type schema
- `MetaModel` — registry with type hierarchy, property resolution, accessor lookup
- `DataAccessor` interface + `MapDataAccessor`, `ReflectiveDataAccessor`
- `InterfaceSchemaAdapter` — reflects Java interfaces into TypeDescriptors
- `TraitProxy` — single entry point for all proxy creation (JDK Proxy, TraitView, ByteBuddy)
- `TraitInvocationHandler` — dispatches getters/setters/equals/hashCode/toString through DataAccessor
- `TraitView` — record for pure MetaModel types with `get(String)` / `set(String, Object)`
- `TraitViewPropertyResolver` — interpreter property resolution for TraitView targets
- `ProxiedList` — lazy element proxying for list-of-maps
- `TraitProxy.autoCast()` — static auto-proxy for interface + Map without MetaModel setup

**ByteBuddy module (`mvel3-trait-bytebuddy`):**
- `ByteBuddyProxyFactory` — generates subclasses of abstract classes via ByteBuddy

**Interpreter integration:**
- `EvalContext.withMetaModel()` + `TraitViewPropertyResolver` wired into resolver chain
- `visitCastExpression` / `visitInlineCastExpression` / `visitInfixOperatorExpression` — MetaModel check, then auto-cast fallback
- `InterpretedEvaluator` — declaration-time auto-proxying via `withDeclarations()`

**Compiled mode integration:**
- `CompilerParameters.metaModel()` field
- `MVELTranspiler` — generates `__metaModel` field + constructor in evaluator class
- `MVELToJavaRewriter.processCastExpr()` — MetaModel types → `TraitProxy.create()`, pure MetaModel → `TraitView.get()`, auto-cast → `TraitProxy.autoCast()`
- `MVELBuilder.importing()` / `metaModel()` fluent API

**Tests:** 40 TCK tests (80 parameterized runs) in `TraitTest` — vet clinic themed tutorial covering 14 sections. Plus unit tests for MetaModel, DataAccessor, TypeDescriptor, InterfaceSchemaAdapter, ProxiedList, TraitViewPropertyResolver, ByteBuddy.

### Issues Filed

- #676 — Epic: trait system extensions
- #677 — JSON backing store
- #678 — YAML backing store
- #679 — Declaration-time proxying (closed — delivered in #546)
- #680 — Pure MetaModel compiled mode (closed — delivered in #546)
- #681 — Interface intersection casts
- #682 — Core object + dynamic store (scheduled next)
- #683 — Auto-cast simple-name collision

### What's Next

#682 (core object + dynamic store) is scheduled next. This is the hybrid pattern where a fixed core class is paired with a dynamic Map/Triple store, and the proxy routes property access to whichever holds the property.

The queue also has #545 (OOPath navigation syntax) as the currently active item — #682 needs to be positioned ahead of it or started explicitly.

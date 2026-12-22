# Pluggable Data Accessors — JSON + YAML Backing Stores

**Issue:** mvel/mvel#677
**Branch:** issue-677-pluggable-data-accessors
**Parent epic:** #676 (trait system extensions)

## Goal

Make the trait system's DataAccessor pluggable across structured data formats.
Jackson and Jakarta JSON-P are the first two implementations — building both
simultaneously ensures the abstraction is format-independent. Combined with
OOPath (#545) and interpreted mode, this makes MVEL3 a typed query language
over JSON/YAML documents.

## Architecture

### SPI: DataAccessorProvider

New interface in `org.mvel3.trait`:

```java
public interface DataAccessorProvider {
    void registerOn(MetaModel metaModel);
}
```

Each provider module implements this interface and declares it in
`META-INF/services/org.mvel3.trait.DataAccessorProvider`. On first
`autoCast` call, `TraitProxy` loads all providers via ServiceLoader
and registers them on `AUTO_META_MODEL`.

The provider callback gives each module full control over what it
registers — accessor class mappings, and optionally schema adapters
for type derivation.

### Fix Map hardcoding

Two places in mvel3-core hardcode `Map` checks that must be generalized:

**`AbstractTraitInvocationHandler.coerceOrProxy()`** (line ~134):
```java
// Before:
if (nestedType != null && value instanceof Map) {
    return TraitProxy.create(metaModel, pd.typeName(), value);
}

// After:
if (nestedType != null && metaModel.findAccessor(value) != null) {
    return TraitProxy.create(metaModel, pd.typeName(), value);
}
```

**`TraitProxy.autoCast()`** (line ~54):
```java
// Before:
if (!type.isInterface() || !(value instanceof java.util.Map)) {
    return null;
}

// After: check if any registered accessor can handle the value
if (!type.isInterface()) return null;
if (!(value instanceof java.util.Map) && AUTO_META_MODEL.findAccessor(value) == null) {
    return null;
}
```

The `AUTO_META_MODEL` initialization also changes — instead of a static
block that only registers `MapDataAccessor`, it lazy-loads ServiceLoader
providers on first use.

### Module: mvel3-trait-jackson

**Maven artifact:** `org.mvel:mvel3-trait-jackson`
**Dependencies:** `jackson-databind`

#### JacksonDataAccessor

Implements `DataAccessor` for `com.fasterxml.jackson.databind.JsonNode`:

- **`get(target, property)`** — `((ObjectNode) target).get(property)` →
  unwrap to Java types. `TextNode` → String, `IntNode`/`LongNode` → Integer/Long,
  `DoubleNode` → Double, `BooleanNode` → Boolean, `NullNode` → null,
  `ObjectNode` → returned as-is (coerceOrProxy handles proxying),
  `ArrayNode` → returned as-is (collection coercion handles wrapping).
- **`set(target, property, value)`** — `((ObjectNode) target).set(property, ...)`.
  Wraps Java values back to JsonNode using an `ObjectMapper`'s `valueToTree`.
- **`has(target, property)`** — `((ObjectNode) target).has(property)`.
- **`propertyNames(target)`** — collect from `((ObjectNode) target).fieldNames()`.

#### JacksonSchemaAdapter

Implements `SchemaAdapter<JsonNode>`. Parses JSON Schema into TypeDescriptors:

```json
{
  "type": "object",
  "properties": {
    "name": {"type": "string"},
    "age": {"type": "integer"},
    "address": {"$ref": "#/$defs/Address"}
  },
  "required": ["name"]
}
```

Maps JSON Schema types to PropertyDescriptor type names:
- `"string"` → `"String"`, `"integer"` → `"Integer"`, `"number"` → `"Double"`
- `"boolean"` → `"Boolean"`, `"array"` → Cardinality.LIST
- `"object"` with properties → nested TypeDescriptor (recursive)
- `"$ref"` → resolved type name

Handles `"required"` array → `PropertyDescriptor.required = true`.

#### JacksonDataAccessorProvider

```java
public class JacksonDataAccessorProvider implements DataAccessorProvider {
    @Override
    public void registerOn(MetaModel metaModel) {
        metaModel.registerAccessor(JsonNode.class, new JacksonDataAccessor());
    }
}
```

### Module: mvel3-trait-jsonp

**Maven artifact:** `org.mvel:mvel3-trait-jsonp`
**Dependencies:** `jakarta.json-api` (API), `org.eclipse.parsson` (impl, test scope)

#### JsonPDataAccessor

Implements `DataAccessor` for `jakarta.json.JsonObject`:

- **`get(target, property)`** — `((JsonObject) target).get(property)` →
  unwrap `JsonValue` to Java types. `JsonString` → String,
  `JsonNumber` → Integer/Long/Double (via `isIntegral()`),
  `JsonValue.TRUE/FALSE` → Boolean, `JsonValue.NULL` → null,
  `JsonObject` → returned as-is, `JsonArray` → returned as-is.
- **`set(target, property, value)`** — JSON-P's `JsonObject` is immutable.
  Build a new `JsonObject` via `Json.createObjectBuilder(original)`, add the
  new entry, rebuild. Store the replacement. This requires the accessor to
  hold a mutable reference or use a wrapper. **Design note:** this is a key
  difference from Jackson — JSON-P's immutability forces a different strategy.
  Options: (a) wrap JsonObject in a mutable holder, (b) throw on set.
  Recommendation: throw `UnsupportedOperationException` on set for JSON-P
  initially — JSON-P objects are typically read-only query targets. Document
  this as a known limitation.
- **`has(target, property)`** — `((JsonObject) target).containsKey(property)`.
- **`propertyNames(target)`** — `((JsonObject) target).keySet()`.

#### JsonPSchemaAdapter

Implements `SchemaAdapter<JsonObject>`. Same JSON Schema → TypeDescriptor
logic as `JacksonSchemaAdapter` but reads from JSON-P's `JsonObject` model
instead of Jackson's `JsonNode`.

#### JsonPDataAccessorProvider

```java
public class JsonPDataAccessorProvider implements DataAccessorProvider {
    @Override
    public void registerOn(MetaModel metaModel) {
        metaModel.registerAccessor(JsonObject.class, new JsonPDataAccessor());
    }
}
```

## Type coercion flow

```
JsonNode/JsonObject value
  → DataAccessor.get() unwraps primitives to Java types
  → coerceOrProxy() checks: is return type a registered trait?
    → YES: metaModel.findAccessor(value) != null?
      → YES: TraitProxy.create() wraps in proxy
      → NO: coerce() for numeric/string conversions
    → NO: coerce() for numeric/string conversions
```

Primitive unwrapping is format-specific (accessor layer).
Nested object proxying is format-independent (proxy layer).
This separation is what makes the abstraction pluggable.

## Collection handling

When a getter returns `List<T>` where T is a trait type:
- Jackson: `ArrayNode` → iterate elements, proxy each `ObjectNode`
- JSON-P: `JsonArray` → iterate elements, proxy each `JsonObject`

Enhancement to `coerceOrProxy`: when the method's return type is
`List<T>` (detected via `Method.getGenericReturnType()` →
`ParameterizedType`), and T maps to a registered trait type, iterate
the returned collection/array and proxy each element. Return an
unmodifiable `List<T>` of proxied elements. The accessor's `get()`
returns the raw array type (`ArrayNode`, `JsonArray`); `coerceOrProxy`
does the wrapping.

## Thread safety

ServiceLoader provider discovery uses `synchronized` on `AUTO_META_MODEL`
(consistent with existing `registerInterfaceTree` synchronization in
`TraitProxy`). Loading happens once on first `autoCast` call; subsequent
calls see the already-populated registry with no synchronization overhead.

## Module structure

```
mvel3-parent/
├── mvel3-core/              (SPI: DataAccessorProvider, generalized coerceOrProxy/autoCast)
├── mvel3-trait-bytebuddy/   (existing)
├── mvel3-trait-jackson/     (new: JacksonDataAccessor, JacksonSchemaAdapter)
└── mvel3-trait-jsonp/       (new: JsonPDataAccessor, JsonPSchemaAdapter)
```

Each trait module follows the `mvel3-trait-bytebuddy` pattern: depends on
`mvel3-core`, brings its own library dependency, provides a ServiceLoader
registration.

## Testing strategy

### Unit tests (per module)

Each module has its own `DataAccessorTest` verifying get/set/has/propertyNames
against realistic data:
- Employee records with nested address objects
- Inventory items with numeric fields and boolean flags
- Documents with arrays of child objects

### Integration tests (TCK)

End-to-end tests in each module demonstrating the full flow:
1. Parse JSON/YAML string → library-specific object
2. Cast to Java interface: `((Employee) jsonNode).getName()`
3. Navigate nested objects: `((Employee) jsonNode).getAddress().getCity()`
4. Modify values (Jackson): `((Employee) jsonNode).setName("updated")`
5. Schema-derived types: parse JSON Schema → register types → cast → access

Same scenarios against both Jackson and JSON-P to prove the abstraction
holds across genuinely different object models.

### Interpreted mode focus

These tests run in interpreted mode (the jq-replacement path). Compiled
mode over MetaModel types is issue #680 and not in scope.

## Impact on existing issues

- **#678 (YAML backing store)** — subsumed by this issue. Jackson covers
  YAML via `jackson-dataformat-yaml`. Should be closed as duplicate.
- **#676 (epic)** — this issue covers the JSON+YAML backing store child.
- **#680 (Pure MetaModel compiled mode)** — not affected; compiled mode
  support is a separate concern.

## References

- `mvel3-core/src/main/java/org/mvel3/trait/DataAccessor.java` — existing SPI
- `mvel3-core/src/main/java/org/mvel3/trait/SchemaAdapter.java` — existing schema SPI
- `mvel3-core/src/main/java/org/mvel3/trait/MetaModel.java` — accessor registry + findAccessor
- `mvel3-core/src/main/java/org/mvel3/trait/TraitProxy.java:54` — autoCast Map hardcoding
- `mvel3-core/src/main/java/org/mvel3/trait/AbstractTraitInvocationHandler.java:134` — coerceOrProxy Map hardcoding
- `mvel3-core/src/main/java/org/mvel3/trait/InterfaceSchemaAdapter.java` — existing schema adapter pattern
- `mvel3-trait-bytebuddy/pom.xml` — module structure precedent
- mvel/mvel#546 — trait foundation
- mvel/mvel#676 — parent epic
- mvel/mvel#545 — OOPath navigation

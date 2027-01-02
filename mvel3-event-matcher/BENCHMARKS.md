# Event Matcher Benchmarks

JMH benchmarks comparing MVEL's event matcher against Amazon Event Ruler.

## Running

```bash
# Full suite (all scenarios, all parameter combinations)
mvn test-compile exec:java -pl mvel3-event-matcher -Pbenchmark

# Single scenario
mvn test-compile exec:java -pl mvel3-event-matcher -Pbenchmark \
  -Dexec.args="-include exactMatch"

# Specific benchmark method
mvn test-compile exec:java -pl mvel3-event-matcher -Pbenchmark \
  -Dexec.args="-include exactMatch_streaming"
```

## Scenarios

### Head-to-head (MVEL vs Event Ruler)

| Scenario | What it tests | Rule count |
|---|---|---|
| Exact Match | Single-field exact value, scaling from 1 to 10k rules | `@Param` 1/100/1k/10k |
| Multi-field | 2-field nested JSON, 101 rules | 101 |
| Many Fields | 15-field event, rules on 2 fields | 101 |
| High Match Ratio | 95 of 100 rules match | 100 |
| Large Values | 200-char string values | 101 |
| Prefix | Isolated prefix matching | 100 |
| High Rule Count | Scaling to 50k rules | `@Param` 10k/50k |

### MVEL-only

These scenarios use predicate types Event Ruler does not support.

| Scenario | What it tests | Why MVEL-only |
|---|---|---|
| Mixed Predicates | exact + prefix + expression + regex | Expression and regex predicates |
| Regex | Isolated regex matching | Event Ruler has no regex support |
| Expression | Isolated expression predicates (`value > N`) | Event Ruler has no expression support |
| Where Clause | Structural pattern + where guard | Event Ruler has no where clause |
| Exact OR | Alternation values (`"a" \| "b" \| "c"`) | Different multi-value semantics |
| Rule Churn | Add rule + match interleaved | Tests dynamic recomputation |

### Structural stress (MVEL internal)

| Scenario | What it stresses | Details |
|---|---|---|
| Shared Prefix | Radix trie compression | 1000 rules with long shared URL prefixes |
| Adversarial Selectivity | Dynamic field reordering (#819) | 9 fields, most-selective last in registration |
| High Rule Count | BitSet scaling (#818) | 10k-50k rules, word-level set operations |

### Language-level

| Benchmark | Path | What it measures |
|---|---|---|
| `exactMatch_mvel` | Compiled `match()` expression | Runtime throughput through MVEL evaluator |
| `exactMatch_api` | `EventMatcher.match(json)` | Direct API throughput |

These two should show identical runtime throughput. Any measurable difference
indicates overhead in `MatchExpressionSupport` that needs fixing.

## Parser variants

Most scenarios benchmark both parser implementations:

- `_tree` — `JacksonEventParser` (tree model: parse JSON to Map, then match)
- `_streaming` — `StreamingEventParser` (token stream: parse and match in one pass)

The streaming parser has an additional optimisation: when no rules have `where`
clauses, it skips building the original nested Map entirely (flat-only fast path).

## Fairness notes

### `@Fork(0)`

Benchmarks run in the current JVM without forking. This is required because
`exec:java` runs benchmarks via `mvn exec:java -Pbenchmark`, and JMH's forked
process cannot reconstruct the Maven test classpath. JIT artifacts from earlier
benchmarks may contaminate later ones.

Mitigation: warmup iterations flush most JIT state. For publication-quality
results, run individual scenarios in separate JVM invocations.

### What is fair

- **JSON parsing** — both sides parse JSON strings. Neither pre-parses.
- **Rule registration** — both sides register rules in `@Setup`. Neither is benchmarked for registration speed (except Rule Churn).
- **Result types** — both return collections of matched rule identifiers.

### Event Ruler version

The pom.xml declares `event-ruler:2.3.0`. The benchmark runner prints both
MVEL and Event Ruler versions at startup.

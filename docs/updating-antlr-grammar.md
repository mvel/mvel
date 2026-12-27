# Updating the ANTLR Grammar

MVEL3's ANTLR grammar layers MVEL-specific rules on top of the upstream
Java grammar from [antlr/grammars-v4](https://github.com/antlr/grammars-v4/tree/master/java/java).

## Architecture

```
JavaLexer.g4      ← upstream verbatim, NEVER modified
JavaParser.g4     ← upstream verbatim, NEVER modified
Mvel3Lexer.g4     ← imports JavaLexer, adds MVEL tokens only
Mvel3Parser.g4    ← imports JavaParser, overrides rules that need MVEL additions
Mvel3ParserBase   ← base class with upstream predicate methods, adapted for Mvel3Parser
JavaParserBase    ← base class for standalone JavaParser (required by upstream grammar)
```

The upstream files are sacred. All MVEL customizations live in the Mvel3*
files. This means upstream grammar updates are a file replacement, not a merge.

## MVEL Overrides in Mvel3Parser.g4

These rules override the imported JavaParser rules:

| Rule | Why |
|------|-----|
| `literal` | Adds BigDecimalLiteral, BigIntegerLiteral, temporalLiteral |
| `expression` | Adds list/map creation, compact with, inline cast, null-safe, power operator |
| `statement` | Adds modifyStatement, withStatement |
| `formalParameters` | Accepts the list of parameters once, so that it can be read in one way only |
| `block` | Re-declared for ANTLR plugin convenience |

MVEL-only rules (not overrides): `mvelStart`, `mvelExpression`, `mvelCompilationUnit`,
`temporalLiteral`, `temporalLiteralChunk`, `listCreationLiteral`, `listElement`,
`mapCreationLiteral`, `mapEntry`, `modifyStatement`, `withStatement`,
`compactWithAssignment`.

## Update Procedure

### Step 1: Download upstream grammar

```bash
curl -sL https://raw.githubusercontent.com/antlr/grammars-v4/master/java/java/JavaParser.g4 \
  -o src/main/antlr4/org/mvel3/parser/antlr4/JavaParser.g4

curl -sL https://raw.githubusercontent.com/antlr/grammars-v4/master/java/java/JavaLexer.g4 \
  -o src/main/antlr4/org/mvel3/parser/antlr4/JavaLexer.g4
```

Drop them in verbatim. Do not modify.

### Step 2: Download upstream JavaParserBase

```bash
curl -sL https://raw.githubusercontent.com/antlr/grammars-v4/master/java/java/Java/JavaParserBase.java \
  -o /tmp/JavaParserBase.java
```

Compare against `src/main/java/org/mvel3/parser/antlr4/JavaParserBase.java`.
If upstream added new predicate methods, add them to both `JavaParserBase.java`
and `Mvel3ParserBase.java` (the latter references `Mvel3Parser` context classes
instead of `JavaParser`).

### Step 3: Check for breaking rule renames

Compare old and new `JavaParser.g4` for rule renames or removals. Focus on
rules that Mvel3Parser.g4 references:

- Rules used in MVEL overrides: check that `expression`, `statement`, `block`
  alternatives still reference valid imported rules
- `mvelCompilationUnit` references the top-level compilation rule (was renamed
  from `compilationUnit` to `compilationunit` in the JDK 23 update)
- Check if `parExpression` or similar convenience rules were added/removed

Update `Mvel3Parser.g4` overrides to match any renamed rules.

### Step 4: Update Mvel3Lexer.g4 if needed

Check if upstream added new tokens that conflict with MVEL tokens. The MVEL
lexer imports JavaLexer, so MVEL token definitions take precedence. But if
upstream adds a token with the same name as an MVEL token, verify the
semantics are compatible.

Currently shared tokens: `WITH` (Java module keyword + MVEL with statement).

### Step 5: Generate and compile

```bash
mvn generate-sources   # ANTLR generates parser classes
mvn compile            # Check for Java compilation errors
```

The ANTLR build warning `options ignored in imported grammar JavaParser` is
expected — the `superClass` option in `JavaParser.g4` is correctly ignored
because `Mvel3Parser.g4` sets its own `superClass = Mvel3ParserBase`.

### Step 6: Fix compilation errors

Common breakage patterns:

| Error | Cause | Fix |
|-------|-------|-----|
| `cannot find symbol: XxxContext` | Rule renamed upstream | Update references in visitor/converter code |
| `does not override method` | Visitor method for removed rule | Remove or rename the visitor method |
| `method not found on context` | Context accessor changed | Update accessor calls (e.g., `parExpression()` removed) |

The visitor/converter files to check:
- `Mvel3ToJavaParserVisitor.java`
- `mveltojavaparser/*.java` (CompilationUnitConverter, ParametersConverter, StatementConverter, SwitchConverter, TypeConverter)
- `mveltojavaparser/expressions/*.java`
- Test files referencing grammar constructs

### Step 7: Run tests

```bash
mvn test
```

All existing tests should pass. Any new upstream syntax features will need
new visitor methods and converter logic to produce JavaParser AST nodes.

## Checklist

- [ ] JavaParser.g4 replaced with upstream (verbatim, no modifications)
- [ ] JavaLexer.g4 replaced with upstream (verbatim, no modifications)
- [ ] JavaParserBase.java updated with any new predicate methods
- [ ] Mvel3ParserBase.java updated to match (using Mvel3Parser context classes)
- [ ] Mvel3Parser.g4 overrides updated for any rule renames/removals
- [ ] Mvel3Lexer.g4 checked for token conflicts
- [ ] `mvn generate-sources` succeeds
- [ ] `mvn compile` succeeds
- [ ] `mvn test` passes (no regressions)
- [ ] Commit references upstream grammar version (e.g., "JDK 23")

## History

| Date | From | To | Notes |
|------|------|----|-------|
| 2026-12-01 | Java 17 (mid-2023 fork) | JDK 23 (Aug 2025 upstream) | Full alignment with grammars-v4 HEAD. Added Mvel3ParserBase/JavaParserBase for predicates. Replaced parExpression with inline. |

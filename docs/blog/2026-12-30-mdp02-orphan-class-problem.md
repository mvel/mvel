---
layout: post
title: "The Orphan .class Problem"
date: 2026-12-30
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [incremental-compilation, compiler, cleanup]
---

# The Orphan .class Problem

MVEL3's incremental compiler tracks which `.class` files each source produces. When a source file is deleted or renamed, the compiler uses that list to clean up stale outputs. The problem: it only tracked top-level types.

javac doesn't just produce `Warehouse.class` for a file containing a `Warehouse` class. If `Warehouse` has an inner `Shelf` class, javac also produces `Warehouse$Shelf.class`. Nest deeper — `Warehouse$Shelf$Bin.class`. Enums, records, interfaces, annotations nested inside a class each get their own `$`-separated output file.

The `outputClassNames` field in `FileState` was built by iterating `CompilationUnit.getTypes()`, which returns only top-level `TypeDeclaration` nodes. Delete a source file with inner classes, and only the top-level `.class` files get cleaned up. The inner class files become orphans — invisible to the incremental state, sitting in the output directory indefinitely.

![Before/after: top-level-only tracking leaves orphans; recursive walk tracks all nested types](images/orphan-class-before-after.svg)

The fix is a recursive walk of the `TypeDeclaration` tree. Each member that is itself a `TypeDeclaration` contributes a `$`-separated name, mirroring javac's naming convention:

```java
public Set<String> outputClassNames() {
    Set<String> names = new HashSet<>();
    String prefix = packageName.isEmpty() ? "" : packageName + ".";
    for (TypeDeclaration<?> td : ast.getTypes()) {
        collectTypeNames(names, td, prefix);
    }
    return names;
}
```

The `instanceof TypeDeclaration<?>` check in `collectTypeNames` covers all subtypes — classes, interfaces, enums, records, and annotations — in a single pattern match. No special-casing needed.

I put the method on `MvelCompilationUnit` itself rather than as a utility. The record already holds `packageName()` and `ast()` — the two things needed to compute output names. Both call sites in `MvelProjectCompiler` (stale detection during recompilation, and state saving) now call `unit.outputClassNames()` instead of inlining the same top-level-only loop.

One scope boundary worth noting: anonymous classes (`Outer$1.class`) and local classes defined inside methods aren't covered. These would require tracking `ObjectCreationExpr` nodes and matching javac's numbering — fragile, and dependent on source order. For MVEL-generated code, named nested types are the realistic case. Anonymous class orphans remain a theoretical gap, but one that would need backend cooperation to close properly.

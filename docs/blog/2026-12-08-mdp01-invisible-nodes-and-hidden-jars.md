---
layout: post
title: "Invisible nodes and hidden jars"
date: 2026-12-08
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [lambda-cache, classloader, drlnameexpr, javac, javaparser]
---

# Invisible nodes and hidden jars

Two bugs today, both rooted in assumptions that don't hold at the boundary between MVEL's AST and standard JavaParser tooling.

## The ghost in the lambda key

Issue #599: `ARef.getSize(value)` and `BRef.getSize(value)` produce identical lambda cache keys, so the second expression silently returns the first one's compiled class. The transpiler generates correct Java — `ARef` and `BRef` are distinct in the source. But after normalization, the LambdaKey body for both reads `return .getSize();`. No scope. No argument. Identical.

The ANTLR4 parser creates `DrlNameExpr` nodes for identifiers, not standard `NameExpr`. `DrlNameExpr` extends `NameExpr` but overrides `accept()` to dispatch through `visitExtensionNode()`. JavaParser's default pretty printer — the one `toString()` uses — doesn't handle MVEL extension nodes. So `DrlNameExpr("ARef").toString()` returns `""`.

`LambdaUtils.createLambdaKeyFromMethodDeclaration` was calling `normalizedBody.toString()` to serialize the method body for the cache key. Every `DrlNameExpr` vanished. Class names, variable references from MVEL parsing — all invisible. The fix: use `PrintUtil.printNode()`, which uses a custom printer that handles MVEL extension nodes.

![DrlNameExpr collision: toString() vs PrintUtil](images/599-drlnameexpr-collision.svg)

The same `DrlNameExpr` bypass also meant the `VariableNameNormalizerVisitor` never renamed MVEL-parsed variable references. `visit(NameExpr)` was overridden but `visit(DrlNameExpr)` wasn't — and the visitor dispatch never falls through from an extension node to its parent type. Adding the override was the second half of the fix.

This is a pattern worth watching: any visitor that handles `NameExpr` and expects to cover all identifier references needs a `DrlNameExpr` override too, or the MVEL-parsed nodes slip through silently.

## Jars without doors

Issue #594: a custom `URLClassLoader` pointing at an external jar doesn't reach javac. The expression `EventRequest.Status.ACTIVE` — where `EventRequest` lives in `eventing-example.jar` — fails with "package does not exist".

The classloader is threaded through the entire pipeline correctly. It reaches both the JavaParser symbol solver (via `ClassLoaderTypeSolver`) and the in-memory javac (via `MemoryFileManager`). The symbol solver works fine — `loadClass()` finds the class by name. But `MemoryFileManager.findClassesInExternalJars()` relies on `classLoader.getResources(packageName)` to discover classes. This calls `getResources("org/drools/examples/eventing")`, which looks for a directory entry in the jar.

The jar doesn't have directory entries. Only `.class` files and `META-INF/MANIFEST.MF`. `getResources()` returns nothing. javac sees an empty package.

The fix: when the classloader is a `URLClassLoader`, extract its URLs and add them to the `StandardJavaFileManager`'s `CLASS_PATH`. javac's native jar scanning doesn't need directory entries — it opens the jar and enumerates all entries. The `findClassesInExternalJars` fallback remains for non-URLClassLoader classloaders.

There was a second problem in the same path. The MVELToJavaRewriter's `getMethod()` doesn't distinguish between property access and nested type access. `EventRequest.Status` looks like a field access on the `EventRequest` class — `Status` isn't a public field, but there's a `getStatus()` method, so the rewriter converts it to `EventRequest.getStatus().ACTIVE`. The fix: check `hasInternalType()` before looking for getters. If the name matches a nested class or enum, leave it alone.

Both fixes are small — the kind where the investigation takes ten times longer than the code change. The `DrlNameExpr` issue in particular was satisfying to track down: the generated source looked correct, the normalization logic looked correct, the key comparison looked correct. The bodies just happened to be identical because two classes of AST node have different serialization behaviour, and the wrong serializer was being used.

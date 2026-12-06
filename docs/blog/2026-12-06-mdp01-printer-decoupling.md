---
layout: post
title: "Cutting the Last Cord"
date: 2026-12-06
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, javaparser, visitor-pattern, decoupling, printer]
series: issue-533-decouple-fork-printer
---

# Cutting the Last Cord

The [multi-module restructure](2026-12-05-mdp06-multi-module-restructure.md) moved extension nodes, their MetaModel classes, and all the code generators out of the fork into MVEL3's own modules. But during that work I'd discovered something awkward: the fork's pretty printer still knew about every extension node type. `DefaultPrettyPrinterVisitor` had 29 visit methods for MVEL/DRL nodes, a 113-line instanceof cascade in `visitExtensionNode`, and 31 `import org.mvel3.*` statements. `ConcreteSyntaxModel` had 29 hardcoded `none()` stubs to pass its own completeness validation. As long as these remained, the fork couldn't compile without MVEL3 on the classpath — which defeated the purpose of moving the nodes out.

## Why it was there

This printer coupling predates the extension visitor architecture I built in earlier sessions. When extension nodes were first added to the fork, someone had to teach the fork's pretty printer how to print them. The solution at the time: add visit methods directly to `DefaultPrettyPrinterVisitor` with the actual printing logic, and wire `visitExtensionNode` as an instanceof cascade to dispatch to them. It worked, but it hardcoded every MVEL/DRL node type into the fork's core.

Meanwhile, MVEL3's `MVELPrintVisitor` — which extends `DefaultPrettyPrinterVisitor` — overrode every single one of these methods. The fork's implementations were completely shadowed. Dead code, carried along by inertia.

## What I removed

The fix was straightforward once I understood the full picture.

**From the fork:**
- Deleted all 29 extension visit methods and the instanceof cascade from `DefaultPrettyPrinterVisitor` — 463 lines gone
- Deleted all 29 `none()` stubs from `ConcreteSyntaxModel`
- Made `forClass()` tolerate extension nodes dynamically by checking `MetaModelRegistry` instead of requiring hardcoded entries

**In MVEL3:**
- Added `visitExtensionNode` to `MVELPrintVisitor` with its own instanceof cascade dispatching to its typed visit methods
- Cleaned out commented-out legacy code — dead `printTypeArgs`, `printArguments`, and `isBigX` methods that served no purpose

![Before/after printer dispatch](images/printer-decoupling.svg)

## The surprise

I expected this to be a clean deletion. Remove the fork methods, the generated visitor chain handles dispatch, everything works. Claude found otherwise during testing: `Node.toString()` uses `DefaultPrettyPrinter`, which creates a bare `DefaultPrettyPrinterVisitor` — not `MVELPrintVisitor`. When extension nodes called `accept()` on this visitor, they hit `visitExtensionNode`, which now fell through to `VoidVisitor`'s default: throw `UnsupportedOperationException`.

The symbol solver's `TypeExtractor` was one of the callers — it uses `Node.toString()` for error messages. Every extension node that appeared in a type resolution path crashed.

The fix: `DefaultPrettyPrinterVisitor` gets a no-op `visitExtensionNode` override. It has no extension type knowledge, so it can't print them — but silently skipping is better than crashing on `toString()`. The real printing dispatch lives in `MVELPrintVisitor`, which `PrintUtil.printNode()` uses.

The deeper point: `MVELPrintVisitor` was relying on the fork's DPPV to provide the instanceof cascade it needed for dispatch. It implemented `DrlVoidVisitor<Void>` (which declares the typed visit methods) but never overrode `visitExtensionNode` to dispatch to them. The fork was doing that work on its behalf. Once I added the cascade to `MVELPrintVisitor` itself, the coupling was genuinely broken — 2298 tests, zero regressions.

## What this opens

The fork's printer package now has zero `org.mvel3` references. Combined with the earlier work on visitors (#527-#528), MetaModel (#529-#530), and generators (#532), the extension node source files in the fork are now deletable. Nothing in the fork's own code references them. That's #525 — the clean reset — and it's the final step in minimising the fork diff for AST nodes.

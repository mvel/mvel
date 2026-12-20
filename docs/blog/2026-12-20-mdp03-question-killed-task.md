---
layout: post
title: "The question that killed the task"
date: 2026-12-20
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [testing, refactoring, class-literals]
series: issue-647-upgrade-tck-themed-tutorials
---

# The question that killed the task

*Continues the [TCK restructuring series](2026-12-20-mdp02-test-tree-cleanup.md).*

The last item on the #647 test cleanup was Batch D — consolidate duplicate test fixtures. `Foo`, `Bar`, `Base`, `Cheese`, `SampleBean`, `MyEnum`, `Thing` each existed twice: once in `org.mvel3`, once in `org.mvel3.test.res`. Same shape, same fields, different packages. The issue was filed as L/High.

The L/High rating came from one sentence in the issue: "hundreds of MVEL expression strings reference these variable names." If the classes move, the expressions break. That's the kind of estimate that survives unchallenged because it sounds plausible. Expressions like `"foo.bar.name"` litter the test suite — hundreds of them. Renaming would mean touching every one.

Except it wouldn't.

The expression `"foo.bar.name"` doesn't reference the class `Foo`. It references the map key `"foo"` — a string passed into `map.put("foo", new Foo())`. The class can be called anything. The map key stays `"foo"`. Moving `Foo` from `org.mvel3` to `org.mvel3.test.res` changes the Java import, not the expression.

![Before and after: how references actually resolve](images/2026-12-20-mdp03-class-literal-resolution.svg)

The entire codebase had exactly four expression strings that hardcoded a fully-qualified class name: a cast, an instanceof check, a static field access, and a generic type parameter. Four. Not hundreds.

And even those four didn't need hardcoded strings. Instead of `"foo instanceof org.mvel3.Foo"`, write `"foo instanceof " + Foo.class.getName()`. Now the compiler tracks the reference. If the class moves again, the string updates automatically. No stale references, ever.

The actual work: delete 7 duplicate files, let the IDE update imports across 42 files, convert 4 strings to class literal concatenation. The test count didn't change. The whole thing took one commit.

The issue was L/High because the analysis stopped at "expressions reference these names" without asking which names. The variable names in expressions are map keys — independent of class names. The class names in expressions were four strings. The rating was an artefact of not distinguishing between two kinds of reference that happen to use the same word.

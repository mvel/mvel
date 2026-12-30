---
layout: post
title: "Closing the Fuzzy Pipeline's Last Mile"
date: 2026-12-30
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [imperfect-reasoning, fuzzy, defuzzification, aggregation, jbang, script-engine]
---

# Closing the Fuzzy Pipeline's Last Mile

MVEL3's fuzzy reasoning has been able to fuzzify crisp inputs and reason over them in expressions since #610. `temperature#hot && humidity#humid` — readable, composable, works in both compiled and interpreted modes. But the pipeline was broken in half. Getting a crisp output back — the whole point of a fuzzy controller — required dropping to Java.

The gap was visible in the TCK. Theme 6 of `FuzzyTest` had a test called `defuzzify_centroid_climateControlFanSpeed` that evaluated `temperature#hot` in an MVEL expression, then immediately escaped to Java to call `Defuzzifier.centroid().defuzzify(List.of(outputActivation))`. The fuzzification was MVEL; the defuzzification was not. Same story for rule aggregation — `AggregationStrategy.max().aggregate(ruleOutputs)` existed as a Java API but couldn't be called from an MVEL expression.

The fix was straightforward once I saw it clearly: the Java API already supported the full pipeline. `FuzzyProfile.of(input, provider).defuzzify(Defuzzifier.centroid())` — that's one line. The classes were there, the methods were there, the types were on the classpath. What was missing was TCK tests proving the round-trip worked in MVEL expressions. No grammar changes, no transpiler changes — just import `FuzzyProfile`, `Defuzzifier`, and `AggregationStrategy` into the test's import set, and write expressions that call them.

![Fuzzy inference pipeline — before and after](images/fuzzy-pipeline-before-after.svg)

Along the way I completed the standard defuzzification method set. The original implementation (#649) had four methods — centroid, bisector, mean-of-maximum, and weighted average. The standard set has six. `SmallestOfMaximumDefuzzifier` and `LargestOfMaximumDefuzzifier` are trivial variants of the existing mean-of-maximum — same domain scan, different reduction. SOM tracks the first x that hits the maximum; LOM tracks the last. Together with MOM they bracket the maximum region: SOM ≤ MOM ≤ LOM, always. I added a test for that invariant.

The TCK tests now demonstrate the complete pipeline in pure MVEL:

```mvel
FuzzyProfile.of(temperature, fanSpeedProvider)
    .defuzzify(Defuzzifier.centroid())
```

A building climate control system fuzzifies a temperature reading against fan speed output sets (off, low, medium, high, full), then defuzzifies to get a crisp fan speed percentage. Hotter temperatures produce higher fan speeds — that's tested. All six defuzzification methods return valid results — tested. The SOM/MOM/LOM bracketing invariant holds — tested. Rule aggregation combines multiple rules targeting the same output set — tested across all four strategies.

## The JBang surprise

I started #803 expecting to register MVEL3 as a JBang script type via some extension SPI. Research into JBang's internals revealed there is no such SPI. Language support is hardcoded — `JavaSource`, `KotlinSource`, `GroovySource` are concrete subclasses with a closed `Type` enum and a fixed factory method. You can't add `.mvel` support externally.

![JBang integration — the revised approach](images/jbang-integration-approach.svg)

This shifted the design. Instead of "register as a JBang script type," the plan is now two pieces:

**#803 — MVEL3 side:** A `mvel3-runner` module with a JSR-223 `ScriptEngine` (standard JVM SPI, discoverable by any host) and a CLI runner (`java -jar mvel3-runner.jar script.mvel`). Direct bytecode backend by default for fast compilation. No JBang-specific code.

**#806 — JBang side:** Fork JBang, add `MvelSource extends Source` following the Kotlin/Groovy pattern, submit upstream once MVEL3 is published. This gives the full JBang experience — `jbang script.mvel` with `//DEPS`, auto-detection by extension, IDE plugin support.

The JSR-223 engine is valuable independently of JBang. Any JVM tool that supports the standard scripting API picks up MVEL3 automatically. The CLI runner works standalone without JBang at all. The fork is an investment in the best possible `jbang` experience, made practical by the fact that the internals (ScriptEngine, compilation pipeline) are already built.

One concern surfaced during design: the bytecode backend has ~33 sites where `IrBuilder` throws `UnsupportedConstructException` and falls back to the transpile (javac) path. For scripting, this fallback is tolerable — the user gets their result either way. But it shouldn't be accepted as permanent. Filed #805 to close the gaps and bring the bytecode backend to full parity.

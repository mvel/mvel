# Permuplate: groupId migration, CI setup, and alpha1 release

**Issue:** mvel/mvel#718
**Date:** 2026-12-23
**Status:** Draft

## Context

Permuplate was transferred from the Quarkiverse GitHub org to `mvel/permuplate`. It still carries Quarkiverse identity: groupId `io.quarkiverse.permuplate`, artifactIds prefixed `quarkus-permuplate-*`, Java package `io.quarkiverse.permuplate`, and parent POM `io.quarkiverse:quarkiverse-parent:21`. No build/test CI exists — only a Jekyll deploy-pages workflow.

MVEL3 needs Permuplate as a build-time Maven plugin dependency (#717). That requires a published artifact with the correct groupId.

## Deliverables

### 1. Identity migration

**GroupId:** `io.quarkiverse.permuplate` → `org.mvel.permuplate`

Consistent with MVEL3's own groupId (`org.mvel`). Permuplate is a general-purpose tool under the mvel org, not tied to a specific MVEL version.

**ArtifactIds:** Drop `quarkus-` prefix.

| Before | After |
|--------|-------|
| `quarkus-permuplate-parent` | `permuplate-parent` |
| `quarkus-permuplate-annotations` | `permuplate-annotations` |
| `quarkus-permuplate-core` | `permuplate-core` |
| `quarkus-permuplate-processor` | `permuplate-processor` |
| `quarkus-permuplate-maven-plugin` | `permuplate-maven-plugin` |
| `quarkus-permuplate-ide-support` | `permuplate-ide-support` |
| `quarkus-permuplate-test-support` | `permuplate-test-support` |
| `quarkus-permuplate-apt-examples` | `permuplate-apt-examples` |
| `quarkus-permuplate-mvn-examples` | `permuplate-mvn-examples` |

**Java package:** `io.quarkiverse.permuplate` → `org.mvel.permuplate`

Affects 315 Java files (185 src + 130 test) across 9 Maven modules. Directory structure moves from `io/quarkiverse/permuplate/` to `org/mvel/permuplate/`.

**IntelliJ plugin** (Gradle module, not in Maven reactor): same package rename, applied separately via IntelliJ refactoring.

**Parent POM:** Remove `io.quarkiverse:quarkiverse-parent:21` inheritance. `permuplate-parent` becomes a standalone POM retaining its own plugin version declarations (compiler 3.15.0, surefire 3.2.5).

**Version:** `1.0.0-alpha1`

### 2. CI setup

**Build workflow** (`.github/workflows/build.yml`):
- Trigger: push to `main`, pull requests targeting `main`
- Matrix: JDK 17, latest Maven
- Steps: checkout, setup-java, `mvn clean verify`
- Existing `deploy-pages.yml` unchanged

**Release workflow** (`.github/workflows/release.yml`):
- Trigger: `workflow_dispatch` with version input
- Steps: checkout, setup-java, set version, `mvn deploy` to GitHub Packages
- Requires `GITHUB_TOKEN` with `packages:write` permission

### 3. Alpha1 release

**Target registry:** GitHub Packages (`https://maven.pkg.github.com/mvel/permuplate`)

**Distribution management** in parent POM:
```xml
<distributionManagement>
    <repository>
        <id>github</id>
        <url>https://maven.pkg.github.com/mvel/permuplate</url>
    </repository>
</distributionManagement>
```

**Consuming from MVEL3:** Add GitHub Packages repository to MVEL3's POM or settings.xml so `permuplate-maven-plugin` resolves during `generate-sources`.

## Execution order

1. Clone repo locally, create feature branch
2. Package rename via IntelliJ refactoring (`io.quarkiverse.permuplate` → `org.mvel.permuplate`)
3. POM updates: groupId, artifactIds, parent removal, version, distributionManagement
4. IntelliJ plugin: package rename + dependency coordinate updates in `build.gradle`
5. Build verification: `mvn clean install`
6. Add CI workflows
7. Push, verify CI green
8. Tag and release `1.0.0-alpha1` via release workflow

## Out of scope

- Maven Central publishing (future, post-alpha)
- MVEL3's own `org.mvel3` → `org.mvel` package rename (#719 — separate issue)
- Shared `org.mvel` parent POM (premature — revisit when a third project exists)

## References

- mvel/mvel#718 — this issue
- mvel/mvel#717 — blocked by this; adopt Permuplate for arity-varied types
- mvel/mvel#719 — MVEL3 package rename (filed during this design)
- Permuplate CLAUDE.md, ARCHITECTURE.md, pom.xml — current state
- MVEL3 pom.xml — groupId `org.mvel` precedent

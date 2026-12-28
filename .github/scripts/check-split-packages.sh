#!/usr/bin/env bash
# Fails when a package is in more than one of our jars, those of our fork of JavaParser included. On the
# module path Java does not start then, and on the classpath a class that is in two jars is taken from
# whichever comes first. The tests run on the classpath, so they do not notice.
#
# Run it after "mvn verify" or "mvn package", from the root of the project.
set -euo pipefail

repository="${1:-$HOME/.m2/repository}"
version=$(sed -n 's:.*<javaparser.version>\(.*\)</javaparser.version>.*:\1:p' pom.xml)

jars=()
for module in $(sed -n 's:.*<module>\(.*\)</module>.*:\1:p' pom.xml); do
    found=0
    for jar in "$module"/target/*.jar; do
        case "$jar" in *-sources.jar | *-tests.jar | *-javadoc.jar) continue ;; esac
        [[ -f "$jar" ]] && jars+=("$jar") && found=1
    done
    if (( ! found )); then
        echo "::error::No jar in $module/target: build the project first"
        exit 1
    fi
done
for artifact in javaparser-core javaparser-symbol-solver-core; do
    jar="$repository/org/mvel/javaparser/$artifact/$version/$artifact-$version.jar"
    if [[ ! -f "$jar" ]]; then
        echo "::error::$jar is missing"
        exit 1
    fi
    jars+=("$jar")
done

# The JVM lists all modules, and below a module what is wrong with it.
if ! result=$(java --module-path "$(IFS=:; echo "${jars[*]}")" --validate-modules 2>&1); then
    echo "::error::Our jars do not work together on the module path"
    grep -B1 '^ ' <<< "$result" || echo "$result"
    exit 1
fi
echo "No package is in two of our ${#jars[@]} jars"

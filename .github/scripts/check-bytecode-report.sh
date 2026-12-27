#!/usr/bin/env bash
# Reads what -Dmvel3.bytecode.report wrote during a test run with -Dmvel3.bytecode=prefer, and shows it in
# the summary of the job.
#
# In prefer mode a class that the JVM refuses is compiled again by javac, so the tests pass although the
# backend is at fault. This script fails then, and also when there is no report or nothing was compiled
# straight to bytecode, because the run has tested nothing.
set -euo pipefail

report="${1:?usage: check-bytecode-report.sh <report file>}"
summary="${GITHUB_STEP_SUMMARY:-/dev/stdout}"

if [[ ! -s "$report" ]]; then
    echo "::error::No bytecode report at $report: the tests did not run with the backend on"
    exit 1
fi

# Every test JVM appends one line of counts, followed by the reasons.
counts='^compiled straight to bytecode: ([0-9]+) of ([0-9]+); handed to javac: ([0-9]+) \(javac compiled ([0-9]+) and rejected ([0-9]+)\); refused by the JVM: ([0-9]+)'
direct=0 total=0 gaps=0 invalid=0 refused=0
while IFS= read -r line; do
    if [[ "$line" =~ $counts ]]; then
        direct=$((direct + BASH_REMATCH[1]))
        total=$((total + BASH_REMATCH[2]))
        gaps=$((gaps + BASH_REMATCH[4]))
        invalid=$((invalid + BASH_REMATCH[5]))
        refused=$((refused + BASH_REMATCH[6]))
    fi
done < "$report"

{
    echo "### Direct bytecode backend"
    echo
    echo "| Units | Straight to bytecode | javac compiled instead | Rejected by javac too | Refused by the JVM |"
    echo "|---|---|---|---|---|"
    echo "| $total | $direct | $gaps | $invalid | $refused |"
} >> "$summary"

if (( direct == 0 )); then
    echo "::error::Nothing was compiled straight to bytecode"
    exit 1
fi
if (( refused > 0 )); then
    echo "::error::The JVM refused $refused units that the backend produced. javac compiled them again, so no test failed"
    grep -F 'rejected by the JVM:' "$report" || true
    exit 1
fi

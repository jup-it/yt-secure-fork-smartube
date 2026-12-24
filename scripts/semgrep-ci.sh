#!/bin/sh
# Run from the repository root inside the pinned Semgrep image.
set -eu

report=${1:-security-reports/semgrep.json}
mkdir -p "$(dirname "$report")"

# Exclude test source sets and dedicated test modules, never production by filename.
status=0
semgrep scan --config security/semgrep.yml --config p/security-audit \
    --exclude '**/src/test/**' \
    --exclude '**/src/testShared/**' \
    --exclude '**/src/androidTest/**' \
    --exclude 'SharedModules/sharedtests/**' \
    --exclude 'exoplayer-amzn-2.10.6/testutils/**' \
    --exclude 'exoplayer-amzn-2.10.6/testutils_robolectric/**' \
    --exclude 'exoplayer-amzn-2.10.6/playbacktests/**' \
    --max-target-bytes 8388608 --metrics off --error --timeout 60 --timeout-threshold 0 \
    --json --output "$report" . || status=$?

if [ ! -s "$report" ]; then
    echo "Semgrep did not produce a report" >&2
    exit 2
fi

# Preserve the report and distinguish incomplete coverage from security findings.
python3 - "$report" <<'PY'
import json
import sys

with open(sys.argv[1], encoding="utf-8") as report_file:
    report = json.load(report_file)

errors = report.get("errors")
results = report.get("results")
if not isinstance(errors, list) or not isinstance(results, list):
    print("Semgrep report has an unexpected format", file=sys.stderr)
    sys.exit(2)
if errors:
    print(f"Semgrep coverage incomplete: {len(errors)} errors (report retained)", file=sys.stderr)
    sys.exit(2)
print(f"Semgrep completed without rule execution errors: {len(results)} findings")
PY

exit "$status"

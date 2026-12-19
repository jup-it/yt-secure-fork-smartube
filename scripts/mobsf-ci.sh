#!/usr/bin/env bash
set -euo pipefail
apk=${1:?APK required}
name="ytsecure-mobsf-${GITHUB_RUN_ID:-$$}"
key=$(openssl rand -hex 32)
echo "::add-mask::$key"
mkdir -p security-reports
trap 'docker rm -f "$name" >/dev/null 2>&1 || true' EXIT
docker run -d --name "$name" -p 127.0.0.1:8000:8000 -e MOBSF_API_KEY="$key" opensecurity/mobile-security-framework-mobsf:v4.7.1@sha256:1b45341273da0e3e520a979903b5c75a5814d165e31e3093fe20540ae70dec96 >/dev/null
for attempt in {1..60}; do
  if curl -fsS -o /dev/null http://127.0.0.1:8000/; then break; fi
  sleep 5
done
base=http://127.0.0.1:8000/api/v1
hash=$(curl -fsS -H "Authorization: $key" -F "file=@$apk" "$base/upload" | jq -er .hash)
curl -fsS --max-time 900 -H "Authorization: $key" -d "hash=$hash" "$base/scan" > security-reports/mobsf-scan.json
curl -fsS -H "Authorization: $key" -d "hash=$hash" "$base/report_json" > security-reports/mobsf.json
jq -e 'type == "object" and (.error | not)' security-reports/mobsf.json >/dev/null

# Fail if the report is incomplete or contains unresolved high-severity findings.
jq -e '(.appsec.high | type == "array" and length == 0)' security-reports/mobsf.json >/dev/null

#!/usr/bin/env bash
set -euo pipefail
mkdir -p security-reports
name="ytsecure-sonar-${GITHUB_RUN_ID:-$$}"
trap 'docker logs --tail 200 "$name" > security-reports/sonarqube-server.log 2>&1 || true; docker rm -f "$name" >/dev/null 2>&1 || true' EXIT
# An isolated, disposable server with loopback-only access and no repo credentials.
sudo sysctl -w vm.max_map_count=524288 >/dev/null
docker run -d --name "$name" -p 127.0.0.1:9000:9000 -e SONAR_ES_BOOTSTRAP_CHECKS_DISABLE=true -e 'SONAR_CE_JAVAOPTS=-Xmx2G -Xms512m' sonarqube:community@sha256:823d10b1fb7b1524c9abd339f13caefbe52a5d1e26f5b3d436099b0aa7e941dc >/dev/null
for attempt in {1..90}; do
  if curl -fsS http://127.0.0.1:9000/api/system/status | jq -e '.status == "UP"' >/dev/null; then break; fi
  sleep 5
done
curl -fsS http://127.0.0.1:9000/api/system/status | jq -e '.status == "UP"' >/dev/null
password="Yt!$(openssl rand -hex 24)7"
echo "::add-mask::$password"
# The initial administrator is the documented default for a newly created container.
curl -fsS -u admin:admin -X POST http://127.0.0.1:9000/api/users/change_password --data-urlencode login=admin --data-urlencode previousPassword=admin --data-urlencode "password=$password" >/dev/null
token=$(curl -fsS -u "admin:$password" -X POST http://127.0.0.1:9000/api/user_tokens/generate --data-urlencode name=ytsecure-ci | jq -er .token)
echo "::add-mask::$token"
binaries=$(find smarttubetv common MediaServiceCore SharedModules/sharedutils -type d \( -path '*/javac/ststableRelease/classes' -o -path '*/kotlin-classes/ststableRelease' -o -path '*/javac/release/classes' -o -path '*/kotlin-classes/release' \) -print | paste -sd,)
test -n "$binaries"
set +e
docker run --rm --network host -u "$(id -u):$(id -g)" -e SONAR_USER_HOME=/tmp/.sonar -e SONAR_HOST_URL=http://127.0.0.1:9000 -e SONAR_TOKEN="$token" -v "$PWD:/usr/src" sonarsource/sonar-scanner-cli:latest@sha256:8bb84373f00346f9a579adb7ccb2999f8cd050ab7167fa9ae08a16069de03c84 -Dsonar.projectKey=yt-secure -Dsonar.sources=smarttubetv/src/main,common/src/main,MediaServiceCore/youtubeapi/src/main,SharedModules/sharedutils/src/main -Dsonar.java.binaries="$binaries" -Dsonar.qualitygate.wait=true -Dsonar.scm.disabled=true
scan_status=$?
set -e
curl -fsS -H "Authorization: Bearer ${token}" 'http://127.0.0.1:9000/api/qualitygates/project_status?projectKey=yt-secure' > security-reports/sonarqube-quality-gate.json || true
curl -fsS -H "Authorization: Bearer ${token}" 'http://127.0.0.1:9000/api/ce/activity?component=yt-secure' > security-reports/sonarqube-ce.json || true
exit "$scan_status"

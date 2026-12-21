#!/usr/bin/env bash
# Launch test: starts Minecraft with Stray under a virtual display (software OpenGL), waits for
# it to load, initializes every Stray class, draws the Stray menu and HUD editor, then quits.
# Passes only if the game wrote "OK". Usage: scripts/smoke-test.sh [minecraft version ...]
# Needs xvfb and Mesa (Ubuntu: apt-get install -y xvfb libgl1-mesa-dri mesa-vulkan-drivers).
set -u
cd "$(dirname "$0")/.."
VERSIONS=("$@")
if [ ${#VERSIONS[@]} -eq 0 ]; then
	VERSIONS=($(ls versions))
fi
STATUS=0
# Prepare every run folder, then start all the versions in one Gradle call so the games
# launch side by side (org.gradle.parallel runs the projects' tasks at the same time).
TASKS=()
LOG=$(mktemp)
for MC in "${VERSIONS[@]}"; do
	RUN="versions/$MC/run-smoke"
	mkdir -p "$RUN"
	rm -f "$RUN/smoke-test-result.txt"
	rm -rf "$RUN/crash-reports" "$RUN/logs/latest.log"
	rm -rf "$RUN/saves"
	printf 'onboardAccessibility:false\nnarrator:0\nsoundCategory_master:0.0\nrenderDistance:2\nsimulationDistance:5\n' > "$RUN/options.txt"
	TASKS+=(":$MC:runSmokeTest")
done
echo "== smoke test: starting Minecraft ${VERSIONS[*]}"
timeout 900 xvfb-run -a -s "-screen 0 1280x720x24" ./gradlew "${TASKS[@]}" --parallel --continue --console=plain -q > "$LOG" 2>&1
CODE=$?
for MC in "${VERSIONS[@]}"; do
	RUN="versions/$MC/run-smoke"
	cp "$LOG" "$RUN/smoke-test.log"
	echo "== smoke test: Minecraft $MC"
	RESULT=$(cat "$RUN/smoke-test-result.txt" 2>/dev/null)
	if [ "$(head -1 <<<"$RESULT")" = "OK" ]; then
		echo "   passed"
		continue
	fi
	STATUS=1
	echo "   FAILED (exit $CODE)"
	[ -n "$RESULT" ] && echo "$RESULT"
	if ls "$RUN"/crash-reports/*.txt >/dev/null 2>&1; then
		echo "--- crash report"
		sed -n '1,60p' "$(ls -t "$RUN"/crash-reports/*.txt | head -1)"
	elif [ ! -f "$RUN/logs/latest.log" ]; then
		echo "--- the game never started; Gradle said:"
		grep -v "^\s*at \|^Picked up" "$RUN/smoke-test.log" | tail -25
	else
		echo "--- end of the game log"
		grep -n "Smoke test\|ERROR\|Exception\|Caused by" "$RUN/logs/latest.log" 2>/dev/null | grep -v "authlib\|Realms\|user properties\|minecraftservices" | tail -40
		[ $CODE -eq 124 ] && echo "(timed out after 15 minutes)"
	fi
done
exit $STATUS

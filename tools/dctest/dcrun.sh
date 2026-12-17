#!/bin/sh
# dcrun.sh NAME [gradle -P args...] : one run of the Dreamcraft test client (Xvfb started and stopped here).
# Output: $OUT/NAME.log (gradle + game log), screenshots are moved from the run dir to $OUT/NAME/.
# DC_DISPLAY: the Xvfb display number (default 96), so two checkouts can run one game each. DC_SCREEN: the Xvfb screen
# (default 1920x1080x24; 2560x1440x24 for screenshots at 1440p). DC_XMX: the client heap (default 5G).
# Needs Java 25 (JAVA_HOME or /opt/jdk25/jdk-25*), Xvfb and Mesa EGL (apt-get install -y libegl1 libegl-mesa0:
# without EGL the game finds no GLX visual on Xvfb and hangs). Run it under the build lock, one game at a time.
HERE=$(cd "$(dirname "$0")" && pwd)
OUT=${DC_OUT:-${SP:-/tmp}/dcrun}
NAME=$1; shift
[ -n "$JAVA_HOME" ] && [ -x "$JAVA_HOME/bin/java" ] && "$JAVA_HOME/bin/java" -version 2>&1 | grep -q '"25' || JAVA_HOME=$(ls -d /opt/jdk25/jdk-25* | head -1)
export JAVA_HOME PATH=$JAVA_HOME/bin:$PATH
cd "$HERE"
RUN=$HERE/build/run/client
mkdir -p "$OUT/$NAME" "$RUN/screenshots"
ls "$RUN/screenshots" > "$OUT/$NAME.before" 2>/dev/null
Xvfb :${DC_DISPLAY:-96} -screen 0 ${DC_SCREEN:-1920x1080x24} >/dev/null 2>&1 &
XPID=$!
sleep 2
DISPLAY=:${DC_DISPLAY:-96} SDL_VIDEO_FORCE_EGL=1 timeout ${DC_TIMEOUT:-1500} sh ./gradlew --no-daemon -q runPack -Pxmx=${DC_XMX:-5G} "$@" > "$OUT/$NAME.log" 2>&1
echo "exit $?" >> "$OUT/$NAME.log"
kill $XPID 2>/dev/null
cp "$RUN/logs/latest.log" "$OUT/$NAME.latest.log" 2>/dev/null
ls "$RUN/screenshots" | grep -vxF -f "$OUT/$NAME.before" | while read f; do mv "$RUN/screenshots/$f" "$OUT/$NAME/"; done
echo done $NAME

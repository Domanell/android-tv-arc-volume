#!/usr/bin/env bash
# Compiles and runs every *Test class in test/ on the JDK, without the Android SDK or a device.
# Stops with an error if one of them fails. build.sh runs it before each build.
#
# Usage: bash test.sh
set -euo pipefail

cd "$(dirname "$0")"

out=build/test
rm -rf "$out"
mkdir -p "$out/classes"

# -sourcepath pulls in only the app classes the tests use; those must not need Android.
find test -name '*.java' > "$out/sources.txt"
javac --release 8 -Xlint:-options -encoding UTF-8 -sourcepath src -d "$out/classes" "@$out/sources.txt"

failed=0
while read -r source; do
    class="${source#test/}"
    class="${class%.java}"
    if ! java -cp "$out/classes" "${class//\//.}"; then
        echo "FAILED: $source" >&2
        failed=1
    fi
done < <(grep 'Test\.java$' "$out/sources.txt" | sort)

if [ "$failed" != 0 ]; then
    echo "Tests failed" >&2
    exit 1
fi
echo "All tests passed"

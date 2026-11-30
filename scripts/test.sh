#!/usr/bin/env bash
# Compiles main + test sources with plain javac and runs the self-contained test suite.
set -euo pipefail
cd "$(dirname "$0")/.."

rm -rf build/test-classes
mkdir -p build/test-classes
find src/main/java src/test/java -name '*.java' > build/test-sources.txt
javac --release 21 -encoding UTF-8 -d build/test-classes @build/test-sources.txt
cp -R src/main/resources/. build/test-classes/

java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp build/test-classes dev.careerpath.SelfTest

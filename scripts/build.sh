#!/usr/bin/env bash
# Builds the backend with plain javac (no Maven or external libraries needed) into build/careerpath.jar
set -euo pipefail
cd "$(dirname "$0")/.."

rm -rf build/classes
mkdir -p build/classes
find src/main/java -name '*.java' > build/sources.txt
javac --release 21 -encoding UTF-8 -Xlint:all -d build/classes @build/sources.txt
cp -R src/main/resources/. build/classes/

jar --create --file build/careerpath.jar --main-class dev.careerpath.App -C build/classes .
echo "Built build/careerpath.jar"

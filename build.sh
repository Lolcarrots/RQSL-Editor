#!/bin/bash
set -e
cd "$(dirname "$0")"
rm -rf build/classes
mkdir -p build/classes
javac --release 17 -encoding UTF-8 -Xlint:all -Xlint:-serial -Xlint:-options -d build/classes src/rqsleditor/*.java
mkdir -p build/classes/rqsleditor/icons
cp icons/rqsl-*.png build/classes/rqsleditor/icons/
printf 'Main-Class: rqsleditor.Main\nAdd-Opens: java.desktop/sun.awt.X11\n' > build/manifest.txt
jar cfm rqsl-editor.jar build/manifest.txt -C build/classes .
echo "built rqsl-editor.jar"

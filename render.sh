#!/bin/sh
# Draws the screens to build/shots and redraws the launcher icon, without a camera.
set -eu
cd "$(dirname "$0")"
out=build/render
rm -rf "$out" && mkdir -p "$out"
src=src/main/java/org/openpmca/filmlab
javac -nowarn -d "$out" tests/desktop/android/graphics/*.java tests/desktop/*.java \
    $src/Film.java $src/Scene.java $src/Rolls.java $src/Lab.java
java -Djava.awt.headless=true -cp "$out" Render build/shots src/main/res/drawable/ic_launcher.png

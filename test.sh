#!/bin/sh
# Host tests. Needs a JDK; the Android classes are replaced by the desktop ones in tests/desktop.
set -eu
cd "$(dirname "$0")"
out=build/test
rm -rf "$out" && mkdir -p "$out"
src=src/main/java/org/openpmca/filmlab
javac -nowarn -d "$out" tests/desktop/android/graphics/*.java \
    $src/Film.java $src/Scene.java $src/Rolls.java $src/Lab.java tests/FilmLabTest.java
java -ea -cp "$out" org.openpmca.filmlab.FilmLabTest

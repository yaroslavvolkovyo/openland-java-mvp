#!/usr/bin/env bash
# Сборка и запуск без Maven: нужен только JDK 17+.
set -e
cd "$(dirname "$0")"
mkdir -p out
javac -encoding UTF-8 -d out src/main/java/openland/*.java
exec java -cp out openland.Main "$@"

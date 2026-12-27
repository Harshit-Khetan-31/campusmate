#!/bin/sh
# Runs Maven inside the Docker build. One failed library download used to fail the whole deploy on Render, so:
# try Maven Central twice, then Google's public copy of it. A real compile error fails all three times and stops the build.
opts="-q -B -Daether.connector.connectTimeout=10000 -Daether.connector.requestTimeout=60000"
./mvnw $opts "$@" && exit 0
echo "== Maven failed (often a download problem). Trying again in 10 seconds."
sleep 10
./mvnw $opts -U "$@" && exit 0
echo "== Failed again. Last try, with Google's copy of Maven Central."
export MVNW_REPOURL=https://maven-central.storage-download.googleapis.com/maven2
exec ./mvnw $opts -U -s .mvn/google-mirror.xml "$@"

#!/usr/bin/env bash
set -euo pipefail

if [[ -z "${VERCEL_JDK_HOME:-}" ]]; then
    temp_jdk=$(mktemp -d)
    trap 'rm -rf "$temp_jdk"' EXIT
    curl --fail --silent --show-error --location --retry 3 \
        https://corretto.aws/downloads/latest/amazon-corretto-17-x64-linux-jdk.tar.gz \
        --output "$temp_jdk/jdk.tar.gz"
    tar -xzf "$temp_jdk/jdk.tar.gz" -C "$temp_jdk" --strip-components=1
    export JAVA_HOME="$temp_jdk"
else
    export JAVA_HOME="$VERCEL_JDK_HOME"
fi
export PATH="$JAVA_HOME/bin:$PATH"

./mvnw -B -ntp -DskipTests package
mkdir -p vercel-runtime
jlink --add-modules java.se,jdk.crypto.ec,jdk.unsupported,jdk.zipfs,jdk.charsets \
    --strip-debug --no-man-pages --no-header-files --compress=2 --output vercel-runtime/jre
cp target/nyc-community-work-shifts-0.1.0-SNAPSHOT.jar vercel-runtime/app.jar

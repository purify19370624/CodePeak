#!/bin/sh
set -e

# Build the jar on the host (requires JDK 17+), then bake it into the image.
# shortcut: image tag is fixed; upgrade when versioning or a CI registry is needed.
cd "$(dirname "$0")/../code-leap-server"
mvn -q clean package -DskipTests
docker build -t code-leap-server:local .

#!/usr/bin/env sh
set -eu

MAVEN_VERSION=3.9.11
BASE_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
DIST_DIR="$BASE_DIR/.mvn/wrapper/dists"
MAVEN_HOME="$DIST_DIR/apache-maven-$MAVEN_VERSION"
MAVEN_CMD="$MAVEN_HOME/bin/mvn"
MAVEN_ZIP="$DIST_DIR/apache-maven-$MAVEN_VERSION-bin.zip"

if [ ! -x "$MAVEN_CMD" ]; then
  mkdir -p "$DIST_DIR"
  MAVEN_URL=$(sed -n 's/^distributionUrl=//p' "$BASE_DIR/.mvn/wrapper/maven-wrapper.properties")
  if [ -z "$MAVEN_URL" ]; then
    echo "distributionUrl is missing from .mvn/wrapper/maven-wrapper.properties" >&2
    exit 1
  fi
  if command -v curl >/dev/null 2>&1; then
    curl -fsSL "$MAVEN_URL" -o "$MAVEN_ZIP"
  elif command -v wget >/dev/null 2>&1; then
    wget -q "$MAVEN_URL" -O "$MAVEN_ZIP"
  else
    echo "curl or wget is required to download Maven" >&2
    exit 1
  fi
  unzip -q "$MAVEN_ZIP" -d "$DIST_DIR"
  chmod +x "$MAVEN_CMD"
fi

exec "$MAVEN_CMD" "$@"

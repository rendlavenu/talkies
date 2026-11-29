#!/bin/bash
# Syncs our fork with upstream rajupp/talkies
set -euo pipefail

HERE="$(cd "$(dirname "$0")/.." && pwd)"
cd "$HERE"

# Ensure JAVA_HOME and ANDROID_HOME are set
if [ -z "${JAVA_HOME:-}" ]; then
  for candidate in /home/broken/.local/share/jdk-21 /usr/lib/jvm/java-21* /usr/lib/jvm/java-17* /opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home; do
    if [ -d "$candidate" ]; then export JAVA_HOME="$candidate"; break; fi
  done
fi
if [ -z "${ANDROID_HOME:-}" ]; then
  for candidate in /data/myWorld/android-build-env/android-sdk "$HOME/Android/Sdk" /opt/homebrew/share/android-commandlinetools; do
    if [ -d "$candidate" ]; then export ANDROID_HOME="$candidate"; break; fi
  done
fi

echo "== Fetching upstream updates..."
git fetch upstream --tags

CURRENT_BRANCH="$(git rev-parse --abbrev-ref HEAD)"
UPSTREAM_HASH="$(git rev-parse upstream/main)"
BASE_HASH="$(git merge-base HEAD upstream/main)"

if [ "$UPSTREAM_HASH" = "$BASE_HASH" ]; then
    echo "== Already up to date with upstream/main ($UPSTREAM_HASH)"
    exit 0
fi

echo "== New upstream commits found:"
git log --oneline HEAD..upstream/main

echo "== Rebasing our patches on top of upstream/main..."
git rebase upstream/main

echo "== Verifying release build..."
./gradlew -q assembleRelease

echo "== Rebase successful! Our fork is cleanly synced with upstream."

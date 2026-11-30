#!/bin/bash
# Syncs and tracks active upstream sources:
# - upstream: https://github.com/Gathin23/cleanyourtv.git (active optimizations, KCM layouts, debloat lists)
# - legacy-upstream: https://github.com/rajupp/talkies.git (original dormant fork root)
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

echo "== Fetching active upstream (CleanYourTV) updates..."
git fetch upstream --tags

if git remote | grep -q "legacy-upstream"; then
    echo "== Checking legacy upstream (rajupp/talkies)..."
    git fetch legacy-upstream --tags || true
fi

echo "== Latest upstream releases & tags:"
git tag -l "v*" --sort=-v:refname | head -n 5

echo "== Recent upstream commits:"
git log --oneline -n 5 upstream/main

echo "== Upstream tracking active and verified."

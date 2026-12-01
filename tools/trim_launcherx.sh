#!/usr/bin/env bash
# Trim Google TV stock launcher (launcherx) background footprint while keeping it
# enabled for Google Assistant (katniss) voice result rendering.
# Safe, non-root, persistent across reboots via Android AppOps.
set -euo pipefail

TV_HOST="${TV_HOST:-192.168.1.77:5555}"
PKG="com.google.android.apps.tv.launcherx"
KATNISS="com.google.android.katniss"

echo "Connecting to $TV_HOST..."
adb connect "$TV_HOST" >/dev/null || true

echo "Ensuring launcherx and katniss are enabled for Assistant rendering..."
adb -s "$TV_HOST" shell "pm enable $PKG" >/dev/null
adb -s "$TV_HOST" shell "pm enable $KATNISS" >/dev/null

echo "Locking down $PKG background execution, wakelocks, foreground services & overlays..."
for op in \
    RUN_IN_BACKGROUND \
    RUN_ANY_IN_BACKGROUND \
    START_FOREGROUND \
    WAKE_LOCK \
    SYSTEM_ALERT_WINDOW \
    ACCESS_NOTIFICATIONS
do
    adb -s "$TV_HOST" shell "cmd appops set $PKG $op ignore"
done

echo "Restoring Katniss as VoiceInteractionService..."
adb -s "$TV_HOST" shell "settings put secure assistant $KATNISS/.search.serviceapi.KatnissVoiceInteractionService"
adb -s "$TV_HOST" shell "settings put secure voice_interaction_service $KATNISS/.search.serviceapi.KatnissVoiceInteractionService"

echo "Stopping idle $PKG processes (reclaims ZRAM/RAM immediately)..."
adb -s "$TV_HOST" shell "am force-stop $PKG"

echo ""
echo "=== Verification ==="
echo "Active $PKG processes (should be empty):"
adb -s "$TV_HOST" shell "ps -A | grep launcherx || echo '  (none running - 0 MB)'"
echo ""
echo "AppOps policy:"
adb -s "$TV_HOST" shell "cmd appops get $PKG" | grep -E "RUN_IN_BACKGROUND|RUN_ANY_IN_BACKGROUND|START_FOREGROUND|WAKE_LOCK|SYSTEM_ALERT_WINDOW" || true
echo ""
echo "Memory summary:"
adb -s "$TV_HOST" shell "free -m"

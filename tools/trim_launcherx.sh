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

echo "Restricting Airtel Xstream (tv.airtel.xstream.tvapp) background execution..."
for op in RUN_IN_BACKGROUND RUN_ANY_IN_BACKGROUND WAKE_LOCK START_FOREGROUND; do
    adb -s "$TV_HOST" shell "cmd appops set tv.airtel.xstream.tvapp $op ignore" 2>/dev/null || true
done
adb -s "$TV_HOST" shell "am set-standby-bucket tv.airtel.xstream.tvapp restricted" 2>/dev/null || true

echo "Disabling Sony AirPlay daemon (com.sony.dtv.airplayapp)..."
adb -s "$TV_HOST" shell "pm disable-user --user 0 com.sony.dtv.airplayapp" >/dev/null 2>&1 || true

echo "Restricting Google Play Store (com.android.vending) & OTT apps background execution..."
for pkg in \
    com.android.vending \
    in.startv.hotstar \
    com.sonyliv \
    com.jio.media.stb.ondemand \
    tv.airtel.xstream.tvapp \
    ahaflix.tv \
    com.suntv.sunnxt
do
    for op in RUN_IN_BACKGROUND RUN_ANY_IN_BACKGROUND WAKE_LOCK START_FOREGROUND; do
        adb -s "$TV_HOST" shell "cmd appops set $pkg $op ignore" 2>/dev/null || true
    done
    adb -s "$TV_HOST" shell "am set-standby-bucket $pkg restricted; am force-stop $pkg" 2>/dev/null || true
done

echo "Disabling safe unused Google/Sony packages (keeping com.google.android.tts for voice)..."
for pkg in \
    com.google.android.marvin.talkback \
    com.google.android.syncadapters.calendar \
    com.google.android.partnersetup \
    com.google.android.onetimeinitializer \
    com.sony.dtv.homekit \
    com.sony.dtv.helpguidecontents \
    com.sony.dtv.smarthelp \
    com.sony.dtv.customersupport \
    com.sony.dtv.ecodashboard \
    com.sony.dtv.eulaviewer \
    com.sony.dtv.privacypolicy \
    com.sony.dtv.softwarelicense \
    com.sony.dtv.osat.music
do
    adb -s "$TV_HOST" shell "pm disable-user --user 0 $pkg" >/dev/null 2>&1 || true
done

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

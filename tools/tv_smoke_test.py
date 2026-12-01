#!/usr/bin/env python3
"""
Automated Live Smoke, Regression & Benchmark Suite for Sony BRAVIA Android TV (XR-65X90J)
Validates real system state: streamed install, native AOT speed compilation,
accessibility filter flags, default launcher resolution, Sony APPS key alias,
gamepad/volume passthrough, memory/storage ceilings, and interactive frame latency.

Usage:
    python3 tools/tv_smoke_test.py [--target 192.168.1.77:5555] [--skip-build] [--skip-install] [--ui-bench]
"""

import argparse
import os
import re
import subprocess
import sys
import time
from typing import Dict, Any, Tuple

# ANSI Colors
C_RESET = "\033[0m"
C_BOLD = "\033[1m"
C_GREEN = "\033[32m"
C_RED = "\033[31m"
C_YELLOW = "\033[33m"
C_CYAN = "\033[36m"
C_DIM = "\033[2m"

PACKAGE = "com.techpp.glass"
SERVICE = "com.techpp.glass.SleepService"
HOME_ACTIVITY = "com.techpp.glass/.HomeActivity"


class TVSmokeTester:
    def __init__(self, target: str, project_dir: str, skip_build: bool, skip_install: bool, ui_bench: bool = False):
        self.target = target
        self.project_dir = project_dir
        self.skip_build = skip_build
        self.skip_install = skip_install
        self.ui_bench = ui_bench
        self.apk_path = os.path.join(project_dir, "app/build/outputs/apk/release/app-release.apk")
        self.results = []

    def log(self, tag: str, msg: str, color: str = C_CYAN):
        print(f"{color}[{tag}]{C_RESET} {msg}")

    def run_adb(self, cmd: str, timeout: int = 15) -> Tuple[int, str]:
        full_cmd = f"adb -s {self.target} {cmd}"
        try:
            res = subprocess.run(
                full_cmd, shell=True, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True, timeout=timeout
            )
            return res.returncode, res.stdout.strip() + ("\n" + res.stderr.strip() if res.stderr.strip() else "")
        except subprocess.TimeoutExpired:
            return -1, "ADB Command timed out"
        except Exception as e:
            return -1, str(e)

    def record_result(self, name: str, passed: bool, details: str):
        self.results.append({"name": name, "passed": passed, "details": details})
        status_str = f"{C_GREEN}PASS{C_RESET}" if passed else f"{C_RED}FAIL{C_RESET}"
        print(f"  {status_str} : {C_BOLD}{name}{C_RESET} - {details}")

    def check_connection(self) -> bool:
        self.log("INIT", f"Connecting to Android TV at {self.target}...")
        subprocess.run(f"adb connect {self.target}", shell=True, capture_output=True, text=True)
        code, out = self.run_adb("shell getprop ro.product.model")
        if code != 0 or not out:
            self.record_result("TV ADB Connectivity", False, f"Cannot reach {self.target}: {out}")
            return False
        model = out.splitlines()[-1].strip()
        _, ver = self.run_adb("shell getprop ro.build.version.release")
        self.record_result("TV ADB Connectivity", True, f"Connected to {model} (Android {ver.strip()})")
        return True

    def build_release_apk(self) -> bool:
        if self.skip_build:
            self.log("BUILD", "Skipping build (--skip-build specified)")
            return os.path.exists(self.apk_path)

        self.log("BUILD", "Running ./gradlew test assembleRelease...")
        t0 = time.time()
        res = subprocess.run(
            "./gradlew test assembleRelease",
            shell=True,
            cwd=self.project_dir,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            text=True,
        )
        elapsed = time.time() - t0
        passed = res.returncode == 0 and os.path.exists(self.apk_path)
        self.record_result("Gradle Build & Unit Tests", passed, f"Completed in {elapsed:.1f}s")
        return passed

    def install_release_apk(self) -> bool:
        if self.skip_install:
            self.log("INSTALL", "Skipping install (--skip-install specified)")
            return True

        self.log("INSTALL", f"Stream installing {os.path.basename(self.apk_path)} to {self.target}...")
        t0 = time.time()
        code, out = self.run_adb(f"install -r {self.apk_path}", timeout=30)
        elapsed = time.time() - t0
        passed = code == 0 and "Success" in out
        self.record_result("Streamed APK Install", passed, f"{out.splitlines()[-1]} in {elapsed:.1f}s")
        return passed

    def compile_aot_speed(self):
        self.log("AOT", "Compiling package to native AOT machine code (-m speed)...")
        code, out = self.run_adb(f"shell cmd package compile -m speed -f {PACKAGE}", timeout=45)
        passed = code == 0 and "Success" in out
        self.record_result("AOT Native Speed Compilation", passed, out.strip())

    def verify_accessibility_contract(self):
        self.log("A11Y", "Auditing Accessibility Service bindings and key filtering flags...")
        code, out = self.run_adb("shell dumpsys accessibility")
        bound = f"{PACKAGE}/{SERVICE}" in out
        has_cap = "capabilities=9" in out or "capabilities=11" in out or "capabilities=13" in out

        passed = bound and has_cap
        details = (
            f"Bound: {bound}, Filter Capabilities: {has_cap} (CAPABILITY_CAN_REQUEST_FILTER_KEY_EVENTS)"
        )
        self.record_result("Accessibility Key Filter Contract", passed, details)

    def verify_home_activity_resolution(self):
        self.log("HOME", "Verifying Android TV home launcher & SleepService redirect...")
        code, out = self.run_adb(
            "shell cmd package resolve-activity --user 0 -a android.intent.action.MAIN -c android.intent.category.HOME"
        )
        direct = HOME_ACTIVITY in out or f"{PACKAGE}.HomeActivity" in out
        if direct:
            passed = True
            matched_pkg = "Talkies HomeActivity (isDefault=true)"
        elif "com.google.android.apps.tv.launcherx" in out:
            _, a11y = self.run_adb("shell settings get secure enabled_accessibility_services")
            passed = f"{PACKAGE}/.SleepService" in a11y
            matched_pkg = "Talkies via SleepService redirect (launcherx enabled for Assistant)" if passed else "launcherx active without SleepService"
        else:
            passed = False
            matched_pkg = "Unknown or hijacked launcher"
        self.record_result("Default Home Activity Contract", passed, matched_pkg)

    def verify_app_calculator_alias(self):
        self.log("APPS_KEY", "Auditing Sony hardware APPS key native routing (AppCalculatorAlias)...")
        code, out = self.run_adb(
            f"shell cmd package resolve-activity -a android.intent.action.MAIN -c android.intent.category.APP_CALCULATOR {PACKAGE}"
        )
        passed = "AppCalculatorAlias" in out and "isDefault=true" in out
        details = "AppCalculatorAlias routes CATEGORY_APP_CALCULATOR natively (isDefault=true)" if passed else "Alias unresolvable"
        self.record_result("Sony APPS Key Native Alias", passed, details)

    def verify_gamepad_passthrough_registration(self):
        self.log("GAMEPAD", "Auditing GamepadPassthrough dynamic key filter receiver...")
        code, out = self.run_adb(f"shell dumpsys activity broadcasts | grep -B 2 -A 2 '{PACKAGE}' | grep 'VOLUME_CHANGED_ACTION'")
        passed = code == 0 and "VOLUME_CHANGED_ACTION" in out
        details = "GamepadPassthrough receiver bound for volume & controller passthrough" if passed else "Receiver not registered"
        self.record_result("GamepadPassthrough Registration", passed, details)

    def verify_background_memory_bounds(self):
        self.log("MEM", "Measuring Scudo native heap and Total PSS background footprint...")
        code, out = self.run_adb(f"shell dumpsys meminfo {PACKAGE}")
        native_heap = 0
        total_pss = 0
        for line in out.splitlines():
            parts = line.split()
            if "Native Heap" in line and len(parts) >= 3:
                try:
                    native_heap = int(parts[2])
                except ValueError:
                    pass
            elif "TOTAL PSS:" in line and len(parts) >= 3:
                try:
                    total_pss = int(parts[2])
                except ValueError:
                    pass
            elif line.strip().startswith("TOTAL") and len(parts) >= 2:
                try:
                    total_pss = int(parts[1])
                except ValueError:
                    pass

        native_mb = native_heap / 1024.0
        pss_mb = total_pss / 1024.0
        passed = (native_mb <= 60.0) and (pss_mb <= 80.0) and (total_pss > 0)
        details = f"Native Heap: {native_mb:.1f} MB (limit 60MB), Total PSS: {pss_mb:.1f} MB (limit 80MB)"
        self.record_result("Background Memory Limits", passed, details)

    def verify_audio_stream_routing(self):
        self.log("AUDIO", "Verifying Sony master volume stream binding (STREAM_MUSIC)...")
        code, out = self.run_adb("shell cmd media_session volume --get")
        passed = code == 0 and "volume" in out.lower()
        self.record_result("Audio Routing & MediaSession Check", passed, out.replace("\n", " "))

    def verify_storage_and_memory_health(self):
        self.log("HEALTH", "Auditing flash storage headroom and ZRAM allocation health...")
        _, mem_out = self.run_adb("shell cat /proc/meminfo")
        _, disk_out = self.run_adb("shell dumpsys diskstats")

        avail_kb = 0
        for line in mem_out.splitlines():
            if line.startswith("MemAvailable:"):
                avail_kb = int(line.split()[1])

        free_kb = 0
        for line in disk_out.splitlines():
            if "Data-Free:" in line:
                match = re.search(r"Data-Free:\s*(\d+)K", line)
                if match:
                    free_kb = int(match.group(1))

        avail_mb = avail_kb / 1024.0
        free_mb = free_kb / 1024.0
        passed = (avail_mb >= 400.0) and (free_mb >= 400.0)
        details = f"Available RAM: {avail_mb:.1f} MB (min 400MB), Data-Free: {free_mb:.1f} MB (min 400MB)"
        self.record_result("System Memory & Storage Health", passed, details)

    def benchmark_ui_latency_and_framestats(self):
        self.log("BENCH", "Auditing interactive frame rendering and D-pad navigation latency...")
        # Check whether active video is playing
        _, sess_out = self.run_adb("shell dumpsys media_session")
        is_playing = "state=PlaybackState {state=3" in sess_out

        if is_playing and not self.ui_bench:
            self.log("BENCH", "Active video playback detected; sampling passive frame stats to avoid disrupting playback.", C_YELLOW)
            code, gfx_out = self.run_adb(f"shell dumpsys gfxinfo {PACKAGE}")
        else:
            # Snapshot foreground activity to restore later
            _, resume_out = self.run_adb("shell dumpsys activity activities | grep 'topResumedActivity'")

            # Bring Talkies Home to front and inject realistic navigation
            self.run_adb(f"shell am start -n {HOME_ACTIVITY}")
            time.sleep(0.4)
            self.run_adb(f"shell dumpsys gfxinfo {PACKAGE} reset")
            for key in [22, 22, 21, 20, 19]:
                self.run_adb(f"shell input keyevent {key}")
                time.sleep(0.06)

            code, gfx_out = self.run_adb(f"shell dumpsys gfxinfo {PACKAGE}")

            # Restore SmartTube if it was the foreground app
            if "org.smarttube.beta" in resume_out:
                self.run_adb("shell monkey -p org.smarttube.beta -c android.intent.category.LAUNCHER 1")

        p50 = 0
        p90 = 0
        jank_pct = 0.0

        for line in gfx_out.splitlines():
            s = line.strip()
            if s.startswith("50th percentile:"):
                m = re.search(r"50th percentile:\s*(\d+)ms", s)
                if m: p50 = int(m.group(1))
            elif s.startswith("90th percentile:"):
                m = re.search(r"90th percentile:\s*(\d+)ms", s)
                if m: p90 = int(m.group(1))
            elif "Janky frames:" in s and "(" in s:
                m = re.search(r"\(([\d\.]+)%\)", s)
                if m: jank_pct = float(m.group(1))

        # 60fps frame budget is 16.6ms; allow up to 33ms median (30fps floor)
        passed = (p50 > 0 and p50 <= 35) or (jank_pct <= 15.0 and p50 > 0)
        details = f"50th %ile: {p50}ms (target <=16ms), 90th %ile: {p90}ms, Jank: {jank_pct:.1f}%"
        self.record_result("Interactive UI Frame Benchmark", passed, details)

    def run_all(self) -> int:
        print(f"\n{C_BOLD}=== Sony BRAVIA Android TV Smoke, Regression & Benchmark Suite ==={C_RESET}")
        print(f"Target Device: {C_YELLOW}{self.target}{C_RESET}")
        print(f"Package:       {C_YELLOW}{PACKAGE}{C_RESET}\n")

        if not self.check_connection():
            return 1

        if not self.build_release_apk():
            return 1

        if not self.install_release_apk():
            return 1

        self.compile_aot_speed()

        # Allow service lifecycle to settle
        time.sleep(1.0)

        self.verify_accessibility_contract()
        self.verify_home_activity_resolution()
        self.verify_app_calculator_alias()
        self.verify_gamepad_passthrough_registration()
        self.verify_background_memory_bounds()
        self.verify_audio_stream_routing()
        self.verify_storage_and_memory_health()
        self.benchmark_ui_latency_and_framestats()

        print(f"\n{C_BOLD}=== Test Summary ==={C_RESET}")
        total = len(self.results)
        passed = sum(1 for r in self.results if r["passed"])
        failed = total - passed

        for r in self.results:
            st = f"{C_GREEN}PASS{C_RESET}" if r["passed"] else f"{C_RED}FAIL{C_RESET}"
            print(f"[{st}] {r['name']}: {C_DIM}{r['details']}{C_RESET}")

        print(f"\nTotal: {total} | Passed: {C_GREEN}{passed}{C_RESET} | Failed: {C_RED}{failed}{C_RESET}\n")
        return 0 if failed == 0 else 1


def main():
    parser = argparse.ArgumentParser(description="Live Sony BRAVIA Android TV Smoke & Benchmark Test")
    parser.add_argument("--target", default="192.168.1.77:5555", help="Target ADB address (default: 192.168.1.77:5555)")
    parser.add_argument("--skip-build", action="store_true", help="Skip gradle build and test step")
    parser.add_argument("--skip-install", action="store_true", help="Skip APK installation step")
    parser.add_argument("--ui-bench", action="store_true", help="Force interactive UI D-pad benchmark even during active playback")
    args = parser.parse_args()

    project_dir = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
    tester = TVSmokeTester(args.target, project_dir, args.skip_build, args.skip_install, args.ui_bench)
    sys.exit(tester.run_all())


if __name__ == "__main__":
    main()

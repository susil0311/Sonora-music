#!/usr/bin/env python3
"""Measure Android cold-launch timing on an attached test device.

Use the same device, installed release variant, compilation state and app data
for before/after comparisons. The app is force-stopped before each sample
(this interrupts playback). No app data is cleared and no APK is installed.
For reproducible measurements, complete onboarding, unlock the screen and
allow the device to settle before running:

    python3 .github/scripts/measure-android-startup.py --runs 5
    python3 .github/scripts/measure-android-startup.py --package moe.susil.sonora.dev.benchmark --runs 10

This is a lightweight am start -W measurement, not an AndroidX Macrobenchmark
or a measure of first fully interactive content. Redirect stdout to a JSON
file to retain the results. --max-median-ms can enforce a measured budget.
"""
import argparse
import json
import re
import statistics
import subprocess
import sys
import time


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--package", default="moe.susil.sonora")
    parser.add_argument("--serial", help="ADB device serial (for multiple connected devices)")
    parser.add_argument("--runs", type=int, default=5)
    parser.add_argument("--max-median-ms", type=float)
    args = parser.parse_args()
    if not re.fullmatch(r"[A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z][A-Za-z0-9_]*)+", args.package):
        parser.error("invalid Android package name")
    if not 1 <= args.runs <= 50:
        parser.error("--runs must be between 1 and 50")
    if args.max_median_ms is not None and not (0 < args.max_median_ms < float("inf")):
        parser.error("--max-median-ms must be a finite positive value")
    base = ["adb"] + (["-s", args.serial] if args.serial else [])

    def adb(*command):
        result = subprocess.run(
            base + list(command), text=True, capture_output=True, timeout=90
        )
        if result.returncode:
            raise RuntimeError(result.stderr.strip() or result.stdout.strip() or "ADB command failed")
        return result.stdout.strip()

    # Resolve the currently enabled launcher alias; Sonora changes aliases
    # when the listener selects an alternate icon.
    action = ["-a", "android.intent.action.MAIN", "-c", "android.intent.category.LAUNCHER"]
    resolved = adb("shell", "cmd", "package", "resolve-activity", "--brief", *action, "-p", args.package)
    component = resolved.splitlines()[-1].strip() if resolved else ""
    if not re.fullmatch(re.escape(args.package) + r"/[A-Za-z0-9_.$]+", component):
        raise RuntimeError(f"Launcher activity not found for {args.package}: {resolved}")

    samples = []
    print("Cold-start measurement interrupts Sonora playback.", file=sys.stderr)
    for index in range(args.runs):
        adb("shell", "am", "force-stop", args.package)
        time.sleep(1)
        output = adb("shell", "am", "start", "-W", *action, "-n", component)
        total = re.search(r"^TotalTime:\s*(\d+)\s*$", output, re.MULTILINE)
        if not re.search(r"^Status:\s*ok\s*$", output, re.MULTILINE) or not total or int(total.group(1)) <= 0:
            raise RuntimeError(f"Launch {index + 1} did not return a valid timing: {output}")
        samples.append(int(total.group(1)))
        print(f"Run {index + 1}/{args.runs}: {samples[-1]} ms", file=sys.stderr)
        # Allow the first frame and related asynchronous initialization to settle.
        if index + 1 < args.runs:
            time.sleep(2)

    median = statistics.median(samples)
    print(json.dumps({
        "package": args.package,
        "metric": "am_start_total_time_ms",
        "samples_ms": samples,
        "median_ms": median,
        "min_ms": min(samples),
        "max_ms": max(samples),
        "budget_ms": args.max_median_ms,
    }, indent=2))
    if args.max_median_ms is not None and median > args.max_median_ms:
        print("Cold startup median exceeds the configured budget.", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except (OSError, subprocess.TimeoutExpired, RuntimeError) as error:
        sys.exit(str(error))

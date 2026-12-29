#!/usr/bin/env python3
"""Measure a foreground Sonora session. Requires an unlocked Android test device.
Open the target screen first. No taps, installs, data clearing or playback changes.
Android frame counters for this package are reset for each sample.
"""
import argparse
import json
import math
import pathlib
import re
import statistics
import subprocess
import time
import zipfile


def distribution(samples):
    if not samples:
        return None
    ordered = sorted(samples)
    return dict(count=len(samples), median=statistics.median(ordered),
                p95=ordered[math.ceil(.95 * len(ordered)) - 1], maximum=ordered[-1])


def gfx(text):
    def number(label):
        hit = re.search(r"(?m)^\s*" + label + r":\s*(\d+)", text)
        return int(hit[1]) if hit else None
    frames = number("Total frames rendered")
    slow = number("Janky frames")
    if not frames or slow is None:
        raise ValueError("No frame counters. Keep the target screen active during measurement.")
    return dict(frames=frames, janky_frames=slow, jank_percent=round(100 * slow / frames, 2))


def pss(text):
    hit = re.search(r"TOTAL PSS:\s*(\d+)", text) or re.search(r"(?m)^\s*TOTAL\s+(\d+)", text)
    if not hit:
        raise ValueError("Process memory unavailable")
    return int(hit[1])


def timing(lines):
    # Only return numbers. Raw diagnostic messages may contain song metadata.
    patterns = {"selection_ms": r"selection to first audio: (\d+)ms",
                "queue_ms": r"selection queue ready: (\d+)ms",
                "seam_ms": r"swap seam: (\d+)ms"}
    return {k: distribution([int(v) for v in re.findall(p, lines)]) for k, p in patterns.items()}


def apk_stats(path):
    with zipfile.ZipFile(path) as archive:
        sizes = {}
        for item in archive.infolist():
            category = item.filename.partition("/")[0]
            if category.endswith(".dex"):
                category = "dex"
            if category not in {"dex", "lib", "assets", "res", "resources.arsc"}:
                category = "other"
            sizes[category] = sizes.get(category, 0) + item.compress_size
    return {"bytes": path.stat().st_size, "compressed_entries": sizes}


def charge_uah(raw):
    fields = dict(line.strip().lower().split(": ", 1) for line in raw.splitlines() if ": " in line.strip())
    if "updates stopped" in raw.lower() or fields.get("status") != "3":
        raise ValueError("Battery must be discharging with live updates")
    if not {"ac powered", "usb powered", "wireless powered"} <= fields.keys() or any(
            value != "false" for key, value in fields.items() if key.endswith(" powered")):
        raise ValueError("Disconnect power and use wireless ADB")
    charge = int(fields.get("charge counter", "0"))
    if charge <= 0:
        raise ValueError("No usable charge counter")
    return charge


def battery_stats(samples):
    if any(end > start for start, end in zip(samples, samples[1:])):
        raise ValueError("Charge rose during sampling. Repeat unplugged.")
    delta = samples[0] - samples[-1]
    return {"device_discharge_mah": delta / 1000 if delta else None, "charge_samples_uah": samples}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--package", default="moe.susil.sonora")
    parser.add_argument("--serial")
    parser.add_argument("--seconds", type=int, default=30)
    parser.add_argument("--apk", type=pathlib.Path)
    parser.add_argument("--baseline-apk", type=pathlib.Path)
    parser.add_argument("--logs", type=pathlib.Path, help="Optional recorded diagnostic log for the same session")
    parser.add_argument("--battery", action="store_true", help="Sample device discharge via wireless ADB")
    args = parser.parse_args()
    if args.apk:
        result = apk_stats(args.apk)
        if args.baseline_apk:
            result["delta_bytes"] = result["bytes"] - args.baseline_apk.stat().st_size
        print(json.dumps(result, indent=2))
        return
    if not re.fullmatch(r"[a-zA-Z0-9_.]+", args.package) or args.seconds < 1:
        parser.error("Invalid package or duration")
    adb = ["adb"] + (["-s", args.serial] if args.serial else [])

    def dump(kind, *extra):
        return subprocess.check_output(adb + ["shell", "dumpsys", kind, args.package, *extra],
                                       timeout=30, text=True)

    def charge():
        return charge_uah(subprocess.check_output(adb + ["shell", "dumpsys", "battery"],
                                                  timeout=15, text=True))

    initial = pss(dump("meminfo"))
    dump("gfxinfo", "reset")
    started = time.monotonic()
    samples = []
    if args.battery:
        samples.append(charge())
        deadline = started + args.seconds
        while (remaining := deadline - time.monotonic()) > 0:
            time.sleep(min(30, remaining))
            samples.append(charge())
    else:
        time.sleep(args.seconds)
    report = gfx(dump("gfxinfo"))
    report["elapsed_seconds"] = round(time.monotonic() - started, 2)
    final = pss(dump("meminfo"))
    report.update(package=args.package, start_pss_kib=initial, end_pss_kib=final, delta_pss_kib=final-initial)
    if samples:
        report.update(battery_stats(samples))
    if args.logs:
        report.update(timing(args.logs.read_text(errors="replace")))
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()

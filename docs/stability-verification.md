# Comparing Sonora builds on Android

Use the same physical phone, OS, brightness, refresh rate, network and downloaded test track for both release builds. Record the commit, device, battery level and temperature. Warm the cache once. Alternate baseline and candidate for at least three runs each, letting the phone cool between runs.

## Scrolling

Open the same long library list. Run the command below and repeat the same swipes for 60 seconds. Repeat separately for search and queue screens. The command resets the app's frame counters. Compare frame counts, jank percentages, frame times and memory across matched runs.

```sh
python3 .github/scripts/measure-sonora-session.py --seconds 60
```

## Battery

Use wireless ADB with all chargers disconnected. Start local playback on repeat with fixed volume and the same output device. Turn the screen off. Record an idle control with playback stopped under the same conditions. Ignore frame metrics for screen-off runs.

```sh
python3 .github/scripts/measure-sonora-session.py --battery --seconds 1800
```

The script polls the device charge counter every 30 seconds. The mAh figure covers the entire phone including ADB overhead. A null delta means the gauge did not move. Use longer sessions if needed. Discard runs interrupted by calls, updates or charging. Compare medians and ranges, keeping idle controls alongside playback results.

## Packaging

On the stability branch a push with [verify-apk] in its head commit message requests release assembly after tests. CI uses a disposable key and checks archive integrity, alignment, signatures, package name and debuggability. It prints sizes without retaining APKs. Distribution signing, installation and playback still need separate verification.

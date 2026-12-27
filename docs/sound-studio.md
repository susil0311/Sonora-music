# Sound Studio on Android

Open Settings → Audio Output → Sound Studio or the output drawer in Now Playing.
Studio starts disabled. Discover includes an offline Blue Hour demo. Install it, pick it under Presets, and enable the switch. Original/Studio comparison removes only Studio; the equalizer, existing reverb and loudness settings stay in place. Optional approximate RMS matching trims the Studio version for a fairer comparison (it is not mastering normalization). Controls are saved per module and presets can be favorited. Save and Restore under Output profile explicitly captures settings for the current output type/name; connecting a different output never automatically enables an effect.

## Module compatibility

This is a subset of [LastWave sound modules](https://github.com/Clash-Projects/LastWaveNative-Plugins/blob/main/docs/sounds.md). No upstream presets or assets are bundled. The ten upstream catalog entries reviewed for this version require unsupported features. The app rejects incompatible graphs. Sound rendering is Sonora's own and is not reference-equivalent.

Use a raw public GitHub sounds.json URL or a direct raw manifest or GitHub release download. Catalog entries require a lowercase SHA-256 digest and matching package ID and numeric version. A catalog hash verifies integrity relative to the catalog. It does not authenticate the author. Direct imports have no independently supplied digest. Use a higher version to replace a module. Replacing the selected module disables it until re-enabled.

The [example](../app/src/main/assets/studio/sound.json) shows numeric controls and presets. Import JSON directly or package sound.json at the root of a ZIP with an optional matching root PNG, JPG or WebP. Logo bytes are discarded. Only the manifest is stored. No archive entries are extracted. Limits are 600,000 bytes total input, 32 KiB manifest, 512 KiB logo and 16 installed imports.

- At most 12 blocks, cost 16, eight numeric controls, twelve presets, eight movers. References must resolve to song or a preceding block.
- gain, pan, width, mix, soft drive, one-pole lowpass/highpass, compression with fixed timing, one delay up to 500 ms or simple room reflections. Built-ins add bass and phase effects.
- Sine and triangle waves, input envelope, transient-triggered beat and blend progress. Beat is a heuristic. The module cannot take over playback timing.
- Formula allowlist is `in*a`, `in*a+other*b`, `tanh(in*a)`, `abs(in)`. Other programs, settings and operations are rejected.

## Playback checks

Stereo PCM between 16 and 96 kHz only. Studio runs after reverb and before the transition filter and final loudness limiter; finite Float32 overs are retained until that shared limiter, rather than clipping inside Studio. Each registered deck prepares its own delay buffer on the control thread only when a delay/room plan is enabled. Parameter updates from the same manifest refresh smoothed coefficient targets without clearing the delay history. On gapless changes, previous-track delay contents become invalid while modulation remains continuous; seek/skip and format changes reset all DSP history. Three consecutive windows over 35% of the deck audio duration trigger a ramp to bypass; during a blend, each deck has a tighter 17.5% Studio allowance. Disable/re-enable or change a preset to retry. A requested bit-perfect mode always bypasses Studio, even if the exclusive route cannot open. The panel distinguishes that policy from a currently active exclusive output, and reports unsupported formats and overload separately.

Before release run the Codemagic regression suite and test both themes on phones. Check gapless boundaries, seek, skip, AutoMix handoff, lossless replacement, USB attach/detach, exclusive fallback, background resume and low-end thermal load while comparing Stats for Nerds with the selected mode. Desktop retains its default player host. TV and Wear have no Studio controls.

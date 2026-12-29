# Measured headphone responses

Open Sound Studio → Spatial audio → Binaural → Import measured HRIR.
Use your own stereo speaker measurements, trimmed with a common start time to preserve relative delays. Supply UTF-8 JSON up to 32 KiB. This identity example demonstrates the format without adding any coloration.

```json
{"sampleRate":48000,"ll":[1,0],"lr":[0,0],"rl":[0,0],"rr":[1,0]}
```

The first letter identifies the input speaker and the second identifies the ear. All four arrays must have the same length from 1 to 128 samples. Use finite linear coefficients up to 2 in magnitude and a combined absolute sum of 0.001 to 4 per ear. Leave headroom for peaks.

Sonora stores the profile in local preferences until removed or replaced. Matching 44100 or 48000 Hz stereo processing uses the measured filters instead of simulated crossfeed. Other supported stereo rates retain the head-width model. Camera tracking adjusts delay and level before the fixed filters. The file represents one speaker pair, without angle interpolation.

Android headset tracking is controlled by Android. The status checks route availability and estimated PCM compatibility. It cannot confirm processing on an individual playback session. To avoid overlapping simulations, turn off Studio effects when using system spatialization.

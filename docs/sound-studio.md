# Sound Studio

Open Settings → Sound Studio. The fixed processor replaces the imported-module engine and installer. Old module preferences are ignored. Other source add-ons are independent.

Effects start disabled. Enable processing to hear changes on the stereo PCM path. Bypass compares the Studio processing and pitch against the global playback configuration. Reset clears Studio controls but keeps global quality, reverb, EQ, speed, normalization and silence skipping.

The spatial profiles are stereo simulations. Binaural uses a manually adjustable interaural delay and shadow approximation. The field controls balance, delay, tonal height and attenuation. Orbit sweeps the position, and Lock freezes its motion. Each profile opens a short visual preview. Its segmented bar shows animation time. Processing is reported separately, and selecting a profile respects the master switch. Reduce motion shows a still preview.

Binaural → Fit to my head accepts a manual width or an optional front-camera estimate. Centre your head, capture a frame and align the eye markers and head edges. Enter a known pupil distance for scale. The initial 63 mm is an assumption. Perspective and guide placement affect accuracy. The estimate uses the ratio of the two image spans. Only an applied width from 13 to 20 cm is stored. Camera access ends on capture or dismissal, and frames are neither written to disk nor uploaded. This estimates ear delay, without measuring an individualized HRTF.

## Live camera tracking

With headphones, enable Studio processing, select Binaural and switch on Camera head tracking. The first five usable frames define neutral. Recenter after moving the phone. Camera tracking is independent of the optional head width measurement.

The bundled on-device face detector estimates yaw and pitch from the front camera. Yaw shifts the stereo delay and level relative to the chosen source. Pitch adjusts the elevation filter. This is a stereo approximation. The app does not identify people or save camera frames or poses. The camera stays active after closing the sheet while Sonora is in the foreground. After losing a single usable face for 550 ms the sound returns to its static setting. Tracking switches off after 15 seconds without a face or 30 seconds of paused playback, on leaving the app, changing profiles, starting a fit, enabling mono or bypassing Studio. It must be explicitly enabled again.

The graphic EQ uses ten fixed-frequency peak filters plus a separate frequency, Q and gain control. Bands near or above Nyquist are skipped. Global EQ and spatial widening can stack with the Studio. The room controls adjust stereo reflection delays and feedback. Global reverb remains separate. Centre reduction affects other centred instruments too. Rain, wind and vinyl use synthesized noise.

The Studio stage runs before the transition processor and loudness limiter, on stereo PCM from 16 to 96 kHz. Direct output bypasses the processing chain. Bit-perfect requests disable Studio effects and pitch. Source quality is a preference, and the actual codec and bitrate are shown when available.

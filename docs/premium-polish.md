# Sonora premium polish

This pass retains the existing Sonora theme, greeting, onboarding, player and lyrics layouts. Shared typography and artwork radii are now explicit; Library shortcuts, search fields, settings groups and status cards use the same surface treatment. Reduced motion applies to skeletons, row feedback, decorative artwork and shared selection transitions. Room and Whispers haptics use the existing application haptic preference.

The scrolling content reserves the measured persistent navigation/mini-player footprint (including insets), with a stable maximum for the folding glass bar. Toasts and queue notices do not expand this reservation. A first-measurement fallback avoids initially hiding content. The fade follows the measured height.

Top Picks verifies a bounded set of recent-release credits against the release header before labelling one “New from” an artist. An unavailable or mismatched header falls back to other recommendations; a cache version bump retires older unverified cards.

## Device verification

- Light/dark themes, legacy font, large system font and both navigation materials.
- Home, library, search, settings and a long playlist: scroll to the last item with and without the mini-player; expand/fold the glass bar, show/hide a queue notice, rotate the device, and open/close the keyboard.
- Verify album and playlist round corners and text contrast; check empty, loading, error and retry states.
- Turn Reduce animations and Haptics off, then check skeletons, category chips, folder art, room joins and message reactions.
- Check recommendations for real release credit and title/artwork agreement, including a shared-artist release, an unrelated release on a landing page, and a failed metadata lookup.
- Confirm online and nearby room creation/pairing, music playback, queue, chat and back navigation remain intact.

No build or device test was run when this branch was created.

## Midnight polish follow-up

- Preserve the existing player geometry, artwork radii, font choices, and
  dynamic sleeve colours. The Sound Orbit crimson has separate light and dark
  shades; it appears on the Home mark, category selection and the ordinary
  navigation bar without recolouring album-art controls.
- Use shared normal/compact spacing across Home shelves and their loading
  skeletons. Keep usable subtitles and the existing Home customisation.
- Appearance keeps all setting values and search keywords, but separates
  theme/font/widgets, motion and effects, player layout, artwork/video, and
  lyrics into small labelled groups.
- The audio-quality and artist labels are more legible. Reduced motion or
  reduced dynamic blur stops quality and output shimmers and removes their
  offscreen text effect.
- The Listen Together hero uses light/dark theme roles, shares its single
  artwork accent with Whispers, and draws cover loading pulses without
  recomposing the image. The scrolling bottom-inset treatment is unchanged.

Verification: check both themes, large fonts, compact Home, glass/ordinary
navigation, all quality badge states, light/dark rooms with and without a
track, unread Whispers, and both reduced-effects switches. Contrast unit tests
cover the actual base palettes. The branch runs the signed Android workflow.

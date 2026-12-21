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

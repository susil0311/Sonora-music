#!/usr/bin/env bash
# Find the modern Android command-line tool even when a CI image omits it from PATH.
resolve_sdkmanager() {
    local root="$1"
    local candidate
    for candidate in \
        "$root/cmdline-tools/latest/bin/sdkmanager" \
        "$root"/cmdline-tools/*/bin/sdkmanager \
        "/usr/local/share/android-sdk/cmdline-tools/latest/bin/sdkmanager"
    do
        if [[ -f "$candidate" && -x "$candidate" ]]; then
            printf '%s\n' "$candidate"
            return 0
        fi
    done
    candidate="$(command -v sdkmanager 2>/dev/null || true)"
    if [[ -n "$candidate" && -f "$candidate" && -x "$candidate" ]]; then
        printf '%s\n' "$candidate"
        return 0
    fi
    # Legacy SDK Tools is a last resort; prefer the most recent cmdline-tools.
    candidate="$root/tools/bin/sdkmanager"
    if [[ -f "$candidate" && -x "$candidate" ]]; then
        printf '%s\n' "$candidate"
        return 0
    fi
    printf 'Android sdkmanager not found in %s/cmdline-tools or PATH. Install Android SDK Command-line Tools on the build machine.\n' "$root" >&2
    return 1
}

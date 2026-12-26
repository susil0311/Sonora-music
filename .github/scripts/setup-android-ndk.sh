#!/usr/bin/env bash
# Select a complete side-by-side NDK before Gradle can try a network install.
set -euo pipefail

sdk_root="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
if [[ -z "$sdk_root" || ! -d "$sdk_root" ]]; then
    echo "::error::Android SDK directory not found." >&2
    exit 1
fi

default_version=27.0.12077973
# Android ships the macOS NDK under darwin-x86_64 even on Apple silicon.
# Accept a native darwin-arm64 host directory as well if provided by a newer NDK.
case "$(uname -s)" in
    Linux) host_tags=(linux-x86_64) ;;
    Darwin) host_tags=(darwin-x86_64 darwin-arm64) ;;
    *) echo "::error::Unsupported Android NDK build host." >&2; exit 1 ;;
esac
valid_ndk() {
    local dir="$sdk_root/ndk/$1"
    [[ -f "$dir/source.properties" &&
       -f "$dir/build/cmake/android.toolchain.cmake" &&
       -x "$dir/ndk-build" ]] || return 1
    grep -Eq "^Pkg[.]Revision[[:space:]]*=[[:space:]]*${1//./[.]}[[:space:]]*$" "$dir/source.properties" || return 1
    local host
    for host in "${host_tags[@]}"; do
        if [[ -x "$dir/toolchains/llvm/prebuilt/$host/bin/clang" ]]; then
            return 0
        fi
    done
    return 1
}

version=""
if valid_ndk "$default_version"; then
    version="$default_version"
else
    # Prefer an installed r27 patch over switching to a different major
    # toolchain. If unavailable, use the nearest newer stable major.
    installed=()
    for dir in "$sdk_root"/ndk/*; do
        candidate="${dir##*/}"
        if [[ "$candidate" =~ ^(27|2[89]|[3-9][0-9])[.][0-9]+[.][0-9]+$ ]] &&
           valid_ndk "$candidate"; then
            installed+=("$candidate")
        fi
    done
    if [[ -n "${installed[0]:-}" ]]; then
        # Ascending major, then descending patch within that major.
        version="$(printf '%s\n' "${installed[@]}" | sort -t. -k1,1n -k2,2nr -k3,3nr | head -n 1)"
    fi
fi

if [[ -z "$version" ]]; then
    echo "No complete compatible NDK installed; installing $default_version."
    source "$(dirname "${BASH_SOURCE[0]}")/android-sdkmanager.sh"
    sdk_manager="$(resolve_sdkmanager "$sdk_root")"
    echo "Using Android SDK manager: $sdk_manager"
    for attempt in 1 2 3; do
        if "$sdk_manager" --sdk_root="$sdk_root" "ndk;$default_version" && valid_ndk "$default_version"; then
            version="$default_version"
            break
        fi
        echo "::warning::NDK installation attempt $attempt failed." >&2
        if (( attempt < 3 )); then
            sleep "$((attempt * 5))"
        fi
    done
fi

if [[ -z "$version" ]]; then
    echo "::error::Unable to install a complete Android NDK after three attempts." >&2
    exit 1
fi

# Both app and TV already honor this local.properties override.
# Preserve other properties written by signing or SDK setup.
# Avoid GNU/BSD sed -i differences on Linux and Codemagic macOS.
python3 - "$version" <<'PY'
from pathlib import Path
import re
import sys

path = Path("local.properties")
lines = path.read_text(encoding="utf-8").splitlines() if path.exists() else []
lines = [line for line in lines if not re.match(r"^\s*ANDROID_NDK_VERSION\s*=", line)]
path.write_text("\n".join(lines + ["ANDROID_NDK_VERSION=" + sys.argv[1]]) + "\n", encoding="utf-8")
PY
echo "Using Android NDK $version from $sdk_root/ndk/$version"

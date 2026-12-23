#!/usr/bin/env bash
# Select a complete side-by-side NDK before Gradle can try a network install.
set -euo pipefail

sdk_root="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
if [[ -z "$sdk_root" || ! -d "$sdk_root" ]]; then
    echo "::error::Android SDK directory not found." >&2
    exit 1
fi

default_version=27.0.12077973
valid_ndk() {
    local dir="$sdk_root/ndk/$1"
    [[ -f "$dir/source.properties" &&
       -f "$dir/build/cmake/android.toolchain.cmake" &&
       -x "$dir/ndk-build" &&
       -x "$dir/toolchains/llvm/prebuilt/linux-x86_64/bin/clang" ]] &&
       grep -Eq "^Pkg[.]Revision[[:space:]]*=[[:space:]]*${1//./[.]}[[:space:]]*$" "$dir/source.properties"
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
    if (( ${#installed[@]} )); then
        # Ascending major, then descending patch within that major.
        version="$(printf '%s\n' "${installed[@]}" | sort -t. -k1,1n -k2,2nr -k3,3nr | head -n 1)"
    fi
fi

if [[ -z "$version" ]]; then
    echo "No complete compatible NDK installed; installing $default_version."
    for attempt in 1 2 3; do
        if sdkmanager --sdk_root="$sdk_root" "ndk;$default_version" && valid_ndk "$default_version"; then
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
touch local.properties
sed -i '/^[[:space:]]*ANDROID_NDK_VERSION[[:space:]]*=/d' local.properties
printf '\nANDROID_NDK_VERSION=%s\n' "$version" >> local.properties
echo "Using Android NDK $version from $sdk_root/ndk/$version"

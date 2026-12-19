#!/usr/bin/env bash
set -euo pipefail
: "${ANDROID_SDK_ROOT:?Missing ANDROID_SDK_ROOT}"
mkdir -p "$ANDROID_SDK_ROOT"
if [[ ! -x "$ANDROID_SDK_ROOT/cmdline-tools/latest/bin/sdkmanager" ]]; then
  tmp="$(mktemp -d)"
  trap 'rm -rf "$tmp"' EXIT
  curl --fail --show-error --location --retry 3 https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip -o "$tmp/tools.zip"
  unzip -q "$tmp/tools.zip" -d "$tmp"
  mkdir -p "$ANDROID_SDK_ROOT/cmdline-tools"
  mv "$tmp/cmdline-tools" "$ANDROID_SDK_ROOT/cmdline-tools/latest"
fi
sdk="$ANDROID_SDK_ROOT/cmdline-tools/latest/bin/sdkmanager"
# yes may exit via SIGPIPE after sdkmanager has consumed licenses.
set +o pipefail
yes | "$sdk" --sdk_root="$ANDROID_SDK_ROOT" --licenses >/dev/null
set -o pipefail
"$sdk" --sdk_root="$ANDROID_SDK_ROOT" "platforms;android-35" "build-tools;34.0.0" "platform-tools"

#!/usr/bin/env bash
set -Eeuo pipefail
[[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_ENVIRONMENT:-}" == github-hosted ]]
test -x "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"
java -version
git -c url.https://github.com/.insteadOf=git@github.com: submodule update --init --recursive
sed -i 's/abiFilters "arm64-v8a", "armeabi-v7a"/abiFilters "arm64-v8a", "x86_64"/' app/build.gradle
grep -Fq 'abiFilters "arm64-v8a", "x86_64"' app/build.gradle
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --install 'platforms;android-36' 'build-tools;35.0.0' 'ndk;28.2.13676358' 'cmake;3.22.1'
bash ./gradlew --no-daemon --console=plain :app:testDebugUnitTest :app:assembleDebug
test -s app/build/outputs/apk/debug/app-debug.apk
unzip -Z1 app/build/outputs/apk/debug/app-debug.apk | grep -E '/libzhiliao\.so$'
sha256sum app/build/outputs/apk/debug/app-debug.apk

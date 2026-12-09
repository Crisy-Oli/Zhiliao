#!/usr/bin/env bash
set -Eeuo pipefail
[[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_ENVIRONMENT:-}" == github-hosted ]]
test -x "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"
# Gradle 8.13 cannot execute on the runner's default Java 25.
export JAVA_HOME="${JAVA_HOME_17_X64:?GitHub Ubuntu JDK 17 unavailable}"
test -x "$JAVA_HOME/bin/java"
export PATH="$JAVA_HOME/bin:$PATH"
java -version
git -c url.https://github.com/.insteadOf=git@github.com: submodule update --init --recursive
sed -i 's/abiFilters "arm64-v8a", "armeabi-v7a"/abiFilters "arm64-v8a", "x86_64"/' app/build.gradle
grep -Fq 'abiFilters "arm64-v8a", "x86_64"' app/build.gradle
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --install 'platforms;android-36' 'build-tools;35.0.0' 'ndk;28.2.13676358' 'cmake;3.22.1'
bash ./gradlew --no-daemon --no-configuration-cache --console=plain :app:testDebugUnitTest :app:assembleDebug
test -s app/build/outputs/apk/debug/app-debug.apk
unzip -Z1 app/build/outputs/apk/debug/app-debug.apk | grep -E '/libzhiliao\.so$'
sha256sum app/build/outputs/apk/debug/app-debug.apk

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
if [[ "${LAB_HOST_BUILD:-41812}" == 41910 ]]; then
  python3 android-test/hosted-preflight/verify-settings-dex.py \
    "${LAB_DIR:-./android-smoke}/zhihu-41910.apk" "$ANDROID_HOME/build-tools/35.0.0/dexdump"
fi
# Add diagnostics only to this hosted test build; do not package it in ordinary builds.
if [[ "${LAB_TEST_PLAN:-home_search}" != startup_benchmark ]]; then
install -m 0644 android-test/hosted-preflight/LabFeedObserver.java app/src/main/java/com/shatyuka/zhiliao/LabFeedObserver.java
python3 - <<'PY'
from pathlib import Path
p=Path('app/src/main/java/com/shatyuka/zhiliao/MainHook.java')
s=p.read_text()
anchor='Hooks.init(lpparam.classLoader);'
assert s.count(anchor)==1
p.write_text(s.replace(anchor, anchor+'\n                            LabFeedObserver.install(lpparam.classLoader, Helper.versionCode);'))
p=Path('app/src/main/java/com/shatyuka/zhiliao/Hooks.java')
s=p.read_text()
anchor='                hook.hook();'
assert s.count(anchor)==1
log='\n                if (hook instanceof ZhihuPreference) XposedBridge.log("ZHILIAO_LAB_SETTINGS_HOOK_REGISTERED");'
s=s.replace(anchor, anchor+log)
begin='        for (IHook hook : hooks) {'
start='                hook.init(classLoader);'
ret=anchor+log
failed='            } catch (Throwable e) {'
assert all(s.count(k)==1 for k in (begin,start,ret,failed))
s=s.replace(begin, begin+'\n            String stage = "init";')
s=s.replace(start, start+'\n                stage = "register";')
s=s.replace(ret, ret+'\n                android.util.Log.i("ZhLabHooks", "ZHILIAO_LAB_HOOK " + hook.getClass().getSimpleName() + " register returned -");')
s=s.replace(failed, failed+'\n                android.util.Log.i("ZhLabHooks", "ZHILIAO_LAB_HOOK " + hook.getClass().getSimpleName() + " " + stage + " failed " + e.getClass().getSimpleName());')
p.write_text(s)
PY
fi
bash ./gradlew --no-daemon --no-configuration-cache --console=plain :app:testDebugUnitTest :app:assembleDebug
test -s app/build/outputs/apk/debug/app-debug.apk
unzip -Z1 app/build/outputs/apk/debug/app-debug.apk | grep -E '/libzhiliao\.so$'
sha256sum app/build/outputs/apk/debug/app-debug.apk

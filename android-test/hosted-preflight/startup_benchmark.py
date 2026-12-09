"""Headless emulator process-cold startup probe; not physical-device timing."""
import os
import re
import statistics
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET

from settings_ui import diagnostic

APP = 'com.zhihu.android'
ENTRY = APP + '/.app.ui.activity.LauncherActivity'
MAIN = APP + '/.app.ui.activity.MainActivity'
MARK = 'ZHILIAO_LAB_ATTACHED versionCode=41910'
COUNT = 6


def parse_start(stdout):
    fields = {}
    keys = {'Status', 'LaunchState', 'Activity', 'TotalTime'}
    for line in stdout.splitlines():
        name, sep, value = line.partition(': ')
        if sep and name in keys:
            if name in fields:
                raise ValueError('duplicate startup field')
            fields[name] = value
    if (fields.get('Status'), fields.get('LaunchState'), fields.get('Activity')) != ('ok', 'COLD', MAIN):
        raise ValueError('not an expected cold start to MainActivity')
    duration = fields.get('TotalTime', '')
    if not re.fullmatch(r'[1-9][0-9]{0,4}', duration):
        raise ValueError('invalid startup time')
    return int(duration)


def adb(*args, timeout=20):
    return subprocess.run(['adb', *args], check=True, stdout=subprocess.PIPE,
                          stderr=subprocess.PIPE, timeout=timeout, text=True).stdout


def current_window():
    adb('shell', 'uiautomator', 'dump', '/data/local/tmp/zh-startup.xml')
    with tempfile.TemporaryDirectory() as work:
        xml = os.path.join(work, 'window.xml')
        adb('pull', '/data/local/tmp/zh-startup.xml', xml)
        return ET.parse(xml)


def startup():
    adb('shell', 'am', 'force-stop', APP)
    time.sleep(1)
    adb('logcat', '-c')
    return parse_start(adb('shell', 'am', 'start', '-W', '-n', ENTRY, timeout=45))


def guest_home(root):
    # First display does not require the remote feed to load or scroll.
    state = diagnostic(root)
    return (state['home_feed'] and state['search_header']
            and '推荐' in state['known_labels']
            and not state['stock_privacy'] and not state['protected_prompt'])


def confirm_home(stage):
    for delay in (0, 4, 8):
        time.sleep(delay)
        root = current_window()
        if guest_home(root):
            return
        state = diagnostic(root)
        if state['stock_privacy'] or state['protected_prompt']:
            break
    # Only log whitelisted signals, never free text or feed item contents.
    print('STARTUP_SURFACE', stage, 'app_nodes', state['app_nodes'],
          'feed', int(state['home_feed']), 'search', int(state['search_header']),
          'rec', int('推荐' in state['known_labels']), 'privacy', int(state['stock_privacy']),
          'protected', int(state['protected_prompt']), flush=True)
    raise ValueError('guest home shell not confirmed')


def prime():
    from first_run_consent import coordinates
    root = current_window()
    if guest_home(root):
        return
    xy = coordinates(root)
    if not xy:
        raise ValueError('ordinary consent not found and guest home not recognized')
    adb('shell', 'input', 'tap', *map(str, xy))
    time.sleep(22)
    confirm_home('prime_after_consent')


def sample(phase):
    saw_on = phase == 'on'
    timings = []
    # Exclude the first start after each Android reboot. Only the Zhihu
    # process is made cold; OS/disk caches and app data are intentionally kept.
    for trial in range(COUNT + 1):
        duration = startup()
        time.sleep(5)
        log = adb('logcat', '-d', '-s', 'LSPosed', 'LSPosed-Bridge')
        if (MARK in log) != saw_on:
            raise ValueError('scope marker did not match')
        if trial in (0, COUNT):
            confirm_home(f'{phase}_{trial}')
        if trial:
            timings.append(duration)
            print(f'COLD_START_SAMPLE phase={phase} trial={trial} total_ms={duration}', flush=True)
    return timings


def report(on, off):
    if any(len(values) != COUNT or any(type(n) is not int or n <= 0 for n in values)
           for values in (on, off)):
        raise ValueError('incomplete startup sample set')
    print(f'COLD_START_COMPARISON on_total_ms={on} off_total_ms={off} '
          f'on_median_ms={statistics.median(on):g} off_median_ms={statistics.median(off):g} '
          'metric=ActivityManager_TotalTime order=on_then_off emulator_only')


def main():
    if (os.getenv('GITHUB_ACTIONS') != 'true' or os.getenv('RUNNER_ENVIRONMENT') != 'github-hosted'
            or not re.fullmatch(r'emulator-[0-9]+', os.getenv('ANDROID_SERIAL', ''))
            or os.getenv('LAB_HOST_BUILD') != '41910'):
        raise ValueError('wrong environment')
    phase = sys.argv[1]
    if phase == 'prime':
        prime()
        print('STARTUP_GUEST_HOME_VERIFIED')
    elif phase in {'on', 'off'}:
        import json
        path = os.path.join(os.environ['RUNNER_TEMP'], 'zh-startup-on.json')
        data = sample(phase)
        if phase == 'on':
            with open(path, 'w', encoding='utf-8') as f:
                json.dump(data, f)
        else:
            with open(path, encoding='utf-8') as f:
                report(json.load(f), data)
    else:
        raise ValueError('wrong benchmark phase')


if __name__ == '__main__':
    try:
        main()
    except (OSError, subprocess.SubprocessError, ValueError, ET.ParseError) as e:
        print('COLD_START_INCONCLUSIVE', sys.argv[1], str(e) if isinstance(e, ValueError) else type(e).__name__)
        sys.exit(1)

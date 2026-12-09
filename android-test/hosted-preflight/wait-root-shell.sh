# ADB may disconnect while Android finishes rebooting or restarts adbd.
# Only proceed after a real shell confirms uid 0; never waive the scope check.
wait_root_shell() {
  local deadline=$((SECONDS+75)) uid
  while (( SECONDS < deadline )); do
    uid=$(timeout 5 adb shell id -u 2>/dev/null | tr -d '\r' || true)
    if [[ "$uid" == 0 ]]; then
      return 0
    fi
    if [[ "$uid" =~ ^[0-9]+$ ]]; then
      timeout 5 adb root >/dev/null 2>&1 || true
    fi
    sleep 2
  done
  echo 'LAB_ROOT_SHELL_UNAVAILABLE' >&2
  return 1
}

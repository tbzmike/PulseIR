set -euxo pipefail
pkg=za.co.tbzmike.pulseir
adb install old.apk
adb shell am start -n "$pkg/.Main"
sleep 3
adb shell input keyevent KEYCODE_HOME
adb install -r candidate.apk
adb shell pm grant "$pkg" android.permission.POST_NOTIFICATIONS
adb shell am start -n "$pkg/.Main"
sleep 4
adb shell dumpsys package "$pkg" | grep -F versionName=1.2.10
adb shell dumpsys jobscheduler > jobs.txt
grep -m1 -F "$pkg/.UpdateJob" jobs.txt
adb shell cmd jobscheduler get-job-state "$pkg" 12410 | tee state.txt
if grep -qi 'unknown' state.txt; then exit 1; fi
grep -q '12410' jobs.txt
grep -qi 'PERSISTED' jobs.txt
adb shell input keyevent KEYCODE_HOME
adb shell cmd jobscheduler run -f "$pkg" 12410
sleep 15
adb shell dumpsys notification --noredact > notices.txt
if grep -E 'NotificationRecord.*pkg=za.co.tbzmike.pulseir.*id=12412' notices.txt; then exit 1; fi
adb shell input keyevent KEYCODE_HOME
adb reboot
sleep 3
timeout 180 adb wait-for-device
for i in $(seq 1 45); do
  [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ] && break
  sleep 2
done
[ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ]
sleep 4
adb shell dumpsys jobscheduler > reboot-jobs.txt
grep -m1 -F "$pkg/.UpdateJob" reboot-jobs.txt
adb shell cmd jobscheduler get-job-state "$pkg" 12410 | tee reboot-state.txt
if grep -qi 'unknown' reboot-state.txt; then exit 1; fi
adb shell input keyevent 82
adb shell am start -W -n "$pkg/.Main" -a android.intent.action.VIEW -f 0x34000000 --es open update-alert
for i in $(seq 1 15); do
  adb shell uiautomator dump /sdcard/tebza-test.xml >/dev/null 2>&1 || true
  adb shell cat /sdcard/tebza-test.xml > ui.xml || true
  grep -q 'You have the latest version' ui.xml && break
  sleep 2
done
if ! grep -q 'You have the latest version' ui.xml; then
  cat ui.xml
  adb logcat -d -s AndroidRuntime:E TebzaIR:W || true
  exit 1
fi
echo 'PASS exact signed upgrade, registered update job, current release check without alert, reboot job persistence'

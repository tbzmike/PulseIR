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
# Build a generic, standalone test-only instrumentation APK with an ephemeral key.
B="$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -1)"
A="$ANDROID_HOME/platforms/android-36/android.jar"
mkdir -p probe/classes probe/dex
javac -source 8 -target 8 -cp "$A" -d probe/classes NetProbe.java
"$B/d8" --min-api 26 --lib "$A" --output probe/dex $(find probe/classes -name '*.class')
cp NetProbeManifest.xml probe/AndroidManifest.xml
"$B/aapt" package -f -M probe/AndroidManifest.xml -I "$A" -F probe/unsigned.apk
(cd probe/dex && zip -q ../unsigned.apk classes.dex)
"$B/zipalign" -f 4 probe/unsigned.apk probe/aligned.apk
keytool -genkeypair -keystore probe/test.jks -storepass android -keypass android -alias test -keyalg RSA -keysize 2048 -validity 3 -dname 'CN=Temporary Network Probe'
"$B/apksigner" sign --ks probe/test.jks --ks-pass pass:android --out probe/test.apk probe/aligned.apk
adb install probe/test.apk
adb shell input keyevent 82
# Wait for actual Android-device endpoint reachability after reboot, not merely boot completion.
device_ready=0
for i in $(seq 1 6); do
  adb shell am instrument -w za.co.tbzmike.irnetprobe/.NetProbe | tee "probe-$i.txt"
  if grep -q 'ready=yes' "probe-$i.txt"; then device_ready=1;break; fi
  sleep 5
done
if [ "$device_ready" -ne 1 ]; then
  adb shell dumpsys connectivity | grep -E 'NetworkAgentInfo|VALIDATED|Active default network' | head -30 || true
  echo 'UNVERIFIED: independent device probe could not reach actual GitHub endpoint after reboot.'
  exit 2
fi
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
  adb shell am instrument -w za.co.tbzmike.irnetprobe/.NetProbe
  echo 'UNVERIFIED: independent device probe was reachable earlier but app did not display current version.'
  exit 1
fi
echo 'PASS Android 16 signed upgrade, persisted scheduled job, forced no-false-alert check, native GitHub endpoint readiness, exact updater intent/current-version result.'

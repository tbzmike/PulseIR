#!/bin/bash
set -euxo pipefail
trap 'rc=$?; if [ "$rc" -ne 0 ]; then adb logcat -d -s System.out AndroidRuntime chromium | tail -220 || true; fi; exit "$rc"' EXIT
V=verify/ir1214
B="$(dirname "$(find "$ANDROID_HOME/build-tools" -name apksigner | sort -V | tail -1)")"
A="$ANDROID_HOME/platforms/android-35/android.jar"
test -f "$A" || A="$ANDROID_HOME/platforms/android-36/android.jar"
mkdir -p /tmp/irverify/classes /tmp/irverify/dex
javac -source 8 -target 8 -cp "$A" -d /tmp/irverify/classes "$V/Verify.java"
"$B/d8" --lib "$A" --min-api 26 --output /tmp/irverify/dex $(find /tmp/irverify/classes -name '*.class')
cp "$V/verify-manifest.xml" /tmp/irverify/AndroidManifest.xml
"$B/aapt" package -f -M /tmp/irverify/AndroidManifest.xml -I "$A" -F /tmp/irverify/base.apk
(cd /tmp/irverify/dex && zip -q /tmp/irverify/base.apk classes.dex)
"$B/zipalign" -f 4 /tmp/irverify/base.apk /tmp/irverify/aligned.apk
keytool -genkeypair -keyalg RSA -keysize 2048 -storetype PKCS12 -keystore /tmp/irverify/key.p12 -alias ci -storepass android -keypass android -dname 'CN=Ephemeral CI test' -validity 1
"$B/apksigner" sign --ks /tmp/irverify/key.p12 --ks-pass pass:android --out /tmp/irverify/test.apk /tmp/irverify/aligned.apk
sleep 15
adb install -g /tmp/irverify/test.apk
adb install -g baseline.apk
adb shell pm grant za.co.tbzmike.pulseir android.permission.POST_NOTIFICATIONS
adb shell am instrument -w -r -e phase baseline za.co.tbzmike.irverify/.Verify | tee /tmp/irverify/baseline.log
adb shell mkdir -p /sdcard/Download
adb push candidate.apk /sdcard/Download/TebzaIR-1.2.14.apk
adb shell appops set za.co.tbzmike.pulseir REQUEST_INSTALL_PACKAGES allow
# Test the public predecessor's existing real in-app APK import/installer handoff. Keep this distinct from the exact signed upgrade.
adb shell am instrument -w -r -e phase import_old za.co.tbzmike.irverify/.Verify | tee /tmp/irverify/import-old.log
adb install -r candidate.apk
adb shell am instrument -w -r -e phase updater za.co.tbzmike.irverify/.Verify | tee /tmp/irverify/updater.log
adb shell am instrument -w -r -e phase candidate za.co.tbzmike.irverify/.Verify | tee /tmp/irverify/candidate.log


adb shell am instrument -w -r -e phase import_current za.co.tbzmike.irverify/.Verify | tee /tmp/irverify/import-current.log
grep -F 'PASSED updater real Android UI' /tmp/irverify/updater.log
grep -F 'PASSED candidate real Android UI' /tmp/irverify/candidate.log
grep -F 'PASSED import_current real Android UI' /tmp/irverify/import-current.log
grep -F 'PASSED import_old real Android UI' /tmp/irverify/import-old.log

grep -F 'PASSED baseline real Android UI' /tmp/irverify/baseline.log

#!/bin/bash
set -euxo pipefail
trap 'rc=$?; if [ "$rc" -ne 0 ]; then adb logcat -d -s System.out AndroidRuntime chromium | tail -100 || true; fi; exit "$rc"' EXIT
V=verify/ir1213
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
adb shell wm size 720x1600
adb shell wm density 320
sleep 35
adb install -g /tmp/irverify/test.apk
adb install -g baseline.apk
adb shell pm grant za.co.tbzmike.pulseir android.permission.POST_NOTIFICATIONS
adb shell am instrument -w -r -e phase baseline za.co.tbzmike.irverify/.Verify | tee /tmp/irverify/baseline.log
grep -F 'PASSED baseline real Android UI' /tmp/irverify/baseline.log
adb install -r candidate.apk
adb shell am instrument -w -r -e phase candidate za.co.tbzmike.irverify/.Verify | tee /tmp/irverify/candidate.log
grep -F 'PASSED candidate real Android UI' /tmp/irverify/candidate.log

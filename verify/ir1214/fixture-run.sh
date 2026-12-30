#!/bin/bash
# Isolated emulator and ephemeral signer; exact production DEX. Never uploads fixtures or keys.
set -euxo pipefail
P=za.co.tbzmike.pulseir
V=verify/ir1214
B="$(dirname "$(find "$ANDROID_HOME/build-tools" -name apksigner | sort -V | tail -1)")"
A="$ANDROID_HOME/platforms/android-35/android.jar"
test -f "$A" || A="$ANDROID_HOME/platforms/android-36/android.jar"
mkdir -p /tmp/irfixture
trap 'rc=$?; adb shell settings put global http_proxy :0 || true; cat /tmp/irfixture/proxy.log || true; adb logcat -d -s System.out AndroidRuntime chromium TebzaIR | tail -130 || true; if [ -s /tmp/irfixture/pid ]; then kill "$(cat /tmp/irfixture/pid)" || true; fi; exit "$rc"' EXIT
python "$V/fixture-build.py"
keytool -genkeypair -keyalg RSA -keysize 2048 -storetype PKCS12 -keystore /tmp/irfixture/test.p12 -alias ci -storepass android -keypass android -dname 'CN=Isolated CI fixture only' -validity 1
for n in old new; do
 "$B/zipalign" -f 4 "fixture-$n.apk" "/tmp/irfixture/$n-aligned.apk"
 "$B/apksigner" sign --ks /tmp/irfixture/test.p12 --ks-pass pass:android --out "/tmp/irfixture/$n.apk" "/tmp/irfixture/$n-aligned.apk"
done
"$B/aapt" dump badging /tmp/irfixture/old.apk | grep "versionCode='17' versionName='1.2.13'"
"$B/aapt" dump badging /tmp/irfixture/new.apk | grep "versionCode='18' versionName='1.2.14'"
# Verify that ephemeral APKs preserve exact candidate DEX and assets; only old manifest version/signing differs.
python - <<'PY'
import zipfile
with zipfile.ZipFile('candidate.apk') as a:
 for p in ('/tmp/irfixture/old.apk','/tmp/irfixture/new.apk'):
  with zipfile.ZipFile(p) as b:
   assert all(a.read(n)==b.read(n) for n in a.namelist() if n.startswith('assets/') or n=='classes.dex')
print("Fixture APKs use exact production DEX + assets; isolated signing certificate only.")
PY
# System trust for this emulator only. Never alter production certificate policy.
cd /tmp/irfixture
openssl req -x509 -newkey rsa:2048 -nodes -keyout ca.key -out ca.pem -days 1 -subj '/CN=Isolated Android Update Fixture CA' -addext 'basicConstraints=critical,CA:TRUE' -addext 'keyUsage=critical,keyCertSign,cRLSign'
openssl req -newkey rsa:2048 -nodes -keyout leaf.key -out leaf.csr -subj '/CN=api.github.com'
printf 'subjectAltName=DNS:api.github.com,DNS:github.com\nkeyUsage=digitalSignature,keyEncipherment\nextendedKeyUsage=serverAuth\n' > leaf.ext
openssl x509 -req -in leaf.csr -CA ca.pem -CAkey ca.key -CAcreateserial -out leaf.pem -days 1 -extfile leaf.ext
CA_NAME="$(openssl x509 -subject_hash_old -noout -in ca.pem).0"
cp ca.pem "$CA_NAME"
adb root
adb wait-for-device
adb shell 'mkdir -p /data/local/tmp/fixture-cacerts; cp /apex/com.android.conscrypt/cacerts/* /data/local/tmp/fixture-cacerts/'
adb push "$CA_NAME" "/data/local/tmp/fixture-cacerts/$CA_NAME"
adb shell 'chmod 0755 /data/local/tmp/fixture-cacerts; chmod 0644 /data/local/tmp/fixture-cacerts/*; chown root:root /data/local/tmp/fixture-cacerts /data/local/tmp/fixture-cacerts/*; chcon u:object_r:system_file:s0 /data/local/tmp/fixture-cacerts /data/local/tmp/fixture-cacerts/*'
# Zygote mount namespace inherited by this newly installed app. Restore impossible only in this throwaway emulator.
adb shell 'for z in $(pidof zygote64 zygote); do nsenter --mount=/proc/$z/ns/mnt -- mount --bind /data/local/tmp/fixture-cacerts /apex/com.android.conscrypt/cacerts; done'
adb shell "for z in \$(pidof zygote64 zygote); do nsenter --mount=/proc/\$z/ns/mnt -- test -f /apex/com.android.conscrypt/cacerts/$CA_NAME; done"
cd - >/dev/null
python "$V/fixture-proxy.py" /tmp/irfixture/new.apk /tmp/irfixture/leaf.pem /tmp/irfixture/leaf.key > /tmp/irfixture/proxy.log 2>&1 &
echo $! > /tmp/irfixture/pid
sleep 2
adb shell svc wifi enable
adb shell svc data enable
adb shell settings put global http_proxy 10.0.2.2:8899
adb shell settings get global http_proxy
adb install -g /tmp/irfixture/old.apk
adb shell pm grant "$P" android.permission.POST_NOTIFICATIONS
adb shell am start -W -n "$P/.Main"
sleep 3
# Force only the metadata check for determinism; auto scheduler must enqueue download itself.
adb shell cmd jobscheduler run -f "$P" 12411 || true
for i in $(seq 1 25); do
 if grep -q 'FIXTURE completed /repos/tbzmike/PulseIR/releases/latest' /tmp/irfixture/proxy.log; then break; fi;sleep 2
done
grep 'FIXTURE completed /repos/tbzmike/PulseIR/releases/latest' /tmp/irfixture/proxy.log
adb shell dumpsys jobscheduler | grep -A25 '/12413' | head -30 || true
# Run only satisfied job. It might already be running automatically.
adb shell cmd jobscheduler run -s "$P" 12413 || true
for i in $(seq 1 30); do
 if grep -q 'FIXTURE completed /tbzmike/PulseIR/releases/download/v1.2.14/TebzaIR-1.2.14.apk' /tmp/irfixture/proxy.log; then break; fi;sleep 2
done
grep 'FIXTURE completed /tbzmike/PulseIR/releases/download/v1.2.14/TebzaIR-1.2.14.apk' /tmp/irfixture/proxy.log
sleep 3
adb shell test ! -f "/data/user/0/$P/files/PulseIR.apk"
echo 'PASS actual scheduled download rejected wrong digest without caching'
touch /tmp/irfixture/good
# Re-check stable metadata and enqueue the real automatic job again.
adb shell cmd jobscheduler run -f "$P" 12410
sleep 3
adb shell cmd jobscheduler run -s "$P" 12413 || true
for i in $(seq 1 35); do
 if adb shell test -f "/data/user/0/$P/files/PulseIR.apk"; then break; fi;sleep 2
done
adb exec-out cat "/data/user/0/$P/files/PulseIR.apk" > /tmp/irfixture/received.apk
cmp /tmp/irfixture/new.apk /tmp/irfixture/received.apk
"$B/apksigner" verify /tmp/irfixture/received.apk
echo 'PASS actual scheduled job -> TLS transfer -> exact verified cache with older installed fixture'
# Actual native updater confirmation using separate, ephemeral instrumentation helper.
mkdir -p /tmp/irfixture/classes /tmp/irfixture/dex
javac -source 8 -target 8 -cp "$A" -d /tmp/irfixture/classes "$V/Verify.java"
"$B/d8" --lib "$A" --min-api 26 --output /tmp/irfixture/dex $(find /tmp/irfixture/classes -name '*.class')
cp "$V/verify-manifest.xml" /tmp/irfixture/AndroidManifest.xml
"$B/aapt" package -f -M /tmp/irfixture/AndroidManifest.xml -I "$A" -F /tmp/irfixture/helper-base.apk
(cd /tmp/irfixture/dex && zip -q /tmp/irfixture/helper-base.apk classes.dex)
"$B/zipalign" -f 4 /tmp/irfixture/helper-base.apk /tmp/irfixture/helper-aligned.apk
"$B/apksigner" sign --ks /tmp/irfixture/test.p12 --ks-pass pass:android --out /tmp/irfixture/helper.apk /tmp/irfixture/helper-aligned.apk
adb install -g /tmp/irfixture/helper.apk
adb shell appops set "$P" REQUEST_INSTALL_PACKAGES allow
adb shell am instrument -w -r -e phase fixture_install za.co.tbzmike.irverify/.Verify | tee /tmp/irfixture/installer.log
grep -F 'PASSED fixture_install real Android UI' /tmp/irfixture/installer.log

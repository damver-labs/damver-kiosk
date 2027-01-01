#!/bin/bash
# Bouwt uit/damver-kiosk-<versie>.apk. Gereedschap staat in /opt/android-bouw; de sleutel in _los/ (kwijt = updates kunnen niet meer over de oude app heen).
set -euo pipefail
cd "$(dirname "$0")"
A=${ANDROID_BOUW:-/opt/android-bouw}; BT=$A/build-tools/android-16; P=$A/platform/android-36/android.jar; export JAVA_HOME=$A/jdk PATH=$A/jdk/bin:$BT:$PATH
VERSIE=$(cat VERSIE); APK=uit/damver-kiosk-$VERSIE.apk; NR=$(echo "$VERSIE" | awk -F. '{print $1*10000+$2*100+$3}')
rm -rf uit/werk; mkdir -p uit/werk/{gen,klas,dex} _los
if [ ! -f _los/sleutel.jks ]; then
  (umask 077; head -c 24 /dev/urandom | base64 > _los/sleutel.txt; keytool -genkeypair -keystore _los/sleutel.jks -storepass:file _los/sleutel.txt -keypass:file _los/sleutel.txt -alias kiosk -keyalg RSA -keysize 3072 -validity 20000 -dname "CN=Damver Kiosk" 2>/dev/null)
fi
aapt2 compile --dir app/res -o uit/werk/res.zip
aapt2 link -o uit/werk/kaal.apk -I $P --manifest app/AndroidManifest.xml --java uit/werk/gen --min-sdk-version 29 --target-sdk-version 34 --version-code "$NR" --version-name "$VERSIE" uit/werk/res.zip
javac -nowarn -Xlint:-options --release 11 -cp $P -d uit/werk/klas $(find app/src uit/werk/gen -name '*.java')
d8 --release --min-api 29 --lib $P --output uit/werk/dex $(find uit/werk/klas -name '*.class')
(cd uit/werk/dex && python3 -c "import zipfile;z=zipfile.ZipFile('../kaal.apk','a',zipfile.ZIP_DEFLATED);z.write('classes.dex')")
zipalign -f 4 uit/werk/kaal.apk uit/werk/recht.apk
apksigner sign --ks _los/sleutel.jks --ks-pass file:_los/sleutel.txt --out "$APK" uit/werk/recht.apk
apksigner verify "$APK" && python3 test/demo.py && ls -l "$APK"

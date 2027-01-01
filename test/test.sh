#!/bin/bash
# Rekenwerk, MQTT en de belofte dat de app niets aan de tablet verandert.
set -euo pipefail
cd "$(dirname "$0")/.."; A=${ANDROID_BOUW:-/opt/android-bouw}; export JAVA_HOME=$A/jdk PATH=$A/jdk/bin:$PATH
mkdir -p uit/test; javac -d uit/test app/src/nl/damver/kiosk/{Kern,Mqtt}.java test/KernTest.java; java -cp uit/test nl.damver.kiosk.KernTest
if $A/build-tools/android-16/aapt2 dump permissions "uit/damver-kiosk-$(cat VERSIE).apk" | grep -E "WRITE_SETTINGS|WRITE_SECURE|DEVICE_ADMIN|[.]INSTALL_PACKAGES|DELETE_PACKAGES|WRITE_EXTERNAL|MANAGE_EXTERNAL|ACCESSIBILITY|QUERY_ALL|KILL_|CHANGE_WIFI|BLUETOOTH|REBOOT|DISABLE_KEYGUARD"; then echo "FOUT: recht dat de tablet kan veranderen"; exit 1; fi
if grep -rnE "Settings\.(System|Secure|Global)\.put|DevicePolicyManager|Runtime\.getRuntime|ProcessBuilder|WallpaperManager|setStreamVolume|CATEGORY_HOME" app/src || grep -n "category.HOME" app/AndroidManifest.xml; then echo "FOUT: code die de tablet kan veranderen"; exit 1; fi
if [ "$(grep -rl "PackageInstaller" app/src)" != app/src/nl/damver/kiosk/Bijwerken.java ] || ! grep -q "setAppPackageName(c.getPackageName())" app/src/nl/damver/kiosk/Bijwerken.java; then echo "FOUT: de app mag alleen zichzelf bijwerken"; exit 1; fi
echo "verandert niets aan de tablet: goed"

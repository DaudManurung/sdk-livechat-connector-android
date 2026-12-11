#!/usr/bin/env bash
# Regression test AAR tunggal, satu perintah. Jalankan dari mana saja:
#   tools/regression.sh [--skip-device] [--skip-cve]
#
# Langkah:
#   1. Unit test SDK
#   2. Build AAR tunggal (./gradlew singleAar)
#   3. Verifikasi statis AAR (tools/verify_single_aar.py)
#   4. Scan CVE library yang di-embed (tools/cve_scan.py) -> docs/CVE_SCAN.md
#   5. Build app uji kosong (tools/depcheck, release + R8, rule app kosong) dan pastikan classpath-nya hanya kotlin-stdlib
#   6. Jalankan app uji di device (kalau ada device adb): connect, kirim pesan, terima balasan, cek classloader
#
# Credential untuk langkah 6 dibaca dari tools/depcheck/local.properties (tidak di-commit), lihat docs/RELEASE_CHECKLIST.md.
set -uo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DEP="$ROOT/tools/depcheck"
SKIP_DEVICE=0; SKIP_CVE=0
for a in "$@"; do
  case "$a" in
    --skip-device) SKIP_DEVICE=1 ;;
    --skip-cve) SKIP_CVE=1 ;;
    *) echo "argumen tidak dikenal: $a"; exit 2 ;;
  esac
done

# Gradle 9 (app uji) butuh JDK 17+. Kalau JAVA_HOME kosong atau versinya lama, cari JDK 17+ (macOS: java_home).
java_major() { "$1/bin/java" -version 2>&1 | awk -F'"' '/version/ {split($2,a,"."); print (a[1]=="1") ? a[2] : a[1]; exit}'; }
if [ -z "${JAVA_HOME:-}" ] || [ "$(java_major "$JAVA_HOME" 2>/dev/null || echo 0)" -lt 17 ]; then
  if [ -x /usr/libexec/java_home ] && J="$(/usr/libexec/java_home -v 17+ 2>/dev/null)"; then
    export JAVA_HOME="$J"
  else
    echo "Butuh JDK 17+ (set JAVA_HOME)."; exit 2
  fi
fi
echo "JDK: $JAVA_HOME"

declare -a RESULTS=()
FAILED=0
record() { RESULTS+=("$(printf '%-34s %s' "$1" "$2")"); case "$2" in FAIL*) FAILED=1 ;; esac; }
step() { echo; echo "==== $1"; }

# 1. Unit test
step "1. Unit test SDK"
if (cd "$ROOT" && ./gradlew testDebugUnitTest --console=plain -q); then
  record "1. Unit test" "PASS ($(cat "$ROOT"/build/test-results/testDebugUnitTest/TEST-*.xml | grep -o 'tests="[0-9]*"' | grep -o '[0-9]*' | paste -sd+ - | bc) test)"
else
  record "1. Unit test" "FAIL"
fi

# 2. Build AAR tunggal
step "2. Build AAR tunggal"
if (cd "$ROOT" && ./gradlew singleAar --console=plain -q); then
  AAR="$(ls -t "$ROOT"/build/outputs/aar-single/*.aar | head -1)"
  record "2. Build AAR tunggal" "PASS ($(basename "$AAR"))"
else
  record "2. Build AAR tunggal" "FAIL"; AAR=""
fi

# 3. Verifikasi statis
step "3. Verifikasi statis AAR"
if [ -n "$AAR" ] && python3 "$ROOT/tools/verify_single_aar.py" "$AAR"; then
  record "3. Verifikasi statis AAR" "PASS"
else
  record "3. Verifikasi statis AAR" "FAIL"
fi

# 4. CVE
step "4. Scan CVE"
if [ "$SKIP_CVE" = 1 ]; then
  record "4. Scan CVE" "SKIP"
else
  python3 "$ROOT/tools/cve_scan.py" --md "$ROOT/docs/CVE_SCAN.md"; rc=$?
  case $rc in
    0) record "4. Scan CVE" "PASS (0 kerentanan, docs/CVE_SCAN.md)" ;;
    1) record "4. Scan CVE" "FAIL (ada kerentanan, lihat docs/CVE_SCAN.md)" ;;
    *) record "4. Scan CVE" "WARN (gagal query, cek koneksi)" ;;
  esac
fi

# 5. Build app uji kosong
step "5. Build app uji kosong (release + R8)"
APK=""
if [ -n "$AAR" ]; then
  rm -f "$DEP"/app/libs/*.aar && cp "$AAR" "$DEP/app/libs/"
  if ! grep -q '^sdk.dir=' "$DEP/local.properties" 2>/dev/null; then
    SDKDIR="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
    echo "sdk.dir=$SDKDIR" >> "$DEP/local.properties"
  fi
  if (cd "$DEP" && ./gradlew :app:assembleRelease --console=plain -q); then
    APK="$DEP/app/build/outputs/apk/release/app-release.apk"
    EXTRA="$(cd "$DEP" && ./gradlew :app:dependencies --configuration releaseRuntimeClasspath --console=plain -q \
      | grep -E -- '--- ' | sed -E 's/^[| +\\-]*--- //; s/ \(\*\)//' \
      | grep -vE '^org\.jetbrains\.kotlin:kotlin-stdlib|^org\.jetbrains:annotations' || true)"
    if [ -z "$EXTRA" ]; then
      record "5. App uji: classpath" "PASS (hanya kotlin-stdlib)"
    else
      record "5. App uji: classpath" "FAIL (ada dependency lain: $(echo $EXTRA | tr '\n' ' '))"
    fi
  else
    record "5. App uji: build release" "FAIL"
  fi
else
  record "5. App uji" "FAIL (tidak ada AAR)"
fi

# 6. Device
step "6. Uji di device"
SERIAL="${ANDROID_SERIAL:-$(adb devices 2>/dev/null | awk 'NR>1 && $2=="device" {print $1; exit}')}"
if [ "$SKIP_DEVICE" = 1 ]; then
  record "6. Uji di device" "SKIP"
elif [ -z "$APK" ]; then
  record "6. Uji di device" "FAIL (APK tidak ada)"
elif [ -z "$SERIAL" ]; then
  record "6. Uji di device" "SKIP (tidak ada device adb)"
else
  PKG=com.imi.dolphin.depcheck
  adb -s "$SERIAL" install -r "$APK" >/dev/null
  adb -s "$SERIAL" logcat -c
  adb -s "$SERIAL" shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1
  adb -s "$SERIAL" shell am start -n "$PKG/.MainActivity" >/dev/null
  RESULT=""
  for _ in $(seq 1 50); do
    sleep 2
    RESULT="$(adb -s "$SERIAL" logcat -d -s DEPCHECK:I | grep -o 'DEPCHECK RESULT: .*' | head -1)"
    [ -n "$RESULT" ] && break
  done
  adb -s "$SERIAL" logcat -d -s DEPCHECK:I | grep -E 'DEPCHECK' | sed -E 's/^[0-9-]+ [0-9:.]+ +[0-9]+ +[0-9]+ I //'
  adb -s "$SERIAL" shell am force-stop "$PKG" >/dev/null 2>&1
  adb -s "$SERIAL" uninstall "$PKG" >/dev/null 2>&1
  case "$RESULT" in
    "DEPCHECK RESULT: PASS") record "6. Uji di device ($SERIAL)" "PASS" ;;
    "") record "6. Uji di device ($SERIAL)" "FAIL (tidak ada hasil dalam 100 detik)" ;;
    *) record "6. Uji di device ($SERIAL)" "FAIL (${RESULT#DEPCHECK RESULT: })" ;;
  esac
fi

echo; echo "================ RINGKASAN"
for r in "${RESULTS[@]}"; do echo "$r"; done
[ "$FAILED" = 0 ] && echo "HASIL AKHIR: LOLOS" || echo "HASIL AKHIR: GAGAL"
exit $FAILED

#!/usr/bin/env python3
"""
Verifikasi statis AAR tunggal (tanpa device). Cocok untuk CI.

Pakai:  python3 tools/verify_single_aar.py [path/ke.aar]   (default: AAR tunggal terbaru di build/outputs/aar-single)
Exit:   0 = lolos, 1 = gagal

Yang dicek:
  1. Struktur AAR: classes.jar, manifest, proguard.txt, notices, SBOM.
  2. Semua class berada di bawah com/imi/dolphin/livechat/ (tidak ada library di package aslinya).
  3. Tidak ada referensi runtime (constant pool: Class, NameAndType, MethodType) ke package library asli.
  4. Setiap referensi ke class di luar AAR termasuk yang diizinkan (platform Android/JDK, Kotlin stdlib, opsional).
  5. Rule R8 penting ada di proguard.txt.
  6. Setiap komponen SBOM tercantum di THIRD_PARTY_NOTICES.
"""
import io, json, pathlib, struct, sys, zipfile

ROOT = pathlib.Path(__file__).resolve().parent.parent
SDK_PREFIX = "com/imi/dolphin/livechat/"
FORBIDDEN = ("okhttp3/", "okio/", "retrofit2/", "io/reactivex/", "com/google/gson/", "org/reactivestreams/",
             "org/greenrobot/", "timber/log/", "ua/naiksoftware/", "com/fasterxml/", "org/java_websocket/",
             "kotlin/reflect/full/", "kotlin/reflect/jvm/", "androidx/")
# Rujukan keluar yang diizinkan: platform, Kotlin stdlib, dan dependency opsional milik library (tidak wajib di app).
ALLOWED_EXTERNAL = ("java/", "javax/", "android/", "dalvik/", "sun/misc/", "org/json/", "kotlin/",
                    "kotlinx/coroutines/",            # hanya Retrofit KotlinExtensions (fungsi suspend), tidak dipakai SDK
                    "org/conscrypt/", "org/bouncycastle/", "org/openjsse/",  # provider TLS opsional OkHttp
                    "org/codehaus/mojo/animal_sniffer/", "org/jetbrains/annotations/")
REQUIRED_RULES = ("@com.imi.dolphin.livechat.eventbus.Subscribe <methods>",
                  "com.imi.dolphin.livechat.shaded.rx.rxjava3.core.Single",
                  "@com.imi.dolphin.livechat.shaded.retrofit2.http.* <methods>")


def class_refs(data):
    """Nama class yang dirujuk lewat constant pool (bentuk internal, mis. 'java/lang/String')."""
    if data[:4] != b"\xca\xfe\xba\xbe":
        return set()
    count = struct.unpack(">H", data[8:10])[0]
    i, idx, utf8, cls, desc = 10, 1, {}, [], []
    while idx < count:
        tag = data[i]
        if tag == 1:
            n = struct.unpack(">H", data[i + 1:i + 3])[0]
            utf8[idx] = data[i + 3:i + 3 + n].decode("utf-8", "replace"); i += 3 + n
        elif tag == 7:
            cls.append(struct.unpack(">H", data[i + 1:i + 3])[0]); i += 3
        elif tag in (8, 16, 19, 20):
            if tag == 16: desc.append(struct.unpack(">H", data[i + 1:i + 3])[0])
            i += 3
        elif tag == 12:
            desc.append(struct.unpack(">H", data[i + 3:i + 5])[0]); i += 5
        elif tag in (3, 4, 9, 10, 11, 17, 18):
            i += 5
        elif tag in (5, 6):
            i += 9; idx += 1
        elif tag == 15:
            i += 4
        else:
            raise ValueError(f"tag constant pool tidak dikenal: {tag}")
        idx += 1
    out = set()
    for k in cls:
        n = utf8.get(k, "")
        out.add(n.lstrip("[").removeprefix("L").removesuffix(";"))
    for k in desc:
        d = utf8.get(k, "")
        j = 0
        while (j := d.find("L", j)) != -1:
            e = d.find(";", j)
            if e == -1: break
            name = d[j + 1:e]
            if "/" in name: out.add(name)
            j = e + 1
    return {n for n in out if n and "/" in n}


def main():
    if len(sys.argv) > 1:
        aar = pathlib.Path(sys.argv[1])
    else:
        found = sorted((ROOT / "build/outputs/aar-single").glob("*.aar"), key=lambda p: p.stat().st_mtime)
        if not found:
            print("Tidak ada AAR tunggal di build/outputs/aar-single. Jalankan ./gradlew singleAar dulu.")
            return 1
        aar = found[-1]
    errors, notes = [], []
    z = zipfile.ZipFile(aar)
    names = set(z.namelist())
    for need in ("classes.jar", "AndroidManifest.xml", "proguard.txt",
                 "assets/dolphin-livechat/THIRD_PARTY_NOTICES.txt", "assets/dolphin-livechat/sbom.cdx.json"):
        if need not in names: errors.append(f"tidak ada di AAR: {need}")
    if errors: return report(aar, errors, notes)

    jar = zipfile.ZipFile(io.BytesIO(z.read("classes.jar")))
    classes = {n[:-6]: jar.read(n) for n in jar.namelist() if n.endswith(".class") and not n.startswith("META-INF/")}
    outside = sorted(n for n in classes if not n.startswith(SDK_PREFIX))
    if outside: errors.append(f"{len(outside)} class di luar {SDK_PREFIX}, mis. {outside[:3]}")

    forbidden, unknown = {}, {}
    for name, data in classes.items():
        for ref in class_refs(data):
            if ref in classes: continue
            if ref.startswith(FORBIDDEN):
                forbidden.setdefault(ref, name)
            elif not ref.startswith(ALLOWED_EXTERNAL):
                unknown.setdefault(ref.rsplit("/", 1)[0], name)
    if forbidden: errors.append(f"rujukan ke package library ASLI: {dict(list(forbidden.items())[:5])}")
    if unknown: errors.append(f"rujukan keluar yang tidak dikenal (dependency baru?): {dict(list(unknown.items())[:5])}")

    rules = z.read("proguard.txt").decode()
    for r in REQUIRED_RULES:
        if r not in rules: errors.append(f"rule R8 hilang: {r}")

    sbom = json.loads(z.read("assets/dolphin-livechat/sbom.cdx.json"))
    notices = z.read("assets/dolphin-livechat/THIRD_PARTY_NOTICES.txt").decode()
    sdk_version = sbom.get("metadata", {}).get("component", {}).get("version", "")
    if not sdk_version or "@SDK_VERSION@" in sdk_version or "@SDK_VERSION@" in notices:
        errors.append("versi SDK tidak tertanam di SBOM/notices (placeholder @SDK_VERSION@ masih ada)")
    elif sdk_version not in aar.name:
        errors.append(f"nama file AAR tidak memuat versi SDK {sdk_version}")
    if "com/imi/dolphin/livechat/DolphinLiveChatVersion" not in classes:
        errors.append("kelas DolphinLiveChatVersion tidak ada")
    for c in sbom["components"]:
        if c["name"] not in notices: errors.append(f"komponen SBOM tidak ada di notices: {c['name']}")

    notes.append(f"{len(classes)} class, semua di bawah {SDK_PREFIX}" if not outside else "")
    notes.append(f"versi SDK: {sdk_version}")
    notes.append(f"{len(sbom['components'])} komponen di SBOM")
    manifest = z.read("AndroidManifest.xml").decode(errors="replace")
    notes.append("permission: " + ", ".join(sorted({p.split('"')[1] for p in manifest.split("uses-permission")[1:] if '"' in p})))
    return report(aar, errors, notes)


def report(aar, errors, notes):
    print(f"AAR: {aar.name}")
    for n in notes:
        if n: print(f"  - {n}")
    if errors:
        print("HASIL: GAGAL")
        for e in errors: print(f"  x {e}")
        return 1
    print("HASIL: LOLOS")
    return 0


if __name__ == "__main__":
    sys.exit(main())

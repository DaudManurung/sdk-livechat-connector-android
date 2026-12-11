#!/usr/bin/env python3
"""
Scan CVE untuk library yang di-embed di AAR tunggal, berdasarkan legal/sbom.cdx.json.

Sumber: OSV (https://osv.dev, menggabungkan GitHub Advisory, NVD, dll.) + versi terbaru dari Maven Central.
Hanya nama paket dan versi yang dikirim ke layanan publik tersebut.

Pakai:   python3 tools/cve_scan.py [--md laporan.md]
Exit:    0 = tidak ada kerentanan yang diketahui, 1 = ada kerentanan, 2 = gagal query
"""
import json, sys, urllib.request, datetime, pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
SBOM = ROOT / "legal" / "sbom.cdx.json"


def http_json(url, body=None, timeout=30):
    req = urllib.request.Request(url, data=json.dumps(body).encode() if body is not None else None,
                                 headers={"Content-Type": "application/json", "User-Agent": "sdk-cve-scan"})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return json.loads(r.read().decode())


def severity(v):
    for s in v.get("severity", []) or []:
        if s.get("type", "").startswith("CVSS"):
            return s.get("score", "")
    return (v.get("database_specific") or {}).get("severity", "") or "-"


def fixed_versions(v, name):
    out = set()
    for a in v.get("affected", []):
        if a.get("package", {}).get("name") != name:
            continue
        for r in a.get("ranges", []):
            for e in r.get("events", []):
                if "fixed" in e:
                    out.add(e["fixed"])
    return sorted(out)


def _vtuple(v):
    import re
    return tuple(int(x) for x in re.findall(r"\d+", v)[:4])


def latest_maven(group, artifact):
    """(terbaru stabil, terbaru stabil di major yang sama) dari maven-metadata.xml Maven Central."""
    import re
    url = f"https://repo1.maven.org/maven2/{group.replace('.', '/')}/{artifact}/maven-metadata.xml"
    try:
        req = urllib.request.Request(url, headers={"User-Agent": "sdk-cve-scan"})
        xml = urllib.request.urlopen(req, timeout=20).read().decode()
    except Exception:
        return None
    stable = [v for v in re.findall(r"<version>([^<]+)</version>", xml)
              if not re.search(r"(?i)alpha|beta|rc|-m\d|snapshot|preview", v)]
    return sorted(stable, key=_vtuple) if stable else None


def main():
    md_out = sys.argv[sys.argv.index("--md") + 1] if "--md" in sys.argv else None
    comps = json.loads(SBOM.read_text())["components"]
    maven = [c for c in comps if c.get("purl", "").startswith("pkg:maven/")]
    other = [c for c in comps if c not in maven]

    try:
        res = http_json("https://api.osv.dev/v1/querybatch", {"queries": [
            {"package": {"ecosystem": "Maven", "name": f"{c['group']}:{c['name']}"}, "version": c["version"]} for c in maven
        ]})["results"]
    except Exception as e:
        print(f"GAGAL query OSV: {e}", file=sys.stderr)
        return 2

    rows, found = [], 0
    for c, r in zip(maven, res):
        name = f"{c['group']}:{c['name']}"
        vulns = []
        for v in r.get("vulns", []) or []:
            d = http_json(f"https://api.osv.dev/v1/vulns/{v['id']}")
            aliases = [a for a in d.get("aliases", []) if a.startswith("CVE-")]
            vulns.append({"id": v["id"], "cve": ", ".join(aliases) or "-", "summary": (d.get("summary") or "")[:90],
                          "severity": severity(d), "fixed": ", ".join(fixed_versions(d, name)) or "-"})
        found += len(vulns)
        versions = latest_maven(c["group"], c["name"]) or []
        major = _vtuple(c["version"])[:1]
        same_major = [v for v in versions if _vtuple(v)[:1] == major]
        latest = (versions[-1] if versions else "?", same_major[-1] if same_major else "?")
        rows.append((c, vulns, latest))

    today = datetime.date.today().isoformat()
    lines = [f"# Hasil scan CVE: library di AAR tunggal ({today})", "",
             "Sumber: OSV.dev (GitHub Advisory, NVD, dll.) dan Maven Central. Input: `legal/sbom.cdx.json`.", "",
             "| Library | Versi di AAR | Terbaru (major sama) | Terbaru (stabil) | Kerentanan diketahui |", "|---|---|---|---|---|"]
    for c, vulns, latest in rows:
        status = "tidak ada" if not vulns else f"**{len(vulns)}**"
        lines.append(f"| `{c['group']}:{c['name']}` | {c['version']} | {latest[1]} | {latest[0]} | {status} |")
    for c in other:
        lines.append(f"| `{c.get('group','')}/{c['name']}` | {c['version']} | - | - | tidak bisa dicek otomatis (salinan source, bukan artefak Maven) |")
    details = [(c, v) for c, vulns, _ in rows for v in vulns]
    if details:
        lines += ["", "## Detail kerentanan", "", "| Library | ID | CVE | Severity | Diperbaiki di | Ringkasan |", "|---|---|---|---|---|---|"]
        for c, v in details:
            lines.append(f"| `{c['name']}` {c['version']} | {v['id']} | {v['cve']} | {v['severity']} | {v['fixed']} | {v['summary']} |")
    lines += ["", f"Total kerentanan diketahui: **{found}**"]
    report = "\n".join(lines)
    print(report)
    if md_out:
        pathlib.Path(md_out).write_text(report + "\n")
    return 1 if found else 0


if __name__ == "__main__":
    sys.exit(main())

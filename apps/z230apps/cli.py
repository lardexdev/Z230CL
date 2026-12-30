"""Pipeline: firmware files -> internal-storage layout.

Usage: python3 -m z230apps.cli <firmware_dir> <files/z230 root>
Encrypted payloads are reported as blocked (not faked); decrypted FFS is
extracted to factoryfs/, decrypted RC1/RC2 carved resources to rsrc/,
IMRC reported with variant for offline decompression step.
"""
from __future__ import annotations
import json, os, sys
from .sniff import sniff, payload_of
from .fat16 import FatImage, NotFatError
from .rsrc import carve, scan_strings
from .store import ensure_layout


def process_file(path: str, layout: dict[str, str]) -> dict:
    with open(path, "rb") as fh:
        data = fh.read()
    s = sniff(data)
    name = os.path.basename(path)
    report = {"file": name, "kind": s.kind, "size": s.size,
              "payload_size": s.payload_size, "footer": s.footer,
              "imrc": s.imrc, "notes": s.notes}
    if s.encrypted:
        report["status"] = "blocked: encrypted 8B ECB payload, decrypt first"
        return report
    if s.kind == "imrc":
        report["status"] = ("blocked: IMRC-compressed; decompress offline "
                            f"(variant {s.imrc['variant']}) then re-run")
        return report
    lower = name.lower()
    if lower.endswith(".ffs") or s.kind == "fat16":
        try:
            written = FatImage(payload_of(data)).extract_to(layout["factoryfs"])
            report["status"] = f"extracted {len(written)} files to factoryfs/"
            report["files"] = [os.path.relpath(w, layout["factoryfs"]) for w in written]
            return report
        except NotFatError as e:
            report["status"] = f"non-standard FFS ({e}); carving instead"
    # RC1/RC2/plain: carve resources into rsrc/<stem>/
    stem = os.path.splitext(name)[0]
    dest = os.path.join(layout["rsrc"], stem)
    os.makedirs(dest, exist_ok=True)
    carved = carve(data)
    saved = []
    for idx, c in enumerate(carved):
        if not c.data:
            continue
        fn = f"{idx:04d}_{c.offset:08x}.{c.kind}"
        with open(os.path.join(dest, fn), "wb") as f:
            f.write(c.data)
        saved.append(fn)
    strings = scan_strings(data)
    with open(os.path.join(dest, "strings.json"), "w", encoding="utf-8") as f:
        json.dump({k: [s_ for _, s_ in v] for k, v in strings.items()},
                  f, ensure_ascii=False, indent=1)
    report["status"] = f"carved {len(saved)} resources to rsrc/{stem}/"
    report["carved"] = saved
    report["string_counts"] = {k: len(v) for k, v in strings.items()}
    return report


def main(argv: list[str]) -> int:
    if len(argv) != 3:
        print(__doc__); return 2
    fw_dir, root = argv[1], argv[2]
    layout = ensure_layout(root)
    reports = []
    for name in sorted(os.listdir(fw_dir)):
        path = os.path.join(fw_dir, name)
        if os.path.isfile(path):
            reports.append(process_file(path, layout))
    print(json.dumps(reports, indent=1, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))

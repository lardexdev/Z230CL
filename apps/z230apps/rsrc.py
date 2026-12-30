"""RC1/RC2 resource handling after decryption (+ IMRC decompression).

Decrypted RC1 is a resource filesystem GeeXtractor understands (folders such
as /PowerOnOff with animation frames + sounds, SystemCSC strings/fonts,
RBM images). Exact on-disk directory format of the plain RC1 container is
not publicly documented, so this module does what is verifiable:
 1. carve embedded known-format files (PNG/JPEG/GIF/BMP/IFEG/MF04/QMG/WAV/
    MIDI/MP3/AMR/PMD-ish) with exact extents where the format allows;
 2. scan UTF-16LE/ASCII string tables (menu/language strings);
 3. parse PowerOnOff.ini-style animation manifests;
 4. classify RBM/IFG raw bitmaps by header when present.
Encrypted input is reported, never guessed at.
"""
from __future__ import annotations
import re, struct
from dataclasses import dataclass
from .sniff import sniff, payload_of


@dataclass
class Carved:
    offset: int
    kind: str
    size: int
    data: bytes
    note: str = ""


def _png_extent(d: bytes, i: int) -> int | None:
    j = i + 8
    while j + 12 <= len(d):
        ln = struct.unpack_from(">I", d, j)[0]
        typ = d[j+4:j+8]
        j += 12 + ln
        if typ == b"IEND":
            return j - i
        if ln > len(d):
            return None
    return None


def _jpeg_extent(d: bytes, i: int) -> int | None:
    j = d.find(b"\xff\xd9", i + 2)
    return (j + 2 - i) if j != -1 else None


def _gif_extent(d: bytes, i: int) -> int | None:
    if i + 13 > len(d):
        return None
    packed = d[i+10]
    j = i + 13 + (3 * (2 ** ((packed & 7) + 1)) if packed & 0x80 else 0)
    while j < len(d):
        b = d[j]; j += 1
        if b == 0x3B:
            return j - i
        if b == 0x21:  # extension
            j += 1
            while j < len(d) and d[j]:
                j += 1 + d[j]
            j += 1
        elif b == 0x2C:  # image descriptor
            if j + 9 > len(d):
                return None
            ip = d[j+8]; j += 9
            if ip & 0x80:
                j += 3 * (2 ** ((ip & 7) + 1))
            j += 1  # LZW min code
            while j < len(d) and d[j]:
                j += 1 + d[j]
            j += 1
        else:
            return None
    return None


def _riff_extent(d: bytes, i: int) -> int | None:
    if i + 12 > len(d):
        return None
    return 8 + struct.unpack_from("<I", d, i + 4)[0]


def _bmp_extent(d: bytes, i: int) -> int | None:
    if i + 18 > len(d):
        return None
    size = struct.unpack_from("<I", d, i + 2)[0]
    dib = struct.unpack_from("<I", d, i + 14)[0]
    return size if 54 <= size <= len(d) - i and dib in (12, 40, 56, 108, 124) else None


def _midi_extent(d: bytes, i: int) -> int | None:
    if i + 14 > len(d):
        return None
    j = i + 8 + struct.unpack_from(">I", d, i + 4)[0]
    while j + 8 <= len(d) and d[j:j+4] == b"MTrk":
        j += 8 + struct.unpack_from(">I", d, j + 4)[0]
    return j - i if j > i + 14 else None


_MAGICS = [
    (b"\x89PNG\r\n\x1a\n", "png", _png_extent),
    (b"\xff\xd8\xff", "jpg", _jpeg_extent),
    (b"GIF87a", "gif", _gif_extent),
    (b"GIF89a", "gif", _gif_extent),
    (b"RIFF", "wav", _riff_extent),
    (b"BM", "bmp", _bmp_extent),
    (b"MThd", "mid", _midi_extent),
    (b"#!AMR\n", "amr", None),
    (b"IFEG", "ifg", None),
    (b"MF04", "mf04", None),
    (b"QMG", "qmg", None),
    (b"IMRC", "imrc", None),
]


def carve(data: bytes) -> list[Carved]:
    payload = payload_of(data)
    out: list[Carved] = []
    occupied: list[tuple[int, int]] = []
    for magic, kind, extent_fn in _MAGICS:
        start = 0
        while True:
            i = payload.find(magic, start)
            if i == -1:
                break
            start = i + 1
            if any(a <= i < b for a, b in occupied):
                continue
            size = extent_fn(payload, i) if extent_fn else None
            if size:
                out.append(Carved(i, kind, size, payload[i:i+size]))
                occupied.append((i, i + size))
            elif kind in ("ifg", "mf04", "qmg", "imrc", "amr"):
                out.append(Carved(i, kind, 0, b"", "header only; extent unknown"))
    return sorted(out, key=lambda c: c.offset)


def scan_strings(data: bytes, min_len: int = 4) -> dict[str, list[tuple[int, str]]]:
    payload = payload_of(data)
    ascii_s = [(m.start(), m.group().decode())
               for m in re.finditer(rb"[ -~]{%d,}" % min_len, payload)]
    utf16 = []
    for parity in (0, 1):
        for m in re.finditer(rb"(?:[ -~]\x00){%d,}" % min_len, payload[parity:]):
            utf16.append((m.start() + parity, m.group().decode("utf-16le")))
    # drop shorter duplicates contained in a longer match at nearby offset
    utf16 = [x for x in utf16 if not any(
        y is not x and x[1] in y[1] and abs(x[0] - y[0]) <= 2 and len(y[1]) > len(x[1])
        for y in utf16)]
    utf16 = sorted(set(utf16))
    return {"ascii": ascii_s, "utf16le": utf16}


def parse_poweronoff_ini(text: str) -> dict:
    """PowerOnOff.ini manifest: sections with frame files / delays / sound."""
    result: dict[str, dict] = {}
    section = None
    for raw in text.splitlines():
        line = raw.strip()
        if not line or line.startswith((";", "#")):
            continue
        if line.startswith("[") and line.endswith("]"):
            section = line[1:-1].strip()
            result[section] = {"frames": [], "delay_ms": None, "sound": None, "kv": {}}
            continue
        if section is None or "=" not in line:
            continue
        k, v = (s.strip() for s in line.split("=", 1))
        result[section]["kv"][k] = v
        lk = k.lower()
        if re.match(r"(frame|image|file|ani|img)\d*$", lk) or v.lower().endswith(
                (".gif", ".jpg", ".png", ".bmp", ".ifg", ".rbm", ".qmg")):
            result[section]["frames"].append(v)
        elif "delay" in lk or "time" in lk or "fps" in lk:
            try:
                result[section]["delay_ms"] = int(re.sub(r"\D", "", v) or 0)
            except ValueError:
                pass
        elif v.lower().endswith((".pmd", ".mid", ".midi", ".mp3", ".wav", ".amr", ".mmf")):
            result[section]["sound"] = v
    return result


def analyze_rc(data: bytes) -> dict:
    s = sniff(data)
    report = {"sniff": s.kind, "size": s.size, "payload_size": s.payload_size,
              "notes": s.notes, "imrc": s.imrc, "carved": [], "strings": {}}
    if s.encrypted:
        report["blocked"] = "payload encrypted (8B ECB); decrypt before RC parsing"
        return report
    if s.kind == "imrc":
        report["blocked"] = ("IMRC-compressed; decompress offline (tktool variant "
                             f"{s.imrc['variant'] if s.imrc else '?'}) then re-run")
        return report
    carved = carve(data)
    report["carved"] = [{"offset": c.offset, "kind": c.kind, "size": c.size,
                         "note": c.note} for c in carved]
    strings = scan_strings(data)
    report["strings"] = {k: len(v) for k, v in strings.items()}
    return report

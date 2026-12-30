"""Container sniffing for Samsung Qualcomm-era firmware payloads.

Known facts encoded here (see README for sources):
- Z230 package files carry a 1024-byte footer: 768 B encrypted-zero blocks
  (eb9d517c7cd4d782 repeated) + 256 B plain trailer starting ababcdab,
  then u32le payload size, then u32le 0x400. Payload = file[:-1024].
- Payloads are 8-byte ECB encrypted; zero block is eb9d517c7cd4d782.
- Decrypted RC1 may start with IMRC (compressed) or be a plain resource FS.
- Decrypted FFS is usually FAT16, older SGH-Z may be non-standard.
"""
from __future__ import annotations
import struct
from dataclasses import dataclass, field

ZERO_CT = bytes.fromhex("eb9d517c7cd4d782")
FOOTER_MAGIC = bytes.fromhex("ababcdab")
IMRC_TK15_HEADS = {b"IMRC\x00\x04\x00\x02", b"IMRC\x00\x02\x01\x03",
                   b"IMRC\x00\x05\x00\x02", b"IMRC\x00\x00\x01\x03"}


@dataclass
class Sniff:
    kind: str                 # encrypted|imrc|fat16|plain|unknown|empty
    size: int
    payload_size: int | None = None
    footer: dict | None = None
    imrc: dict | None = None
    fat: dict | None = None
    notes: list[str] = field(default_factory=list)

    @property
    def encrypted(self) -> bool:
        return self.kind == "encrypted"


def parse_footer(data: bytes) -> dict | None:
    if len(data) < 1024:
        return None
    foot = data[-1024:]
    if foot[768:772] != FOOTER_MAGIC:
        return None
    payload_size, field400 = struct.unpack_from("<II", foot, 772)
    # Field is encrypted-region end (= trailer offset, file-256) minus
    # 0..4 B alignment padding on Z230 files, NOT payload length.
    zero_blocks = sum(1 for i in range(0, 768, 8) if foot[i:i+8] == ZERO_CT)
    return {"payload_size": payload_size, "field_0x400": field400,
            "zero_blocks_in_footer": zero_blocks,
            "size_matches": len(data) - 1024 <= payload_size <= len(data) - 256,
            "encrypted_end": payload_size,
            "trailer_hex": foot[768:800].hex()}


def parse_imrc_header(data: bytes) -> dict | None:
    if len(data) < 32 or data[:4] != b"IMRC":
        return None
    words = struct.unpack_from("<8I", data, 0)
    if data[:8] in IMRC_TK15_HEADS:
        variant = "tktool15"
    elif data[8:12] == b"\x0c\x00\x00\x00":
        variant = "tktool12"
    elif data[8:12] == b"\x0b\x00\x00\x00":
        variant = "tktool10"
    elif data[:8] == b"IMRC\x04\x00\x00\x00":
        variant = "tktool10-softbank"
    else:
        variant = "unknown"
    # XDA observations: +0x04 often 0x1000 (block), +0x08 index type,
    # +0x14 decompressed size (LE) on some variants, then offset table.
    return {"variant": variant, "words": [hex(w) for w in words],
            "block_size_guess": words[1], "index_type_guess": words[2],
            "decompressed_size_guess": words[5]}


def parse_fat_bpb(data: bytes) -> dict | None:
    if len(data) < 512:
        return None
    bps, spc = struct.unpack_from("<HB", data, 11)
    rsvd, nfats, root_entries = struct.unpack_from("<HBH", data, 14)
    total16, media, fat_secs = struct.unpack_from("<HBH", data, 19)
    if bps not in (512, 1024, 2048, 4096) or spc == 0 or spc & (spc - 1):
        return None
    if nfats == 0 or rsvd == 0 or fat_secs == 0:
        return None
    if data[510:512] not in (b"\x55\xaa", b"\x00\x00"):
        return None
    total = total16 or struct.unpack_from("<I", data, 32)[0]
    return {"bytes_per_sector": bps, "sectors_per_cluster": spc,
            "reserved_sectors": rsvd, "fats": nfats,
            "root_entries": root_entries, "total_sectors": total,
            "media": media, "fat_sectors": fat_secs,
            "oem": data[3:11].decode("ascii", "replace"),
            "label": data[43:54].decode("ascii", "replace").strip()}


def sniff(data: bytes) -> Sniff:
    if not data:
        return Sniff("empty", 0)
    footer = parse_footer(data)
    payload = data[:-1024] if footer else data
    notes = []
    if footer:
        notes.append("1024B Samsung footer; payload excludes footer")
        if not footer["size_matches"]:
            notes.append(f"footer payload_size {footer['payload_size']} != {len(payload)}")
    # Encrypted: aligned 8B blocks, zero-CT repeats dominate padding areas.
    blocks = [payload[i:i+8] for i in range(0, len(payload) - 7, 8)]
    zero_ct = sum(1 for b in blocks if b == ZERO_CT)
    imrc = parse_imrc_header(payload)
    fat = parse_fat_bpb(payload)
    if imrc:
        return Sniff("imrc", len(data), len(payload), footer, imrc, None, notes)
    if fat:
        return Sniff("fat16", len(data), len(payload), footer, None, fat, notes)
    if len(payload) % 8 == 0 and zero_ct >= 4:
        notes.append(f"{zero_ct} encrypted-zero blocks; 8B ECB payload, decrypt first")
        return Sniff("encrypted", len(data), len(payload), footer, None, None, notes)
    if footer and zero_ct >= 1:
        notes.append("footer present and encrypted-zero blocks present")
        return Sniff("encrypted", len(data), len(payload), footer, None, None, notes)
    return Sniff("plain" if _looks_plain(payload) else "unknown",
                 len(data), len(payload), footer, None, None, notes)


def _looks_plain(data: bytes) -> bool:
    head = data[:4096]
    printable = sum(1 for b in head if 9 <= b <= 13 or 32 <= b < 127)
    return printable > len(head) * 0.85


def payload_of(data: bytes) -> bytes:
    return data[:-1024] if parse_footer(data) else data

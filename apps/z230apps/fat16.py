"""Read-only FAT12/16 extractor (FFS after decryption).

Handles BPB, FAT chains, 8.3 + LFN entries, subdirectories, deleted-entry
skipping. Extraction is path-traversal safe. Non-standard SGH-Z FFS images
(no valid BPB) raise NotFatError so callers fall back to carving.
"""
from __future__ import annotations
import os, struct
from dataclasses import dataclass
from .sniff import parse_fat_bpb


class NotFatError(ValueError):
    pass


@dataclass
class FatEntry:
    path: str
    is_dir: bool
    size: int
    cluster: int
    data: bytes = b""


class FatImage:
    def __init__(self, data: bytes):
        bpb = parse_fat_bpb(data)
        if not bpb:
            raise NotFatError("no valid FAT BPB (encrypted or non-standard FFS)")
        self.data, self.bpb = data, bpb
        bps = bpb["bytes_per_sector"]
        self.cluster_size = bps * bpb["sectors_per_cluster"]
        self.fat_off = bpb["reserved_sectors"] * bps
        self.root_off = self.fat_off + bpb["fats"] * bpb["fat_sectors"] * bps
        self.root_bytes = bpb["root_entries"] * 32
        self.data_off = self.root_off + self.root_bytes
        total_clusters = ((bpb["total_sectors"] * bps - self.data_off)
                          // self.cluster_size) if bpb["total_sectors"] else 0
        self.fat_bits = 12 if 0 < total_clusters < 4085 else 16

    def _fat_next(self, cluster: int) -> int:
        if self.fat_bits == 16:
            off = self.fat_off + cluster * 2
            return struct.unpack_from("<H", self.data, off)[0] if off + 2 <= len(self.data) else 0xFFFF
        off = self.fat_off + cluster * 3 // 2
        if off + 2 > len(self.data):
            return 0xFFF
        v = struct.unpack_from("<H", self.data, off)[0]
        return (v >> 4) if cluster & 1 else (v & 0xFFF)

    def _chain(self, start: int) -> bytes:
        out, seen, c = bytearray(), set(), start
        eoc = 0xFFF8 if self.fat_bits == 16 else 0xFF8
        while 2 <= c < eoc and c not in seen:
            seen.add(c)
            off = self.data_off + (c - 2) * self.cluster_size
            out += self.data[off:off + self.cluster_size]
            c = self._fat_next(c)
        return bytes(out)

    def _dir_entries(self, raw: bytes, prefix: str, depth: int = 0):
        if depth > 16:
            return
        lfn_parts: dict[int, str] = {}
        for i in range(0, len(raw) - 31, 32):
            e = raw[i:i+32]
            first = e[0]
            if first == 0x00:
                break
            if first == 0xE5:
                lfn_parts.clear(); continue
            attr = e[11]
            if attr == 0x0F:  # LFN
                seq = first & 0x1F
                chars = e[1:11] + e[14:26] + e[28:32]
                lfn_parts[seq] = chars.decode("utf-16le", "ignore").split("\x00")[0]
                continue
            if attr & 0x08:  # volume label
                lfn_parts.clear(); continue
            if lfn_parts:
                name = "".join(lfn_parts[k] for k in sorted(lfn_parts))
                lfn_parts.clear()
            else:
                base = e[0:8].decode("ascii", "replace").strip()
                ext = e[8:11].decode("ascii", "replace").strip()
                name = base + ("." + ext if ext else "")
            if name in (".", "..") or not name:
                continue
            cluster = struct.unpack_from("<H", e, 26)[0]
            size = struct.unpack_from("<I", e, 28)[0]
            path = f"{prefix}/{name}" if prefix else name
            if attr & 0x10:
                yield FatEntry(path, True, 0, cluster)
                yield from self._dir_entries(self._chain(cluster), path, depth + 1)
            else:
                yield FatEntry(path, False, size, cluster,
                               self._chain(cluster)[:size])

    def entries(self) -> list[FatEntry]:
        root = self.data[self.root_off:self.root_off + self.root_bytes]
        return list(self._dir_entries(root, ""))

    def extract_to(self, dest: str) -> list[str]:
        dest = os.path.abspath(dest)
        written = []
        for e in self.entries():
            target = os.path.abspath(os.path.join(dest, e.path))
            if not target.startswith(dest + os.sep):
                continue  # traversal guard
            if e.is_dir:
                os.makedirs(target, exist_ok=True)
            else:
                os.makedirs(os.path.dirname(target), exist_ok=True)
                with open(target, "wb") as f:
                    f.write(e.data)
                written.append(target)
        return written

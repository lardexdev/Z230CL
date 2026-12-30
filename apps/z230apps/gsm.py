"""GSM 03.38 alphabet + SMS PDU (deliver/submit) encode/decode. Real codec."""
from __future__ import annotations
from datetime import datetime, timedelta, timezone

GSM7 = ("@£$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞ\x1bÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?"
        "¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà")
EXT = {0x0A: "\f", 0x14: "^", 0x28: "{", 0x29: "}", 0x2F: "\\",
       0x3C: "[", 0x3D: "~", 0x3E: "]", 0x40: "|", 0x65: "€"}
EXT_REV = {v: k for k, v in EXT.items()}


def septets(text: str) -> list[int] | None:
    out = []
    for ch in text:
        if ch in EXT_REV:
            out += [0x1B, EXT_REV[ch]]
        elif ch in GSM7:
            out.append(GSM7.index(ch))
        else:
            return None
    return out


def pack_septets(seps: list[int], fill_bits: int = 0) -> bytes:
    out, acc, bits = bytearray(), 0, fill_bits
    for s in seps:
        acc |= s << bits; bits += 7
        while bits >= 8:
            out.append(acc & 0xFF); acc >>= 8; bits -= 8
    if bits:
        out.append(acc & 0xFF)
    return bytes(out)


def unpack_septets(data: bytes, count: int, fill_bits: int = 0) -> list[int]:
    out, acc, bits, idx = [], 0, -fill_bits, 0
    while len(out) < count:
        while bits < 7 and idx < len(data):
            acc |= data[idx] << max(bits, 0) if bits >= 0 else data[idx] >> (-bits)
            bits += 8; idx += 1
        if bits < 7:
            break
        out.append(acc & 0x7F); acc >>= 7; bits -= 7
    return out


def decode_gsm7(data: bytes, count: int, fill_bits: int = 0) -> str:
    seps = unpack_septets(data, count, fill_bits)
    out, esc = [], False
    for s in seps:
        if esc:
            out.append(EXT.get(s, " ")); esc = False
        elif s == 0x1B:
            esc = True
        else:
            out.append(GSM7[s] if s < len(GSM7) else "?")
    return "".join(out)


def encode_gsm7(text: str) -> tuple[bytes, int] | None:
    seps = septets(text)
    return None if seps is None else (pack_septets(seps), len(seps))


def _bcd_number(raw: bytes, digits: int) -> str:
    out = []
    for b in raw:
        out.append(str(b & 0xF))
        if len(out) < digits:
            out.append(str(b >> 4))
    return "".join(out)[:digits].replace("a", "*").replace("b", "#")


def _encode_number(number: str) -> bytes:
    digits = number.lstrip("+")
    out = bytearray()
    for i in range(0, len(digits), 2):
        lo = int(digits[i]); hi = int(digits[i+1]) if i + 1 < len(digits) else 0xF
        out.append(lo | (hi << 4))
    return bytes(out)


def parse_sms_pdu(hex_or_bytes) -> dict:
    """Parse SMS-DELIVER / SMS-SUBMIT TPDU (no SMSC prefix handling beyond skip)."""
    d = bytes.fromhex(hex_or_bytes) if isinstance(hex_or_bytes, str) else bytes(hex_or_bytes)
    i = 0
    smsc = None
    if d:
        smsc_len = d[0]
        if smsc_len:
            smsc = _bcd_number(d[2:1+smsc_len], (smsc_len - 1) * 2)
        i = 1 + smsc_len
    first = d[i]; i += 1
    mti = first & 3
    result = {"smsc": smsc, "mti": mti, "type": {0: "deliver", 1: "submit"}.get(mti, "other"),
              "udhi": bool(first & 0x40)}
    if mti == 1:
        result["mr"] = d[i]; i += 1
    addr_len = d[i]; addr_type = d[i+1]; i += 2
    addr_bytes = (addr_len + 1) // 2
    number = _bcd_number(d[i:i+addr_bytes], addr_len); i += addr_bytes
    result["address"] = ("+" + number) if (addr_type & 0x70) == 0x10 else number
    result["pid"] = d[i]; result["dcs"] = d[i+1]; i += 2
    if mti == 0:  # SCTS 7 bytes semi-octet
        scts = [_bcd_number(d[i+k:i+k+1], 2) for k in range(7)]
        tz_quarters = int(scts[6][:2]) if scts[6][:2].isdigit() else 0
        sign = -1 if d[i+6] & 0x08 else 1
        try:
            dt = datetime(2000+int(scts[0]), int(scts[1]), int(scts[2]),
                          int(scts[3]), int(scts[4]), int(scts[5]),
                          tzinfo=timezone(sign * timedelta(minutes=15*tz_quarters)))
            result["timestamp"] = dt.isoformat()
        except ValueError:
            result["timestamp"] = None
        i += 7
    elif mti == 1 and (first & 0x18):  # VP present (relative 1B here)
        result["vp"] = d[i]; i += (1 if (first & 0x18) == 0x10 else 7)
    udl = d[i]; i += 1
    ud = d[i:]
    result["udl"] = udl
    concat = None; header_octets = 0
    if result["udhi"] and ud:
        header_octets = ud[0] + 1
        j = 1
        while j + 1 < header_octets:
            iei, ln = ud[j], ud[j+1]
            if iei == 0x00 and ln == 3:
                concat = {"ref": ud[j+2], "total": ud[j+3], "seq": ud[j+4]}
            elif iei == 0x08 and ln == 4:
                concat = {"ref": (ud[j+2] << 8) | ud[j+3], "total": ud[j+4], "seq": ud[j+5]}
            j += 2 + ln
    result["concat"] = concat
    dcs = result["dcs"]
    alphabet = (dcs >> 2) & 3
    if alphabet == 2:  # UCS2
        result["text"] = ud[header_octets:].decode("utf-16-be", "replace")
        result["encoding"] = "ucs2"
    elif alphabet == 1:
        result["text"] = ud[header_octets:].decode("latin-1")
        result["encoding"] = "8bit"
    else:
        fill = (7 - (header_octets * 8) % 7) % 7 if header_octets else 0
        header_septets = (header_octets * 8 + fill) // 7 if header_octets else 0
        result["text"] = decode_gsm7(ud[header_octets:], udl - header_septets, fill)
        result["encoding"] = "gsm7"
    return result


def build_sms_submit(number: str, text: str, mr: int = 0) -> bytes:
    """SMS-SUBMIT TPDU without SMSC (prepend 00 for modem PDU mode)."""
    enc = encode_gsm7(text)
    if enc and enc[1] <= 160:
        ud, udl, dcs = enc[0], enc[1], 0x00
    else:
        ud = text.encode("utf-16-be"); udl, dcs = len(ud), 0x08
    digits = number.lstrip("+")
    ton = 0x91 if number.startswith("+") else 0x81
    return (bytes([0x01, mr, len(digits), ton]) + _encode_number(number)
            + bytes([0x00, dcs, udl]) + ud)

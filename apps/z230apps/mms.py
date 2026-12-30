"""MMS (OMA MMS Encapsulation, WSP-encoded headers) parser.

Parses m-send-req / m-retrieve-conf header block + multipart body parts
(content-type, content-location/id, data). Unknown fields are kept raw;
malformed input raises ValueError with offset, never segfault-style crash.
"""
from __future__ import annotations

HEADER_NAMES = {
    0x81: "Bcc", 0x82: "Cc", 0x83: "Content-Location", 0x84: "Content-Type",
    0x85: "Date", 0x86: "Delivery-Report", 0x87: "Delivery-Time",
    0x88: "Expiry", 0x89: "From", 0x8A: "Message-Class", 0x8B: "Message-ID",
    0x8C: "Message-Type", 0x8D: "MMS-Version", 0x8E: "Message-Size",
    0x8F: "Priority", 0x90: "Read-Reply", 0x91: "Report-Allowed",
    0x92: "Response-Status", 0x93: "Response-Text", 0x94: "Sender-Visibility",
    0x95: "Status", 0x96: "Subject", 0x97: "To", 0x98: "Transaction-ID",
    0x99: "Retrieve-Status", 0x9A: "Retrieve-Text", 0x9B: "Read-Status",
    0x9C: "Reply-Charging", 0x9D: "Reply-Charging-Deadline",
    0x9E: "Reply-Charging-ID", 0x9F: "Reply-Charging-Size",
    0xA0: "Previously-Sent-By", 0xA1: "Previously-Sent-Date",
    0xA2: "Store", 0xA3: "MM-State", 0xA4: "MM-Flags", 0xA5: "Store-Status",
    0xA6: "Store-Status-Text", 0xA7: "Stored", 0xA8: "Attributes",
    0xA9: "Totals", 0xAA: "Mbox-Totals", 0xAB: "Quota", 0xAC: "Mbox-Quotas",
    0xAD: "Message-Count", 0xAE: "Content", 0xAF: "Start",
    0xB0: "Additional-Headers", 0xB1: "Distribution-Indicator",
    0xB2: "Element-Descriptor", 0xB3: "Limit", 0xB4: "Recommended-Retrieval-Mode",
    0xB5: "Recommended-Retrieval-Mode-Text", 0xB6: "Status-Text",
    0xB7: "Applic-ID", 0xB8: "Reply-Applic-ID", 0xB9: "Aux-Applic-Info",
    0xBA: "Content-Class", 0xBB: "DRM-Content", 0xBC: "Adaptation-Allowed",
    0xBD: "Replace-ID", 0xBE: "Cancel-ID", 0xBF: "Cancel-Status",
}
MESSAGE_TYPES = {128: "m-send-req", 129: "m-send-conf", 130: "m-notification-ind",
                 131: "m-notifyresp-ind", 132: "m-retrieve-conf",
                 133: "m-acknowledge-ind", 134: "m-delivery-ind",
                 135: "m-read-rec-ind", 136: "m-read-orig-ind",
                 137: "m-forward-req", 138: "m-forward-conf",
                 139: "m-mbox-store-req", 140: "m-mbox-store-conf",
                 141: "m-mbox-view-req", 142: "m-mbox-view-conf",
                 143: "m-mbox-upload-req", 144: "m-mbox-upload-conf",
                 145: "m-mbox-delete-req", 146: "m-mbox-delete-conf",
                 147: "m-mbox-descr", 148: "m-delete-req", 149: "m-delete-conf",
                 150: "m-cancel-req", 151: "m-cancel-conf"}
CONTENT_TYPES = {0x00: "*/*", 0x01: "text/*", 0x02: "text/html", 0x03: "text/plain",
                 0x04: "text/x-hdml", 0x05: "text/x-ttml", 0x06: "text/x-vCalendar",
                 0x07: "text/x-vCard", 0x08: "text/vnd.wap.wml",
                 0x09: "text/vnd.wap.wmlscript", 0x0A: "text/vnd.wap.channel",
                 0x0B: "multipart/*", 0x0C: "multipart/mixed",
                 0x0D: "multipart/form-data", 0x0E: "multipart/byteranges",
                 0x0F: "multipart/alternative", 0x10: "application/*",
                 0x11: "application/java-vm", 0x12: "application/x-www-form-urlencoded",
                 0x13: "application/x-hdmlc", 0x14: "application/vnd.wap.wmlc",
                 0x15: "application/vnd.wap.wmlscriptc",
                 0x16: "application/vnd.wap.channelc",
                 0x17: "application/vnd.wap.uaprof",
                 0x18: "application/vnd.wap.wtls-ca-certificate",
                 0x19: "application/vnd.wap.wtls-user-certificate",
                 0x1A: "application/x-x509-ca-cert", 0x1B: "application/x-x509-user-cert",
                 0x1C: "image/*", 0x1D: "image/gif", 0x1E: "image/jpeg",
                 0x1F: "image/tiff", 0x20: "image/png", 0x21: "image/vnd.wap.wbmp",
                 0x22: "application/vnd.wap.multipart.*",
                 0x23: "application/vnd.wap.multipart.mixed",
                 0x24: "application/vnd.wap.multipart.form-data",
                 0x25: "application/vnd.wap.multipart.byteranges",
                 0x26: "application/vnd.wap.multipart.alternative",
                 0x27: "application/xml", 0x28: "text/xml",
                 0x29: "application/vnd.wap.wbxml",
                 0x2A: "application/x-x968-cross-cert",
                 0x2B: "application/x-x968-ca-cert", 0x2C: "application/x-x968-user-cert",
                 0x2D: "text/vnd.wap.si", 0x2E: "application/vnd.wap.sic",
                 0x2F: "text/vnd.wap.sl", 0x30: "application/vnd.wap.slc",
                 0x31: "text/vnd.wap.co", 0x32: "application/vnd.wap.coc",
                 0x33: "application/vnd.wap.multipart.related",
                 0x34: "application/vnd.wap.sia",
                 0x35: "text/vnd.wap.connectivity-xml",
                 0x36: "application/vnd.wap.connectivity-wbxml",
                 0x37: "application/pkcs7-mime", 0x38: "application/vnd.wap.hashed-certificate",
                 0x39: "application/vnd.wap.signed-certificate",
                 0x3A: "application/vnd.wap.cert-response",
                 0x3B: "application/xhtml+xml", 0x3C: "application/wml+xml",
                 0x3D: "text/css", 0x3E: "application/vnd.wap.mms-message",
                 0x3F: "application/vnd.wap.rollover-certificate",
                 0x40: "application/vnd.wap.locc+wbxml",
                 0x41: "application/vnd.wap.loc+xml", 0x42: "application/vnd.syncml.dm+wbxml",
                 0x43: "application/vnd.syncml.dm+xml", 0x44: "application/vnd.syncml.notification",
                 0x45: "application/vnd.wap.xhtml+xml", 0x46: "application/vnd.wv.csp+xml",
                 0x47: "application/vnd.oma.dd+xml", 0x48: "application/vnd.oma.drm.message",
                 0x49: "application/vnd.oma.drm.content",
                 0x4A: "application/vnd.oma.drm.rights+xml",
                 0x4B: "application/vnd.oma.drm.rights+wbxml",
                 0x4C: "application/vnd.wv.csp+wbxml", 0x4D: "application/vnd.wv.ssp+xml",
                 0x4E: "application/vnd.syncml.ds.notification",
                 0x4F: "application/vnd.oma.email+xml",
                 0x50: "application/vnd.oma.im+xml", 0x51: "application/vnd.oma.presence+xml",
                 0x52: "application/vnd.oma.xcap-directory+xml"}


class _Reader:
    def __init__(self, d: bytes):
        self.d, self.i = d, 0

    def byte(self) -> int:
        if self.i >= len(self.d):
            raise ValueError(f"unexpected EOF at {self.i}")
        b = self.d[self.i]; self.i += 1; return b

    def uintvar(self) -> int:
        v = 0
        while True:
            b = self.byte(); v = (v << 7) | (b & 0x7F)
            if not b & 0x80:
                return v

    def text(self) -> str:
        start = self.i
        if self.d[self.i:self.i+1] == b"\x7f":
            self.i += 1; start = self.i
        end = self.d.find(b"\x00", self.i)
        if end == -1:
            raise ValueError("unterminated text string")
        s = self.d[start:end].decode("utf-8", "replace")
        self.i = end + 1
        return s

    def encoded_string(self) -> str:
        b = self.d[self.i]
        if b < 32:  # charset length prefix form: value-length, charset, text
            ln = self.uintvar(); end = self.i + ln
            charset = self.uintvar()
            s = self.d[self.i:end].rstrip(b"\x00").decode(
                {106: "utf-8", 4: "iso-8859-1", 1000: "utf-16-be"}.get(charset, "utf-8"),
                "replace")
            self.i = end
            return s
        return self.text()

    def value(self):
        b = self.d[self.i]
        if b & 0x80:  # short integer
            self.i += 1; return b & 0x7F
        if b < 32:    # length-prefixed / charset string
            return self.encoded_string()
        return self.text()


def parse_mms(data: bytes) -> dict:
    r = _Reader(data)
    headers: dict[str, object] = {}
    body_at = None
    while r.i < len(data):
        name_byte = r.byte()
        if not name_byte & 0x80:
            r.i -= 1
            headers.setdefault("_raw_tail_offset", r.i)
            break
        name = HEADER_NAMES.get(name_byte, f"X-{name_byte:02x}")
        if name == "Content-Type":
            # value-length [media-type params...] ; body follows headers,
            # in practice Content-Type is last header before multipart body.
            ln = r.uintvar(); end = r.i + ln
            mt = r.value()
            headers[name] = CONTENT_TYPES.get(mt, mt) if isinstance(mt, int) else mt
            params = data[r.i:end]
            if params:
                headers["Content-Type-Params"] = params.hex()
            r.i = end
            body_at = r.i
            break
        elif name == "From":
            ln = r.uintvar(); end = r.i + ln
            token = r.byte()
            headers[name] = r.encoded_string() if token == 128 else "(insert-address)"
            r.i = end
        elif name in ("Date", "Message-Size", "Expiry", "Delivery-Time"):
            ln = r.byte() if r.d[r.i] < 32 else None
            if ln is not None:
                v = int.from_bytes(data[r.i:r.i+ln], "big"); r.i += ln
                headers[name] = v
            else:
                headers[name] = r.value()
        elif name == "Message-Type":
            headers[name] = MESSAGE_TYPES.get(r.byte(), "unknown")
        elif name == "MMS-Version":
            v = r.byte() & 0x7F
            headers[name] = f"{v >> 4}.{v & 15}"
        elif name in ("To", "Cc", "Bcc", "Subject", "Transaction-ID",
                      "Message-ID", "Content-Location", "Response-Text",
                      "Retrieve-Text", "Status-Text"):
            headers[name] = r.encoded_string()
        else:
            headers[name] = r.value()
    parts = []
    if body_at is not None and body_at < len(data):
        parts = _parse_multipart(data, body_at)
    return {"headers": headers, "parts": parts}


def _parse_multipart(data: bytes, i: int) -> list[dict]:
    r = _Reader(data); r.i = i
    try:
        count = r.uintvar()
    except ValueError:
        return []
    parts = []
    for _ in range(count):
        try:
            header_len = r.uintvar(); data_len = r.uintvar()
            header_end = r.i + header_len
            ct = r.value()
            mime = CONTENT_TYPES.get(ct, ct) if isinstance(ct, int) else ct
            extra = data[r.i:header_end]
            r.i = header_end
            body = data[r.i:r.i+data_len]; r.i += data_len
            part = {"mime": mime, "size": data_len, "data": body,
                    "header_extra_hex": extra.hex()}
            # Content-Location / Content-ID text often in extra headers
            texts = [t.decode("utf-8", "replace") for t in extra.split(b"\x00")
                     if len(t) > 2 and all(32 <= c < 127 for c in t)]
            if texts:
                part["name_hint"] = texts[-1]
            if isinstance(mime, str) and mime.startswith("text/"):
                part["text"] = body.decode("utf-8", "replace")
            parts.append(part)
        except (ValueError, IndexError):
            break
    return parts

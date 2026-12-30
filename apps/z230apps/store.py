"""Contacts + messages data layer persisted in internal-storage layout.

files/z230/
  factoryfs/  extracted FactoryFs (read-mostly, COW overlay by FS layer)
  rsrc/       extracted RC1/RC2 resources (read-only)
  efs/        THIS layer: contacts.json, messages.json, settings.json
              (atomic write via tmp+rename; guest DB format unknown until
               decryption, so JSON is the canonical CL store and importers
               accept vCard / SMS PDU / MMS headers)
  sdcard/     virtual microSD
"""
from __future__ import annotations
import json, os, re, time, uuid
from dataclasses import dataclass, field, asdict


def ensure_layout(root: str) -> dict[str, str]:
    paths = {name: os.path.join(root, name)
             for name in ("factoryfs", "rsrc", "efs", "sdcard")}
    for p in paths.values():
        os.makedirs(p, exist_ok=True)
    return paths


def _atomic_write(path: str, data: str) -> None:
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        f.write(data); f.flush(); os.fsync(f.fileno())
    os.replace(tmp, path)


@dataclass
class Contact:
    name: str
    numbers: list[str] = field(default_factory=list)
    email: str = ""
    group: str = ""
    speed_dial: int | None = None
    id: str = field(default_factory=lambda: uuid.uuid4().hex[:12])


@dataclass
class Message:
    kind: str                 # sms|mms
    direction: str            # in|out|draft
    address: str
    text: str = ""
    subject: str = ""
    timestamp: float = field(default_factory=time.time)
    read: bool = False
    attachments: list[dict] = field(default_factory=list)  # {name,mime,path}
    concat_ref: int | None = None
    id: str = field(default_factory=lambda: uuid.uuid4().hex[:12])


class Store:
    def __init__(self, root: str):
        self.paths = ensure_layout(root)
        self.efs = self.paths["efs"]
        self.contacts: list[Contact] = self._load("contacts.json", Contact)
        self.messages: list[Message] = self._load("messages.json", Message)
        self.settings: dict = self._load_json("settings.json", {})

    def _load(self, name, cls):
        raw = self._load_json(name, [])
        out = []
        for item in raw:
            try:
                out.append(cls(**{k: v for k, v in item.items()
                                  if k in cls.__dataclass_fields__}))
            except (TypeError, AttributeError):
                continue  # corrupt record: skip, never crash boot
        return out

    def _load_json(self, name, default):
        try:
            with open(os.path.join(self.efs, name), encoding="utf-8") as f:
                return json.load(f)
        except (OSError, ValueError):
            return default

    def save(self) -> None:
        _atomic_write(os.path.join(self.efs, "contacts.json"),
                      json.dumps([asdict(c) for c in self.contacts],
                                 ensure_ascii=False, indent=1))
        _atomic_write(os.path.join(self.efs, "messages.json"),
                      json.dumps([asdict(m) for m in self.messages],
                                 ensure_ascii=False, indent=1))
        _atomic_write(os.path.join(self.efs, "settings.json"),
                      json.dumps(self.settings, ensure_ascii=False, indent=1))

    # ---- contacts ----
    def add_contact(self, name: str, number: str = "", **kw) -> Contact:
        c = Contact(name=name, numbers=[number] if number else [], **kw)
        self.contacts.append(c); self.save(); return c

    def find_contact(self, query: str) -> list[Contact]:
        q = re.sub(r"\D", "", query)
        return [c for c in self.contacts
                if query.lower() in c.name.lower()
                or (q and any(re.sub(r"\D", "", n).endswith(q) for n in c.numbers))]

    def delete_contact(self, contact_id: str) -> bool:
        before = len(self.contacts)
        self.contacts = [c for c in self.contacts if c.id != contact_id]
        self.save(); return len(self.contacts) != before

    def import_vcard(self, text: str) -> int:
        count = 0
        for card in re.split(r"BEGIN:VCARD", text, flags=re.I)[1:]:
            name = re.search(r"^FN[^:]*:(.+)$", card, re.M | re.I)
            tels = re.findall(r"^TEL[^:]*:(.+)$", card, re.M | re.I)
            email = re.search(r"^EMAIL[^:]*:(.+)$", card, re.M | re.I)
            if name:
                self.contacts.append(Contact(
                    name=name.group(1).strip(),
                    numbers=[t.strip() for t in tels],
                    email=email.group(1).strip() if email else ""))
                count += 1
        self.save(); return count

    def export_vcard(self) -> str:
        out = []
        for c in self.contacts:
            out += ["BEGIN:VCARD", "VERSION:3.0", f"FN:{c.name}"]
            out += [f"TEL;TYPE=CELL:{n}" for n in c.numbers]
            if c.email:
                out.append(f"EMAIL:{c.email}")
            out.append("END:VCARD")
        return "\r\n".join(out) + "\r\n"

    # ---- messages ----
    def add_message(self, msg: Message) -> Message:
        self.messages.append(msg); self.save(); return msg

    def inbox(self, unread_only: bool = False) -> list[Message]:
        return sorted((m for m in self.messages if m.direction == "in"
                       and (m.read or not unread_only)),
                      key=lambda m: m.timestamp, reverse=True)

    def thread(self, address: str) -> list[Message]:
        digits = re.sub(r"\D", "", address)
        return sorted((m for m in self.messages
                       if re.sub(r"\D", "", m.address).endswith(digits[-9:])),
                      key=lambda m: m.timestamp)

    def mark_read(self, message_id: str) -> bool:
        for m in self.messages:
            if m.id == message_id:
                m.read = True; self.save(); return True
        return False

    def delete_message(self, message_id: str) -> bool:
        before = len(self.messages)
        self.messages = [m for m in self.messages if m.id != message_id]
        self.save(); return len(self.messages) != before

    def ingest_sms_pdu(self, pdu) -> Message:
        from .gsm import parse_sms_pdu
        p = parse_sms_pdu(pdu)
        return self.add_message(Message(
            kind="sms", direction="in" if p["type"] == "deliver" else "out",
            address=p["address"], text=p["text"],
            concat_ref=(p["concat"] or {}).get("ref")))

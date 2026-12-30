"""SHP menu model + RC2/RC1 animation player logic.

Menu: when decrypted resources exist, labels/icons come from RC1 string and
image tables bound by guest code; until then the tree below is the Z230-class
SHP main-menu structure (documented feature set) with stable IDs the HLE
layer dispatches on. It is data, not a fake UI: guest code / shell renders it.

Animation: frame sequence player with per-frame delay, loop, sound cue,
flip/power events; frames are file paths under rsrc/ (PowerOnOff) or carved
blobs. RC2 = power on/off splash/animation container.
"""
from __future__ import annotations
import os
from dataclasses import dataclass, field


@dataclass
class MenuItem:
    id: str
    label: str
    icon: str = ""            # resource name in rsrc/, resolved when extracted
    children: list["MenuItem"] = field(default_factory=list)
    action: str = ""          # HLE action id, e.g. "messages.inbox"

    def find(self, item_id: str) -> "MenuItem | None":
        if self.id == item_id:
            return self
        for c in self.children:
            hit = c.find(item_id)
            if hit:
                return hit
        return None

    def flatten(self, depth: int = 0):
        yield depth, self
        for c in self.children:
            yield from c.flatten(depth + 1)


def default_menu() -> MenuItem:
    m = MenuItem
    return m("root", "Menu", children=[
        m("call_log", "Call log", children=[
            m("missed", "Missed calls", action="calls.missed"),
            m("dialled", "Dialled calls", action="calls.dialled"),
            m("received", "Received calls", action="calls.received"),
            m("delete_all", "Delete all", action="calls.delete_all"),
            m("call_time", "Call time", action="calls.time"),
            m("call_cost", "Call cost", action="calls.cost")]),
        m("phonebook", "Phonebook", children=[
            m("contacts", "Contact list", action="contacts.list"),
            m("new_contact", "Create contact", action="contacts.new"),
            m("groups", "Groups", action="contacts.groups"),
            m("speed_dial", "Speed dial", action="contacts.speed_dial"),
            m("own_number", "Own number", action="contacts.own"),
            m("management", "Management", action="contacts.management")]),
        m("messages", "Messages", children=[
            m("create", "Create message", action="messages.create"),
            m("inbox", "Inbox", action="messages.inbox"),
            m("drafts", "Drafts", action="messages.drafts"),
            m("outbox", "Outbox", action="messages.outbox"),
            m("sent", "Sentbox", action="messages.sent"),
            m("templates", "Templates", action="messages.templates"),
            m("settings_msg", "Settings", action="messages.settings"),
            m("memory_status", "Memory status", action="messages.memory")]),
        m("internet", "Internet", action="browser.open"),
        m("multimedia", "Multimedia", children=[
            m("camera", "Camera", action="camera.open"),
            m("camcorder", "Camcorder", action="camera.video"),
            m("music", "Music player", action="media.music"),
            m("voice_recorder", "Voice recorder", action="media.recorder")]),
        m("file_manager", "File manager", children=[
            m("images", "Images", action="files.images"),
            m("videos", "Videos", action="files.videos"),
            m("music_files", "Music", action="files.music"),
            m("sounds", "Sounds", action="files.sounds"),
            m("other_files", "Other files", action="files.other"),
            m("memory_card", "Memory card", action="files.sdcard")]),
        m("calendar", "Calendar", action="calendar.open"),
        m("applications", "Applications", children=[
            m("java", "Java world", action="java.list"),
            m("alarm", "Alarm", action="apps.alarm"),
            m("calculator", "Calculator", action="apps.calculator"),
            m("converter", "Converter", action="apps.converter"),
            m("timer", "Timer", action="apps.timer"),
            m("stopwatch", "Stopwatch", action="apps.stopwatch"),
            m("world_clock", "World clock", action="apps.world_clock"),
            m("notes", "Notes", action="apps.notes"),
            m("bluetooth", "Bluetooth", action="apps.bluetooth")]),
        m("settings", "Settings", children=[
            m("phone_settings", "Phone settings", action="settings.phone"),
            m("display", "Display settings", action="settings.display"),
            m("sound", "Sound settings", action="settings.sound"),
            m("network", "Network settings", action="settings.network"),
            m("security", "Security", action="settings.security"),
            m("reset", "Reset settings", action="settings.reset")]),
    ])


@dataclass
class Frame:
    source: str               # path under rsrc/ or carved-blob id
    delay_ms: int = 100


@dataclass
class Animation:
    name: str                 # power_on | power_off | charging | ...
    frames: list[Frame] = field(default_factory=list)
    sound: str | None = None
    loop: bool = False


class AnimationPlayer:
    """Deterministic player: host calls tick(elapsed_ms), gets frame index
    changes + events. No wall-clock dependence inside (testable, and the CL
    scheduler can drive it from guest timers)."""

    def __init__(self, anim: Animation):
        self.anim = anim
        self.index = 0
        self.elapsed_in_frame = 0
        self.playing = bool(anim.frames)
        self.finished = not anim.frames
        self._sound_fired = False

    def current(self) -> Frame | None:
        return self.anim.frames[self.index] if self.anim.frames else None

    def tick(self, elapsed_ms: int) -> list[tuple[str, object]]:
        events: list[tuple[str, object]] = []
        if not self.playing or self.finished:
            return events
        if self.anim.sound and not self._sound_fired:
            events.append(("sound", self.anim.sound)); self._sound_fired = True
        self.elapsed_in_frame += elapsed_ms
        while self.playing:
            frame = self.anim.frames[self.index]
            if self.elapsed_in_frame < frame.delay_ms:
                break
            self.elapsed_in_frame -= frame.delay_ms
            if self.index + 1 < len(self.anim.frames):
                self.index += 1
                events.append(("frame", self.index))
            elif self.anim.loop:
                self.index = 0
                events.append(("frame", 0))
            else:
                self.playing = False; self.finished = True
                events.append(("finished", self.anim.name))
                break
        return events

    def skip(self) -> None:
        self.playing = False; self.finished = True


def animations_from_poweronoff(manifest: dict, rsrc_root: str) -> dict[str, Animation]:
    out = {}
    for section, info in manifest.items():
        frames = []
        for name in info.get("frames", []):
            path = name if os.path.isabs(name) else os.path.join(
                rsrc_root, "PowerOnOff", os.path.basename(name.replace("\\", "/")))
            frames.append(Frame(path, info.get("delay_ms") or 100))
        key = section.lower().replace(" ", "_")
        out[key] = Animation(name=key, frames=frames, sound=info.get("sound"),
                             loop="charg" in key)
    return out


def discover_animations(rsrc_root: str) -> dict[str, Animation]:
    """Find PowerOnOff folder extracted from RC1/RC2 and build animations
    from sorted frame files even without a manifest."""
    from .rsrc import parse_poweronoff_ini
    base = None
    for cand in (os.path.join(rsrc_root, "PowerOnOff"),
                 os.path.join(rsrc_root, "poweronoff")):
        if os.path.isdir(cand):
            base = cand; break
    if not base:
        return {}
    for name in os.listdir(base):
        if name.lower().endswith(".ini"):
            with open(os.path.join(base, name), encoding="utf-8", errors="replace") as f:
                return animations_from_poweronoff(parse_poweronoff_ini(f.read()), rsrc_root)
    frames = sorted(os.path.join(base, n) for n in os.listdir(base)
                    if n.lower().endswith((".gif", ".jpg", ".png", ".bmp", ".ifg", ".rbm")))
    sounds = [os.path.join(base, n) for n in os.listdir(base)
              if n.lower().endswith((".pmd", ".mid", ".mp3", ".wav", ".amr", ".mmf"))]
    if not frames:
        return {}
    half = max(1, len(frames) // 2)
    return {
        "power_on": Animation("power_on", [Frame(p) for p in frames[:half]],
                              sounds[0] if sounds else None),
        "power_off": Animation("power_off", [Frame(p) for p in frames[half:]],
                               sounds[1] if len(sounds) > 1 else None),
    }

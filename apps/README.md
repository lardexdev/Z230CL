# Z230 CL — apps/data layer (menu, contacts, messages, animations)

Real implementation, Python reference layer for the Android CL. The same
logic ports to Kotlin/C++ in the APK; formats/codecs are identical.

## Layout (Android internal storage)
```
files/z230/factoryfs/  extracted FactoryFs (.ffs)
files/z230/rsrc/       extracted RC1/RC2 resources (incl. PowerOnOff/)
files/z230/efs/        contacts.json, messages.json, settings.json (atomic)
files/z230/sdcard/     virtual microSD
```

## What runs now (verified by tests, 16/16)
- `z230apps/sniff.py` — container detection: Samsung 1024B footer
  (768B encrypted-zero + 256B trailer `ababcdab`, encrypted-end field =
  trailer offset −0..4B padding, `0x400`), 8B-ECB encrypted payload
  (zero block `eb9d517c7cd4d782`), IMRC header + variant
  (tktool10/10-softbank/12/15), FAT BPB.
- `z230apps/fat16.py` — read-only FAT12/16 extractor: BPB, FAT chains,
  8.3+LFN, subdirs, traversal-safe extraction to `factoryfs/`.
  Non-standard SGH-Z FFS (no BPB) raises `NotFatError` → carving fallback.
- `z230apps/rsrc.py` — RC1/RC2 after decryption: carve PNG/JPEG/GIF/BMP/
  WAV/MIDI with exact extents, IFEG/MF04/QMG/IMRC/AMR headers, ASCII +
  UTF-16LE string-table scan (menu/language strings), `PowerOnOff.ini`
  manifest parser. Encrypted/IMRC input reported blocked, never guessed.
- `z230apps/gsm.py` — GSM 03.38 alphabet (incl. extension table), septet
  pack/unpack, SMS-DELIVER/SUBMIT PDU parse (GSM7/UCS2/8-bit, UDH concat,
  SCTS timezone), SMS-SUBMIT builder.
- `z230apps/mms.py` — OMA MMS WSP header parser (message type, version,
  from/to/subject/date/size…) + multipart body parts with MIME/text.
- `z230apps/store.py` — contacts/messages/settings persistence in `efs/`
  (atomic tmp+rename, corrupt-record tolerant), vCard import/export,
  inbox/thread/search/mark-read, SMS PDU ingestion.
- `z230apps/menu_anim.py` — SHP main-menu tree with stable IDs + HLE
  action IDs (call log, phonebook, messages, internet, multimedia, file
  manager, calendar, applications/Java, settings); deterministic
  animation player (frames, per-frame delay, loop, sound cue, skip)
  driven by host/guest timers; `discover_animations()` builds power
  on/off animations from extracted `rsrc/PowerOnOff/` (+ manifest).
- `z230apps/cli.py` — pipeline firmware dir → layout:
  `python3 -m z230apps.cli <firmware_dir> <files/z230 root>`

Tests: `python3 -m unittest discover -s tests` — synthetic FAT16 image,
footer/IMRC fixtures, carving, GSM/SMS round-trips, MMS fixture, store
persistence, menu, animation timing, CLI pipeline, plus real Z230
firmware sniff (all payloads correctly reported encrypted).

## Blocked by decryption (honest boundary)
All Z230XEFK1 payloads are 8B-ECB encrypted; algorithm/key unresolved
(Bada SEED ruled out). Until decrypted:
- RC1 contents (menu icons/labels, PowerOnOff frames/sounds, fonts,
  SystemCSC strings) cannot be extracted — parser ready, input blocked.
- Whether decrypted RC1 is IMRC-compressed is unknown; if it is, offline
  decompression (tktool variant from header) precedes GeeXtractor-style
  extraction. Known community IMRC decoders emulate the decompressor —
  offline tooling only, never in the CL runtime (no Unicorn rule).
- FFS exact variant (FAT16 vs non-standard SGH-Z) unknown until decrypted;
  both paths implemented (FAT extractor + carving).
- Guest contacts/SMS database format inside EFS unknown; CL canonical
  store is JSON in `efs/`, importers cover vCard/SMS PDU/MMS. If guest
  code reads its own DB files, HLE must sync JSON ↔ guest format once
  that format is reverse-engineered from decrypted firmware.
- Menu labels/icons above are the Z230-class SHP structure; exact
  localized labels/icons bind from decrypted RC1 string/image tables.

## Research basis
- Legacy Portable Computing Wiki, Samsung firmware guide + boot
  animations page: Qualcomm sets = amss/FactoryFs/Rsrc1/Rsrc2; .ffs
  usually FAT16 (TestDisk/RevSkills), non-standard → GeeXtractor (made
  for older SGH-Z UMTS .bin phones); uncompressed .rc1 → GeeXtractor,
  `IMRC`-headed .rc1 → IMRC decoder (`imrc.py in out 0x1000`) then
  GeeXtractor; animations/sounds in `/PowerOnOff/` (PMD sounds),
  PowerOnOff.ini + GIF converter; .rc2 = splash/power on-off via
  GeeXtractor/Image Search Editor.
  https://www.gtrxac.fi/wiki/Firmware_manipulation_guide/Samsung
  https://www.gtrxac.fi/wiki/Firmware_manipulation_guide/Samsung/Extracting_boot_animations
- IMRC header variants (tktool10/12/15, SoftBank) from the public
  IMRC unpacker dispatch table:
  https://github.com/raulmrio28-git/ImrcUnpacker-Unicorn
  (header facts only; no code copied, decoder not vendored/run here)
- Service-manual file roles (Z720, same family): amss = modem+Mocha UI,
  .rc1 = application files, .rc2 = power on/off animation,
  .ffs = default filesystem.
- Local measurement on Z230XEFK1: footer structure and encrypted-end
  field semantics above; RC1 17,265,544 B, RC2 232,384 B, FFS
  12,373,840 B, all encrypted.

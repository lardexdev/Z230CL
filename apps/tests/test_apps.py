import os, struct, sys, tempfile, unittest
sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))
from z230apps import *
from z230apps.sniff import ZERO_CT
from z230apps.cli import process_file


def make_fat16() -> bytes:
    bps, spc, rsvd, nfats, root_n, fat_secs = 512, 1, 1, 2, 16, 4
    total = 200
    img = bytearray(total * bps)
    img[0:3] = b"\xeb\x3c\x90"; img[3:11] = b"SAMSUNG "
    struct.pack_into("<HBHBH", img, 11, bps, spc, rsvd, nfats, root_n)
    struct.pack_into("<HBH", img, 19, total, 0xF8, fat_secs)
    img[510:512] = b"\x55\xaa"
    fat_off = rsvd * bps
    root_off = fat_off + nfats * fat_secs * bps
    data_off = root_off + root_n * 32
    def cluster_off(c): return data_off + (c - 2) * bps
    def set_fat(c, v):
        for f in range(nfats):
            struct.pack_into("<H", img, fat_off + f * fat_secs * bps + c * 2, v)
    set_fat(0, 0xFFF8); set_fat(1, 0xFFFF)
    # file HELLO.TXT cluster2, dir POWERONOFF cluster3 with FRAME.GIF cluster4
    hello = b"Hello Z230!"
    img[cluster_off(2):cluster_off(2)+len(hello)] = hello; set_fat(2, 0xFFFF)
    gif = b"GIF89a" + bytes([1, 0, 1, 0, 0, 0, 0]) + b";"
    img[cluster_off(4):cluster_off(4)+len(gif)] = gif; set_fat(4, 0xFFFF)
    def entry(name, ext, attr, cluster, size):
        e = bytearray(32)
        e[0:8] = name.ljust(8).encode(); e[8:11] = ext.ljust(3).encode()
        e[11] = attr; struct.pack_into("<H", e, 26, cluster)
        struct.pack_into("<I", e, 28, size); return bytes(e)
    img[root_off:root_off+32] = entry("HELLO", "TXT", 0x20, 2, len(hello))
    img[root_off+32:root_off+64] = entry("POWERONO", "FF", 0x10, 3, 0)
    sub = cluster_off(3)
    img[sub:sub+32] = entry(".", "", 0x10, 3, 0)
    img[sub+32:sub+64] = entry("FRAME", "GIF", 0x20, 4, len(gif))
    set_fat(3, 0xFFFF)
    return bytes(img)


class TestSniff(unittest.TestCase):
    def test_encrypted_footer(self):
        payload = ZERO_CT * 16 + b"\x01\x02\x03\x04\x05\x06\x07\x08" * 4
        footer = ZERO_CT * 96 + bytes.fromhex("ababcdab") + struct.pack("<II", len(payload) + 768, 0x400) + b"\x00" * 244
        s = sniff(payload + footer)
        self.assertEqual(s.kind, "encrypted")
        self.assertTrue(s.footer["size_matches"])
        self.assertEqual(s.payload_size, len(payload))

    def test_imrc_variants(self):
        for head, variant in [(b"IMRC\x00\x04\x00\x02", "tktool15"),
                              (b"IMRC\x04\x00\x00\x00", "tktool10-softbank")]:
            data = head + struct.pack("<II", 0x1000, 0x0B) + b"\x00" * 32
            self.assertEqual(parse_imrc_header(data)["variant"], variant)
        data = b"IMRC" + struct.pack("<III", 0x1000, 0x0B, 6) + b"\x00" * 32
        self.assertEqual(parse_imrc_header(data)["variant"], "tktool10")

    def test_real_firmware_blocked(self):
        fw = os.path.expanduser("~/workspace/z230/firmware")
        if not os.path.isdir(fw):
            self.skipTest("no firmware")
        for name in os.listdir(fw):
            if name == "Multiloader.ini":
                continue
            s = sniff(open(os.path.join(fw, name), "rb").read())
            self.assertEqual(s.kind, "encrypted", name)
            self.assertTrue(s.footer["size_matches"], name)


class TestFat(unittest.TestCase):
    def test_extract(self):
        img = FatImage(make_fat16())
        paths = {e.path: e for e in img.entries()}
        self.assertEqual(paths["HELLO.TXT"].data, b"Hello Z230!")
        self.assertTrue(paths["POWERONO.FF/FRAME.GIF"].data.startswith(b"GIF89a"))
        with tempfile.TemporaryDirectory() as td:
            written = img.extract_to(td)
            self.assertEqual(len(written), 2)
            self.assertTrue(os.path.exists(os.path.join(td, "HELLO.TXT")))

    def test_not_fat(self):
        with self.assertRaises(NotFatError):
            FatImage(b"\x00" * 1024)


class TestRsrc(unittest.TestCase):
    def test_carve_and_strings(self):
        png = b"\x89PNG\r\n\x1a\n" + struct.pack(">I", 0) + b"IEND" + b"\xaeB`\x82"
        gif = b"GIF89a" + bytes([1, 0, 1, 0, 0, 0, 0]) + b";"
        blob = b"\x00" * 16 + png + b"Messages\x00\x00" + "Contatti".encode("utf-16le") + b"\x00\x00" + gif
        carved = carve(blob)
        self.assertEqual([c.kind for c in carved], ["png", "gif"])
        strings = scan_strings(blob)
        self.assertIn("Messages", [s for _, s in strings["ascii"]])
        self.assertIn("Contatti", [s for _, s in strings["utf16le"]])

    def test_poweronoff_ini(self):
        m = parse_poweronoff_ini("[PowerOn]\nFrame1=on1.gif\nFrame2=on2.gif\nDelay=120\nSound=on.pmd\n")
        self.assertEqual(m["PowerOn"]["frames"], ["on1.gif", "on2.gif"])
        self.assertEqual(m["PowerOn"]["delay_ms"], 120)
        self.assertEqual(m["PowerOn"]["sound"], "on.pmd")

    def test_analyze_encrypted_blocked(self):
        report = analyze_rc(ZERO_CT * 32)
        self.assertIn("blocked", report)


class TestGsmSms(unittest.TestCase):
    def test_gsm7_roundtrip(self):
        for text in ("Hello Antonio!", "Ciao € {test} [ok]", "àèéùìò"):
            enc = encode_gsm7(text)
            self.assertIsNotNone(enc, text)
            self.assertEqual(decode_gsm7(enc[0], enc[1]), text)

    def test_submit_parse_roundtrip(self):
        pdu = b"\x00" + build_sms_submit("+393331234567", "Ciao Antonio")
        p = parse_sms_pdu(pdu)
        self.assertEqual(p["type"], "submit")
        self.assertEqual(p["address"], "+393331234567")
        self.assertEqual(p["text"], "Ciao Antonio")

    def test_deliver_ucs2(self):
        text = "你好"
        ud = text.encode("utf-16-be")
        pdu = (b"\x00\x04\x0b\x91" + bytes.fromhex("3933123456f7")
               + bytes([0, 8]) + bytes.fromhex("62103012304500")
               + bytes([len(ud)]) + ud)
        p = parse_sms_pdu(pdu)
        self.assertEqual(p["type"], "deliver")
        self.assertEqual(p["encoding"], "ucs2")
        self.assertEqual(p["text"], text)
        self.assertIsNotNone(p["timestamp"])


class TestMms(unittest.TestCase):
    def test_parse(self):
        # m-retrieve-conf, version 1.2, from, subject, multipart text part
        body_part = b"Ciao MMS"
        part = bytes([1]) + bytes([3, len(body_part), 0x83]) + body_part  # hdrlen,data len, text/plain
        # fix: header = content-type short int 0x83
        part = bytes([2, 1, len(body_part), 0x83, 0x00])[:0] + bytes([1, len(body_part), 0x83]) + body_part
        # multipart: count, header_len, data_len, content-type, data
        multipart = bytes([1, 1, len(body_part), 0x83]) + body_part
        ct_value = bytes([0xB3])  # application/vnd.wap.multipart.related (0x33|0x80)
        headers = (bytes([0x8C, 132]) + bytes([0x8D, 0x92])
                   + bytes([0x98]) + b"txn1\x00"
                   + bytes([0x89, 8, 128]) + b"+39333\x00"
                   + bytes([0x96]) + b"Foto\x00"
                   + bytes([0x84, len(ct_value)]) + ct_value)
        m = parse_mms(headers + multipart)
        self.assertEqual(m["headers"]["Message-Type"], "m-retrieve-conf")
        self.assertEqual(m["headers"]["MMS-Version"], "1.2")
        self.assertEqual(m["headers"]["From"], "+39333")
        self.assertEqual(m["headers"]["Subject"], "Foto")
        self.assertEqual(m["parts"][0]["mime"], "text/plain")
        self.assertEqual(m["parts"][0]["text"], "Ciao MMS")


class TestStoreMenuAnim(unittest.TestCase):
    def test_store_persistence(self):
        with tempfile.TemporaryDirectory() as td:
            root = os.path.join(td, "z230")
            st = Store(root)
            st.add_contact("Jackilyn", "+639123456789")
            st.ingest_sms_pdu(b"\x00" + build_sms_submit("+393331234567", "Ciao"))
            self.assertEqual(st.import_vcard(
                "BEGIN:VCARD\nFN:Mamma\nTEL:+39000000\nEND:VCARD\n"), 1)
            st2 = Store(root)
            self.assertEqual(len(st2.contacts), 2)
            self.assertEqual(st2.messages[0].text, "Ciao")
            self.assertIn("FN:Jackilyn", st2.export_vcard())
            for d in ("factoryfs", "rsrc", "efs", "sdcard"):
                self.assertTrue(os.path.isdir(os.path.join(root, d)))

    def test_menu(self):
        menu = default_menu()
        self.assertIsNotNone(menu.find("inbox"))
        self.assertEqual(menu.find("inbox").action, "messages.inbox")
        labels = [i.label for _, i in menu.flatten()]
        for expected in ("Phonebook", "Messages", "Multimedia", "Settings"):
            self.assertIn(expected, labels)

    def test_animation_player(self):
        anim = Animation("power_on", [Frame("a.gif", 100), Frame("b.gif", 100),
                                      Frame("c.gif", 50)], sound="on.pmd")
        p = AnimationPlayer(anim)
        self.assertEqual(p.tick(50), [("sound", "on.pmd")])
        self.assertEqual(p.tick(60), [("frame", 1)])
        events = p.tick(200)
        self.assertIn(("finished", "power_on"), events)
        self.assertTrue(p.finished)

    def test_cli_pipeline_synthetic(self):
        with tempfile.TemporaryDirectory() as td:
            fw = os.path.join(td, "fw"); os.makedirs(fw)
            open(os.path.join(fw, "FactoryFs.ffs"), "wb").write(make_fat16())
            open(os.path.join(fw, "Rsrc.rc1"), "wb").write(ZERO_CT * 32)
            layout = ensure_layout(os.path.join(td, "z230"))
            r1 = process_file(os.path.join(fw, "FactoryFs.ffs"), layout)
            self.assertIn("extracted", r1["status"])
            r2 = process_file(os.path.join(fw, "Rsrc.rc1"), layout)
            self.assertIn("blocked", r2["status"])


if __name__ == "__main__":
    unittest.main(verbosity=2)

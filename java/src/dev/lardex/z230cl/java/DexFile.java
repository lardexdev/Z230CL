package dev.lardex.z230cl.java;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.Adler32;

/**
 * Minimal, strict DEX (Dalvik/ART) file parser + verifier.
 *
 * Used after JAR-&gt;DEX conversion to prove the output is a real, loadable
 * dex before it is installed read-only and handed to DexClassLoader, and by
 * the Android shell as a pre-load sanity check. Parses the header, the
 * string/type/proto/field/method id tables and the class_defs table, and
 * verifies both header integrity fields exactly as ART does:
 *   signature = SHA-1 of all bytes from offset 32 to end of file
 *   checksum  = Adler-32 of all bytes from offset 12 to end of file
 * Reference: https://source.android.com/docs/core/runtime/dex-format
 */
public final class DexFile {
    public static class DexException extends IOException {
        public DexException(String m) { super(m); }
    }

    private final byte[] data;
    public final int version;            // e.g. 35, 37, 38, 39, 40, 41
    public final int fileSize;
    public final int stringIdsSize, typeIdsSize, protoIdsSize;
    public final int fieldIdsSize, methodIdsSize, classDefsSize;
    private final int stringIdsOff, typeIdsOff, methodIdsOff, classDefsOff;

    private DexFile(byte[] data) throws DexException {
        this.data = data;
        if (data.length < 112) throw new DexException("dex too small: " + data.length + " B");
        // magic: "dex\n" + three ASCII digits + '\0'  (035, 037, 038, 039, 040, 041)
        if (data[0] != 'd' || data[1] != 'e' || data[2] != 'x' || data[3] != '\n'
                || data[7] != 0
                || !isDigit(data[4]) || !isDigit(data[5]) || !isDigit(data[6]))
            throw new DexException("bad dex magic: " + Arrays.toString(Arrays.copyOf(data, 8)));
        version = (data[4] - '0') * 100 + (data[5] - '0') * 10 + (data[6] - '0');
        if (version < 35 || version > 41)
            throw new DexException("unsupported dex version " + version);
        fileSize = u32(32);
        if (fileSize != data.length)
            throw new DexException("dex file_size " + fileSize + " != actual " + data.length);
        int headerSize = u32(36);
        if (headerSize != 112) throw new DexException("dex header_size " + headerSize + " != 112");
        int endian = u32(40);
        if (endian != 0x12345678)
            throw new DexException("dex endian_tag " + Integer.toHexString(endian) + " != 0x12345678");
        stringIdsSize = u32(56); stringIdsOff = u32(60);
        typeIdsSize   = u32(64); typeIdsOff   = u32(68);
        protoIdsSize  = u32(72);
        fieldIdsSize  = u32(80);
        methodIdsSize = u32(88); methodIdsOff  = u32(92);
        classDefsSize = u32(96); classDefsOff  = u32(100);
        checkTable("string_ids", stringIdsSize, stringIdsOff, 4);
        checkTable("type_ids", typeIdsSize, typeIdsOff, 4);
        checkTable("proto_ids", protoIdsSize, u32(76), 12);
        checkTable("field_ids", fieldIdsSize, u32(84), 8);
        checkTable("method_ids", methodIdsSize, methodIdsOff, 8);
        checkTable("class_defs", classDefsSize, classDefsOff, 32);
        verifyIntegrity();
    }

    private static boolean isDigit(byte b) { return b >= '0' && b <= '9'; }

    private void checkTable(String name, int size, int off, int itemSize) throws DexException {
        if (size < 0 || off < 0 || (size > 0 && (off < 112 || (long) off + (long) size * itemSize > data.length)))
            throw new DexException("dex " + name + " table out of bounds: size=" + size + " off=" + off);
    }

    private void verifyIntegrity() throws DexException {
        try {
            byte[] sha = MessageDigest.getInstance("SHA-1")
                    .digest(Arrays.copyOfRange(data, 32, data.length));
            if (!Arrays.equals(sha, Arrays.copyOfRange(data, 12, 32)))
                throw new DexException("dex SHA-1 signature mismatch");
        } catch (DexException e) {
            throw e;
        } catch (Exception e) {
            throw new DexException("dex SHA-1 check failed: " + e);
        }
        Adler32 adler = new Adler32();
        adler.update(data, 12, data.length - 12);
        if ((int) adler.getValue() != u32(8))
            throw new DexException("dex Adler-32 checksum mismatch");
    }

    private int u32(int off) {
        return (data[off] & 0xFF) | ((data[off + 1] & 0xFF) << 8)
                | ((data[off + 2] & 0xFF) << 16) | ((data[off + 3] & 0xFF) << 24);
    }
    private int u16(int off) { return (data[off] & 0xFF) | ((data[off + 1] & 0xFF) << 8); }

    public static DexFile parse(File f) throws IOException {
        return new DexFile(Files.readAllBytes(f.toPath()));
    }
    public static DexFile parse(byte[] data) throws DexException { return new DexFile(data); }

    /** All strings in string_ids order (MUTF-8 decoded as UTF-8; exact for ASCII/BMP). */
    public List<String> strings() throws DexException {
        List<String> out = new ArrayList<>(stringIdsSize);
        for (int i = 0; i < stringIdsSize; i++) out.add(stringAt(i));
        return out;
    }

    public String stringAt(int idx) throws DexException {
        if (idx < 0 || idx >= stringIdsSize) throw new DexException("string idx out of range: " + idx);
        int off = u32(stringIdsOff + 4 * idx);
        if (off < 0 || off >= data.length) throw new DexException("string_data_off out of bounds: " + off);
        int p = off;                       // uleb128 utf16 length, then MUTF-8 + NUL
        while (p < data.length && (data[p] & 0x80) != 0) p++;
        p++;
        int end = p;
        while (end < data.length && data[end] != 0) end++;
        if (end >= data.length) throw new DexException("unterminated dex string at " + off);
        return new String(data, p, end - p, StandardCharsets.UTF_8);
    }

    /** Type descriptors in type_ids order, e.g. "Ljavax/microedition/midlet/MIDlet;". */
    public List<String> types() throws DexException {
        List<String> out = new ArrayList<>(typeIdsSize);
        for (int i = 0; i < typeIdsSize; i++) out.add(typeAt(i));
        return out;
    }

    public String typeAt(int idx) throws DexException {
        if (idx < 0 || idx >= typeIdsSize) throw new DexException("type idx out of range: " + idx);
        return stringAt(u32(typeIdsOff + 4 * idx));
    }

    /** One method_id: defining class descriptor + method name. */
    public record MethodRef(String classDescriptor, String name) {}

    public List<MethodRef> methods() throws DexException {
        List<MethodRef> out = new ArrayList<>(methodIdsSize);
        for (int i = 0; i < methodIdsSize; i++) {
            int off = methodIdsOff + 8 * i;
            int classIdx = u16(off);
            int nameIdx = u32(off + 4);
            out.add(new MethodRef(typeAt(classIdx), stringAt(nameIdx)));
        }
        return out;
    }

    /** Descriptors of classes actually defined in this dex (class_defs). */
    public List<String> definedClasses() throws DexException {
        List<String> out = new ArrayList<>(classDefsSize);
        for (int i = 0; i < classDefsSize; i++)
            out.add(typeAt(u32(classDefsOff + 32 * i)));
        return out;
    }

    @Override public String toString() {
        return "dex v" + version + " " + fileSize + "B strings=" + stringIdsSize
                + " types=" + typeIdsSize + " protos=" + protoIdsSize
                + " fields=" + fieldIdsSize + " methods=" + methodIdsSize
                + " class_defs=" + classDefsSize;
    }
}

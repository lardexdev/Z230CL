package javax.microedition.m3g;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Hashtable;
import java.util.List;
import java.util.Set;
import java.util.zip.Adler32;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * JSR 184 Loader: deserializes .m3g files (file-format appendix of the
 * specification) and PNG images into Object3D scene graphs.
 *
 * <p>Format implemented: 12-byte file identifier, sections (scheme 0
 * uncompressed / scheme 1 zlib, both Adler32-checksummed), mandatory
 * uncompressed header section, leaf-first object ordering with 1-based
 * ObjectIndex references (0 = null), and every serializable object
 * type: AnimationController, AnimationTrack, Appearance, Background,
 * Camera, CompositingMode, Fog, PolygonMode, Group, Image2D (incl.
 * palettised), TriangleStripArray (implicit + byte/short/int explicit
 * indices), Light, Material, Mesh, MorphingMesh, SkinnedMesh,
 * Texture2D, Sprite3D, KeyframeSequence (float/byte/short encodings),
 * VertexArray (raw + delta), VertexBuffer, World and
 * ExternalReference (nested .m3g or PNG, resolved relative to the
 * containing file, loops rejected).
 *
 * <p>Returns the root-level objects: those not referenced by any other
 * object, in file order. Malformed input (bad identifier, checksum,
 * lengths, references, enum/boolean/float values, trailing object
 * bytes) is rejected with IOException; nothing is returned partially.
 */
public final class Loader {
    private Loader() {}

    private static final byte[] FILE_IDENTIFIER = {
            (byte) 0xAB, 'J', 'S', 'R', '1', '8', '4', (byte) 0xBB,
            '\r', '\n', 0x1A, '\n'};
    private static final byte[] PNG_SIGNATURE = {
            (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

    // Object types (file format appendix, section "Object types").
    private static final int T_HEADER = 0;
    private static final int T_ANIMATION_CONTROLLER = 1;
    private static final int T_ANIMATION_TRACK = 2;
    private static final int T_APPEARANCE = 3;
    private static final int T_BACKGROUND = 4;
    private static final int T_CAMERA = 5;
    private static final int T_COMPOSITING_MODE = 6;
    private static final int T_FOG = 7;
    private static final int T_POLYGON_MODE = 8;
    private static final int T_GROUP = 9;
    private static final int T_IMAGE2D = 10;
    private static final int T_TRIANGLE_STRIP_ARRAY = 11;
    private static final int T_LIGHT = 12;
    private static final int T_MATERIAL = 13;
    private static final int T_MESH = 14;
    private static final int T_MORPHING_MESH = 15;
    private static final int T_SKINNED_MESH = 16;
    private static final int T_TEXTURE2D = 17;
    private static final int T_SPRITE3D = 18;
    private static final int T_KEYFRAME_SEQUENCE = 19;
    private static final int T_VERTEX_ARRAY = 20;
    private static final int T_VERTEX_BUFFER = 21;
    private static final int T_WORLD = 22;
    private static final int T_EXTERNAL_REFERENCE = 255;

    /**
     * Load from a URI: http(s) URL, classpath resource (leading '/'),
     * or a file path (falling back to a classpath resource of that
     * name). External references resolve relative to this name.
     */
    public static Object3D[] load(String name) throws IOException {
        if (name == null) throw new NullPointerException("name");
        byte[] data = fetch(name, null);
        Set<String> chain = new HashSet<>();
        chain.add(name);
        return loadBytes(data, 0, name, chain);
    }

    /** Load .m3g or PNG data starting at {@code offset}. */
    public static Object3D[] load(byte[] data, int offset) throws IOException {
        if (data == null) throw new NullPointerException("data");
        if (offset < 0 || offset > data.length)
            throw new IndexOutOfBoundsException("offset " + offset);
        return loadBytes(data, offset, null, new HashSet<>());
    }

    /** Convenience overload of {@link #load(byte[], int)}. */
    public static Object3D[] load(byte[] data) throws IOException {
        return load(data, 0);
    }

    /** Convenience overload: reads the stream fully, then loads. */
    public static Object3D[] load(InputStream in) throws IOException {
        if (in == null) throw new NullPointerException("in");
        return loadBytes(in.readAllBytes(), 0, null, new HashSet<>());
    }

    private static Object3D[] loadBytes(byte[] data, int offset, String base,
                                        Set<String> chain) throws IOException {
        if (startsWith(data, offset, PNG_SIGNATURE)) {
            return new Object3D[]{pngToImage2D(data, offset, data.length - offset)};
        }
        Parser parser = new Parser(base, chain);
        return parser.parseFile(data, offset);
    }

    private static boolean startsWith(byte[] data, int offset, byte[] prefix) {
        if (data.length - offset < prefix.length) return false;
        for (int i = 0; i < prefix.length; i++)
            if (data[offset + i] != prefix[i]) return false;
        return true;
    }

    private static Image2D pngToImage2D(byte[] data, int offset, int length)
            throws IOException {
        javax.microedition.lcdui.Image img =
                javax.microedition.lcdui.Image.createImage(data, offset, length);
        return new Image2D(Image2D.RGBA, img);
    }

    // ------------------------------------------------------------------
    // Resource fetching / external reference resolution
    // ------------------------------------------------------------------

    private static byte[] fetch(String name, String base) throws IOException {
        String resolved = resolveName(name, base);
        if (resolved.startsWith("http://") || resolved.startsWith("https://")) {
            try (InputStream in = new URL(resolved).openStream()) {
                return in.readAllBytes();
            }
        }
        if (resolved.startsWith("/")) {
            byte[] resource = readResource(resolved);
            if (resource != null) return resource;
            File file = new File(resolved);
            if (file.isFile()) return Files.readAllBytes(file.toPath());
            throw new IOException("resource not found: " + resolved);
        }
        File file = new File(resolved);
        if (file.isFile()) return Files.readAllBytes(file.toPath());
        byte[] resource = readResource("/" + resolved);
        if (resource != null) return resource;
        throw new IOException("file not found: " + resolved
                + (base != null ? " (referenced from " + base + ")" : ""));
    }

    private static byte[] readResource(String path) throws IOException {
        InputStream in = Loader.class.getResourceAsStream(path);
        if (in == null) {
            ClassLoader cl = Thread.currentThread().getContextClassLoader();
            if (cl != null) in = cl.getResourceAsStream(path.substring(1));
        }
        if (in == null) return null;
        try (InputStream stream = in) {
            return stream.readAllBytes();
        }
    }

    /** Resolve {@code name} against {@code base} (may be null). */
    private static String resolveName(String name, String base) throws IOException {
        if (name.startsWith("http://") || name.startsWith("https://")
                || name.startsWith("/") || base == null) {
            return name;
        }
        if (base.startsWith("http://") || base.startsWith("https://")) {
            return new URL(new URL(base), name).toString();
        }
        int slash = base.lastIndexOf('/');
        if (slash >= 0) return base.substring(0, slash + 1) + name;
        return name;
    }

    // ------------------------------------------------------------------
    // Parser
    // ------------------------------------------------------------------

    private static final class Parser {
        private final String base;
        private final Set<String> chain;
        private final List<Object3D> objects = new ArrayList<>();
        private final List<Boolean> referenced = new ArrayList<>();
        private int currentIndex; // 1-based index of the object being parsed
        private long headerTotalFileSize = -1;

        Parser(String base, Set<String> chain) {
            this.base = base;
            this.chain = chain;
        }

        Object3D[] parseFile(byte[] data, int offset) throws IOException {
            if (!startsWith(data, offset, FILE_IDENTIFIER))
                throw new IOException("not an M3G file: bad file identifier");
            int pos = offset + FILE_IDENTIFIER.length;
            int fileEnd = data.length;
            int section = 0;
            while (pos < fileEnd) {
                if (fileEnd - pos < 13)
                    throw new IOException("truncated section header at " + pos);
                int scheme = data[pos] & 255;
                long totalLength = u32At(data, pos + 1);
                long uncompressedLength = u32At(data, pos + 5);
                if (scheme != 0 && scheme != 1)
                    throw new IOException("unknown compression scheme " + scheme);
                if (totalLength < 13 || totalLength > data.length - pos)
                    throw new IOException("bad section length " + totalLength);
                if (section > 0 && pos + totalLength > fileEnd)
                    throw new IOException("section extends past end of file");
                int objectsLength = (int) totalLength - 13;
                // Adler32 over scheme..objects (everything before checksum).
                Adler32 adler = new Adler32();
                adler.update(data, pos, 9 + objectsLength);
                long storedChecksum = u32At(data, pos + 9 + objectsLength);
                if (adler.getValue() != storedChecksum)
                    throw new IOException("section " + section + " checksum mismatch");
                byte[] objectData = extractObjects(data, pos + 9, objectsLength,
                        scheme, uncompressedLength, section);
                int objectsBefore = objects.size();
                parseObjects(objectData, section);
                if (section == 0) {
                    if (scheme != 0)
                        throw new IOException("header section must be uncompressed");
                    if (objects.size() != 1 || objects.get(0) != null)
                        throw new IOException(
                                "first section must contain only the header object");
                    if (headerTotalFileSize < FILE_IDENTIFIER.length + totalLength
                            || headerTotalFileSize > data.length - offset)
                        throw new IOException("header total file size "
                                + headerTotalFileSize + " does not fit the data");
                    fileEnd = offset + (int) headerTotalFileSize;
                } else if (objects.size() == objectsBefore && uncompressedLength != 0) {
                    throw new IOException("section " + section + " has no objects");
                }
                pos += (int) totalLength;
                section++;
            }
            if (section < 2)
                throw new IOException("M3G file has no scene section");
            if (pos != fileEnd)
                throw new IOException("file length does not match header total size");
            List<Object3D> roots = new ArrayList<>();
            for (int i = 0; i < objects.size(); i++) {
                Object3D object = objects.get(i);
                if (object != null && !referenced.get(i)) roots.add(object);
            }
            if (roots.isEmpty())
                throw new IOException("M3G file contains no root-level object");
            return roots.toArray(new Object3D[0]);
        }

        private byte[] extractObjects(byte[] data, int start, int length,
                                      int scheme, long uncompressedLength,
                                      int section) throws IOException {
            if (uncompressedLength > 64L * 1024 * 1024)
                throw new IOException("section " + section + " implausibly large");
            if (scheme == 0) {
                if (uncompressedLength != length)
                    throw new IOException("uncompressed section length mismatch");
                byte[] out = new byte[length];
                System.arraycopy(data, start, out, 0, length);
                return out;
            }
            byte[] out = new byte[(int) uncompressedLength];
            Inflater inflater = new Inflater();
            inflater.setInput(data, start, length);
            try {
                int produced = inflater.inflate(out);
                if (produced != out.length || !inflater.finished())
                    throw new IOException("zlib section " + section
                            + " did not inflate to " + out.length + " bytes");
            } catch (DataFormatException e) {
                throw new IOException("zlib section " + section + " corrupt", e);
            } finally {
                inflater.end();
            }
            return out;
        }

        private void parseObjects(byte[] objectData, int section) throws IOException {
            Reader reader = new Reader(objectData);
            while (reader.remaining() > 0) {
                int type = reader.u8();
                long length = reader.u32();
                if (length > reader.remaining())
                    throw new IOException("object type " + type
                            + " length exceeds section");
                Reader body = reader.slice((int) length);
                currentIndex = objects.size() + 1;
                Object3D object = parseObject(type, body, section);
                body.requireFullyConsumed(type);
                objects.add(object);
                referenced.add(false);
            }
        }

        private Object3D parseObject(int type, Reader r, int section)
                throws IOException {
            switch (type) {
                case T_HEADER -> {
                    if (section != 0)
                        throw new IOException("header object outside first section");
                    parseHeader(r);
                    return null;
                }
                case T_EXTERNAL_REFERENCE -> {
                    String uri = r.stringZ();
                    if (uri.isEmpty())
                        throw new IOException("empty external reference URI");
                    return loadExternal(uri);
                }
                case T_ANIMATION_CONTROLLER -> {
                    ObjData data = readObject3D(r);
                    AnimationController controller = new AnimationController();
                    controller.setSpeed(r.f32(), 0);
                    controller.setWeight(r.f32());
                    int start = r.i32(), end = r.i32();
                    controller.setActiveInterval(start, end);
                    float refSeq = r.f32();
                    int refWorld = r.i32();
                    controller.setReference(refSeq, refWorld);
                    data.apply(controller);
                    return controller;
                }
                case T_ANIMATION_TRACK -> {
                    ObjData data = readObject3D(r);
                    KeyframeSequence sequence = ref(r, KeyframeSequence.class);
                    AnimationController controller = ref(r, AnimationController.class);
                    long property = r.u32();
                    if (sequence == null)
                        throw new IOException("AnimationTrack without KeyframeSequence");
                    if (property < AnimationTrack.ALPHA
                            || property > AnimationTrack.VISIBILITY)
                        throw new IOException("bad animation property " + property);
                    AnimationTrack track = new AnimationTrack(sequence, (int) property);
                    track.setController(controller);
                    data.apply(track);
                    return track;
                }
                case T_APPEARANCE -> {
                    ObjData data = readObject3D(r);
                    int layer = r.s8();
                    if (layer < -63 || layer > 63)
                        throw new IOException("appearance layer out of range " + layer);
                    CompositingMode compositing = ref(r, CompositingMode.class);
                    Fog fog = ref(r, Fog.class);
                    PolygonMode polygon = ref(r, PolygonMode.class);
                    Material material = ref(r, Material.class);
                    int textureCount = r.count(4, "textures");
                    Appearance appearance = new Appearance();
                    appearance.setLayer(layer);
                    appearance.setCompositingMode(compositing);
                    appearance.setFog(fog);
                    appearance.setPolygonMode(polygon);
                    appearance.setMaterial(material);
                    for (int i = 0; i < textureCount; i++)
                        appearance.setTexture(i, ref(r, Texture2D.class));
                    data.apply(appearance);
                    return appearance;
                }
                case T_BACKGROUND -> {
                    ObjData data = readObject3D(r);
                    int color = r.colorRGBA();
                    Image2D image = ref(r, Image2D.class);
                    int cropX = r.i32(), cropY = r.i32();
                    int cropW = r.i32(), cropH = r.i32();
                    boolean colorClear = r.bool(), depthClear = r.bool();
                    Background background = new Background();
                    background.setColor(color);
                    background.setImage(image);
                    background.setCrop(cropX, cropY, cropW, cropH);
                    background.setColorClearEnable(colorClear);
                    background.setDepthClearEnable(depthClear);
                    data.apply(background);
                    return background;
                }
                case T_CAMERA -> {
                    NodeData data = readNode(r);
                    int projectionType = r.u8();
                    Camera camera = new Camera();
                    if (projectionType == Camera.GENERIC) {
                        camera.setGeneric(r.matrix());
                    } else if (projectionType == Camera.PARALLEL
                            || projectionType == Camera.PERSPECTIVE) {
                        float fovy = r.f32(), aspect = r.f32();
                        float near = r.f32(), far = r.f32();
                        if (fovy <= 0 || aspect <= 0 || near <= 0 || far <= near)
                            throw new IOException("bad camera projection parameters");
                        if (projectionType == Camera.PERSPECTIVE)
                            camera.setPerspective(fovy, aspect, near, far);
                        else
                            camera.setParallel(fovy, aspect, near, far);
                    } else {
                        throw new IOException("bad camera projection type "
                                + projectionType);
                    }
                    data.apply(camera);
                    return camera;
                }
                case T_COMPOSITING_MODE -> {
                    ObjData data = readObject3D(r);
                    boolean depthTest = r.bool(), depthWrite = r.bool();
                    boolean colorWrite = r.bool(), alphaWrite = r.bool();
                    int blending = r.u8();
                    if (blending < CompositingMode.ALPHA
                            || blending > CompositingMode.REPLACE)
                        throw new IOException("bad blending mode " + blending);
                    int alphaThreshold = r.u8();
                    float depthFactor = r.f32(), depthUnits = r.f32();
                    CompositingMode mode = new CompositingMode();
                    mode.setDepthTestEnable(depthTest);
                    mode.setDepthWriteEnable(depthWrite);
                    mode.setColorWriteEnable(colorWrite);
                    mode.setAlphaWriteEnable(alphaWrite);
                    mode.setBlending(blending);
                    mode.setAlphaThreshold(alphaThreshold / 255f);
                    mode.setDepthOffset(depthFactor, depthUnits);
                    data.apply(mode);
                    return mode;
                }
                case T_FOG -> {
                    ObjData data = readObject3D(r);
                    int color = r.colorRGB();
                    int mode = r.u8();
                    Fog fog = new Fog();
                    fog.setColor(color);
                    if (mode == Fog.EXPONENTIAL) {
                        fog.setMode(mode);
                        fog.setDensity(r.f32());
                    } else if (mode == Fog.LINEAR) {
                        fog.setMode(mode);
                        float near = r.f32(), far = r.f32();
                        fog.setLinear(near, far);
                    } else {
                        throw new IOException("bad fog mode " + mode);
                    }
                    data.apply(fog);
                    return fog;
                }
                case T_POLYGON_MODE -> {
                    ObjData data = readObject3D(r);
                    int culling = r.u8(), shading = r.u8(), winding = r.u8();
                    if (culling < PolygonMode.CULL_BACK
                            || culling > PolygonMode.CULL_NONE)
                        throw new IOException("bad culling mode " + culling);
                    if (shading != PolygonMode.SHADE_FLAT
                            && shading != PolygonMode.SHADE_SMOOTH)
                        throw new IOException("bad shading mode " + shading);
                    if (winding != PolygonMode.WINDING_CCW
                            && winding != PolygonMode.WINDING_CW)
                        throw new IOException("bad winding mode " + winding);
                    boolean twoSided = r.bool(), localCamera = r.bool();
                    boolean perspective = r.bool();
                    PolygonMode polygon = new PolygonMode();
                    polygon.setCulling(culling);
                    polygon.setShading(shading);
                    polygon.setWinding(winding);
                    polygon.setTwoSidedLightingEnable(twoSided);
                    polygon.setLocalCameraLightingEnable(localCamera);
                    polygon.setPerspectiveCorrectionEnable(perspective);
                    data.apply(polygon);
                    return polygon;
                }
                case T_GROUP, T_WORLD -> {
                    NodeData data = readNode(r);
                    int childCount = r.count(4, "children");
                    List<Node> children = new ArrayList<>();
                    for (int i = 0; i < childCount; i++) {
                        Node child = ref(r, Node.class);
                        if (child == null)
                            throw new IOException("null child in Group");
                        children.add(child);
                    }
                    Group group = type == T_WORLD ? new World() : new Group();
                    for (Node child : children) {
                        try {
                            group.addChild(child);
                        } catch (IllegalStateException e) {
                            throw new IOException("node already has a parent", e);
                        }
                    }
                    if (type == T_WORLD) {
                        World world = (World) group;
                        world.setActiveCamera(ref(r, Camera.class));
                        world.setBackground(ref(r, Background.class));
                    }
                    data.apply(group);
                    return group;
                }
                case T_IMAGE2D -> {
                    ObjData data = readObject3D(r);
                    Image2D image = readImage2D(r);
                    data.apply(image);
                    return image;
                }
                case T_TRIANGLE_STRIP_ARRAY -> {
                    ObjData data = readObject3D(r);
                    TriangleStripArray strips = readTriangleStripArray(r);
                    data.apply(strips);
                    return strips;
                }
                case T_LIGHT -> {
                    NodeData data = readNode(r);
                    float constant = r.f32(), linear = r.f32(), quadratic = r.f32();
                    int color = r.colorRGB();
                    int mode = r.u8();
                    if (mode < Light.AMBIENT || mode > Light.SPOT)
                        throw new IOException("bad light mode " + mode);
                    float intensity = r.f32();
                    float spotAngle = r.f32(), spotExponent = r.f32();
                    Light light = new Light();
                    light.setAttenuation(constant, linear, quadratic);
                    light.setColor(color);
                    light.setMode(mode);
                    light.setIntensity(intensity);
                    light.setSpotAngle(spotAngle);
                    light.setSpotExponent(spotExponent);
                    data.apply(light);
                    return light;
                }
                case T_MATERIAL -> {
                    ObjData data = readObject3D(r);
                    int ambient = r.colorRGBA(), diffuse = r.colorRGBA();
                    int emissive = r.colorRGBA(), specular = r.colorRGBA();
                    float shininess = r.f32();
                    boolean tracking = r.bool();
                    Material material = new Material();
                    material.setColor(Material.AMBIENT, ambient);
                    material.setColor(Material.DIFFUSE, diffuse);
                    material.setColor(Material.EMISSIVE, emissive);
                    material.setColor(Material.SPECULAR, specular);
                    material.setShininess(shininess);
                    material.setVertexColorTrackingEnable(tracking);
                    data.apply(material);
                    return material;
                }
                case T_MESH, T_MORPHING_MESH, T_SKINNED_MESH -> {
                    return readMesh(type, r);
                }
                case T_TEXTURE2D -> {
                    TransData data = readTransformable(r);
                    Image2D image = ref(r, Image2D.class);
                    if (image == null)
                        throw new IOException("Texture2D without image");
                    int blendColor = r.colorRGB();
                    int blending = r.u8();
                    int wrappingS = r.u8(), wrappingT = r.u8();
                    int levelFilter = r.u8(), imageFilter = r.u8();
                    if (blending < Texture2D.FUNC_ADD
                            || blending > Texture2D.FUNC_REPLACE)
                        throw new IOException("bad texture blending " + blending);
                    if ((wrappingS != Texture2D.WRAP_CLAMP
                            && wrappingS != Texture2D.WRAP_REPEAT)
                            || (wrappingT != Texture2D.WRAP_CLAMP
                            && wrappingT != Texture2D.WRAP_REPEAT))
                        throw new IOException("bad texture wrapping");
                    if (levelFilter < Texture2D.FILTER_BASE_LEVEL
                            || levelFilter > Texture2D.FILTER_NEAREST)
                        throw new IOException("bad texture level filter " + levelFilter);
                    if (imageFilter != Texture2D.FILTER_LINEAR
                            && imageFilter != Texture2D.FILTER_NEAREST)
                        throw new IOException("bad texture image filter " + imageFilter);
                    Texture2D texture = new Texture2D(image);
                    texture.setBlendColor(blendColor);
                    texture.setBlending(blending);
                    texture.setWrapping(wrappingS, wrappingT);
                    texture.setFiltering(levelFilter, imageFilter);
                    data.apply(texture);
                    return texture;
                }
                case T_SPRITE3D -> {
                    NodeData data = readNode(r);
                    boolean scaled = r.bool();
                    int cropX = r.i32(), cropY = r.i32();
                    int cropW = r.i32(), cropH = r.i32();
                    Image2D image = ref(r, Image2D.class);
                    Appearance appearance = ref(r, Appearance.class);
                    Sprite3D sprite = new Sprite3D(scaled, image, appearance);
                    sprite.setCrop(cropX, cropY, cropW, cropH);
                    data.apply(sprite);
                    return sprite;
                }
                case T_KEYFRAME_SEQUENCE -> {
                    ObjData data = readObject3D(r);
                    KeyframeSequence sequence = readKeyframeSequence(r);
                    data.apply(sequence);
                    return sequence;
                }
                case T_VERTEX_ARRAY -> {
                    ObjData data = readObject3D(r);
                    VertexArray array = readVertexArray(r);
                    data.apply(array);
                    return array;
                }
                case T_VERTEX_BUFFER -> {
                    ObjData data = readObject3D(r);
                    VertexBuffer buffer = readVertexBuffer(r);
                    data.apply(buffer);
                    return buffer;
                }
                default -> throw new IOException("unknown object type " + type);
            }
        }

        private void parseHeader(Reader r) throws IOException {
            int major = r.u8(), minor = r.u8();
            if (major != 1)
                throw new IOException("unsupported M3G file version "
                        + major + "." + minor);
            r.bool(); // external links flag (informational)
            headerTotalFileSize = r.u32();
            r.u32(); // approximate content size (hint)
            r.stringZ(); // authoring field
        }

        private Object3D loadExternal(String uri) throws IOException {
            String resolved = resolveName(uri, base);
            if (!chain.add(resolved))
                throw new IOException("external reference loop at " + resolved);
            try {
                byte[] data = fetch(uri, base);
                Object3D[] roots = loadBytes(data, 0, resolved, chain);
                return roots[0];
            } finally {
                chain.remove(resolved);
            }
        }

        private Mesh readMesh(int type, Reader r) throws IOException {
            NodeData data = readNode(r);
            VertexBuffer vertices = ref(r, VertexBuffer.class);
            if (vertices == null)
                throw new IOException("Mesh without VertexBuffer");
            int submeshCount = r.count(8, "submeshes");
            if (submeshCount < 1)
                throw new IOException("Mesh without submeshes");
            IndexBuffer[] submeshes = new IndexBuffer[submeshCount];
            Appearance[] appearances = new Appearance[submeshCount];
            for (int i = 0; i < submeshCount; i++) {
                submeshes[i] = ref(r, IndexBuffer.class);
                appearances[i] = ref(r, Appearance.class);
                if (submeshes[i] == null)
                    throw new IOException("submesh without IndexBuffer");
            }
            Mesh mesh;
            if (type == T_MORPHING_MESH) {
                int targetCount = r.count(8, "morph targets");
                if (targetCount < 1)
                    throw new IOException("MorphingMesh without targets");
                VertexBuffer[] targets = new VertexBuffer[targetCount];
                float[] weights = new float[targetCount];
                for (int i = 0; i < targetCount; i++) {
                    targets[i] = ref(r, VertexBuffer.class);
                    weights[i] = r.f32();
                    if (targets[i] == null)
                        throw new IOException("null morph target");
                }
                MorphingMesh morphing = new MorphingMesh(
                        vertices, targets, submeshes, appearances);
                morphing.setWeights(weights);
                mesh = morphing;
            } else if (type == T_SKINNED_MESH) {
                Group skeleton = ref(r, Group.class);
                if (skeleton == null)
                    throw new IOException("SkinnedMesh without skeleton");
                int boneCount = r.count(16, "bone references");
                SkinnedMesh skinned = new SkinnedMesh(
                        vertices, submeshes, appearances, skeleton);
                for (int i = 0; i < boneCount; i++) {
                    Node bone = ref(r, Node.class);
                    long firstVertex = r.u32(), vertexCount = r.u32();
                    int weight = r.i32();
                    if (bone == null)
                        throw new IOException("null bone reference");
                    if (firstVertex > Integer.MAX_VALUE
                            || vertexCount > Integer.MAX_VALUE)
                        throw new IOException("bone vertex range too large");
                    skinned.addTransform(bone, weight,
                            (int) firstVertex, (int) vertexCount);
                }
                mesh = skinned;
            } else {
                mesh = new Mesh(vertices, submeshes, appearances);
            }
            data.apply(mesh);
            return mesh;
        }

        private Image2D readImage2D(Reader r) throws IOException {
            int format = r.u8();
            if (format < Image2D.ALPHA || format > Image2D.RGBA)
                throw new IOException("bad Image2D format " + format);
            boolean mutable = r.bool();
            long width = r.u32(), height = r.u32();
            if (width < 1 || height < 1 || width > 8192 || height > 8192
                    || width * height > 16L * 1024 * 1024)
                throw new IOException("bad Image2D size " + width + "x" + height);
            int bpp = Image2D.bytesPerPixel(format);
            if (mutable) {
                Image2D image = new Image2D(format, (int) width, (int) height, null);
                image.setMutable(true);
                return image;
            }
            byte[] palette = r.byteArray("palette");
            byte[] pixels = r.byteArray("pixels");
            long pixelCount = width * height;
            byte[] expanded;
            if (palette.length == 0) {
                if (pixels.length != pixelCount * bpp)
                    throw new IOException("Image2D pixel data length "
                            + pixels.length + " != " + pixelCount * bpp);
                expanded = pixels;
            } else {
                if (palette.length % bpp != 0 || palette.length / bpp > 256)
                    throw new IOException("bad Image2D palette length "
                            + palette.length);
                if (pixels.length != pixelCount)
                    throw new IOException("palettised Image2D pixel length "
                            + pixels.length + " != " + pixelCount);
                expanded = new byte[(int) (pixelCount * bpp)];
                for (int i = 0; i < pixels.length; i++) {
                    int index = pixels[i] & 255;
                    if (index * bpp + bpp > palette.length)
                        throw new IOException("palette index out of range " + index);
                    System.arraycopy(palette, index * bpp, expanded, i * bpp, bpp);
                }
            }
            return new Image2D(format, (int) width, (int) height, expanded);
        }

        private TriangleStripArray readTriangleStripArray(Reader r)
                throws IOException {
            int encoding = r.u8();
            int[] indices = null;
            int firstIndex = 0;
            switch (encoding) {
                case 0 -> {
                    long first = r.u32();
                    if (first > Integer.MAX_VALUE)
                        throw new IOException("first index too large");
                    firstIndex = (int) first;
                }
                case 1 -> {
                    byte[] raw = r.byteArray("indices");
                    indices = new int[raw.length];
                    for (int i = 0; i < raw.length; i++) indices[i] = raw[i] & 255;
                }
                case 2 -> {
                    int count = r.count(2, "indices");
                    indices = new int[count];
                    for (int i = 0; i < count; i++) indices[i] = r.u16();
                }
                case 3 -> {
                    int count = r.count(4, "indices");
                    indices = new int[count];
                    for (int i = 0; i < count; i++) {
                        long v = r.u32();
                        if (v > Integer.MAX_VALUE)
                            throw new IOException("vertex index too large");
                        indices[i] = (int) v;
                    }
                }
                default -> throw new IOException(
                        "bad TriangleStripArray encoding " + encoding);
            }
            int stripCount = r.count(4, "strip lengths");
            int[] stripLengths = new int[stripCount];
            long total = 0;
            for (int i = 0; i < stripCount; i++) {
                long len = r.u32();
                if (len > Integer.MAX_VALUE)
                    throw new IOException("strip length too large");
                stripLengths[i] = (int) len;
                total += len;
            }
            if (total > 4_000_000L)
                throw new IOException("triangle strip total length too large");
            if (indices != null && total != indices.length)
                throw new IOException("strip lengths sum " + total
                        + " != index count " + indices.length);
            return indices == null
                    ? new TriangleStripArray(firstIndex, stripLengths)
                    : new TriangleStripArray(indices, stripLengths);
        }

        private KeyframeSequence readKeyframeSequence(Reader r) throws IOException {
            int interpolation = r.u8();
            int repeatMode = r.u8();
            int encoding = r.u8();
            if (interpolation < KeyframeSequence.LINEAR
                    || interpolation > KeyframeSequence.STEP)
                throw new IOException("bad keyframe interpolation " + interpolation);
            if (repeatMode != KeyframeSequence.CONSTANT
                    && repeatMode != KeyframeSequence.LOOP)
                throw new IOException("bad keyframe repeat mode " + repeatMode);
            if (encoding < 0 || encoding > 2)
                throw new IOException("bad keyframe encoding " + encoding);
            long duration = r.u32(), validFirst = r.u32(), validLast = r.u32();
            long componentCount = r.u32(), keyframeCount = r.u32();
            if (duration > Integer.MAX_VALUE || componentCount < 1
                    || componentCount > 64 || keyframeCount < 1
                    || keyframeCount > 1_000_000
                    || validFirst > validLast || validLast >= keyframeCount)
                throw new IOException("bad KeyframeSequence header");
            int bytesPerKeyframe = 4 + (int) componentCount
                    * (encoding == 0 ? 4 : encoding);
            if (keyframeCount * bytesPerKeyframe > r.remaining())
                throw new IOException("KeyframeSequence data truncated");
            float[] bias = null, scale = null;
            if (encoding != 0) {
                bias = new float[(int) componentCount];
                scale = new float[(int) componentCount];
                for (int c = 0; c < componentCount; c++) bias[c] = r.f32();
                for (int c = 0; c < componentCount; c++) scale[c] = r.f32();
            }
            KeyframeSequence sequence = new KeyframeSequence(
                    (int) keyframeCount, (int) componentCount, interpolation);
            int previousTime = Integer.MIN_VALUE;
            for (int k = 0; k < keyframeCount; k++) {
                int time = r.i32();
                if (k > 0 && time <= previousTime)
                    throw new IOException("keyframe times not increasing");
                previousTime = time;
                float[] value = new float[(int) componentCount];
                for (int c = 0; c < componentCount; c++) {
                    value[c] = switch (encoding) {
                        case 0 -> r.f32();
                        case 1 -> bias[c] + scale[c] * r.u8();
                        default -> bias[c] + scale[c] * r.u16();
                    };
                }
                sequence.setKeyframe(k, time, value);
            }
            sequence.setDuration((int) duration);
            sequence.setValidRange((int) validFirst, (int) validLast);
            sequence.setRepeatMode(repeatMode);
            return sequence;
        }

        private VertexArray readVertexArray(Reader r) throws IOException {
            int componentSize = r.u8();
            int componentCount = r.u8();
            int encoding = r.u8();
            int vertexCount = r.u16();
            if (componentSize != 1 && componentSize != 2)
                throw new IOException("bad VertexArray component size "
                        + componentSize);
            if (componentCount < 2 || componentCount > 4)
                throw new IOException("bad VertexArray component count "
                        + componentCount);
            if (encoding != 0 && encoding != 1)
                throw new IOException("bad VertexArray encoding " + encoding);
            VertexArray array = new VertexArray(
                    vertexCount, componentCount, componentSize);
            int total = vertexCount * componentCount;
            if (componentSize == 1) {
                byte[] values = new byte[total];
                int[] running = new int[componentCount];
                for (int v = 0; v < vertexCount; v++) {
                    for (int c = 0; c < componentCount; c++) {
                        int raw = r.s8();
                        running[c] = encoding == 1 && v > 0
                                ? (byte) (running[c] + raw) : raw;
                        values[v * componentCount + c] = (byte) running[c];
                    }
                }
                if (vertexCount > 0) array.set(0, vertexCount, values);
            } else {
                short[] values = new short[total];
                int[] running = new int[componentCount];
                for (int v = 0; v < vertexCount; v++) {
                    for (int c = 0; c < componentCount; c++) {
                        int raw = r.i16();
                        running[c] = encoding == 1 && v > 0
                                ? (short) (running[c] + raw) : raw;
                        values[v * componentCount + c] = (short) running[c];
                    }
                }
                if (vertexCount > 0) array.set(0, vertexCount, values);
            }
            return array;
        }

        private VertexBuffer readVertexBuffer(Reader r) throws IOException {
            int defaultColor = r.colorRGBA();
            VertexArray positions = ref(r, VertexArray.class);
            float[] positionBias = r.vec3();
            float positionScale = r.f32();
            VertexArray normals = ref(r, VertexArray.class);
            VertexArray colors = ref(r, VertexArray.class);
            int texCount = r.count(20, "texture coordinate arrays");
            VertexBuffer buffer = new VertexBuffer();
            buffer.setDefaultColor(defaultColor);
            if (positions != null)
                buffer.setPositions(positions, positionScale, positionBias);
            buffer.setNormals(normals);
            buffer.setColors(colors);
            for (int i = 0; i < texCount; i++) {
                VertexArray texCoords = ref(r, VertexArray.class);
                float[] bias = r.vec3();
                float scale = r.f32();
                buffer.setTexCoords(i, texCoords, scale, bias);
            }
            return buffer;
        }

        // Superclass data ------------------------------------------------

        private ObjData readObject3D(Reader r) throws IOException {
            ObjData data = new ObjData();
            data.userId = (int) r.u32();
            int trackCount = r.count(4, "animation tracks");
            for (int i = 0; i < trackCount; i++) {
                AnimationTrack track = ref(r, AnimationTrack.class);
                if (track == null)
                    throw new IOException("null animation track reference");
                data.tracks.add(track);
            }
            int parameterCount = r.count(8, "user parameters");
            if (parameterCount > 0) {
                data.userParameters = new Hashtable<>();
                for (int i = 0; i < parameterCount; i++) {
                    int parameterId = (int) r.u32();
                    byte[] value = r.byteArray("user parameter value");
                    if (data.userParameters.put(parameterId, value) != null)
                        throw new IOException("duplicate user parameter id "
                                + parameterId);
                }
            }
            return data;
        }

        private TransData readTransformable(Reader r) throws IOException {
            TransData data = new TransData();
            data.obj = readObject3D(r);
            if (r.bool()) {
                data.translation = r.vec3();
                data.orientation = r.vec4(); // angle, axis x/y/z
                data.scale = r.vec3();
            }
            if (r.bool()) data.generalTransform = r.matrix();
            return data;
        }

        private NodeData readNode(Reader r) throws IOException {
            NodeData data = new NodeData();
            data.trans = readTransformable(r);
            data.renderingEnabled = r.bool();
            data.pickingEnabled = r.bool();
            data.alphaFactor = r.u8() / 255f;
            data.scope = r.i32();
            if (r.bool()) {
                data.zTarget = r.u8();
                data.yTarget = r.u8();
                validateAlignmentTarget(data.zTarget);
                validateAlignmentTarget(data.yTarget);
                data.zReference = ref(r, Node.class);
                data.yReference = ref(r, Node.class);
            }
            return data;
        }

        private void validateAlignmentTarget(int target) throws IOException {
            if (target != Node.NONE && (target < Node.ORIGIN || target > Node.X_AXIS))
                throw new IOException("bad alignment target " + target);
        }

        private <T extends Object3D> T ref(Reader r, Class<T> type)
                throws IOException {
            long index = r.u32();
            if (index == 0) return null;
            if (index >= currentIndex)
                throw new IOException("forward/self object reference " + index
                        + " in object " + currentIndex);
            Object3D object = objects.get((int) index - 1);
            if (object == null)
                throw new IOException("reference to header object");
            if (!type.isInstance(object))
                throw new IOException("reference type mismatch: expected "
                        + type.getSimpleName() + ", got "
                        + object.getClass().getSimpleName());
            referenced.set((int) index - 1, true);
            return type.cast(object);
        }
    }

    private static long u32At(byte[] data, int pos) {
        return (data[pos] & 255L) | ((data[pos + 1] & 255L) << 8)
                | ((data[pos + 2] & 255L) << 16) | ((data[pos + 3] & 255L) << 24);
    }

    // Superclass data holders -------------------------------------------

    private static final class ObjData {
        int userId;
        final List<AnimationTrack> tracks = new ArrayList<>();
        Hashtable<Integer, byte[]> userParameters;

        void apply(Object3D object) {
            object.setUserID(userId);
            for (AnimationTrack track : tracks) object.addAnimationTrack(track);
            if (userParameters != null) object.setUserObject(userParameters);
        }
    }

    private static final class TransData {
        ObjData obj;
        float[] translation, orientation, scale;
        Transform generalTransform;

        void apply(Transformable object) {
            obj.apply(object);
            if (translation != null) {
                object.setTranslation(translation[0], translation[1], translation[2]);
                object.setOrientation(orientation[0], orientation[1],
                        orientation[2], orientation[3]);
                object.setScale(scale[0], scale[1], scale[2]);
            }
            if (generalTransform != null) object.setTransform(generalTransform);
        }
    }

    private static final class NodeData {
        TransData trans;
        boolean renderingEnabled, pickingEnabled;
        float alphaFactor;
        int scope;
        int zTarget = Node.NONE, yTarget = Node.NONE;
        Node zReference, yReference;

        void apply(Node node) {
            trans.apply(node);
            node.setRenderingEnable(renderingEnabled);
            node.setPickingEnable(pickingEnabled);
            node.setAlphaFactor(alphaFactor);
            node.setScope(scope);
            node.setAlignment(zReference, zTarget, yReference, yTarget);
        }
    }

    // Little-endian bounded reader ---------------------------------------

    private static final class Reader {
        private final byte[] data;
        private int pos;
        private final int end;

        Reader(byte[] data) { this(data, 0, data.length); }
        private Reader(byte[] data, int pos, int end) {
            this.data = data;
            this.pos = pos;
            this.end = end;
        }

        int remaining() { return end - pos; }

        Reader slice(int length) throws IOException {
            require(length);
            Reader sub = new Reader(data, pos, pos + length);
            pos += length;
            return sub;
        }

        void requireFullyConsumed(int type) throws IOException {
            if (remaining() != 0)
                throw new IOException("object type " + type + " has "
                        + remaining() + " trailing bytes");
        }

        private void require(int n) throws IOException {
            if (n < 0 || remaining() < n)
                throw new IOException("unexpected end of object data");
        }

        int u8() throws IOException {
            require(1);
            return data[pos++] & 255;
        }
        int s8() throws IOException {
            require(1);
            return data[pos++];
        }
        boolean bool() throws IOException {
            int v = u8();
            if (v != 0 && v != 1) throw new IOException("bad boolean value " + v);
            return v == 1;
        }
        int u16() throws IOException {
            require(2);
            int v = (data[pos] & 255) | ((data[pos + 1] & 255) << 8);
            pos += 2;
            return v;
        }
        int i16() throws IOException {
            return (short) u16();
        }
        long u32() throws IOException {
            require(4);
            long v = u32At(data, pos);
            pos += 4;
            return v;
        }
        int i32() throws IOException {
            return (int) u32();
        }
        float f32() throws IOException {
            float v = Float.intBitsToFloat(i32());
            if (!Float.isFinite(v))
                throw new IOException("non-finite float in M3G data");
            return v;
        }
        /** UInt32 count, sanity-checked against remaining bytes. */
        int count(int minElementBytes, String what) throws IOException {
            long count = u32();
            if (count > 10_000_000L
                    || count * Math.max(1, minElementBytes) > remaining() + minElementBytes)
                throw new IOException("implausible " + what + " count " + count);
            return (int) count;
        }
        byte[] byteArray(String what) throws IOException {
            long length = u32();
            if (length > remaining())
                throw new IOException(what + " length exceeds object data");
            byte[] out = new byte[(int) length];
            System.arraycopy(data, pos, out, 0, (int) length);
            pos += (int) length;
            return out;
        }
        String stringZ() throws IOException {
            int start = pos;
            while (pos < end && data[pos] != 0) pos++;
            if (pos >= end)
                throw new IOException("unterminated string in M3G data");
            String s = new String(data, start, pos - start, StandardCharsets.UTF_8);
            pos++; // NUL
            return s;
        }
        int colorRGB() throws IOException {
            int r = u8(), g = u8(), b = u8();
            return (r << 16) | (g << 8) | b;
        }
        int colorRGBA() throws IOException {
            int r = u8(), g = u8(), b = u8(), a = u8();
            return (a << 24) | (r << 16) | (g << 8) | b;
        }
        float[] vec3() throws IOException {
            return new float[]{f32(), f32(), f32()};
        }
        float[] vec4() throws IOException {
            return new float[]{f32(), f32(), f32(), f32()};
        }
        /** Matrix is stored row-major; Transform is column-major. */
        Transform matrix() throws IOException {
            float[] rowMajor = new float[16];
            for (int i = 0; i < 16; i++) rowMajor[i] = f32();
            float[] columnMajor = new float[16];
            for (int row = 0; row < 4; row++)
                for (int col = 0; col < 4; col++)
                    columnMajor[col * 4 + row] = rowMajor[row * 4 + col];
            Transform transform = new Transform();
            transform.set(columnMajor);
            return transform;
        }
    }
}

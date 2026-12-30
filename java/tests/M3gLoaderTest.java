import javax.microedition.m3g.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/**
 * Builds .m3g fixtures byte-by-byte (JSR 184 file format appendix)
 * and asserts the loaded object graph. Covers every serializable
 * object type, zlib sections, Adler32 failure, external references
 * (nested .m3g + PNG), user IDs/parameters, animation tracks and
 * animate().
 */
public class M3gLoaderTest {
    static int checks;
    static void check(boolean c, String w) {
        checks++;
        if (!c) throw new AssertionError("FAIL " + w);
        System.out.println("ok - " + w);
    }
    static void checkEq(Object actual, Object expected, String w) {
        check(Objects.equals(actual, expected),
                w + " (expected " + expected + ", got " + actual + ")");
    }
    static void checkFloat(float actual, float expected, String w) {
        check(Math.abs(actual - expected) < 1e-5f,
                w + " (expected " + expected + ", got " + actual + ")");
    }

    // ---- little-endian fixture writer ----
    static final class W {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        W u8(int v) { out.write(v & 255); return this; }
        W s8(int v) { return u8(v); }
        W bool(boolean v) { return u8(v ? 1 : 0); }
        W u16(int v) { return u8(v).u8(v >> 8); }
        W i16(int v) { return u16(v); }
        W u32(long v) { return u8((int) v).u8((int) (v >> 8))
                .u8((int) (v >> 16)).u8((int) (v >> 24)); }
        W i32(int v) { return u32(v & 0xFFFFFFFFL); }
        W f32(float v) { return i32(Float.floatToIntBits(v)); }
        W strZ(String s) {
            byte[] b = s.getBytes(StandardCharsets.UTF_8);
            out.write(b, 0, b.length);
            return u8(0);
        }
        W raw(byte[] b) { out.write(b, 0, b.length); return this; }
        W byteArray(byte[] b) { return u32(b.length).raw(b); }
        W rgb(int r, int g, int b) { return u8(r).u8(g).u8(b); }
        W rgba(int r, int g, int b, int a) { return u8(r).u8(g).u8(b).u8(a); }
        W vec(float... v) { for (float f : v) f32(f); return this; }
        byte[] bytes() { return out.toByteArray(); }
    }

    static byte[] chunk(int type, byte[] body) {
        return new W().u8(type).u32(body.length).raw(body).bytes();
    }

    static byte[] section(int scheme, byte[] objects) throws IOException {
        byte[] stored = objects;
        if (scheme == 1) {
            Deflater deflater = new Deflater();
            deflater.setInput(objects);
            deflater.finish();
            byte[] buf = new byte[objects.length + 64];
            int n = deflater.deflate(buf);
            deflater.end();
            stored = Arrays.copyOf(buf, n);
        }
        W w = new W().u8(scheme).u32(13L + stored.length)
                .u32(objects.length).raw(stored);
        byte[] head = w.bytes();
        Adler32 adler = new Adler32();
        adler.update(head);
        return new W().raw(head).u32(adler.getValue()).bytes();
    }

    static final byte[] IDENTIFIER = {
            (byte) 0xAB, 'J', 'S', 'R', '1', '8', '4', (byte) 0xBB,
            '\r', '\n', 0x1A, '\n'};

    static byte[] makeFile(byte[]... sceneSections) throws IOException {
        int sceneLength = 0;
        for (byte[] s : sceneSections) sceneLength += s.length;
        // Header section length is independent of the total-size value.
        byte[] headerBody = new W().u8(1).u8(0).bool(true)
                .u32(0).u32(0).strZ("M3gLoaderTest").bytes();
        int headerSectionLength = section(0, chunk(0, headerBody)).length;
        int total = IDENTIFIER.length + headerSectionLength + sceneLength;
        headerBody = new W().u8(1).u8(0).bool(true)
                .u32(total).u32(total).strZ("M3gLoaderTest").bytes();
        W file = new W().raw(IDENTIFIER).raw(section(0, chunk(0, headerBody)));
        for (byte[] s : sceneSections) file.raw(s);
        byte[] bytes = file.bytes();
        if (bytes.length != total) throw new AssertionError("fixture size");
        return bytes;
    }

    // ---- superclass data builders ----
    static byte[] objData(int userId, int... trackRefs) {
        W w = new W().u32(userId).u32(trackRefs.length);
        for (int ref : trackRefs) w.u32(ref);
        return w.u32(0).bytes(); // no user parameters
    }

    static final class ND { // Node superclass data
        int userId;
        int[] tracks = {};
        float[] translation, orientation, scale; // component transform
        float[] general;                          // row-major 4x4
        boolean rendering = true, picking = true;
        int alpha = 255, scope = -1;
        boolean align;
        int zTarget, yTarget, zRef, yRef;
        Hashtable<Integer, byte[]> params;

        byte[] write() {
            W w = new W().u32(userId).u32(tracks.length);
            for (int ref : tracks) w.u32(ref);
            if (params == null) {
                w.u32(0);
            } else {
                w.u32(params.size());
                for (Map.Entry<Integer, byte[]> e : params.entrySet())
                    w.u32(e.getKey()).byteArray(e.getValue());
            }
            if (translation != null) {
                w.bool(true).vec(translation).vec(orientation).vec(scale);
            } else {
                w.bool(false);
            }
            if (general != null) w.bool(true).vec(general);
            else w.bool(false);
            w.bool(rendering).bool(picking).u8(alpha).i32(scope);
            if (align) w.bool(true).u8(zTarget).u8(yTarget).u32(zRef).u32(yRef);
            else w.bool(false);
            return w.bytes();
        }
    }

    static byte[] transData(int userId, float[] t, float[] o, float[] s) {
        W w = new W().raw(objData(userId));
        if (t != null) w.bool(true).vec(t).vec(o).vec(s);
        else w.bool(false);
        return w.bool(false).bytes();
    }

    static ND nd(int userId) { ND nd = new ND(); nd.userId = userId; return nd; }

    public static void main(String[] args) throws Exception {
        sceneOne();
        sceneTwoCompressed();
        externalReferences();
        errorCases();
        System.out.println("M3gLoaderTest: " + checks + " checks passed");
    }

    static int add(List<byte[]> objects, int type, byte[] body) {
        objects.add(chunk(type, body));
        return objects.size() + 1; // header is object 1
    }
    static byte[] concat(List<byte[]> parts) {
        W w = new W();
        for (byte[] p : parts) w.raw(p);
        return w.bytes();
    }

    static void sceneOne() throws Exception {
        List<byte[]> o = new ArrayList<>();

        // KeyframeSequence: LINEAR, LOOP, float encoding, 3 components.
        int iKs = add(o, 19, new W().raw(objData(10))
                .u8(KeyframeSequence.LINEAR).u8(KeyframeSequence.LOOP).u8(0)
                .u32(1000).u32(0).u32(1).u32(3).u32(2)
                .i32(0).vec(0, 0, 0)
                .i32(1000).vec(10, 20, 30).bytes());
        // AnimationController: speed 2, weight 0.5, active [0,5000].
        int iCtrl = add(o, 1, new W().raw(objData(11))
                .f32(2).f32(0.5f).i32(0).i32(5000).f32(0).i32(0).bytes());
        // AnimationTrack: TRANSLATION.
        int iTrack = add(o, 2, new W().raw(objData(12))
                .u32(iKs).u32(iCtrl).u32(AnimationTrack.TRANSLATION).bytes());

        // VertexArray positions: short, 3 comp, raw.
        W pos = new W().raw(objData(501)).u8(2).u8(3).u8(0).u16(4);
        for (short v : new short[]{0, 0, 0, 10, 0, 0, 0, 10, 0, 10, 10, 0}) pos.i16(v);
        int iPos = add(o, 20, pos.bytes());
        // VertexArray colors: byte, 4 comp, raw (255 wraps to -1 signed).
        W col = new W().raw(objData(502)).u8(1).u8(4).u8(0).u16(4);
        for (int i = 0; i < 4; i++) col.u8(255).u8(i * 10).u8(0).u8(255);
        int iCol = add(o, 20, col.bytes());
        // VertexArray texcoords: short, 2 comp.
        W tex = new W().raw(objData(503)).u8(2).u8(2).u8(0).u16(4);
        for (short v : new short[]{0, 0, 1, 0, 0, 1, 1, 1}) tex.i16(v);
        int iTex = add(o, 20, tex.bytes());

        // VertexBuffer: default color, positions+bias/scale, colors, 1 tex unit.
        int iVb = add(o, 21, new W().raw(objData(500))
                .rgba(1, 2, 3, 4)
                .u32(iPos).vec(1, 2, 3).f32(0.5f)
                .u32(0).u32(iCol)
                .u32(1).u32(iTex).vec(0.25f, 0.5f, 0).f32(2).bytes());

        // TriangleStripArray: explicit byte indices, one strip of 4.
        int iTsa = add(o, 11, new W().raw(objData(504)).u8(1)
                .byteArray(new byte[]{0, 1, 2, 3})
                .u32(1).u32(4).bytes());

        int iMat = add(o, 13, new W().raw(objData(600))
                .rgba(10, 20, 30, 40).rgba(200, 100, 50, 255)
                .rgba(1, 2, 3, 4).rgba(5, 6, 7, 8)
                .f32(12.5f).bool(true).bytes());
        int iPoly = add(o, 8, new W().raw(objData(601))
                .u8(PolygonMode.CULL_NONE).u8(PolygonMode.SHADE_FLAT)
                .u8(PolygonMode.WINDING_CW).bool(true).bool(false).bool(true)
                .bytes());
        int iComp = add(o, 6, new W().raw(objData(602))
                .bool(true).bool(false).bool(true).bool(false)
                .u8(CompositingMode.ALPHA_ADD).u8(128)
                .f32(1.5f).f32(-2).bytes());
        int iFog = add(o, 7, new W().raw(objData(603))
                .rgb(0x11, 0x22, 0x33).u8(Fog.LINEAR).f32(5).f32(50).bytes());
        // Image2D: RGB 2x1 palettised (red, green).
        int iImg = add(o, 10, new W().raw(objData(604))
                .u8(Image2D.RGB).bool(false).u32(2).u32(1)
                .byteArray(new byte[]{(byte) 255, 0, 0, 0, (byte) 255, 0})
                .byteArray(new byte[]{0, 1}).bytes());
        // Texture2D with component transform.
        int iTex2d = add(o, 17, new W()
                .raw(transData(605, new float[]{0.1f, 0.2f, 0},
                        new float[]{0, 0, 1, 0}, new float[]{1, 1, 1}))
                .u32(iImg).rgb(1, 2, 3).u8(Texture2D.FUNC_MODULATE)
                .u8(Texture2D.WRAP_CLAMP).u8(Texture2D.WRAP_REPEAT)
                .u8(Texture2D.FILTER_LINEAR).u8(Texture2D.FILTER_NEAREST)
                .bytes());
        int iApp = add(o, 3, new W().raw(objData(606)).s8(-3)
                .u32(iComp).u32(iFog).u32(iPoly).u32(iMat)
                .u32(1).u32(iTex2d).bytes());

        ND meshNd = nd(100);
        meshNd.tracks = new int[]{iTrack};
        meshNd.translation = new float[]{1, 2, 3};
        meshNd.orientation = new float[]{90, 0, 1, 0};
        meshNd.scale = new float[]{2, 2, 2};
        meshNd.picking = false;
        meshNd.alpha = 128;
        meshNd.scope = 7;
        int iMesh = add(o, 14, new W().raw(meshNd.write())
                .u32(iVb).u32(1).u32(iTsa).u32(iApp).bytes());

        ND camNd = nd(200);
        camNd.translation = new float[]{0, 0, 10};
        camNd.orientation = new float[]{0, 0, 1, 0};
        camNd.scale = new float[]{1, 1, 1};
        int iCam = add(o, 5, new W().raw(camNd.write())
                .u8(Camera.PERSPECTIVE).f32(60).f32(0.8f).f32(0.1f).f32(100)
                .bytes());

        ND lightNd = nd(201);
        lightNd.align = true;
        lightNd.zTarget = Node.ORIGIN;
        lightNd.zRef = iCam;
        int iLight = add(o, 12, new W().raw(lightNd.write())
                .f32(1).f32(0.5f).f32(0.25f).rgb(255, 128, 0)
                .u8(Light.DIRECTIONAL).f32(2).f32(45).f32(3).bytes());

        int iBg = add(o, 4, new W().raw(objData(202))
                .rgba(10, 20, 30, 40).u32(iImg)
                .i32(1).i32(2).i32(3).i32(4).bool(true).bool(false).bytes());

        ND groupNd = nd(300);
        groupNd.translation = new float[]{5, 0, 0};
        groupNd.orientation = new float[]{0, 0, 1, 0};
        groupNd.scale = new float[]{1, 1, 1};
        groupNd.params = new Hashtable<>();
        groupNd.params.put(7, new byte[]{1, 2, 3});
        int iGroup = add(o, 9, new W().raw(groupNd.write())
                .u32(2).u32(iMesh).u32(iLight).bytes());

        // World with a general transform (row-major, translation x=7).
        ND worldNd = nd(400);
        worldNd.general = new float[]{
                1, 0, 0, 7,
                0, 1, 0, 0,
                0, 0, 1, 0,
                0, 0, 0, 1};
        add(o, 22, new W().raw(worldNd.write())
                .u32(2).u32(iGroup).u32(iCam)
                .u32(iCam).u32(iBg).bytes());

        byte[] file = makeFile(section(0, concat(o)));
        Object3D[] roots = Loader.load(file);
        checkEq(roots.length, 1, "scene1: single root");
        check(roots[0] instanceof World, "scene1: root is World");
        World world = (World) roots[0];
        checkEq(world.getUserID(), 400, "world userID");
        checkEq(world.getChildCount(), 2, "world children");
        float[] matrix = new float[16];
        Transform transform = new Transform();
        world.getTransform(transform);
        transform.get(matrix);
        checkFloat(matrix[12], 7, "world general transform translation (row-major -> column-major)");
        checkEq(world.getReferences(null), 4, "world reference count (2 children + camera + background)");

        Group group = (Group) world.getChild(0);
        checkEq(group.getUserID(), 300, "group userID");
        check(group.getUserObject() instanceof Hashtable, "group user parameters Hashtable");
        byte[] param = ((Hashtable<Integer, byte[]>) group.getUserObject()).get(7);
        check(param != null && Arrays.equals(param, new byte[]{1, 2, 3}),
                "group user parameter 7 value");
        checkEq(group.getChildCount(), 2, "group children");

        Mesh mesh = (Mesh) group.getChild(0);
        checkEq(mesh.getUserID(), 100, "mesh userID");
        check(mesh.getParent() == group, "mesh parent");
        check(!mesh.isPickingEnabled() && mesh.isRenderingEnabled(), "mesh node flags");
        checkFloat(mesh.getAlphaFactor(), 128 / 255f, "mesh alphaFactor");
        checkEq(mesh.getScope(), 7, "mesh scope");
        float[] v3 = new float[3];
        mesh.getTranslation(v3);
        check(v3[0] == 1 && v3[1] == 2 && v3[2] == 3, "mesh translation");
        float[] v4 = new float[4];
        mesh.getOrientation(v4);
        check(v4[0] == 90 && v4[2] == 1, "mesh orientation angle/axis");
        mesh.getScale(v3);
        check(v3[0] == 2 && v3[1] == 2 && v3[2] == 2, "mesh scale");
        check(world.find(100) == mesh, "world.find(100) is mesh");

        checkEq(mesh.getAnimationTrackCount(), 1, "mesh animation track count");
        AnimationTrack track = mesh.getAnimationTrack(0);
        checkEq(track.getTargetProperty(), AnimationTrack.TRANSLATION, "track property");
        checkEq(track.getKeyframeSequence().getDuration(), 1000, "keyframe duration");
        checkEq(track.getKeyframeSequence().getRepeatMode(),
                KeyframeSequence.LOOP, "keyframe repeat mode");
        checkFloat(track.getController().getSpeed(), 2, "controller speed");
        checkFloat(track.getController().getWeight(), 0.5f, "controller weight");
        checkEq(track.getController().getActiveIntervalEnd(), 5000, "controller active end");

        VertexBuffer vb = mesh.getVertexBuffer();
        checkEq(vb.getUserID(), 500, "vertex buffer userID");
        checkEq(vb.getDefaultColor(), 0x04010203, "vertex buffer default color ARGB");
        float[] scaleBias = new float[4];
        VertexArray positions = vb.getPositions(scaleBias);
        checkEq(positions.getUserID(), 501, "positions userID");
        checkEq(positions.getVertexCount(), 4, "positions vertex count");
        checkEq(positions.getComponentCount(), 3, "positions component count");
        checkEq(positions.getComponentType(), 2, "positions component size");
        short[] shortValues = new short[12];
        positions.get(0, 4, shortValues);
        check(shortValues[3] == 10 && shortValues[7] == 10 && shortValues[9] == 10,
                "positions values");
        check(scaleBias[0] == 0.5f && scaleBias[1] == 1 && scaleBias[2] == 2
                && scaleBias[3] == 3, "positions scale/bias");
        check(vb.getNormals() == null, "normals null");
        checkEq(vb.getColors().getComponentCount(), 4, "colors component count");
        VertexArray texCoords = vb.getTexCoords(0, scaleBias);
        check(texCoords != null && texCoords.getComponentCount() == 2, "texcoords present");
        check(scaleBias[0] == 2 && scaleBias[1] == 0.25f && scaleBias[2] == 0.5f,
                "texcoords scale/bias");

        IndexBuffer strips = mesh.getIndexBuffer(0);
        checkEq(mesh.getSubmeshCount(), 1, "submesh count");
        checkEq(strips.getIndexCount(), 6, "triangle strip index count (2 triangles)");

        Appearance app = mesh.getAppearance(0);
        checkEq(app.getLayer(), -3, "appearance layer");
        checkEq(app.getMaterial().getColor(Material.DIFFUSE), 0xFFC86432,
                "material diffuse ARGB");
        checkEq(app.getMaterial().getColor(Material.AMBIENT), 0x280A141E,
                "material ambient ARGB");
        checkFloat(app.getMaterial().getShininess(), 12.5f, "material shininess");
        check(app.getMaterial().isVertexColorTrackingEnabled(), "material vertex color tracking");
        checkEq(app.getPolygonMode().getCulling(), PolygonMode.CULL_NONE, "polygon culling");
        checkEq(app.getPolygonMode().getShading(), PolygonMode.SHADE_FLAT, "polygon shading");
        checkEq(app.getPolygonMode().getWinding(), PolygonMode.WINDING_CW, "polygon winding");
        check(app.getPolygonMode().isTwoSidedLightingEnabled()
                && !app.getPolygonMode().isLocalCameraLightingEnabled()
                && app.getPolygonMode().isPerspectiveCorrectionEnabled(),
                "polygon lighting flags");
        CompositingMode comp = app.getCompositingMode();
        checkEq(comp.getBlending(), CompositingMode.ALPHA_ADD, "compositing blending");
        check(comp.isDepthTestEnabled() && !comp.isDepthWriteEnabled()
                && comp.isColorWriteEnabled() && !comp.isAlphaWriteEnabled(),
                "compositing write/test flags");
        checkFloat(comp.getAlphaThreshold(), 128 / 255f, "compositing alpha threshold");
        checkFloat(comp.getDepthOffsetFactor(), 1.5f, "compositing depth offset factor");
        checkFloat(comp.getDepthOffsetUnits(), -2, "compositing depth offset units");
        checkEq(app.getFog().getColor(), 0x112233, "fog color");
        checkEq(app.getFog().getMode(), Fog.LINEAR, "fog mode");
        checkFloat(app.getFog().getNearDistance(), 5, "fog near");
        checkFloat(app.getFog().getFarDistance(), 50, "fog far");

        Texture2D texture = app.getTexture(0);
        check(texture != null, "appearance texture 0");
        checkEq(texture.getBlending(), Texture2D.FUNC_MODULATE, "texture blending");
        checkEq(texture.getWrappingS(), Texture2D.WRAP_CLAMP, "texture wrap S");
        checkEq(texture.getWrappingT(), Texture2D.WRAP_REPEAT, "texture wrap T");
        checkEq(texture.getLevelFilter(), Texture2D.FILTER_LINEAR, "texture level filter");
        checkEq(texture.getImageFilter(), Texture2D.FILTER_NEAREST, "texture image filter");
        checkEq(texture.getBlendColor(), 0x010203, "texture blend color");
        texture.getTranslation(v3);
        checkFloat(v3[0], 0.1f, "texture component translation");
        Image2D image = texture.getImage();
        checkEq(image.getFormat(), Image2D.RGB, "image format");
        checkEq(image.getWidth(), 2, "image width (palettised)");
        checkEq(image.getPixel(0, 0), 0xFFFF0000, "palette pixel 0 red");
        checkEq(image.getPixel(1, 0), 0xFF00FF00, "palette pixel 1 green");

        Camera camera = world.getActiveCamera();
        check(camera != null && camera.getUserID() == 200, "active camera");
        checkEq(camera.getProjection((Transform) null), Camera.PERSPECTIVE, "camera projection mode");
        float[] proj = new float[4];
        camera.getProjection(proj);
        check(proj[0] == 60 && proj[1] == 0.8f && proj[2] == 0.1f && proj[3] == 100,
                "camera projection params");

        Light light = (Light) group.getChild(1);
        checkEq(light.getMode(), Light.DIRECTIONAL, "light mode");
        checkEq(light.getColor(), 0xFF8000, "light color");
        checkFloat(light.getIntensity(), 2, "light intensity");
        checkFloat(light.getLinearAttenuation(), 0.5f, "light linear attenuation");
        checkFloat(light.getSpotAngle(), 45, "light spot angle");
        check(light.getZReference() == camera && light.getZTarget() == Node.ORIGIN,
                "light alignment reference/target");

        Background background = world.getBackground();
        check(background != null && background.getUserID() == 202, "world background");
        checkEq(background.getColor(), 0x280A141E, "background color ARGB");
        check(background.getImage() == image, "background image shared reference");
        check(background.getCropX() == 1 && background.getCropY() == 2
                && background.getCropWidth() == 3 && background.getCropHeight() == 4,
                "background crop");
        check(background.isColorClearEnabled() && !background.isDepthClearEnabled(),
                "background clear flags");

        // animate: controller speed 2, world 250 -> sequence 500 -> halfway.
        world.animate(250);
        mesh.getTranslation(v3);
        check(v3[0] == 5 && v3[1] == 10 && v3[2] == 15,
                "animate(250) applied translation track (got "
                        + v3[0] + "," + v3[1] + "," + v3[2] + ")");

        // Same file through InputStream and byte[]+offset entry points.
        Object3D[] viaStream = Loader.load(new ByteArrayInputStream(file));
        check(viaStream.length == 1 && viaStream[0] instanceof World,
                "load(InputStream)");
        byte[] prefixed = new byte[file.length + 5];
        System.arraycopy(file, 0, prefixed, 5, file.length);
        Object3D[] viaOffset = Loader.load(prefixed, 5);
        check(viaOffset.length == 1 && viaOffset[0] instanceof World,
                "load(byte[], offset)");
    }

    static void sceneTwoCompressed() throws Exception {
        List<byte[]> o = new ArrayList<>();

        // KeyframeSequence byte encoding: value = bias + scale * byte.
        int iKsByte = add(o, 19, new W().raw(objData(20))
                .u8(KeyframeSequence.STEP).u8(KeyframeSequence.CONSTANT).u8(1)
                .u32(100).u32(0).u32(1).u32(2).u32(2)
                .vec(1, 2).vec(0.5f, 1)          // bias, scale
                .i32(0).u8(10).u8(20)            // -> (6, 22)
                .i32(100).u8(30).u8(40).bytes()); // -> (16, 42)
        // KeyframeSequence short encoding, ORIENTATION track, no controller.
        int iKsShort = add(o, 19, new W().raw(objData(21))
                .u8(KeyframeSequence.SLERP).u8(KeyframeSequence.CONSTANT).u8(2)
                .u32(1000).u32(0).u32(1).u32(4).u32(2)
                .vec(0, 0, 0, 0).vec(0.001f, 0.001f, 0.001f, 0.001f)
                .i32(0).u16(0).u16(1000).u16(0).u16(0)       // quat (0,1,0,0)*.001? scaled below
                .i32(1000).u16(0).u16(0).u16(0).u16(1000).bytes());
        int iTrack = add(o, 2, new W().raw(objData(22))
                .u32(iKsShort).u32(0).u32(AnimationTrack.ORIENTATION).bytes());

        // Mutable Image2D (no pixel data in file).
        int iMutable = add(o, 10, new W().raw(objData(23))
                .u8(Image2D.RGBA).bool(true).u32(4).u32(4).bytes());
        // Empty Appearance.
        int iApp = add(o, 3, new W().raw(objData(24)).s8(0)
                .u32(0).u32(0).u32(0).u32(0).u32(0).bytes());
        // Sprite3D scaled with crop.
        ND spriteNd = nd(25);
        int iSprite = add(o, 18, new W().raw(spriteNd.write())
                .bool(true).i32(1).i32(1).i32(2).i32(2)
                .u32(iMutable).u32(iApp).bytes());

        // VertexArray delta-encoded shorts: (0,0,0) (+10,0,0) (0,+10,0) (+10,0,0)
        W delta = new W().raw(objData(26)).u8(2).u8(3).u8(1).u16(4);
        for (short v : new short[]{0, 0, 0, 10, 0, 0, -10, 10, 0, 10, -10, 0})
            delta.i16(v);
        int iDelta = add(o, 20, delta.bytes());
        int iVb = add(o, 21, new W().raw(objData(27))
                .rgba(255, 255, 255, 255).u32(iDelta).vec(0, 0, 0).f32(1)
                .u32(0).u32(0).u32(0).bytes());
        // Morph target buffer (same array shared).
        int iVb2 = add(o, 21, new W().raw(objData(28))
                .rgba(255, 255, 255, 255).u32(iDelta).vec(0, 0, 1).f32(2)
                .u32(0).u32(0).u32(0).bytes());
        // TriangleStripArray implicit indices + explicit int indices.
        int iTsaImplicit = add(o, 11, new W().raw(objData(29)).u8(0)
                .u32(0).u32(1).u32(4).bytes());
        int iTsaInt = add(o, 11, new W().raw(objData(30)).u8(3)
                .u32(3).u32(2).u32(1).u32(0).u32(1).u32(3).bytes());
        // Fog exponential.
        int iFogExp = add(o, 7, new W().raw(objData(31))
                .rgb(9, 9, 9).u8(Fog.EXPONENTIAL).f32(0.25f).bytes());
        // Camera generic + parallel (roots of their own, checked via group).
        ND camGNd = nd(32);
        W generic = new W().raw(camGNd.write()).u8(Camera.GENERIC);
        float[] identity = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
        generic.vec(identity);
        int iCamGeneric = add(o, 5, generic.bytes());
        ND camPNd = nd(33);
        int iCamParallel = add(o, 5, new W().raw(camPNd.write())
                .u8(Camera.PARALLEL).f32(30).f32(1).f32(1).f32(10).bytes());

        // MorphingMesh with one target, weight 0.75.
        ND morphNd = nd(34);
        int iMorph = add(o, 15, new W().raw(morphNd.write())
                .u32(iVb).u32(1).u32(iTsaImplicit).u32(iApp)
                .u32(1).u32(iVb2).f32(0.75f).bytes());

        // Skeleton: group -> bone group (animated orientation).
        ND boneNd = nd(36);
        boneNd.tracks = new int[]{iTrack};
        int iBone = add(o, 9, new W().raw(boneNd.write()).u32(0).bytes());
        ND skeletonNd = nd(35);
        int iSkeleton = add(o, 9, new W().raw(skeletonNd.write())
                .u32(1).u32(iBone).bytes());
        // SkinnedMesh: bone influences vertices 0..1 weight 3, and 2..3 weight 1.
        ND skinNd = nd(37);
        int iSkinned = add(o, 16, new W().raw(skinNd.write())
                .u32(iVb).u32(1).u32(iTsaInt).u32(0)
                .u32(iSkeleton).u32(2)
                .u32(iBone).u32(0).u32(2).i32(3)
                .u32(iBone).u32(2).u32(2).i32(1).bytes());

        // Root group holding everything not otherwise referenced.
        ND rootNd = nd(40);
        add(o, 9, new W().raw(rootNd.write())
                .u32(6).u32(iSprite).u32(iMorph).u32(iSkinned)
                .u32(iCamGeneric).u32(iCamParallel).u32(iSkeleton).bytes());
        // Fog + byte-keyframes stay unreferenced: they are roots too.
        byte[] file = makeFile(section(1, concat(o))); // zlib section
        Object3D[] roots = Loader.load(file);
        checkEq(roots.length, 3, "scene2 (zlib): root count (group + fog + keyframes)");

        Group root = null;
        Fog fog = null;
        KeyframeSequence ksByte = null;
        for (Object3D r : roots) {
            if (r instanceof Group g) root = g;
            else if (r instanceof Fog f) fog = f;
            else if (r instanceof KeyframeSequence k) ksByte = k;
        }
        check(root != null && root.getUserID() == 40, "scene2 root group");
        check(fog != null && fog.getMode() == Fog.EXPONENTIAL, "exponential fog root");
        checkFloat(fog.getDensity(), 0.25f, "fog density");
        float[] value = new float[2];
        checkEq(ksByte.getKeyframe(0, value), 0, "byte keyframe time");
        check(value[0] == 6 && value[1] == 22,
                "byte-encoded keyframe value bias+scale*q (got "
                        + value[0] + "," + value[1] + ")");

        Sprite3D sprite = (Sprite3D) root.getChild(0);
        check(sprite.isScaled(), "sprite scaled");
        check(sprite.getCropX() == 1 && sprite.getCropWidth() == 2, "sprite crop");
        check(sprite.getImage().isMutable(), "mutable image flag");
        checkEq(sprite.getImage().getWidth(), 4, "mutable image width");
        check(sprite.getAppearance() != null, "sprite appearance");

        MorphingMesh morph = (MorphingMesh) root.getChild(1);
        checkEq(morph.getMorphTargetCount(), 1, "morph target count");
        float[] weights = new float[1];
        morph.getWeights(weights);
        checkFloat(weights[0], 0.75f, "morph initial weight");
        checkEq(morph.getIndexBuffer(0).getIndexCount(), 6,
                "implicit triangle strip indices");
        VertexArray deltaArray = morph.getVertexBuffer().getPositions(null);
        short[] deltaValues = new short[12];
        deltaArray.get(0, 4, deltaValues);
        check(deltaValues[3] == 10 && deltaValues[6] == 0 && deltaValues[7] == 10
                && deltaValues[9] == 10 && deltaValues[10] == 0,
                "delta-encoded vertex array decoded");

        SkinnedMesh skinned = (SkinnedMesh) root.getChild(2);
        check(skinned.getSkeleton() == root.getChild(5), "skinned skeleton reference");
        checkEq(skinned.getIndexBuffer(0).getIndexCount(), 3,
                "explicit int triangle strip indices");
        Group bone = (Group) skinned.getSkeleton().getChild(0);
        int[] indices = new int[8];
        float[] boneWeights = new float[8];
        int boneVertexCount = skinned.getBoneVertices(bone, indices, boneWeights);
        checkEq(boneVertexCount, 4, "bone vertex count (two ranges)");
        check(indices[0] == 0 && indices[2] == 2, "bone vertex indices");
        checkFloat(boneWeights[0], 1, "bone weight normalized (sole bone)");

        Camera genericCam = (Camera) root.getChild(3);
        checkEq(genericCam.getProjection((Transform) null), Camera.GENERIC, "generic camera");
        Camera parallelCam = (Camera) root.getChild(4);
        checkEq(parallelCam.getProjection((Transform) null), Camera.PARALLEL, "parallel camera");
    }

    static void externalReferences() throws Exception {
        Path dir = Files.createTempDirectory("z230-m3g-ext");
        // External .m3g containing a single Material root.
        List<byte[]> ext = new ArrayList<>();
        add(ext, 13, new W().raw(objData(700))
                .rgba(0, 0, 0, 255).rgba(0, 255, 0, 255)
                .rgba(0, 0, 0, 255).rgba(0, 0, 0, 255)
                .f32(1).bool(false).bytes());
        Files.write(dir.resolve("material.m3g"),
                makeFile(section(0, concat(ext))));
        // External PNG 2x2 (host ImageIO writes the fixture).
        java.awt.image.BufferedImage png =
                new java.awt.image.BufferedImage(2, 2,
                        java.awt.image.BufferedImage.TYPE_INT_ARGB);
        png.setRGB(0, 0, 0xFFFF0000);
        ByteArrayOutputStream pngBytes = new ByteArrayOutputStream();
        javax.imageio.ImageIO.write(png, "png", pngBytes);
        Files.write(dir.resolve("texture.png"), pngBytes.toByteArray());

        // Direct PNG load returns an Image2D root.
        Object3D[] pngRoots = Loader.load(pngBytes.toByteArray());
        check(pngRoots.length == 1 && pngRoots[0] instanceof Image2D,
                "load(PNG bytes) returns Image2D");
        checkEq(((Image2D) pngRoots[0]).getWidth(), 2, "PNG image width");

        // Main file: ExternalReference material + PNG texture image.
        List<byte[]> o = new ArrayList<>();
        int iExtMat = add(o, 255, new W().strZ("material.m3g").bytes());
        int iExtImg = add(o, 255, new W().strZ("texture.png").bytes());
        int iTex = add(o, 17, new W().raw(transData(701, null, null, null))
                .u32(iExtImg).rgb(0, 0, 0).u8(Texture2D.FUNC_REPLACE)
                .u8(Texture2D.WRAP_REPEAT).u8(Texture2D.WRAP_REPEAT)
                .u8(Texture2D.FILTER_BASE_LEVEL).u8(Texture2D.FILTER_NEAREST)
                .bytes());
        int iApp = add(o, 3, new W().raw(objData(702)).s8(0)
                .u32(0).u32(0).u32(0).u32(iExtMat)
                .u32(1).u32(iTex).bytes());
        Path main = dir.resolve("main.m3g");
        Files.write(main, makeFile(section(0, concat(o))));

        Object3D[] roots = Loader.load(main.toString());
        checkEq(roots.length, 1, "external: single root");
        Appearance app = (Appearance) roots[0];
        checkEq(app.getMaterial().getUserID(), 700, "external material userID");
        checkEq(app.getMaterial().getColor(Material.DIFFUSE), 0xFF00FF00,
                "external material diffuse");
        checkEq(app.getTexture(0).getImage().getWidth(), 2,
                "external PNG texture width");
        checkEq(app.getTexture(0).getImage().getFormat(), Image2D.RGBA,
                "external PNG texture format");
    }

    static void errorCases() throws Exception {
        // Minimal valid file: header + one empty group.
        List<byte[]> o = new ArrayList<>();
        add(o, 9, new W().raw(nd(1).write()).u32(0).bytes());
        byte[] valid = makeFile(section(0, concat(o)));
        checkEq(Loader.load(valid).length, 1, "minimal file loads");

        // Checksum failure: flip a byte inside the scene section objects.
        byte[] corrupt = valid.clone();
        corrupt[corrupt.length - 6] ^= 0x40;
        expectIOException(corrupt, "checksum mismatch rejected");

        // Bad identifier.
        byte[] badId = valid.clone();
        badId[1] = 'X';
        expectIOException(badId, "bad file identifier rejected");

        // Truncated file.
        expectIOException(Arrays.copyOf(valid, valid.length - 3),
                "truncated file rejected");

        // Forward reference: group referencing object 99.
        List<byte[]> fwd = new ArrayList<>();
        add(fwd, 9, new W().raw(nd(2).write()).u32(1).u32(99).bytes());
        expectIOException(makeFile(section(0, concat(fwd))),
                "forward reference rejected");

        // Reference type mismatch: Appearance material -> Group.
        List<byte[]> mismatch = new ArrayList<>();
        int iGroup = add(mismatch, 9, new W().raw(nd(3).write()).u32(0).bytes());
        add(mismatch, 3, new W().raw(objData(4)).s8(0)
                .u32(0).u32(0).u32(0).u32(iGroup).u32(0).bytes());
        expectIOException(makeFile(section(0, concat(mismatch))),
                "reference type mismatch rejected");

        // Unknown object type.
        List<byte[]> unknown = new ArrayList<>();
        add(unknown, 99, objData(5));
        expectIOException(makeFile(section(0, concat(unknown))),
                "unknown object type rejected");

        // Trailing bytes inside an object chunk.
        List<byte[]> trailing = new ArrayList<>();
        byte[] groupBody = new W().raw(nd(6).write()).u32(0).u8(0x7F).bytes();
        add(trailing, 9, groupBody);
        expectIOException(makeFile(section(0, concat(trailing))),
                "trailing object bytes rejected");

        // External reference loop: file referencing itself by name.
        Path dir = Files.createTempDirectory("z230-m3g-loop");
        List<byte[]> loop = new ArrayList<>();
        add(loop, 255, new W().strZ("loop.m3g").bytes());
        Path loopFile = dir.resolve("loop.m3g");
        Files.write(loopFile, makeFile(section(0, concat(loop))));
        try {
            Loader.load(loopFile.toString());
            check(false, "external reference loop rejected");
        } catch (IOException e) {
            check(true, "external reference loop rejected");
        }
    }

    static void expectIOException(byte[] data, String what) {
        try {
            Loader.load(data);
            check(false, what);
        } catch (IOException e) {
            check(true, what + " [" + e.getMessage() + "]");
        }
    }
}

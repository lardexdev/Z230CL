package javax.microedition.m3g;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * JSR 184 base class for every scene-graph object. Holds the user ID,
 * user object (Loader fills it with a Hashtable of user parameters)
 * and the animation tracks targeting this object.
 */
public abstract class Object3D {
    private int userId;
    private Object userObject;
    private final List<AnimationTrack> tracks = new ArrayList<>();

    public void setUserID(int id) { userId = id; }
    public int getUserID() { return userId; }
    public void setUserObject(Object o) { userObject = o; }
    public Object getUserObject() { return userObject; }

    public void addAnimationTrack(AnimationTrack track) {
        if (track == null) throw new NullPointerException("track");
        if (!tracks.contains(track)) tracks.add(track);
    }
    public void removeAnimationTrack(AnimationTrack track) { tracks.remove(track); }
    public int getAnimationTrackCount() { return tracks.size(); }
    public AnimationTrack getAnimationTrack(int i) { return tracks.get(i); }

    /** First object with this user ID in this subtree (self included), or null. */
    public Object3D find(int userId) {
        return this.userId == userId ? this : null;
    }

    /**
     * References held by this object (animation tracks here; subclasses
     * add their own). If {@code references} is null, only the count is
     * returned; otherwise up to references.length entries are filled
     * and the total count is returned. Null references are not counted.
     */
    public int getReferences(Object3D[] references) {
        List<Object3D> refs = new ArrayList<>();
        collectReferences(refs);
        return fillReferences(refs, references);
    }

    void collectReferences(List<Object3D> refs) {
        refs.addAll(tracks);
    }

    static int fillReferences(List<Object3D> refs, Object3D[] out) {
        if (out != null) {
            int n = Math.min(refs.size(), out.length);
            for (int i = 0; i < n; i++) out[i] = refs.get(i);
        }
        return refs.size();
    }

    /**
     * Apply all animation tracks on this object and, recursively, on
     * every referenced object, at {@code worldTime}. Returns a validity
     * period in world-time units: how long the applied values stay
     * current (Integer.MAX_VALUE if nothing will change).
     */
    public int animate(int worldTime) {
        return animate(worldTime, new IdentityHashMap<>());
    }

    private int animate(int worldTime, IdentityHashMap<Object3D, Boolean> visited) {
        if (visited.put(this, Boolean.TRUE) != null) return Integer.MAX_VALUE;
        int validity = animateOwnTracks(worldTime);
        List<Object3D> refs = new ArrayList<>();
        collectReferences(refs);
        for (Object3D ref : refs) {
            if (ref != null) validity = Math.min(validity, ref.animate(worldTime, visited));
        }
        return validity;
    }

    private int animateOwnTracks(int worldTime) {
        if (tracks.isEmpty()) return Integer.MAX_VALUE;
        int validity = Integer.MAX_VALUE;
        Map<Integer, float[]> sums = new java.util.HashMap<>();
        Map<Integer, Float> weights = new java.util.HashMap<>();
        for (AnimationTrack track : tracks) {
            AnimationController controller = track.getController();
            KeyframeSequence sequence = track.getKeyframeSequence();
            float sequenceTime;
            float weight;
            if (controller == null) {
                sequenceTime = worldTime;
                weight = 1f;
            } else {
                if (!controller.isActive(worldTime)) {
                    if (worldTime < controller.getActiveIntervalStart())
                        validity = Math.min(validity,
                                controller.getActiveIntervalStart() - worldTime);
                    continue;
                }
                sequenceTime = controller.getPosition(worldTime);
                weight = controller.getWeight();
                int end = controller.getActiveIntervalEnd();
                if (end != Integer.MAX_VALUE)
                    validity = Math.min(validity, Math.max(0, end - worldTime));
                float speed = Math.abs(controller.getSpeed());
                float next = sequence.nextKeyframeTime(sequenceTime);
                if (next >= 0 && speed > 0)
                    validity = Math.min(validity,
                            Math.max(0, (int) ((next - sequenceTime) / speed)));
            }
            if (weight == 0) continue;
            float[] value = sequence.sample(sequenceTime);
            int property = track.getTargetProperty();
            float[] sum = sums.get(property);
            if (sum == null || sum.length < value.length) {
                float[] grown = new float[value.length];
                if (sum != null) System.arraycopy(sum, 0, grown, 0, sum.length);
                sum = grown;
                sums.put(property, sum);
            }
            if (property == AnimationTrack.ORIENTATION && value.length == 4
                    && weights.containsKey(property)) {
                double dot = 0;
                for (int c = 0; c < 4; c++) dot += sum[c] * value[c];
                if (dot < 0) for (int c = 0; c < 4; c++) value[c] = -value[c];
            }
            for (int c = 0; c < value.length; c++) sum[c] += value[c] * weight;
            weights.merge(property, weight, Float::sum);
        }
        for (Map.Entry<Integer, float[]> e : sums.entrySet()) {
            float total = weights.get(e.getKey());
            if (total == 0) continue;
            float[] value = e.getValue();
            for (int c = 0; c < value.length; c++) value[c] /= total;
            applyAnimatedProperty(e.getKey(), value);
        }
        return validity;
    }

    private void applyAnimatedProperty(int property, float[] v) {
        switch (property) {
            case AnimationTrack.TRANSLATION -> {
                if (this instanceof Transformable t && v.length >= 3)
                    t.setTranslation(v[0], v[1], v[2]);
            }
            case AnimationTrack.SCALE -> {
                if (this instanceof Transformable t && v.length >= 3)
                    t.setScale(v[0], v[1], v[2]);
            }
            case AnimationTrack.ORIENTATION -> {
                if (this instanceof Transformable t && v.length >= 4) {
                    float[] q = {v[0], v[1], v[2], v[3]};
                    KeyframeSequence.normalize4(q);
                    if (q[3] < 0) for (int c = 0; c < 4; c++) q[c] = -q[c];
                    double angle = 2 * Math.acos(Math.min(1, q[3]));
                    double s = Math.sin(angle / 2);
                    if (s < 1e-6) t.setOrientation(0, 0, 1, 0);
                    else t.setOrientation((float) Math.toDegrees(angle),
                            (float) (q[0] / s), (float) (q[1] / s), (float) (q[2] / s));
                }
            }
            case AnimationTrack.ALPHA -> {
                if (this instanceof Node n && v.length >= 1)
                    n.setAlphaFactor(Math.max(0, Math.min(1, v[0])));
            }
            case AnimationTrack.VISIBILITY -> {
                if (this instanceof Node n && v.length >= 1)
                    n.setRenderingEnable(v[0] > 0);
            }
            case AnimationTrack.PICKABILITY -> {
                if (this instanceof Node n && v.length >= 1)
                    n.setPickingEnable(v[0] > 0);
            }
            case AnimationTrack.COLOR -> {
                if (v.length >= 3) {
                    int rgb = colorRgb(v);
                    if (this instanceof Light l) l.setColor(rgb);
                    else if (this instanceof Fog f) f.setColor(rgb);
                    else if (this instanceof Texture2D t) t.setBlendColor(rgb);
                    else if (this instanceof Background b) b.setColor(colorArgb(v));
                }
            }
            case AnimationTrack.AMBIENT_COLOR, AnimationTrack.DIFFUSE_COLOR,
                 AnimationTrack.EMISSIVE_COLOR, AnimationTrack.SPECULAR_COLOR -> {
                if (this instanceof Material m && v.length >= 3) {
                    int target = switch (property) {
                        case AnimationTrack.AMBIENT_COLOR -> Material.AMBIENT;
                        case AnimationTrack.DIFFUSE_COLOR -> Material.DIFFUSE;
                        case AnimationTrack.EMISSIVE_COLOR -> Material.EMISSIVE;
                        default -> Material.SPECULAR;
                    };
                    m.setColor(target, colorArgb(v));
                }
            }
            case AnimationTrack.DENSITY -> {
                if (this instanceof Fog f && v.length >= 1) f.setDensity(v[0]);
            }
            case AnimationTrack.NEAR_DISTANCE, AnimationTrack.FAR_DISTANCE -> {
                if (v.length >= 1 && this instanceof Fog f) {
                    if (property == AnimationTrack.NEAR_DISTANCE)
                        f.setLinear(v[0], f.getFarDistance());
                    else f.setLinear(f.getNearDistance(), v[0]);
                } else if (v.length >= 1 && this instanceof Camera cam) {
                    float[] p = new float[4];
                    cam.getProjection(p);
                    int mode = cam.getProjection((Transform) null);
                    float near = property == AnimationTrack.NEAR_DISTANCE ? v[0] : p[2];
                    float far = property == AnimationTrack.FAR_DISTANCE ? v[0] : p[3];
                    if (mode == Camera.PERSPECTIVE) cam.setPerspective(p[0], p[1], near, far);
                    else if (mode == Camera.PARALLEL) cam.setParallel(p[0], p[1], near, far);
                }
            }
            case AnimationTrack.FIELD_OF_VIEW -> {
                if (v.length >= 1 && this instanceof Camera cam) {
                    float[] p = new float[4];
                    cam.getProjection(p);
                    int mode = cam.getProjection((Transform) null);
                    if (mode == Camera.PERSPECTIVE) cam.setPerspective(v[0], p[1], p[2], p[3]);
                    else if (mode == Camera.PARALLEL) cam.setParallel(v[0], p[1], p[2], p[3]);
                }
            }
            case AnimationTrack.INTENSITY -> {
                if (this instanceof Light l && v.length >= 1) l.setIntensity(v[0]);
            }
            case AnimationTrack.SPOT_ANGLE -> {
                if (this instanceof Light l && v.length >= 1) l.setSpotAngle(v[0]);
            }
            case AnimationTrack.SPOT_EXPONENT -> {
                if (this instanceof Light l && v.length >= 1) l.setSpotExponent(v[0]);
            }
            case AnimationTrack.SHININESS -> {
                if (this instanceof Material m && v.length >= 1) m.setShininess(v[0]);
            }
            case AnimationTrack.MORPH_WEIGHTS -> {
                if (this instanceof MorphingMesh mm) {
                    float[] w = new float[mm.getMorphTargetCount()];
                    System.arraycopy(v, 0, w, 0, Math.min(v.length, w.length));
                    mm.setWeights(w);
                }
            }
            case AnimationTrack.CROP -> {
                if (v.length >= 4) {
                    int x = Math.round(v[0]), y = Math.round(v[1]);
                    int w = Math.round(v[2]), h = Math.round(v[3]);
                    if (this instanceof Background b) b.setCrop(x, y, w, h);
                    else if (this instanceof Sprite3D s) s.setCrop(x, y, w, h);
                }
            }
            default -> { }
        }
    }

    private static int clamp255(float f) {
        return Math.max(0, Math.min(255, Math.round(f * 255f)));
    }
    private static int colorRgb(float[] v) {
        return (clamp255(v[0]) << 16) | (clamp255(v[1]) << 8) | clamp255(v[2]);
    }
    private static int colorArgb(float[] v) {
        int a = v.length >= 4 ? clamp255(v[3]) : 255;
        return (a << 24) | colorRgb(v);
    }
}

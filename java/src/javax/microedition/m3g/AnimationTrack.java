package javax.microedition.m3g;

/**
 * JSR 184 animation track: binds a KeyframeSequence (optionally timed
 * by an AnimationController) to one animatable property of the
 * Object3D the track is added to.
 */
public class AnimationTrack extends Object3D {
    public static final int ALPHA = 256;
    public static final int AMBIENT_COLOR = 257;
    public static final int COLOR = 258;
    public static final int CROP = 259;
    public static final int DENSITY = 260;
    public static final int DIFFUSE_COLOR = 261;
    public static final int EMISSIVE_COLOR = 262;
    public static final int FAR_DISTANCE = 263;
    public static final int FIELD_OF_VIEW = 264;
    public static final int INTENSITY = 265;
    public static final int MORPH_WEIGHTS = 266;
    public static final int NEAR_DISTANCE = 267;
    public static final int ORIENTATION = 268;
    public static final int PICKABILITY = 269;
    public static final int SCALE = 270;
    public static final int SHININESS = 271;
    public static final int SPECULAR_COLOR = 272;
    public static final int SPOT_ANGLE = 273;
    public static final int SPOT_EXPONENT = 274;
    public static final int TRANSLATION = 275;
    public static final int VISIBILITY = 276;

    private final KeyframeSequence keyframeSequence;
    private final int targetProperty;
    private AnimationController controller;

    public AnimationTrack(KeyframeSequence sequence, int property) {
        if (sequence == null) throw new NullPointerException("sequence");
        if (property < ALPHA || property > VISIBILITY)
            throw new IllegalArgumentException("bad property " + property);
        this.keyframeSequence = sequence;
        this.targetProperty = property;
    }

    public KeyframeSequence getKeyframeSequence() { return keyframeSequence; }
    public int getTargetProperty() { return targetProperty; }

    public void setController(AnimationController controller) { this.controller = controller; }
    public AnimationController getController() { return controller; }

    @Override
    public int getReferences(Object3D[] references) {
        java.util.List<Object3D> refs = new java.util.ArrayList<>();
        collectReferences(refs);
        return fillReferences(refs, references);
    }

    @Override
    void collectReferences(java.util.List<Object3D> refs) {
        super.collectReferences(refs);
        refs.add(keyframeSequence);
        if (controller != null) refs.add(controller);
    }
}

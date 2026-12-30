package javax.microedition.m3g;

/**
 * JSR 184 keyframe sequence: time-stamped vector values with an
 * interpolation mode and a repeat mode. Values are stored verbatim;
 * {@link #sample(float)} evaluates the sequence at a sequence time
 * (used by {@link Object3D#animate(int)} through AnimationTracks).
 */
public class KeyframeSequence extends Object3D {
    public static final int LINEAR = 176;
    public static final int SLERP = 177;
    public static final int SPLINE = 178;
    public static final int SQUAD = 179;
    public static final int STEP = 180;

    public static final int CONSTANT = 192;
    public static final int LOOP = 193;

    private final int numKeyframes;
    private final int numComponents;
    private final int interpolation;
    private final int[] times;
    private final float[][] values;
    private int duration;
    private int validFirst;
    private int validLast;
    private int repeatMode = CONSTANT;

    public KeyframeSequence(int numKeyframes, int numComponents, int interpolation) {
        if (numKeyframes < 1) throw new IllegalArgumentException("numKeyframes < 1");
        if (numComponents < 1) throw new IllegalArgumentException("numComponents < 1");
        if (interpolation < LINEAR || interpolation > STEP)
            throw new IllegalArgumentException("bad interpolation " + interpolation);
        this.numKeyframes = numKeyframes;
        this.numComponents = numComponents;
        this.interpolation = interpolation;
        this.times = new int[numKeyframes];
        this.values = new float[numKeyframes][numComponents];
        this.validLast = numKeyframes - 1;
    }

    public void setKeyframe(int index, int time, float[] value) {
        if (index < 0 || index >= numKeyframes)
            throw new IndexOutOfBoundsException("keyframe " + index);
        if (value == null || value.length < numComponents)
            throw new IllegalArgumentException("value too short");
        times[index] = time;
        System.arraycopy(value, 0, values[index], 0, numComponents);
    }

    /** Returns the keyframe time; copies the value into {@code value} if non-null. */
    public int getKeyframe(int index, float[] value) {
        if (index < 0 || index >= numKeyframes)
            throw new IndexOutOfBoundsException("keyframe " + index);
        if (value != null) System.arraycopy(values[index], 0, value, 0, numComponents);
        return times[index];
    }

    public int getKeyframeCount() { return numKeyframes; }
    public int getComponentCount() { return numComponents; }
    public int getInterpolationType() { return interpolation; }

    public void setDuration(int duration) {
        if (duration < 0) throw new IllegalArgumentException("duration < 0");
        this.duration = duration;
    }
    public int getDuration() { return duration; }

    public void setValidRange(int first, int last) {
        if (first < 0 || last < first || last >= numKeyframes)
            throw new IllegalArgumentException("bad valid range " + first + ".." + last);
        validFirst = first;
        validLast = last;
    }
    public int getValidRangeFirst() { return validFirst; }
    public int getValidRangeLast() { return validLast; }

    public void setRepeatMode(int mode) {
        if (mode != CONSTANT && mode != LOOP)
            throw new IllegalArgumentException("bad repeat mode " + mode);
        repeatMode = mode;
    }
    public int getRepeatMode() { return repeatMode; }

    /**
     * Evaluate at sequence time {@code t}. LOOP wraps t into
     * [0, duration); CONSTANT clamps. Outside the valid keyframe time
     * range the end values are held.
     */
    float[] sample(float t) {
        float[] out = new float[numComponents];
        if (repeatMode == LOOP && duration > 0) {
            t = t % duration;
            if (t < 0) t += duration;
        }
        int first = validFirst, last = validLast;
        if (t <= times[first] || first == last) {
            System.arraycopy(values[first], 0, out, 0, numComponents);
            return out;
        }
        if (t >= times[last]) {
            System.arraycopy(values[last], 0, out, 0, numComponents);
            return out;
        }
        int i = first;
        while (i < last - 1 && times[i + 1] <= t) i++;
        float span = times[i + 1] - times[i];
        float f = span <= 0 ? 0 : (t - times[i]) / span;
        switch (interpolation) {
            case STEP -> System.arraycopy(values[i], 0, out, 0, numComponents);
            case SLERP -> {
                if (numComponents == 4) slerp(values[i], values[i + 1], f, out);
                else lerp(values[i], values[i + 1], f, out);
            }
            case SQUAD -> {
                if (numComponents == 4) squad(i, f, out);
                else spline(i, f, out);
            }
            case SPLINE -> spline(i, f, out);
            default -> lerp(values[i], values[i + 1], f, out); // LINEAR
        }
        return out;
    }

    /** Sequence time of the next keyframe strictly after t, or -1. */
    float nextKeyframeTime(float t) {
        if (repeatMode == LOOP && duration > 0) {
            float w = t % duration;
            if (w < 0) w += duration;
            for (int i = validFirst; i <= validLast; i++)
                if (times[i] > w) return t + (times[i] - w);
            return t + (duration - w) + times[validFirst];
        }
        for (int i = validFirst; i <= validLast; i++)
            if (times[i] > t) return times[i];
        return -1;
    }

    private void lerp(float[] a, float[] b, float f, float[] out) {
        for (int c = 0; c < numComponents; c++) out[c] = a[c] + (b[c] - a[c]) * f;
    }

    /** Catmull-Rom spline through the valid keyframes. */
    private void spline(int i, float f, float[] out) {
        float[] p0 = values[Math.max(validFirst, i - 1)];
        float[] p1 = values[i];
        float[] p2 = values[i + 1];
        float[] p3 = values[Math.min(validLast, i + 2)];
        float f2 = f * f, f3 = f2 * f;
        for (int c = 0; c < numComponents; c++) {
            out[c] = 0.5f * ((2 * p1[c])
                    + (-p0[c] + p2[c]) * f
                    + (2 * p0[c] - 5 * p1[c] + 4 * p2[c] - p3[c]) * f2
                    + (-p0[c] + 3 * p1[c] - 3 * p2[c] + p3[c]) * f3);
        }
    }

    private static void slerp(float[] a, float[] b, float f, float[] out) {
        double dot = 0;
        for (int c = 0; c < 4; c++) dot += a[c] * b[c];
        float sign = 1;
        if (dot < 0) { dot = -dot; sign = -1; }
        if (dot > 0.9995) {
            for (int c = 0; c < 4; c++) out[c] = a[c] + (sign * b[c] - a[c]) * f;
            normalize4(out);
            return;
        }
        double theta = Math.acos(Math.min(1, dot));
        double sin = Math.sin(theta);
        double wa = Math.sin((1 - f) * theta) / sin;
        double wb = sign * Math.sin(f * theta) / sin;
        for (int c = 0; c < 4; c++) out[c] = (float) (wa * a[c] + wb * b[c]);
    }

    /** Spherical quadrangle interpolation (Shoemake) for quaternion keys. */
    private void squad(int i, float f, float[] out) {
        float[] q0 = values[Math.max(validFirst, i - 1)];
        float[] q1 = values[i];
        float[] q2 = values[i + 1];
        float[] q3 = values[Math.min(validLast, i + 2)];
        float[] a = controlPoint(q0, q1, q2);
        float[] b = controlPoint(q1, q2, q3);
        float[] s1 = new float[4], s2 = new float[4];
        slerp(q1, q2, f, s1);
        slerp(a, b, f, s2);
        slerp(s1, s2, 2 * f * (1 - f), out);
    }

    private static float[] controlPoint(float[] qPrev, float[] q, float[] qNext) {
        // a = q * exp(-(log(q^-1 qNext) + log(q^-1 qPrev)) / 4)
        float[] logNext = quatLog(quatMul(quatConj(q), qNext));
        float[] logPrev = quatLog(quatMul(quatConj(q), qPrev));
        float[] sum = new float[4];
        for (int c = 0; c < 4; c++) sum[c] = -(logNext[c] + logPrev[c]) / 4f;
        return quatMul(q, quatExp(sum));
    }

    static float[] quatMul(float[] a, float[] b) {
        return new float[]{
            a[3] * b[0] + a[0] * b[3] + a[1] * b[2] - a[2] * b[1],
            a[3] * b[1] - a[0] * b[2] + a[1] * b[3] + a[2] * b[0],
            a[3] * b[2] + a[0] * b[1] - a[1] * b[0] + a[2] * b[3],
            a[3] * b[3] - a[0] * b[0] - a[1] * b[1] - a[2] * b[2]};
    }

    static float[] quatConj(float[] q) {
        float n = q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3];
        if (n == 0) return new float[]{0, 0, 0, 1};
        return new float[]{-q[0] / n, -q[1] / n, -q[2] / n, q[3] / n};
    }

    private static float[] quatLog(float[] q) {
        float[] n = q.clone();
        normalize4(n);
        if (n[3] < 0) for (int c = 0; c < 4; c++) n[c] = -n[c];
        double v = Math.sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2]);
        double angle = Math.atan2(v, n[3]);
        float s = v < 1e-6 ? 1f : (float) (angle / v);
        return new float[]{n[0] * s, n[1] * s, n[2] * s, 0};
    }

    private static float[] quatExp(float[] v) {
        double angle = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        if (angle < 1e-6) return new float[]{v[0], v[1], v[2], 1};
        double s = Math.sin(angle) / angle;
        return new float[]{(float) (v[0] * s), (float) (v[1] * s),
                (float) (v[2] * s), (float) Math.cos(angle)};
    }

    static void normalize4(float[] q) {
        float n = (float) Math.sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3]);
        if (n == 0) { q[0] = q[1] = q[2] = 0; q[3] = 1; return; }
        for (int c = 0; c < 4; c++) q[c] /= n;
    }
}

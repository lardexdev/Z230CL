package javax.microedition.m3g;

/**
 * JSR 184 animation controller: maps world time to sequence time for a
 * set of AnimationTracks, with an active interval, speed and blending
 * weight.
 */
public class AnimationController extends Object3D {
    private float speed = 1f;
    private float weight = 1f;
    private int activeStart = 0;
    private int activeEnd = Integer.MAX_VALUE;
    private float referenceSequenceTime = 0f;
    private int referenceWorldTime = 0;

    public AnimationController() {}

    public void setActiveInterval(int start, int end) {
        activeStart = start;
        activeEnd = end;
    }
    public int getActiveIntervalStart() { return activeStart; }
    public int getActiveIntervalEnd() { return activeEnd; }

    /** Set speed, keeping the sequence position at {@code worldTime} unchanged. */
    public void setSpeed(float speed, int worldTime) {
        referenceSequenceTime = getPosition(worldTime);
        referenceWorldTime = worldTime;
        this.speed = speed;
    }
    public float getSpeed() { return speed; }

    /** Set the sequence position that corresponds to {@code worldTime}. */
    public void setPosition(float sequenceTime, int worldTime) {
        referenceSequenceTime = sequenceTime;
        referenceWorldTime = worldTime;
    }

    /**
     * Sequence time at {@code worldTime}. Outside the active interval
     * the position is held at the interval boundary value.
     */
    public float getPosition(int worldTime) {
        int clamped = Math.max(activeStart, Math.min(activeEnd, worldTime));
        return referenceSequenceTime + (clamped - referenceWorldTime) * speed;
    }

    public void setWeight(float weight) { this.weight = weight; }
    public float getWeight() { return weight; }

    boolean isActive(int worldTime) {
        return worldTime >= activeStart && worldTime <= activeEnd;
    }

    /** Loader-only: restore the serialized reference point verbatim. */
    void setReference(float sequenceTime, int worldTime) {
        referenceSequenceTime = sequenceTime;
        referenceWorldTime = worldTime;
    }
    float getReferenceSequenceTime() { return referenceSequenceTime; }
    int getReferenceWorldTime() { return referenceWorldTime; }
}

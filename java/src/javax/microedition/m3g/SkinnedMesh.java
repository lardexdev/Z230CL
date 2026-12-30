package javax.microedition.m3g;

import java.util.ArrayList;
import java.util.List;

/**
 * JSR 184 skinned mesh: skeleton group plus per-bone vertex ranges
 * with weights. The ranges/weights are stored and queryable; the
 * software renderer does not apply skinning deformation yet.
 */
public class SkinnedMesh extends Mesh {
    private final Group skeleton;
    /** Each entry: {bone, weight, firstVertex, numVertices}. */
    private final List<Object[]> bones = new ArrayList<>();

    public SkinnedMesh(VertexBuffer v, IndexBuffer[] s, Appearance[] a, Group skeleton) {
        super(v, s, a);
        this.skeleton = skeleton;
    }

    public Group getSkeleton() { return skeleton; }

    public void addTransform(Node bone, int weight, int firstVertex, int numVertices) {
        bones.add(new Object[]{bone, weight, firstVertex, numVertices});
    }

    /**
     * Fills {@code transform} with the bone's transform relative to the
     * skeleton root (identity if the bone is unknown) and returns the
     * weight registered for the bone (0 if unknown).
     */
    public int getBoneTransform(Node bone, Transform transform) {
        int weight = 0;
        for (Object[] b : bones) if (b[0] == bone) { weight = (Integer) b[1]; break; }
        if (transform != null) {
            transform.setIdentity();
            if (weight != 0 || containsBone(bone)) {
                Transform boneWorld = worldTransform(bone);
                if (skeleton != null) {
                    Transform skeletonWorld = worldTransform(skeleton);
                    skeletonWorld.invert();
                    skeletonWorld.postMultiply(boneWorld);
                    transform.set(skeletonWorld);
                } else {
                    transform.set(boneWorld);
                }
            }
        }
        return weight;
    }

    private boolean containsBone(Node bone) {
        for (Object[] b : bones) if (b[0] == bone) return true;
        return false;
    }

    private static Transform worldTransform(Node node) {
        java.util.Deque<Transform> stack = new java.util.ArrayDeque<>();
        for (Node n = node; n != null; n = n.parent) stack.push(n.composite());
        Transform result = new Transform();
        while (!stack.isEmpty()) result.postMultiply(stack.pop());
        return result;
    }

    /**
     * Fills indices/weights (either may be null) with the vertices
     * influenced by {@code bone}; weights are normalized so the weights
     * of all bones at a vertex sum to 1. Returns the vertex count.
     */
    public int getBoneVertices(Node bone, int[] indices, float[] weights) {
        int vertexCount = getVertexBuffer() == null ? 0 : getVertexBuffer().getVertexCount();
        float[] totals = new float[Math.max(vertexCount, 1)];
        for (Object[] b : bones) {
            int w = (Integer) b[1], first = (Integer) b[2], num = (Integer) b[3];
            for (int i = first; i < first + num && i < totals.length; i++)
                if (i >= 0) totals[i] += w;
        }
        int count = 0;
        for (Object[] b : bones) {
            if (b[0] != bone) continue;
            int w = (Integer) b[1], first = (Integer) b[2], num = (Integer) b[3];
            for (int i = 0; i < num; i++) {
                int vertex = first + i;
                if (indices != null && count < indices.length) indices[count] = vertex;
                if (weights != null && count < weights.length) {
                    float total = vertex >= 0 && vertex < totals.length ? totals[vertex] : 0;
                    weights[count] = total > 0 ? w / total : 0;
                }
                count++;
            }
        }
        return count;
    }

    @Override
    void collectReferences(List<Object3D> l) {
        super.collectReferences(l);
        if (skeleton != null) l.add(skeleton);
        for (Object[] b : bones) if (b[0] != null) l.add((Object3D) b[0]);
    }
}

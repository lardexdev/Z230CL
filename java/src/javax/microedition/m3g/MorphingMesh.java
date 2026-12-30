package javax.microedition.m3g;
/** Data model only: morph weights stored, deformation not applied yet. */
public class MorphingMesh extends Mesh {
    private final VertexBuffer[] targets; private float[] weights;
    public MorphingMesh(VertexBuffer base,VertexBuffer[] targets,IndexBuffer[] s,Appearance[] a){
        super(base,s,a);this.targets=targets;weights=new float[targets.length];
    }
    public int getMorphTargetCount(){return targets.length;}
    public VertexBuffer getMorphTarget(int i){return targets[i];}
    public void setWeights(float[] w){weights=w.clone();}
    public void getWeights(float[] w){System.arraycopy(weights,0,w,0,weights.length);}
    @Override void collectReferences(java.util.List<Object3D> l){super.collectReferences(l);
        for(VertexBuffer t:targets)if(t!=null)l.add(t);}
}

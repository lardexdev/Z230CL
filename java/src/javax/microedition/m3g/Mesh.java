package javax.microedition.m3g;
public class Mesh extends Node {
    final VertexBuffer vertices;
    final IndexBuffer[] submeshes;
    final Appearance[] appearances;
    public Mesh(VertexBuffer vertices,IndexBuffer[] submeshes,Appearance[] appearances){
        this.vertices=vertices;this.submeshes=submeshes;this.appearances=appearances;
    }
    public Mesh(VertexBuffer vertices,IndexBuffer submesh,Appearance appearance){
        this(vertices,new IndexBuffer[]{submesh},new Appearance[]{appearance});
    }
    public VertexBuffer getVertexBuffer(){return vertices;}
    public IndexBuffer getIndexBuffer(int i){return submeshes[i];}
    public Appearance getAppearance(int i){return appearances[i];}
    public void setAppearance(int i,Appearance a){appearances[i]=a;}
    public int getSubmeshCount(){return submeshes.length;}
    @Override void collectReferences(java.util.List<Object3D> l){super.collectReferences(l);
        if(vertices!=null)l.add(vertices);
        for(IndexBuffer s:submeshes)if(s!=null)l.add(s);
        for(Appearance a:appearances)if(a!=null)l.add(a);}
}

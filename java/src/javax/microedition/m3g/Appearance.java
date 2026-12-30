package javax.microedition.m3g;
public class Appearance extends Object3D {
    private Material material; private PolygonMode polygonMode;
    private CompositingMode compositingMode; private Fog fog;
    private Texture2D[] textures=new Texture2D[2];
    private int layer;
    public Appearance(){}
    public void setMaterial(Material m){material=m;} public Material getMaterial(){return material;}
    public void setPolygonMode(PolygonMode p){polygonMode=p;} public PolygonMode getPolygonMode(){return polygonMode;}
    public void setCompositingMode(CompositingMode c){compositingMode=c;}
    public CompositingMode getCompositingMode(){return compositingMode;}
    public void setFog(Fog f){fog=f;} public Fog getFog(){return fog;}
    public void setTexture(int index,Texture2D t){
        if(index>=textures.length)textures=java.util.Arrays.copyOf(textures,index+1);
        textures[index]=t;}
    public Texture2D getTexture(int index){return index<textures.length?textures[index]:null;}
    public void setLayer(int l){layer=l;} public int getLayer(){return layer;}
    @Override public int getReferences(Object3D[] r){java.util.List<Object3D> l=new java.util.ArrayList<>();collectReferences(l);return fillReferences(l,r);}
    @Override void collectReferences(java.util.List<Object3D> l){super.collectReferences(l);
        if(material!=null)l.add(material); if(polygonMode!=null)l.add(polygonMode);
        if(compositingMode!=null)l.add(compositingMode); if(fog!=null)l.add(fog);
        for(Texture2D t:textures)if(t!=null)l.add(t);}
}

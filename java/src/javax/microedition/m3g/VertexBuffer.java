package javax.microedition.m3g;
public class VertexBuffer extends Object3D {
    VertexArray positions,normals,colors;
    private VertexArray[] texCoords=new VertexArray[2];
    private float[][] texScaleBias={{1,0,0,0},{1,0,0,0}};
    private float[] posScaleBias={1,0,0,0};
    private int defaultColor=0xFFFFFFFF;
    public VertexBuffer(){}
    public void setPositions(VertexArray positions,float scale,float[] bias){
        this.positions=positions;
        posScaleBias=new float[]{scale,bias==null?0:bias[0],bias==null?0:bias[1],bias==null?0:bias[2]};
    }
    public VertexArray getPositions(float[] scaleBias){
        if(scaleBias!=null)System.arraycopy(posScaleBias,0,scaleBias,0,4);
        return positions;
    }
    public void setNormals(VertexArray n){normals=n;}
    public VertexArray getNormals(){return normals;}
    public void setColors(VertexArray c){colors=c;}
    public VertexArray getColors(){return colors;}
    public void setTexCoords(int index,VertexArray texCoords,float scale,float[] bias){
        if(index>=this.texCoords.length){
            this.texCoords=java.util.Arrays.copyOf(this.texCoords,index+1);
            texScaleBias=java.util.Arrays.copyOf(texScaleBias,index+1);
        }
        this.texCoords[index]=texCoords;
        texScaleBias[index]=new float[]{scale,bias==null?0:bias[0],bias==null?0:bias[1],bias==null?0:bias[2]};
    }
    public VertexArray getTexCoords(int index,float[] scaleBias){
        if(index>=texCoords.length)return null;
        if(scaleBias!=null&&texScaleBias[index]!=null)
            System.arraycopy(texScaleBias[index],0,scaleBias,0,4);
        return texCoords[index];
    }
    public void setDefaultColor(int argb){defaultColor=argb;}
    public int getDefaultColor(){return defaultColor;}
    public int getVertexCount(){return positions==null?0:positions.getVertexCount();}
    float[] position(int i){
        return new float[]{
            positions.get(i,0)*posScaleBias[0]+posScaleBias[1],
            positions.get(i,1)*posScaleBias[0]+posScaleBias[2],
            positions.get(i,2)*posScaleBias[0]+posScaleBias[3]};
    }
    @Override public int getReferences(Object3D[] r){java.util.List<Object3D> l=new java.util.ArrayList<>();collectReferences(l);return fillReferences(l,r);}
    @Override void collectReferences(java.util.List<Object3D> l){super.collectReferences(l);
        if(positions!=null)l.add(positions); if(normals!=null)l.add(normals);
        if(colors!=null)l.add(colors);
        for(VertexArray t:texCoords)if(t!=null)l.add(t);}
    int color(int i){
        if(colors==null)return defaultColor;
        int r=(int)colors.get(i,0)&255,g=(int)colors.get(i,1)&255,b=(int)colors.get(i,2)&255;
        int a=colors.getComponentCount()>3?(int)colors.get(i,3)&255:255;
        return (a<<24)|(r<<16)|(g<<8)|b;
    }
}

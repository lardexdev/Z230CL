package javax.microedition.m3g;
public class VertexArray extends Object3D {
    final int numVertices, numComponents, componentSize;
    private final float[] data;
    public VertexArray(int numVertices,int numComponents,int componentSize){
        this.numVertices=numVertices;this.numComponents=numComponents;
        this.componentSize=componentSize;
        data=new float[numVertices*numComponents];
    }
    public int getVertexCount(){return numVertices;}
    public int getComponentCount(){return numComponents;}
    public int getComponentType(){return componentSize;}
    public void set(int firstVertex,int numVertices,short[] values){
        for(int i=0;i<numVertices*numComponents;i++)data[firstVertex*numComponents+i]=values[i];
    }
    public void set(int firstVertex,int numVertices,byte[] values){
        for(int i=0;i<numVertices*numComponents;i++)data[firstVertex*numComponents+i]=values[i];
    }
    public void get(int firstVertex,int numVertices,float[] values){
        System.arraycopy(data,firstVertex*numComponents,values,0,numVertices*numComponents);
    }
    public void get(int firstVertex,int numVertices,byte[] values){
        for(int i=0;i<numVertices*numComponents;i++)values[i]=(byte)data[firstVertex*numComponents+i];
    }
    public void get(int firstVertex,int numVertices,short[] values){
        for(int i=0;i<numVertices*numComponents;i++)values[i]=(short)data[firstVertex*numComponents+i];
    }
    float get(int vertex,int component){
        return component<numComponents?data[vertex*numComponents+component]:0;
    }
}

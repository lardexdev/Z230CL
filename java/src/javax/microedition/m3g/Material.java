package javax.microedition.m3g;
public class Material extends Object3D {
    public static final int AMBIENT=1024,DIFFUSE=2048,EMISSIVE=4096,SPECULAR=8192;
    private final int[] colors={0xFF000000,0xFFFFFFFF,0xFF000000,0xFF000000};
    private float shininess; private boolean vertexColorTracking;
    public Material(){}
    public void setColor(int target,int argb){
        int i=switch(target){case AMBIENT->0;case DIFFUSE->1;case EMISSIVE->2;case SPECULAR->3;default->-1;};
        if(i>=0)colors[i]=argb;
    }
    public int getColor(int target){
        return switch(target){case AMBIENT->colors[0];case DIFFUSE->colors[1];
            case EMISSIVE->colors[2];case SPECULAR->colors[3];default->0;};
    }
    public void setShininess(float s){shininess=s;}
    public float getShininess(){return shininess;}
    public void setVertexColorTrackingEnable(boolean e){vertexColorTracking=e;}
    public boolean isVertexColorTrackingEnabled(){return vertexColorTracking;}
}

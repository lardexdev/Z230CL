package javax.microedition.m3g;
public class Fog extends Object3D {
    public static final int EXPONENTIAL=80,LINEAR=81;
    private int mode=LINEAR,color; private float density=1,near=1,far=10;
    public Fog(){}
    public void setMode(int m){mode=m;} public int getMode(){return mode;}
    public void setColor(int rgb){color=rgb;} public int getColor(){return color;}
    public void setDensity(float d){density=d;} public float getDensity(){return density;}
    public void setLinear(float near,float far){this.near=near;this.far=far;}
    public float getNearDistance(){return near;} public float getFarDistance(){return far;}
}

package javax.microedition.m3g;
public class Light extends Node {
    public static final int AMBIENT=128,DIRECTIONAL=129,OMNI=130,SPOT=131;
    private int mode=DIRECTIONAL,color=0xFFFFFF;
    private float intensity=1, spotAngle=45, spotExponent;
    private float constant=1,linear,quadratic;
    public Light(){}
    public void setMode(int m){mode=m;} public int getMode(){return mode;}
    public void setColor(int rgb){color=rgb;} public int getColor(){return color;}
    public void setIntensity(float i){intensity=i;} public float getIntensity(){return intensity;}
    public void setSpotAngle(float a){spotAngle=a;} public float getSpotAngle(){return spotAngle;}
    public void setSpotExponent(float e){spotExponent=e;} public float getSpotExponent(){return spotExponent;}
    public void setAttenuation(float c,float l,float q){constant=c;linear=l;quadratic=q;}
    public float getConstantAttenuation(){return constant;}
    public float getLinearAttenuation(){return linear;}
    public float getQuadraticAttenuation(){return quadratic;}
}

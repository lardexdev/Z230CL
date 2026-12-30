package javax.microedition.m3g;
public class CompositingMode extends Object3D {
    public static final int ALPHA=64,ALPHA_ADD=65,MODULATE=66,MODULATE_X2=67,REPLACE=68;
    /** Legacy aliases (pre-Loader names), same spec values. */
    public static final int ALPHA_BLEND=ALPHA,ALPHA_REPLACE=REPLACE;
    private int blending=REPLACE; private boolean alphaWrite=true,colorWrite=true,depthWrite=true,depthTest=true;
    private float depthOffsetFactor,depthOffsetUnits,alphaThreshold;
    public CompositingMode(){}
    public void setBlending(int m){blending=m;} public int getBlending(){return blending;}
    public void setAlphaWriteEnable(boolean e){alphaWrite=e;}
    public boolean isAlphaWriteEnabled(){return alphaWrite;}
    public void setColorWriteEnable(boolean e){colorWrite=e;}
    public boolean isColorWriteEnabled(){return colorWrite;}
    public void setDepthWriteEnable(boolean e){depthWrite=e;}
    public boolean isDepthWriteEnabled(){return depthWrite;}
    public void setDepthTestEnable(boolean e){depthTest=e;}
    public boolean isDepthTestEnabled(){return depthTest;}
    public void setDepthOffset(float f,float u){depthOffsetFactor=f;depthOffsetUnits=u;}
    public float getDepthOffsetFactor(){return depthOffsetFactor;}
    public float getDepthOffsetUnits(){return depthOffsetUnits;}
    public void setAlphaThreshold(float t){alphaThreshold=t;}
    public float getAlphaThreshold(){return alphaThreshold;}
}

package javax.microedition.m3g;
public class PolygonMode extends Object3D {
    public static final int CULL_BACK=160,CULL_FRONT=161,CULL_NONE=162;
    public static final int SHADE_FLAT=164,SHADE_SMOOTH=165;
    public static final int WINDING_CCW=168,WINDING_CW=169;
    private int culling=CULL_BACK,shading=SHADE_SMOOTH,winding=WINDING_CCW;
    private boolean twoSidedLighting,localCameraLighting,perspectiveCorrection=true;
    public PolygonMode(){}
    public void setCulling(int m){culling=m;} public int getCulling(){return culling;}
    public void setShading(int m){shading=m;} public int getShading(){return shading;}
    public void setWinding(int m){winding=m;} public int getWinding(){return winding;}
    public void setTwoSidedLightingEnable(boolean e){twoSidedLighting=e;}
    public boolean isTwoSidedLightingEnabled(){return twoSidedLighting;}
    public void setLocalCameraLightingEnable(boolean e){localCameraLighting=e;}
    public boolean isLocalCameraLightingEnabled(){return localCameraLighting;}
    public void setPerspectiveCorrectionEnable(boolean e){perspectiveCorrection=e;}
    public boolean isPerspectiveCorrectionEnabled(){return perspectiveCorrection;}
}

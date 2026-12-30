package javax.microedition.m3g;
public class Camera extends Node {
    public static final int GENERIC=48,PARALLEL=49,PERSPECTIVE=50;
    private int mode=GENERIC;
    private final Transform projection=new Transform();
    private float fovy=60, aspect=176f/220f, near=0.1f, far=1000;
    public Camera(){setPerspective(fovy,aspect,near,far);}
    public void setGeneric(Transform t){mode=GENERIC;projection.set(t);}
    public void setParallel(float fovy,float aspect,float near,float far){
        mode=PARALLEL;this.fovy=fovy;this.aspect=aspect;this.near=near;this.far=far;
        projection.setIdentity();
        float h=(float)Math.tan(Math.toRadians(fovy/2))*near;
        projection.m[0]=near/(h*aspect); projection.m[5]=near/h;
        projection.m[10]=-2/(far-near); projection.m[14]=-(far+near)/(far-near);
    }
    public void setPerspective(float fovy,float aspect,float near,float far){
        mode=PERSPECTIVE;this.fovy=fovy;this.aspect=aspect;this.near=near;this.far=far;
        projection.setIdentity();
        float f=(float)(1/Math.tan(Math.toRadians(fovy/2)));
        projection.m[0]=f/aspect; projection.m[5]=f;
        projection.m[10]=(far+near)/(near-far); projection.m[11]=-1;
        projection.m[14]=2*far*near/(near-far); projection.m[15]=0;
    }
    public int getProjection(Transform t){
        if(t!=null)t.set(projection);
        return mode;
    }
    public void getProjection(float[] params){
        params[0]=fovy;params[1]=aspect;params[2]=near;params[3]=far;
    }
}

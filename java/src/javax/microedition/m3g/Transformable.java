package javax.microedition.m3g;
public abstract class Transformable extends Object3D {
    private final Transform transform=new Transform();
    private float tx,ty,tz, sx=1,sy=1,sz=1, angle, ax,ay=1,az;
    public void setTransform(Transform t){ if(t==null)transform.setIdentity(); else transform.set(t); }
    public void getTransform(Transform t){t.set(transform);}
    public void setTranslation(float x,float y,float z){tx=x;ty=y;tz=z;}
    public void getTranslation(float[] v){v[0]=tx;v[1]=ty;v[2]=tz;}
    public void translate(float x,float y,float z){tx+=x;ty+=y;tz+=z;}
    public void setScale(float x,float y,float z){sx=x;sy=y;sz=z;}
    public void getScale(float[] v){v[0]=sx;v[1]=sy;v[2]=sz;}
    public void scale(float x,float y,float z){sx*=x;sy*=y;sz*=z;}
    public void setOrientation(float angle,float ax,float ay,float az){
        this.angle=angle;this.ax=ax;this.ay=ay;this.az=az;}
    public void getOrientation(float[] v){v[0]=angle;v[1]=ax;v[2]=ay;v[3]=az;}
    public void preRotate(float angle,float ax,float ay,float az){this.angle+=angle;}
    public void postRotate(float angle,float ax,float ay,float az){this.angle+=angle;}
    /** Composite local transform: T * R * S * transform. */
    Transform composite(){
        Transform t=new Transform();
        t.postTranslate(tx,ty,tz);
        if(angle!=0)t.postRotate(angle,ax,ay,az);
        t.postScale(sx,sy,sz);
        t.postMultiply(transform);
        return t;
    }
}

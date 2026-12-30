package javax.microedition.m3g;
/** 4x4 float matrix, column-major like M3G. Real math. */
public class Transform {
    final float[] m=new float[16];
    public Transform(){setIdentity();}
    public Transform(Transform t){System.arraycopy(t.m,0,m,0,16);}
    public void setIdentity(){java.util.Arrays.fill(m,0);m[0]=m[5]=m[10]=m[15]=1;}
    public void set(float[] matrix){System.arraycopy(matrix,0,m,0,16);}
    public void get(float[] matrix){System.arraycopy(m,0,matrix,0,16);}
    public void set(Transform t){System.arraycopy(t.m,0,m,0,16);}
    public void postMultiply(Transform t){
        float[] r=new float[16];
        for(int c=0;c<4;c++)for(int row=0;row<4;row++){
            float s=0; for(int k=0;k<4;k++)s+=m[k*4+row]*t.m[c*4+k];
            r[c*4+row]=s;
        }
        System.arraycopy(r,0,m,0,16);
    }
    public void postTranslate(float x,float y,float z){
        Transform t=new Transform(); t.m[12]=x;t.m[13]=y;t.m[14]=z; postMultiply(t);
    }
    public void postScale(float x,float y,float z){
        Transform t=new Transform(); t.m[0]=x;t.m[5]=y;t.m[10]=z; postMultiply(t);
    }
    public void postRotate(float angle,float ax,float ay,float az){
        double a=Math.toRadians(angle), c=Math.cos(a), s=Math.sin(a), ic=1-c;
        double len=Math.sqrt(ax*ax+ay*ay+az*az); if(len==0)return;
        ax/=len;ay/=len;az/=len;
        Transform t=new Transform();
        t.m[0]=(float)(c+ax*ax*ic);      t.m[1]=(float)(ay*ax*ic+az*s);  t.m[2]=(float)(az*ax*ic-ay*s);
        t.m[4]=(float)(ax*ay*ic-az*s);   t.m[5]=(float)(c+ay*ay*ic);    t.m[6]=(float)(az*ay*ic+ax*s);
        t.m[8]=(float)(ax*az*ic+ay*s);   t.m[9]=(float)(ay*az*ic-ax*s); t.m[10]=(float)(c+az*az*ic);
        postMultiply(t);
    }
    public void transform(float[] vectors){
        for(int i=0;i+3<vectors.length;i+=4){
            float x=vectors[i],y=vectors[i+1],z=vectors[i+2],w=vectors[i+3];
            vectors[i]  =m[0]*x+m[4]*y+m[8]*z+m[12]*w;
            vectors[i+1]=m[1]*x+m[5]*y+m[9]*z+m[13]*w;
            vectors[i+2]=m[2]*x+m[6]*y+m[10]*z+m[14]*w;
            vectors[i+3]=m[3]*x+m[7]*y+m[11]*z+m[15]*w;
        }
    }
    public void invert(){
        // general 4x4 inverse via Gauss-Jordan
        double[][] a=new double[4][8];
        for(int r=0;r<4;r++){for(int c=0;c<4;c++)a[r][c]=m[c*4+r];a[r][4+r]=1;}
        for(int c=0;c<4;c++){
            int piv=c; for(int r=c+1;r<4;r++)if(Math.abs(a[r][c])>Math.abs(a[piv][c]))piv=r;
            double[] tmp=a[c];a[c]=a[piv];a[piv]=tmp;
            double d=a[c][c]; if(d==0)return;
            for(int j=0;j<8;j++)a[c][j]/=d;
            for(int r=0;r<4;r++)if(r!=c){double f=a[r][c];for(int j=0;j<8;j++)a[r][j]-=f*a[c][j];}
        }
        for(int r=0;r<4;r++)for(int c=0;c<4;c++)m[c*4+r]=(float)a[r][4+c];
    }
    public void transpose(){
        float[] r=new float[16];
        for(int i=0;i<4;i++)for(int j=0;j<4;j++)r[j*4+i]=m[i*4+j];
        System.arraycopy(r,0,m,0,16);
    }
}

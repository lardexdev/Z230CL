package javax.microedition.m3g;
public class Background extends Object3D {
    private int color=0x000000; private boolean colorClear=true,depthClear=true;
    private Image2D image; private int cropX,cropY,cropW,cropH;
    public Background(){}
    public void setColor(int argb){color=argb;} public int getColor(){return color;}
    public void setColorClearEnable(boolean e){colorClear=e;}
    public boolean isColorClearEnabled(){return colorClear;}
    public void setDepthClearEnable(boolean e){depthClear=e;}
    public boolean isDepthClearEnabled(){return depthClear;}
    public void setImage(Image2D img){image=img;}
    public Image2D getImage(){return image;}
    public void setCrop(int x,int y,int w,int h){cropX=x;cropY=y;cropW=w;cropH=h;}
    public int getCropX(){return cropX;} public int getCropY(){return cropY;}
    public int getCropWidth(){return cropW;} public int getCropHeight(){return cropH;}
    @Override public int getReferences(Object3D[] r){java.util.List<Object3D> l=new java.util.ArrayList<>();collectReferences(l);return fillReferences(l,r);}
    @Override void collectReferences(java.util.List<Object3D> l){super.collectReferences(l);if(image!=null)l.add(image);}
}

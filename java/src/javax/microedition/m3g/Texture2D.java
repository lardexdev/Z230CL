package javax.microedition.m3g;
public class Texture2D extends Transformable {
    public static final int FUNC_ADD=224,FUNC_BLEND=225,FUNC_DECAL=226,FUNC_MODULATE=227,FUNC_REPLACE=228;
    public static final int FILTER_BASE_LEVEL=208,FILTER_LINEAR=209,FILTER_NEAREST=210;
    public static final int WRAP_CLAMP=240,WRAP_REPEAT=241;
    private Image2D image; private int blending=FUNC_MODULATE;
    private int levelFilter=FILTER_BASE_LEVEL,imageFilter=FILTER_NEAREST;
    private int wrapS=WRAP_REPEAT,wrapT=WRAP_REPEAT,blendColor;
    public Texture2D(Image2D image){this.image=image;}
    public void setImage(Image2D img){image=img;}
    public Image2D getImage(){return image;}
    public void setBlending(int m){blending=m;} public int getBlending(){return blending;}
    public void setFiltering(int level,int image){levelFilter=level;imageFilter=image;}
    public int getLevelFilter(){return levelFilter;} public int getImageFilter(){return imageFilter;}
    public void setWrapping(int s,int t){wrapS=s;wrapT=t;}
    public int getWrappingS(){return wrapS;} public int getWrappingT(){return wrapT;}
    public void setBlendColor(int rgb){blendColor=rgb;} public int getBlendColor(){return blendColor;}
    @Override public int getReferences(Object3D[] r){java.util.List<Object3D> l=new java.util.ArrayList<>();collectReferences(l);return fillReferences(l,r);}
    @Override void collectReferences(java.util.List<Object3D> l){super.collectReferences(l);if(image!=null)l.add(image);}
}

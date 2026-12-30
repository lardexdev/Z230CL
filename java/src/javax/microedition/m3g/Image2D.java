package javax.microedition.m3g;
public class Image2D extends Object3D {
    public static final int ALPHA=96,LUMINANCE=97,LUMINANCE_ALPHA=98,RGB=99,RGBA=100;
    private final int format,width,height; private final byte[] pixels;
    private boolean mutable;
    public Image2D(int format,int width,int height,byte[] pixels){
        this.format=format;this.width=width;this.height=height;
        this.pixels=pixels==null?new byte[width*height*bytesPerPixel(format)]:pixels.clone();
    }
    public Image2D(int format,Object image){ // javax.microedition.lcdui.Image
        this.format=format;
        javax.microedition.lcdui.Image img=(javax.microedition.lcdui.Image)image;
        width=img.getWidth();height=img.getHeight();
        pixels=new byte[width*height*4];
        int[] rgb=new int[width*height];
        img.getRGB(rgb,0,width,0,0,width,height);
        for(int i=0;i<rgb.length;i++){
            pixels[i*4]=(byte)(rgb[i]>>16);pixels[i*4+1]=(byte)(rgb[i]>>8);
            pixels[i*4+2]=(byte)rgb[i];pixels[i*4+3]=(byte)(rgb[i]>>24);
        }
    }
    static int bytesPerPixel(int f){return switch(f){case ALPHA,LUMINANCE->1;case LUMINANCE_ALPHA->2;case RGB->3;default->4;};}
    public int getFormat(){return format;}
    public int getWidth(){return width;} public int getHeight(){return height;}
    public boolean isMutable(){return mutable;}
    void setMutable(boolean m){mutable=m;}
    public void set(int x,int y,int w,int h,byte[] pixels){
        int bpp=bytesPerPixel(format);
        for(int yy=0;yy<h;yy++)
            System.arraycopy(pixels,yy*w*bpp,this.pixels,((y+yy)*width+x)*bpp,w*bpp);
    }
    /** ARGB pixel at (x,y); extra beyond JSR 184, for tests/tools. */
    public int getPixel(int x,int y){
        return sample((x+0.5f)/width,1-(y+0.5f)/height);
    }
    int sample(float u,float v){
        int x=Math.max(0,Math.min(width-1,(int)(u*width)));
        int y=Math.max(0,Math.min(height-1,(int)((1-v)*height)));
        int bpp=bytesPerPixel(format),o=(y*width+x)*bpp;
        return switch(format){
            case ALPHA->(pixels[o]&255)<<24;
            case LUMINANCE->{int l=pixels[o]&255;yield 0xFF000000|(l<<16)|(l<<8)|l;}
            case LUMINANCE_ALPHA->{int l=pixels[o]&255;yield ((pixels[o+1]&255)<<24)|(l<<16)|(l<<8)|l;}
            case RGB->0xFF000000|((pixels[o]&255)<<16)|((pixels[o+1]&255)<<8)|(pixels[o+2]&255);
            default->((pixels[o+3]&255)<<24)|((pixels[o]&255)<<16)|((pixels[o+1]&255)<<8)|(pixels[o+2]&255);
        };
    }
}

package javax.microedition.lcdui;

import java.io.*;

/** LCDUI Image backed by ARGB pixels. PNG/JPEG decode via ImageIO when present (host JVM);
 *  on Android the shell must supply a BitmapFactory-backed decoder (see README). */
public class Image {
    final int w, h;
    final int[] px; // ARGB
    private final boolean mutable;

    Image(int w, int h, boolean mutable) {
        this.w=w; this.h=h; this.mutable=mutable; this.px=new int[w*h];
        java.util.Arrays.fill(px, 0xFFFFFFFF);
    }
    Image(int[] px, int w, int h) { this.px=px; this.w=w; this.h=h; this.mutable=false; }

    public static Image createImage(int w, int h) {
        if (w<=0||h<=0) throw new IllegalArgumentException("size");
        return new Image(w,h,true);
    }
    public static Image createImage(Image src) {
        Image i=new Image(src.w,src.h,false);
        System.arraycopy(src.px,0,i.px,0,src.px.length); return i;
    }
    public static Image createImage(Image src,int x,int y,int w,int h,int transform) {
        Image i=new Image(w,h,false);
        for(int yy=0;yy<h;yy++)for(int xx=0;xx<w;xx++){
            int sx=x+xx, sy=y+yy;
            switch(transform){
                case 2: sx=x+(w-1-xx); break;
                case 1: sy=y+(h-1-yy); break;
                case 3: sx=x+(w-1-xx); sy=y+(h-1-yy); break;
                default: break; // ROT90 family handled by Sprite; identity here
            }
            if(sx>=0&&sy>=0&&sx<src.w&&sy<src.h) i.px[yy*w+xx]=src.px[sy*src.w+sx];
        }
        return i;
    }
    public static Image createRGBImage(int[] rgb,int w,int h,boolean processAlpha) {
        int[] px=new int[w*h];
        for(int i=0;i<px.length;i++) px[i]=processAlpha?rgb[i]:(rgb[i]|0xFF000000);
        return new Image(px,w,h);
    }
    public static Image createImage(byte[] data,int off,int len) throws IOException {
        try {
            Class<?> iio=Class.forName("javax.imageio.ImageIO");
            Object img=iio.getMethod("read",InputStream.class)
                    .invoke(null,new ByteArrayInputStream(data,off,len));
            if(img==null) throw new IOException("undecodable image");
            int w=(Integer)img.getClass().getMethod("getWidth").invoke(img);
            int h=(Integer)img.getClass().getMethod("getHeight").invoke(img);
            int[] px=new int[w*h];
            img.getClass().getMethod("getRGB",int.class,int.class,int.class,int.class,int[].class,int.class,int.class)
               .invoke(img,0,0,w,h,px,0,w);
            return new Image(px,w,h);
        } catch (ClassNotFoundException e) {
            throw new IOException("no image decoder on this host (Android shell supplies one)");
        } catch (ReflectiveOperationException e) { throw new IOException(e); }
    }
    public static Image createImage(String name) throws IOException {
        InputStream in=Image.class.getResourceAsStream(name);
        if(in==null) throw new IOException("resource not found: "+name);
        try(in){ byte[] b=in.readAllBytes(); return createImage(b,0,b.length); }
    }
    public int getWidth(){return w;} public int getHeight(){return h;}
    public boolean isMutable(){return mutable;}
    public Graphics getGraphics(){
        if(!mutable) throw new IllegalStateException("immutable image");
        return new Graphics(px,w,h);
    }
    public void getRGB(int[] rgb,int off,int scan,int x,int y,int w,int h){
        for(int yy=0;yy<h;yy++) System.arraycopy(px,(y+yy)*this.w+x,rgb,off+yy*scan,w);
    }
}

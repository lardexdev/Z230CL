package javax.microedition.lcdui.game;
import javax.microedition.lcdui.*;
public class Sprite extends Layer {
    public static final int TRANS_NONE=0,TRANS_MIRROR_ROT180=1,TRANS_MIRROR=2,TRANS_ROT180=3,
        TRANS_MIRROR_ROT270=4,TRANS_ROT90=5,TRANS_ROT270=6,TRANS_MIRROR_ROT90=7;
    private Image image; private int frameW,frameH,frame,transform;
    private int[] sequence; private int refX,refY;
    private int collisionX,collisionY,collisionW,collisionH;
    public Sprite(Image img){super(img.getWidth(),img.getHeight());image=img;frameW=w;frameH=h;
        collisionW=w;collisionH=h;}
    public Sprite(Image img,int fw,int fh){super(fw,fh);image=img;frameW=fw;frameH=fh;
        collisionW=fw;collisionH=fh;}
    public Sprite(Sprite s){super(s.frameW,s.frameH);image=s.image;frameW=s.frameW;frameH=s.frameH;
        frame=s.frame;transform=s.transform;x=s.x;y=s.y;collisionW=frameW;collisionH=frameH;}
    public int getRawFrameCount(){return (image.getWidth()/frameW)*(image.getHeight()/frameH);}
    public int getFrameSequenceLength(){return sequence==null?getRawFrameCount():sequence.length;}
    public void setFrameSequence(int[] seq){sequence=seq==null?null:seq.clone();frame=0;}
    public void setFrame(int f){frame=f;}
    public int getFrame(){return frame;}
    public void nextFrame(){frame=(frame+1)%getFrameSequenceLength();}
    public void prevFrame(){frame=(frame-1+getFrameSequenceLength())%getFrameSequenceLength();}
    public void setTransform(int t){transform=t;}
    public void setRefPixelPosition(int x,int y){this.x=x-refX;this.y=y-refY;}
    public void setReferencePixel(int x,int y){refX=x;refY=y;}
    public int getRefPixelX(){return x+refX;} public int getRefPixelY(){return y+refY;}
    public void defineCollisionRectangle(int x,int y,int w,int h){
        collisionX=x;collisionY=y;collisionW=w;collisionH=h;}
    public boolean collidesWith(Sprite s,boolean pixelLevel){
        return x+collisionX < s.x+s.collisionX+s.collisionW
            && x+collisionX+collisionW > s.x+s.collisionX
            && y+collisionY < s.y+s.collisionY+s.collisionH
            && y+collisionY+collisionH > s.y+s.collisionY;
    }
    public boolean collidesWith(TiledLayer t,boolean pixelLevel){
        return x+collisionX < t.getX()+t.getWidth() && x+collisionX+collisionW > t.getX()
            && y+collisionY < t.getY()+t.getHeight() && y+collisionY+collisionH > t.getY();
    }
    public boolean collidesWith(Image img,int ix,int iy,boolean pixelLevel){
        return x+collisionX < ix+img.getWidth() && x+collisionX+collisionW > ix
            && y+collisionY < iy+img.getHeight() && y+collisionY+collisionH > iy;
    }
    public void setImage(Image img,int fw,int fh){image=img;frameW=fw;frameH=fh;frame=0;}
    @Override public void paint(Graphics g){
        if(!isVisible())return;
        int raw=sequence==null?frame:sequence[frame];
        int cols=image.getWidth()/frameW;
        int sx=(raw%cols)*frameW, sy=(raw/cols)*frameH;
        g.drawRegion(image,sx,sy,frameW,frameH,transform,x,y,Graphics.LEFT|Graphics.TOP);
    }
}

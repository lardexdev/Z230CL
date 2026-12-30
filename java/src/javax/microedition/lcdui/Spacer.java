package javax.microedition.lcdui;
public class Spacer extends Item {
    private final int w,h;
    public Spacer(int w,int h){super(null);this.w=w;this.h=h;}
    public void setMinimumSize(int w,int h){}
    @Override int render(Graphics g,int y){return h;}
}

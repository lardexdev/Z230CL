package javax.microedition.lcdui.game;
import javax.microedition.lcdui.Graphics;
public abstract class Layer {
    protected int x,y; protected final int w,h; private boolean visible=true;
    protected Layer(int w,int h){this.w=w;this.h=h;}
    public void setPosition(int x,int y){this.x=x;this.y=y;}
    public void move(int dx,int dy){x+=dx;y+=dy;}
    public int getX(){return x;} public int getY(){return y;}
    public int getWidth(){return w;} public int getHeight(){return h;}
    public void setVisible(boolean v){visible=v;}
    public boolean isVisible(){return visible;}
    public abstract void paint(Graphics g);
}

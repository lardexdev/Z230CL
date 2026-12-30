package javax.microedition.lcdui.game;
import javax.microedition.lcdui.Graphics;
import java.util.*;
public class LayerManager {
    private final List<Layer> layers=new ArrayList<>(); // index 0 = front
    private int viewX,viewY,viewW=176,viewH=220;
    public void append(Layer l){layers.add(l);}
    public void insert(Layer l,int i){layers.add(i,l);}
    public void remove(Layer l){layers.remove(l);}
    public Layer getLayerAt(int i){return layers.get(i);}
    public int getSize(){return layers.size();}
    public void setViewWindow(int x,int y,int w,int h){viewX=x;viewY=y;viewW=w;viewH=h;}
    public void paint(Graphics g,int x,int y){
        Graphics sub=new Graphics(g.px,g.W,g.H);
        sub.translate(x-viewX,y-viewY); sub.setClip(viewX,viewY,viewW,viewH);
        for(int i=layers.size()-1;i>=0;i--)layers.get(i).paint(sub);
    }
}

package javax.microedition.lcdui;
public abstract class CustomItem extends Item {
    protected CustomItem(String label){super(label);}
    protected abstract int getMinContentWidth();
    protected abstract int getMinContentHeight();
    protected abstract int getPrefContentWidth(int h);
    protected abstract int getPrefContentHeight(int w);
    protected abstract void paint(Graphics g,int w,int h);
    protected void keyPressed(int k){} protected void keyReleased(int k){}
    protected void keyRepeated(int k){}
    protected void pointerPressed(int x,int y){}
    protected void pointerReleased(int x,int y){}
    protected void pointerDragged(int x,int y){}
    protected void showNotify(){} protected void hideNotify(){}
    protected boolean traverse(int dir,int vw,int vh,int[] vis){return false;}
    protected void traverseOut(){}
    public final void repaint(){}
    public final void repaint(int x,int y,int w,int h){}
    public final void invalidate(){}
    public final void notifyStateChanged(){}
    @Override int render(Graphics g,int y){
        int h=getPrefContentHeight(176);
        Graphics sub=new Graphics(g.px,g.W,g.H); sub.translate(0,y);
        paint(sub,176,h); return h+2;
    }
}

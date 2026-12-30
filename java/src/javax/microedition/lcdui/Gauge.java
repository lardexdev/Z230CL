package javax.microedition.lcdui;
public class Gauge extends Item {
    public static final int CONTINUOUS_IDLE=0,INCREMENTAL_IDLE=1,CONTINUOUS_RUNNING=2,INCREMENTAL_UPDATING=3;
    public static final int INDEFINITE=-1;
    private int value; private final int max; private final boolean interactive;
    public Gauge(String label,boolean interactive,int max,int initial){
        super(label);this.interactive=interactive;this.max=max;this.value=initial;
    }
    public int getValue(){return value;}
    public void setValue(int v){value=Math.max(0,Math.min(max,v));}
    public int getMaxValue(){return max;}
    public void setMaxValue(int m){}
    public boolean isInteractive(){return interactive;}
    @Override int render(Graphics g,int y){
        g.setColor(0x000000);
        if(label!=null){g.drawString(label,2,y,Graphics.LEFT|Graphics.TOP);y+=11;}
        g.drawRect(2,y,172,10);
        if(max>0){g.setColor(0x204060);g.fillRect(3,y+1,170*value/max,8);}
        return (label!=null?11:0)+13;
    }
}

package javax.microedition.lcdui;

import dev.lardex.z230cl.java.HostBridge;
import javax.microedition.midlet.MIDlet;

/** MIDP Display bound to the Z230 176x220 LCD via HostBridge. One per MIDlet run. */
public class Display {
    public static final int LIST_ELEMENT=1, CHOICE_GROUP_ELEMENT=2, ALERT=3;
    public static final int COLOR_BACKGROUND=0, COLOR_FOREGROUND=1, COLOR_HIGHLIGHTED_BACKGROUND=2,
            COLOR_HIGHLIGHTED_FOREGROUND=3, COLOR_BORDER=4, COLOR_HIGHLIGHTED_BORDER=5;

    private static Display current;
    private final HostBridge host;
    private Displayable shown;
    private final int[] frame=new int[176*220];

    public Display(HostBridge host){ this.host=host; current=this; }
    public static Display getDisplay(MIDlet m){
        if(current==null) throw new IllegalStateException("no MIDlet runtime running");
        return current;
    }
    static Display currentDisplay(){return current;}
    public HostBridge host(){return host;}
    public int[] framebuffer(){return frame;}

    public void setCurrent(Displayable d){
        if(shown!=null) shown.display=null;
        shown=d;
        if(d!=null){ d.display=this; if(d instanceof Canvas c) c.showNotify(); }
        refresh();
    }
    public void setCurrent(Alert alert, Displayable next){
        alert.next=next; setCurrent(alert);
    }
    public Displayable getCurrent(){return shown;}

    /** Paint current screen + title/ticker/softkey bar, present to host LCD. */
    public synchronized void refresh(){
        Graphics g=new Graphics(frame,176,220);
        g.setColor(0xFFFFFF); g.fillRect(0,0,176,220);
        if(shown!=null){
            int top=0;
            if(shown.title!=null){ g.setColor(0x204060); g.fillRect(0,0,176,14);
                g.setColor(0xFFFFFF); g.drawString(shown.title,2,3,Graphics.LEFT|Graphics.TOP); top=14; }
            if(shown.ticker!=null){ g.setColor(0x000000);
                g.drawString(shown.ticker.getString(),2,top+2,Graphics.LEFT|Graphics.TOP); top+=12; }
            Graphics body=new Graphics(frame,176,220);
            body.translate(0,top); body.setClip(0,0,176,220-top-16);
            shown.render(body);
            // softkey bar
            g.setColor(0x204060); g.fillRect(0,204,176,16); g.setColor(0xFFFFFF);
            Command left=null,right=null;
            for(Command c:shown.commands){
                if(c.getCommandType()==Command.BACK||c.getCommandType()==Command.EXIT
                        ||c.getCommandType()==Command.CANCEL) right=c;
                else if(left==null) left=c;
            }
            if(left!=null)g.drawString(left.getLabel(),2,208,Graphics.LEFT|Graphics.TOP);
            if(right!=null)g.drawString(right.getLabel(),174,208,Graphics.RIGHT|Graphics.TOP);
        }
        host.presentFrame(frame.clone());
    }
    public boolean flashBacklight(int millis){host.flashBacklight(millis);return true;}
    public boolean vibrate(int millis){host.vibrate(millis);return true;}
    public int numColors(){return 262144;}
    public boolean isColor(){return true;}
    public int numAlphaLevels(){return 256;}
    public int getColor(int colorSpecifier){
        return switch(colorSpecifier){
            case COLOR_BACKGROUND->0xFFFFFF; case COLOR_FOREGROUND->0x000000;
            case COLOR_HIGHLIGHTED_BACKGROUND->0x204060; case COLOR_HIGHLIGHTED_FOREGROUND->0xFFFFFF;
            default->0x808080; };
    }
    public boolean getObjectValue(int key){return false;}
    public int getObjectValueInt(int key){return 0;}
    public void callSerially(Runnable r){ r.run(); }
}

package javax.microedition.lcdui;
import java.util.*;
public abstract class Displayable {
    String title; Ticker ticker;
    final java.util.List<Command> commands=new ArrayList<>();
    CommandListener listener;
    Display display;
    public Display getDisplay(){return display;}
    public boolean isShown(){ return display!=null && display.getCurrent()==this; }
    public void setTitle(String t){title=t; if(display!=null)display.refresh();}
    public String getTitle(){return title;}
    public void setTicker(Ticker t){ticker=t;}
    public Ticker getTicker(){return ticker;}
    public void addCommand(Command c){ if(!commands.contains(c))commands.add(c); }
    public void removeCommand(Command c){commands.remove(c);}
    public void setCommandListener(CommandListener l){listener=l;}
    public int getWidth(){return 176;}
    public int getHeight(){return 220;}
    /** Render this screen (without softkey bar; Display adds it). */
    abstract void render(Graphics g);
    void fireCommand(Command c){ if(listener!=null)listener.commandAction(c,this); }
    public java.util.List<Command> commands(){ return Collections.unmodifiableList(commands); }
}

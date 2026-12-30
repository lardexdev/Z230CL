package javax.microedition.lcdui;
import java.util.*;
public class List extends Screen implements Choice {
    public static final Command SELECT_COMMAND=new Command("Select",Command.SCREEN,0);
    private final java.util.List<String> items=new ArrayList<>();
    private final java.util.List<Image> images=new ArrayList<>();
    private final java.util.List<Boolean> selected=new ArrayList<>();
    private final int type; private int cursor;
    public List(String title,int type){this.title=title;this.type=type;}
    public List(String title,int type,String[] els,Image[] imgs){
        this(title,type);
        for(int i=0;i<els.length;i++)append(els[i],imgs==null?null:imgs[i]);
    }
    public int append(String s,Image img){items.add(s);images.add(img);selected.add(false);return items.size()-1;}
    public void insert(int i,String s,Image img){items.add(i,s);images.add(i,img);selected.add(i,false);}
    public void delete(int i){items.remove(i);images.remove(i);selected.remove(i);}
    public void deleteAll(){items.clear();images.clear();selected.clear();cursor=0;}
    public void set(int i,String s,Image img){items.set(i,s);images.set(i,img);}
    public String getString(int i){return items.get(i);}
    public Image getImage(int i){return images.get(i);}
    public int size(){return items.size();}
    public int getSelectedIndex(){
        if(type==MULTIPLE)return -1;
        for(int i=0;i<selected.size();i++)if(selected.get(i))return i;
        return items.isEmpty()?-1:cursor;
    }
    public int getSelectedFlags(boolean[] out){
        int n=0; for(int i=0;i<Math.min(out.length,selected.size());i++){out[i]=selected.get(i);if(out[i])n++;}
        return n;
    }
    public void setSelectedIndex(int i,boolean sel){
        if(type!=MULTIPLE&&sel)Collections.fill(selected,false);
        selected.set(i,sel); cursor=i; if(display!=null)display.refresh();
    }
    public void setSelectedFlags(boolean[] sel){
        for(int i=0;i<Math.min(sel.length,selected.size());i++)selected.set(i,sel[i]);
    }
    public void setFitPolicy(int p){} public int getFitPolicy(){return TEXT_WRAP_DEFAULT;}
    public void setFont(int i,Font f){} public Font getFont(int i){return Font.getDefaultFont();}
    /** D-pad navigation from runtime. */
    public void moveCursor(int delta){
        if(items.isEmpty())return;
        cursor=Math.max(0,Math.min(items.size()-1,cursor+delta));
        if(type==IMPLICIT)setSelectedIndex(cursor,true);
        if(display!=null)display.refresh();
    }
    public void activate(){ // FIRE / OK
        if(type==MULTIPLE)setSelectedIndex(cursor,!selected.get(cursor));
        else setSelectedIndex(cursor,true);
        fireCommand(SELECT_COMMAND);
    }
    @Override void render(Graphics g){
        int y=2;
        for(int i=0;i<items.size()&&y<190;i++,y+=16){
            if(i==cursor){g.setColor(0x204060);g.fillRect(0,y-1,176,15);g.setColor(0xFFFFFF);}
            else g.setColor(0x000000);
            String mark=type==MULTIPLE?(selected.get(i)?"[x] ":"[ ] "):(selected.get(i)?"* ":"  ");
            g.drawString(mark+items.get(i),2,y+2,Graphics.LEFT|Graphics.TOP);
        }
    }
}

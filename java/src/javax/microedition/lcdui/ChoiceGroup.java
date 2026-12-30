package javax.microedition.lcdui;
import java.util.*;
public class ChoiceGroup extends Item implements Choice {
    private final java.util.List<String> items=new ArrayList<>();
    private final java.util.List<Boolean> selected=new ArrayList<>();
    private final int type;
    public ChoiceGroup(String label,int type){super(label);this.type=type;}
    public ChoiceGroup(String label,int type,String[] els,Image[] imgs){
        this(label,type); for(String e:els)append(e,null);
    }
    public int append(String s,Image i){items.add(s);selected.add(false);return items.size()-1;}
    public void insert(int i,String s,Image img){items.add(i,s);selected.add(i,false);}
    public void delete(int i){items.remove(i);selected.remove(i);}
    public void deleteAll(){items.clear();selected.clear();}
    public void set(int i,String s,Image img){items.set(i,s);}
    public String getString(int i){return items.get(i);}
    public Image getImage(int i){return null;}
    public int size(){return items.size();}
    public int getSelectedIndex(){for(int i=0;i<selected.size();i++)if(selected.get(i))return i;return -1;}
    public int getSelectedFlags(boolean[] o){int n=0;for(int i=0;i<Math.min(o.length,selected.size());i++){o[i]=selected.get(i);if(o[i])n++;}return n;}
    public void setSelectedIndex(int i,boolean sel){
        if(type!=MULTIPLE&&sel)Collections.fill(selected,false); selected.set(i,sel);
    }
    public void setSelectedFlags(boolean[] s){for(int i=0;i<Math.min(s.length,selected.size());i++)selected.set(i,s[i]);}
    public void setFitPolicy(int p){} public int getFitPolicy(){return TEXT_WRAP_DEFAULT;}
    public void setFont(int i,Font f){} public Font getFont(int i){return Font.getDefaultFont();}
    @Override int render(Graphics g,int y){
        g.setColor(0x000000);
        if(label!=null){g.drawString(label,2,y,Graphics.LEFT|Graphics.TOP);y+=11;}
        for(int i=0;i<items.size();i++,y+=12)
            g.drawString((selected.get(i)?"[x] ":"[ ] ")+items.get(i),6,y,Graphics.LEFT|Graphics.TOP);
        return y;
    }
}

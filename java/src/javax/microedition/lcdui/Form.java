package javax.microedition.lcdui;
import java.util.*;
public class Form extends Screen {
    private final java.util.List<Item> items=new ArrayList<>();
    private ItemStateListener stateListener;
    public Form(String title){this.title=title;}
    public Form(String title,Item[] its){this(title);for(Item i:its)append(i);}
    public int append(Item i){items.add(i);return items.size()-1;}
    public int append(String s){return append(new StringItem(null,s));}
    public int append(Image img){return append(new ImageItem(null,img,Item.LAYOUT_DEFAULT,null));}
    public void insert(int i,Item item){items.add(i,item);}
    public void delete(int i){items.remove(i);}
    public void deleteAll(){items.clear();}
    public void set(int i,Item item){items.set(i,item);}
    public Item get(int i){return items.get(i);}
    public int size(){return items.size();}
    public void setItemStateListener(ItemStateListener l){stateListener=l;}
    public int getWidth(){return 176;} public int getHeight(){return 190;}
    @Override void render(Graphics g){
        int y=2;
        for(Item i:items){ y+=i.render(g,y); if(y>200)break; }
    }
}

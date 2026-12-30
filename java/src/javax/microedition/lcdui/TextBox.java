package javax.microedition.lcdui;
public class TextBox extends Screen {
    private final TextField field;
    public TextBox(String title,String text,int maxSize,int constraints){
        this.title=title; field=new TextField(null,text,maxSize,constraints);
    }
    public String getString(){return field.getString();}
    public void setString(String t){field.setString(t);}
    public int getMaxSize(){return field.getMaxSize();}
    public int setMaxSize(int m){return field.setMaxSize(m);}
    public int getConstraints(){return field.getConstraints();}
    public void setConstraints(int c){field.setConstraints(c);}
    public int size(){return field.size();}
    public int getCaretPosition(){return field.getCaretPosition();}
    public void insert(String s,int pos){field.insert(s,pos);}
    public void delete(int o,int l){field.delete(o,l);}
    public void setInitialInputMode(String m){}
    public void typeChar(char c){field.typeChar(c); if(display!=null)display.refresh();}
    @Override void render(Graphics g){ field.render(g,2); }
}

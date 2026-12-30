package javax.microedition.lcdui;
public class TextField extends Item {
    public static final int ANY=0,EMAILADDR=1,NUMERIC=2,PHONENUMBER=3,URL=4,DECIMAL=5;
    public static final int PASSWORD=0x10000,UNEDITABLE=0x20000,SENSITIVE=0x40000,
        NON_PREDICTIVE=0x80000,INITIAL_CAPS_WORD=0x100000,INITIAL_CAPS_SENTENCE=0x200000;
    public static final int CONSTRAINT_MASK=0xFFFF;
    private String text; private final int maxSize, constraints; private int caret;
    public TextField(String label,String text,int maxSize,int constraints){
        super(label); this.maxSize=maxSize; this.constraints=constraints;
        this.text=text==null?"":text; caret=this.text.length();
    }
    public String getString(){return text;}
    public void setString(String t){text=t==null?"":t;caret=text.length();}
    public int getMaxSize(){return maxSize;}
    public int setMaxSize(int m){return maxSize;}
    public int getConstraints(){return constraints;}
    public void setConstraints(int c){}
    public int size(){return text.length();}
    public int getCaretPosition(){return caret;}
    public void insert(String src,int pos){
        if(text.length()+src.length()>maxSize)src=src.substring(0,maxSize-text.length());
        text=text.substring(0,pos)+src+text.substring(pos); caret=pos+src.length();
    }
    public void insert(char[] data,int o,int l,int pos){insert(new String(data,o,l),pos);}
    public void delete(int o,int l){text=text.substring(0,o)+text.substring(o+l);caret=o;}
    public void setChars(char[] data,int o,int l){setString(new String(data,o,l));}
    public int getChars(char[] data){text.getChars(0,text.length(),data,0);return text.length();}
    public void setInitialInputMode(String m){}
    /** Runtime text entry: append char / backspace from simulated keypad. */
    public void typeChar(char c){ if(c=='\b'){if(caret>0)delete(caret-1,1);} else insert(String.valueOf(c),caret); }
    @Override int render(Graphics g,int y){
        g.setColor(0x000000);
        if(label!=null)g.drawString(label,2,y,Graphics.LEFT|Graphics.TOP);
        int yy=y+(label!=null?11:0);
        g.drawRect(2,yy,172,14);
        String shown=(constraints&PASSWORD)!=0?"*".repeat(text.length()):text;
        g.drawString(shown+"|",4,yy+3,Graphics.LEFT|Graphics.TOP);
        return (label!=null?11:0)+17;
    }
}

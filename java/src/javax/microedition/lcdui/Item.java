package javax.microedition.lcdui;
public abstract class Item {
    public static final int LAYOUT_DEFAULT=0,LAYOUT_LEFT=1,LAYOUT_RIGHT=2,LAYOUT_CENTER=3,
        LAYOUT_TOP=0x10,LAYOUT_BOTTOM=0x20,LAYOUT_VCENTER=0x30,LAYOUT_NEWLINE_BEFORE=0x100,
        LAYOUT_NEWLINE_AFTER=0x200,LAYOUT_SHRINK=0x400,LAYOUT_EXPAND=0x800,LAYOUT_2=0x4000;
    public static final int PLAIN=0,HYPERLINK=1,BUTTON=2;
    protected String label; private int layout, appearance;
    private Command defaultCommand; private ItemCommandListener listener;
    protected Item(String label){this.label=label;}
    public String getLabel(){return label;}
    public void setLabel(String l){label=l;}
    public void setLayout(int l){layout=l;} public int getLayout(){return layout;}
    public void setPreferredSize(int w,int h){}
    public int getPreferredWidth(){return 176;} public int getPreferredHeight(){return 16;}
    public int getMinimumWidth(){return 20;} public int getMinimumHeight(){return 10;}
    public void addCommand(Command c){}
    public void removeCommand(Command c){}
    public void setDefaultCommand(Command c){defaultCommand=c;}
    public void setItemCommandListener(ItemCommandListener l){listener=l;}
    public void setAppearanceMode(int m){appearance=m;}
    abstract int render(Graphics g,int y); // returns height used
    void activate(){ if(listener!=null&&defaultCommand!=null)listener.commandAction(defaultCommand,this); }
}

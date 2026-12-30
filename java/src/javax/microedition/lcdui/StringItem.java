package javax.microedition.lcdui;
public class StringItem extends Item {
    private String text; private Font font=Font.getDefaultFont();
    public StringItem(String label,String text){super(label);this.text=text;}
    public StringItem(String label,String text,int appearance){super(label);this.text=text;setAppearanceMode(appearance);}
    public String getText(){return text;} public void setText(String t){text=t;}
    public void setFont(Font f){font=f;} public Font getFont(){return font;}
    @Override int render(Graphics g,int y){
        g.setColor(0x000000); g.setFont(font);
        String s=(label!=null?label+" ":"")+(text==null?"":text);
        g.drawString(s,2,y,Graphics.LEFT|Graphics.TOP);
        return font.getHeight()+2;
    }
}

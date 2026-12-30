package javax.microedition.lcdui;
public class Alert extends Screen {
    public static final int FOREVER=-2;
    private String text; private Image image; private AlertType type;
    private int timeout=2000; private Gauge indicator;
    public Displayable next;
    public Alert(String title){this.title=title;}
    public Alert(String title,String text,Image img,AlertType type){
        this.title=title;this.text=text;this.image=img;this.type=type;
    }
    public String getString(){return text;} public void setString(String t){text=t;}
    public Image getImage(){return image;} public void setImage(Image i){image=i;}
    public AlertType getType(){return type;} public void setType(AlertType t){type=t;}
    public int getTimeout(){return timeout;} public void setTimeout(int t){timeout=t;}
    public int getDefaultTimeout(){return 2000;}
    public void setIndicator(Gauge g){indicator=g;} public Gauge getIndicator(){return indicator;}
    @Override void render(Graphics g){
        g.setColor(0x000000);
        int y=4;
        if(image!=null){g.drawImage(image,88-image.getWidth()/2,y,Graphics.LEFT|Graphics.TOP);y+=image.getHeight()+4;}
        if(text!=null){
            // naive word wrap at 28 chars
            String[] words=text.split(" "); String line="";
            for(String w:words){
                if((line+" "+w).trim().length()>28){g.drawString(line.trim(),4,y,Graphics.LEFT|Graphics.TOP);y+=11;line=w;}
                else line+=" "+w;
            }
            if(!line.trim().isEmpty())g.drawString(line.trim(),4,y,Graphics.LEFT|Graphics.TOP);
        }
        if(indicator!=null)indicator.render(g,170);
    }
}

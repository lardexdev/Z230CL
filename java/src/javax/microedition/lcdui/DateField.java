package javax.microedition.lcdui;
import java.util.*;
public class DateField extends Item {
    public static final int DATE=1,TIME=2,DATE_TIME=3;
    private Date date; private final int mode;
    public DateField(String label,int mode){super(label);this.mode=mode;}
    public DateField(String label,int mode,TimeZone tz){this(label,mode);}
    public Date getDate(){return date;} public void setDate(Date d){date=d;}
    public int getInputMode(){return mode;}
    @Override int render(Graphics g,int y){
        g.setColor(0x000000);
        g.drawString((label!=null?label+" ":"")+(date==null?"--":date.toString()),2,y,Graphics.LEFT|Graphics.TOP);
        return 12;
    }
}

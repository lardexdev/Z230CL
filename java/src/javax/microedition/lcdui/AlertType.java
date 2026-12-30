package javax.microedition.lcdui;
public class AlertType {
    public static final AlertType ALARM=new AlertType(), CONFIRMATION=new AlertType(),
        ERROR=new AlertType(), INFO=new AlertType(), WARNING=new AlertType();
    private AlertType(){}
    public boolean playSound(Display d){ return d!=null&&d.flashBacklight(200); }
}

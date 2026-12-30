import javax.microedition.midlet.*;
import javax.microedition.lcdui.*;
import javax.microedition.rms.*;
import javax.microedition.media.*;
import javax.microedition.io.*;
import javax.wireless.messaging.*;

public class DemoMidlet extends MIDlet implements CommandListener {
    public static String log = "";
    Display display;
    DemoCanvas canvas;
    protected void startApp() {
        log += "start;";
        display = Display.getDisplay(this);
        canvas = new DemoCanvas();
        canvas.addCommand(new Command("Exit", Command.EXIT, 1));
        canvas.setCommandListener(this);
        display.setCurrent(canvas);
        try {
            RecordStore rs = RecordStore.openRecordStore("scores", true);
            if (rs.getNumRecords() == 0) rs.addRecord("42".getBytes(), 0, 2);
            log += "rms=" + new String(rs.getRecord(1)) + ";";
            rs.closeRecordStore();
            Manager.playTone(60, 100, 80);
            MessageConnection mc = (MessageConnection) Connector.open("sms://+390000000000");
            TextMessage m = (TextMessage) mc.newMessage(MessageConnection.TEXT_MESSAGE);
            m.setPayloadText("ciao");
            mc.send(m);
            log += "sms-sent;";
        } catch (Exception e) { log += "err:" + e + ";"; }
    }
    protected void pauseApp() { log += "pause;"; }
    protected void destroyApp(boolean u) { log += "destroy;"; }
    public void commandAction(Command c, Displayable d) {
        log += "cmd:" + c.getLabel() + ";";
        notifyDestroyed();
    }
    class DemoCanvas extends Canvas {
        protected void paint(Graphics g) {
            g.setColor(0x0000FF); g.fillRect(0, 0, 176, 220);
            g.setColor(0xFF0000); g.fillRect(10, 10, 50, 50);
            g.setColor(0xFFFFFF); g.drawString("Z230", 20, 80, Graphics.LEFT | Graphics.TOP);
            g.setColor(0x00FF00); g.fillTriangle(100, 150, 150, 150, 125, 100);
        }
        protected void keyPressed(int code) {
            log += "key:" + code + "/" + getGameAction(code) + ";";
            repaint();
        }
    }
}

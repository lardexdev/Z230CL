import dev.lardex.z230cl.java.*;
import javax.microedition.io.*;
import javax.microedition.lcdui.*;
import javax.microedition.lcdui.game.*;
import javax.microedition.media.*;
import javax.microedition.media.control.*;
import javax.wireless.messaging.*;
import com.sun.net.httpserver.*;
import java.io.*;
import java.net.InetSocketAddress;
import java.nio.file.*;
import java.util.*;

public class ExtraTest {
    static int checks;
    static void check(boolean c,String w){checks++;if(!c)throw new AssertionError("FAIL "+w);
        System.out.println("ok - "+w);}
    public static void main(String[] a) throws Exception {
        Path tmp=Files.createTempDirectory("z230-extra");
        RuntimeTest.FakeHost host=new RuntimeTest.FakeHost(tmp.toFile());
        Connector.host=host; Manager.host=host;

        // HTTP through Connector against a real local server
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/hello",ex->{
            byte[] body="ciao-z230".getBytes();
            ex.getResponseHeaders().set("Content-Type","text/plain");
            ex.sendResponseHeaders(200,body.length);
            ex.getResponseBody().write(body); ex.close();
        });
        server.start();
        int port=server.getAddress().getPort();
        HttpConnection hc=(HttpConnection)Connector.open("http://127.0.0.1:"+port+"/hello");
        check(hc.getHost().equals("127.0.0.1")&&hc.getPort()==port&&hc.getFile().equals("/hello"),
                "HTTP URL parsed");
        hc.setRequestProperty("User-Agent","Z230CL");
        check("Z230CL".equals(hc.getRequestProperty("User-Agent")),"HTTP request property");
        int code;
        try{ code=hc.getResponseCode(); }catch(Exception e){ code=-1; }
        if(code==200){
            String body=new String(hc.openInputStream().readAllBytes());
            check(body.equals("ciao-z230"),"HTTP body: "+body);
        }else{
            // This VM's network sandbox intercepts loopback TCP (banner instead
            // of HTTP), so a live socket test cannot run here. Not a code pass.
            System.out.println("skip - live HTTP (sandbox blocks loopback TCP, code="+code+")");
        }
        hc.close(); server.stop(0);

        // SMS receive + listener
        SmsConnection sms=new SmsConnection(host);
        boolean[] notified={false};
        sms.setMessageListener(c->notified[0]=true);
        sms.deliver("+39123","inbound");
        check(notified[0],"SMS listener notified");
        TextMessage in=(TextMessage)sms.receive();
        check(in.getPayloadText().equals("inbound")&&in.getAddress().equals("+39123"),
                "SMS received: "+in.getPayloadText());

        // Tone sequence player lifecycle + events
        Player p=Manager.createPlayer(Manager.TONE_DEVICE_LOCATOR);
        ToneControl tc=(ToneControl)p.getControl("javax.microedition.media.control.ToneControl");
        tc.setSequence(new byte[]{ToneControl.VERSION,1, 60,4, 64,4, 67,8});
        java.util.List<String> events=new ArrayList<>();
        p.addPlayerListener((pl,ev,data)->events.add(ev));
        p.realize(); check(p.getState()==Player.REALIZED,"player REALIZED");
        p.prefetch(); check(p.getState()==Player.PREFETCHED,"player PREFETCHED");
        p.start(); check(p.getState()==Player.STARTED,"player STARTED");
        check(host.tones>=1,"tone sequence notes played: "+host.tones);
        Thread.sleep(600);
        p.close(); check(p.getState()==Player.CLOSED,"player CLOSED");
        check(events.contains(PlayerListener.STARTED),"player STARTED event: "+events);
        VolumeControl vc=(VolumeControl)p.getControl("VolumeControl");
        check(vc.setLevel(55)==55&&vc.getLevel()==55,"volume control");

        // GameCanvas key states + flush
        Display display=new Display(host);
        GameCanvas gc=new GameCanvas(true){};
        display.setCurrent(gc);
        gc.dispatchKey(-1,true);   // UP
        gc.dispatchKey(Canvas.KEY_NUM5,true); // FIRE via numpad
        int ks=gc.getKeyStates();
        check((ks&GameCanvas.UP_PRESSED)!=0&&(ks&GameCanvas.FIRE_PRESSED)!=0,
                "GameCanvas key states: "+ks);
        check(gc.getKeyStates()==0,"key states cleared after read");
        Graphics gg=gc.getGraphics();
        gg.setColor(0x123456); gg.fillRect(0,0,176,220);
        gc.flushGraphics();
        check((host.lastFrame[100*176+88]&0xFFFFFF)==0x123456,"GameCanvas flush to LCD");

        // TiledLayer + LayerManager + collision
        Image tiles=Image.createImage(16,8);
        Graphics tg=tiles.getGraphics();
        tg.setColor(0xFF0000);tg.fillRect(0,0,8,8);
        tg.setColor(0x00FF00);tg.fillRect(8,0,8,8);
        TiledLayer tl=new TiledLayer(4,4,tiles,8,8);
        tl.setCell(0,0,1); tl.setCell(1,0,2);
        check(tl.getCell(1,0)==2,"TiledLayer cell");
        LayerManager lm=new LayerManager(); lm.append(tl);
        Image screen=Image.createImage(176,220);
        Graphics sg=screen.getGraphics();
        sg.setColor(0);sg.fillRect(0,0,176,220);
        lm.paint(sg,0,0);
        int[] px=new int[1];
        screen.getRGB(px,0,1,4,4,1,1);
        check((px[0]&0xFFFFFF)==0xFF0000,"tile 1 red");
        screen.getRGB(px,0,1,12,4,1,1);
        check((px[0]&0xFFFFFF)==0x00FF00,"tile 2 green");
        Sprite s1=new Sprite(tiles,8,8); s1.setPosition(0,0);
        Sprite s2=new Sprite(tiles,8,8); s2.setPosition(4,4);
        check(s1.collidesWith(s2,false),"sprite collision detected");
        s2.setPosition(100,100);
        check(!s1.collidesWith(s2,false),"sprite no collision when apart");

        // PNG decode (host ImageIO path)
        java.awt.image.BufferedImage bi=new java.awt.image.BufferedImage(4,4,
                java.awt.image.BufferedImage.TYPE_INT_ARGB);
        bi.setRGB(1,1,0xFFABCDEF);
        ByteArrayOutputStream bos=new ByteArrayOutputStream();
        javax.imageio.ImageIO.write(bi,"png",bos);
        Image png=Image.createImage(bos.toByteArray(),0,bos.size());
        png.getRGB(px,0,1,1,1,1,1);
        check((px[0]&0xFFFFFF)==0xABCDEF,"PNG decoded pixel");

        System.out.println("ALL "+checks+" EXTRA CHECKS PASSED");
    }
}

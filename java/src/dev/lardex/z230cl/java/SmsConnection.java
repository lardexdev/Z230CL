package dev.lardex.z230cl.java;

import javax.wireless.messaging.*;
import java.io.IOException;
import java.util.Date;
import java.util.concurrent.*;

/** JSR 120 MessageConnection over the CL fake modem (HostBridge). SMS only, as on Z230. */
public class SmsConnection implements MessageConnection {
    private final HostBridge host;
    private final BlockingQueue<Message> inbox=new LinkedBlockingQueue<>();
    private volatile MessageListener listener;
    private volatile boolean closed;

    private final String defaultAddress;
    public SmsConnection(HostBridge host){this(host,null);}
    public SmsConnection(HostBridge host,String defaultAddress){
        this.host=host;this.defaultAddress=defaultAddress;}

    static abstract class Base implements Message {
        String address; final Date ts=new Date();
        public String getAddress(){return address;}
        public void setAddress(String a){address=a;}
        public Date getTimestamp(){return ts;}
    }
    static class Text extends Base implements TextMessage {
        String payload;
        public String getPayloadText(){return payload;}
        public void setPayloadText(String d){payload=d;}
    }
    static class Binary extends Base implements BinaryMessage {
        byte[] payload;
        public byte[] getPayloadData(){return payload;}
        public void setPayloadData(byte[] d){payload=d;}
    }

    public Message newMessage(String type){ return newMessage(type,null); }
    public Message newMessage(String type,String address){
        Base m=TEXT_MESSAGE.equals(type)?new Text():new Binary();
        m.address=address!=null?address:defaultAddress; return m;
    }
    public void send(Message msg) throws IOException {
        if(closed)throw new IOException("closed");
        String addr=msg.getAddress();
        if(addr==null)throw new IOException("no address");
        int port=0;
        int colon=addr.lastIndexOf(':');
        if(colon>0&&addr.substring(colon+1).matches("\\d+")){
            port=Integer.parseInt(addr.substring(colon+1));
            addr=addr.substring(0,colon);
        }
        if(msg instanceof TextMessage t)host.sendSms(addr,t.getPayloadText());
        else if(msg instanceof BinaryMessage b)host.sendSmsBinary(addr,b.getPayloadData(),port);
    }
    public Message receive() throws IOException {
        try{
            Message m=inbox.poll(30,TimeUnit.SECONDS);
            if(m==null)throw new IOException("receive timeout");
            return m;
        }catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException(e);}
    }
    public void setMessageListener(MessageListener l){listener=l;}
    public int numberOfSegments(Message msg){
        if(msg instanceof TextMessage t&&t.getPayloadText()!=null)
            return Math.max(1,(t.getPayloadText().length()+159)/160);
        return 1;
    }
    /** Inbound SMS from fake modem / push registry. */
    public void deliver(String from,String text){
        Text m=new Text(); m.address=from; m.payload=text;
        inbox.offer(m);
        MessageListener l=listener;
        if(l!=null)l.notifyIncomingMessage(this);
    }
    public void close(){closed=true;}
}

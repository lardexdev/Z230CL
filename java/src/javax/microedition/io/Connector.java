package javax.microedition.io;

import dev.lardex.z230cl.java.*;
import java.io.*;

/** MIDP Generic Connection Framework entry point. */
public final class Connector {
    public static final int READ=1,WRITE=2,READ_WRITE=3;
    public static volatile HostBridge host;
    private Connector(){}

    public static Connection open(String name) throws IOException { return open(name,READ_WRITE,false); }
    public static Connection open(String name,int mode) throws IOException { return open(name,mode,false); }
    public static Connection open(String name,int mode,boolean timeouts) throws IOException {
        if(name.startsWith("http://")||name.startsWith("https://"))
            return new HttpConnectionImpl(name);
        if(name.startsWith("sms://")||name.startsWith("cbs://")){
            if(host==null)throw new IOException("modem host not set");
            return new SmsConnection(host,name.substring(name.indexOf("://")+3));
        }
        if(name.startsWith("socket://")||name.startsWith("datagram://"))
            throw new ConnectionNotFoundException("socket/datagram: use http or sms in this CL build");
        throw new ConnectionNotFoundException("unsupported scheme: "+name);
    }
    public static InputStream openInputStream(String name) throws IOException {
        Connection c=open(name,READ);
        if(c instanceof InputConnection ic)return ic.openInputStream();
        throw new IOException("not an input connection: "+name);
    }
    public static OutputStream openOutputStream(String name) throws IOException {
        Connection c=open(name,WRITE);
        if(c instanceof OutputConnection oc)return oc.openOutputStream();
        throw new IOException("not an output connection: "+name);
    }
    public static DataInputStream openDataInputStream(String name) throws IOException {
        return new DataInputStream(openInputStream(name));
    }
    public static DataOutputStream openDataOutputStream(String name) throws IOException {
        return new DataOutputStream(openOutputStream(name));
    }
}

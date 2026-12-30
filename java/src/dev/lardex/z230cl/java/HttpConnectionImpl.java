package dev.lardex.z230cl.java;

import javax.microedition.io.*;
import java.io.*;
import java.net.*;
import java.util.*;

/** MIDP HttpConnection. Host JVM: HttpURLConnection. Android: shell swaps in
 *  an HttpURLConnection-backed equivalent (same API exists on Android). */
public class HttpConnectionImpl implements HttpConnection {
    private final URL url;
    private HttpURLConnection conn;
    private String method=GET;
    private final Map<String,String> reqProps=new LinkedHashMap<>();
    private ByteArrayOutputStream outBuf;
    private InputStream in;
    private boolean connected;

    public HttpConnectionImpl(String url) throws IOException { this.url=new URL(url); }
    private void connect() throws IOException {
        if(connected)return;
        conn=(HttpURLConnection)url.openConnection(Proxy.NO_PROXY);
        conn.setRequestMethod(method);
        conn.setInstanceFollowRedirects(true);
        conn.setConnectTimeout(10000); conn.setReadTimeout(10000);
        for(Map.Entry<String,String> e:reqProps.entrySet())
            conn.setRequestProperty(e.getKey(),e.getValue());
        if(outBuf!=null&&outBuf.size()>0){
            conn.setDoOutput(true);
            try(OutputStream o=conn.getOutputStream()){o.write(outBuf.toByteArray());}
        }
        connected=true;
    }
    public InputStream openInputStream() throws IOException {
        connect();
        if(in==null)in=conn.getResponseCode()>=400?conn.getErrorStream():conn.getInputStream();
        return in;
    }
    public DataInputStream openDataInputStream() throws IOException {
        return new DataInputStream(openInputStream());
    }
    public OutputStream openOutputStream(){
        if(outBuf==null)outBuf=new ByteArrayOutputStream();
        return outBuf;
    }
    public DataOutputStream openDataOutputStream(){return new DataOutputStream(openOutputStream());}
    public void close() throws IOException {
        if(in!=null)in.close();
        if(conn!=null)conn.disconnect();
    }
    public String getType(){try{connect();return conn.getContentType();}catch(IOException e){return null;}}
    public String getEncoding(){try{connect();return conn.getContentEncoding();}catch(IOException e){return null;}}
    public long getLength(){try{connect();return conn.getContentLengthLong();}catch(IOException e){return -1;}}
    public String getURL(){return url.toString();}
    public String getProtocol(){return url.getProtocol();}
    public String getHost(){return url.getHost();}
    public String getFile(){return url.getPath();}
    public String getRef(){return url.getRef();}
    public String getQuery(){return url.getQuery();}
    public int getPort(){return url.getPort()==-1?url.getDefaultPort():url.getPort();}
    public String getRequestMethod(){return method;}
    public void setRequestMethod(String m) throws IOException {
        if(connected)throw new IOException("already connected"); method=m;
    }
    public String getRequestProperty(String k){return reqProps.get(k);}
    public void setRequestProperty(String k,String v) throws IOException {
        if(connected)throw new IOException("already connected"); reqProps.put(k,v);
    }
    public int getResponseCode() throws IOException {connect();return conn.getResponseCode();}
    public String getResponseMessage() throws IOException {connect();return conn.getResponseMessage();}
    public long getExpiration() throws IOException {connect();return conn.getExpiration();}
    public long getDate() throws IOException {connect();return conn.getDate();}
    public long getLastModified() throws IOException {connect();return conn.getLastModified();}
    public String getHeaderField(String n) throws IOException {connect();return conn.getHeaderField(n);}
    public int getHeaderFieldInt(String n,int d) throws IOException {connect();return conn.getHeaderFieldInt(n,d);}
    public long getHeaderFieldDate(String n,long d) throws IOException {connect();return conn.getHeaderFieldDate(n,d);}
    public String getHeaderField(int n) throws IOException {connect();return conn.getHeaderField(n);}
    public String getHeaderFieldKey(int n) throws IOException {connect();return conn.getHeaderFieldKey(n);}
}

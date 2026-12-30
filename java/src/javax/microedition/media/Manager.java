package javax.microedition.media;

import dev.lardex.z230cl.java.*;
import java.io.*;

/** JSR 135 Manager. Host bridge injected by runtime. */
public final class Manager {
    public static final String TONE_DEVICE_LOCATOR="device://tone";
    public static volatile HostBridge host;
    private Manager(){}
    public static Player createPlayer(String locator) throws IOException, MediaException {
        if(host==null)throw new MediaException("media host not set");
        if(TONE_DEVICE_LOCATOR.equals(locator))
            return new MediaPlayer(host,null,"audio/x-tone-seq");
        if(locator.startsWith("http://")||locator.startsWith("https://")){
            try(InputStream in=host.openHttp(locator,"GET",null,null)){
                return new MediaPlayer(host,in.readAllBytes(),guessType(locator));
            }
        }
        throw new MediaException("unsupported locator: "+locator);
    }
    public static Player createPlayer(InputStream stream,String type) throws IOException, MediaException {
        if(host==null)throw new MediaException("media host not set");
        return new MediaPlayer(host,stream.readAllBytes(),type);
    }
    public static void playTone(int note,int duration,int volume) throws MediaException {
        if(host==null)throw new MediaException("media host not set");
        host.playTone(note,duration,volume);
    }
    public static String[] getSupportedContentTypes(String protocol){
        return new String[]{"audio/x-wav","audio/midi","audio/amr","audio/x-tone-seq","video/3gpp"};
    }
    public static String[] getSupportedProtocols(String contentType){
        return new String[]{"http","https","device"};
    }
    private static String guessType(String url){
        String u=url.toLowerCase();
        if(u.endsWith(".mid")||u.endsWith(".midi"))return "audio/midi";
        if(u.endsWith(".amr"))return "audio/amr";
        if(u.endsWith(".3gp"))return "video/3gpp";
        return "audio/x-wav";
    }
}

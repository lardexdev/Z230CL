package dev.lardex.z230cl.java;

import javax.microedition.io.Connector;
import javax.microedition.lcdui.*;
import javax.microedition.media.Manager;
import javax.microedition.midlet.MIDlet;
import javax.microedition.rms.RecordStore;
import java.io.File;
import java.lang.reflect.*;
import java.net.*;
import java.util.*;

/**
 * Real MIDlet lifecycle manager: loads the MIDlet class (host JVM:
 * URLClassLoader over the suite JAR; Android: the same manager fed by a
 * DexClassLoader over the install-time converted classes.dex, created by
 * MidletDexLoader in the Android shell and passed to start(suite, idx,
 * loader)), wires Display/RMS/Connector/Media to the HostBridge, drives
 * startApp/pauseApp/destroyApp, routes simulated keypad + flip + SMS.
 *
 * Storage (Android internal storage, via HostBridge):
 *   JARs scanned from        files/z230/sdcard/
 *   Converted suite under    files/z230/efs/java/<suiteId>/{classes.dex,suite.jar}
 *   RMS + suite data under   files/z230/efs/java/<suiteId>/rms/
 */
public class MidletManager implements MidletRuntime {
    private final HostBridge host;
    private final JarInstaller installer=new JarInstaller();
    private final HeapBudget heap=new HeapBudget(Z230JavaProfile.HEAP_BYTES);
    private Display display;
    private MIDlet midlet;
    private MidletSuite suite;
    private State state=State.DESTROYED;
    private SmsConnection smsInbox;
    private ClassLoader loader;
    private boolean loaderOwned;   // true only for our own URLClassLoader (host JVM)

    public MidletManager(HostBridge host){this.host=host;}

    public java.util.List<MidletSuite> scanSuites() throws java.io.IOException {
        try{ return installer.scan(host.sdcardDir()); }
        catch(Exception e){ throw new java.io.IOException(e); }
    }
    /** Inspect-only install (host/tests): no DEX conversion. */
    public MidletSuite install(File jar) throws Exception {
        MidletSuite s=installer.inspect(jar);
        host.suiteDataDir(s.id).mkdirs();
        state=State.INSTALLED;
        return s;
    }
    /**
     * Full install: inspect + JAR-&gt;DEX conversion (D8, host JVM) into
     * files/z230/efs/java/&lt;id&gt;/ via the host's suite data dir parent.
     */
    public MidletSuite install(File jar,DexConverter converter) throws Exception {
        // suiteDataDir(id) is efs/java/<id>; converter wants the efs/java root.
        MidletSuite probe=installer.inspect(jar);
        File efsJava=host.suiteDataDir(probe.id).getParentFile();
        MidletSuite s=installer.install(jar,efsJava,converter);
        state=State.INSTALLED;
        return s;
    }
    public JarInstaller installer(){return installer;}

    /** Start with the default class source: URLClassLoader over the JAR (host JVM). */
    public synchronized void start(MidletSuite suite,int midletIndex){
        start(suite,midletIndex,null);
    }

    /**
     * Start with an externally supplied classloader — on Android a
     * DexClassLoader over efs/java/&lt;id&gt;/classes.dex whose parent is the
     * app classloader, so javax.microedition.* resolves to this runtime's
     * API classes and the MIDlet subclass identity matches MIDlet.class.
     * The loader stays owned by the caller and is not closed on destroy.
     */
    public synchronized void start(MidletSuite suite,int midletIndex,ClassLoader externalLoader){
        try{
            this.suite=suite;
            display=new Display(host);
            Connector.host=host;
            Manager.host=host;
            File rmsDir=new File(host.suiteDataDir(suite.id),"rms");
            rmsDir.mkdirs();
            RecordStore.setRootDir(rmsDir);
            Map<String,String> props=new LinkedHashMap<>(Z230JavaProfile.systemProperties());
            props.putAll(suite.attributes);
            MIDlet.appProperties=props;
            MIDlet.destroyedCallback=()->{state=State.DESTROYED;};
            MIDlet.pausedCallback=()->{state=State.PAUSED;};
            smsInbox=new SmsConnection(host);

            String className=suite.midlets.get(midletIndex)[2];
            if(externalLoader!=null){ loader=externalLoader; loaderOwned=false; }
            else{
                loader=new URLClassLoader(new URL[]{suite.jar.toURI().toURL()},
                        MIDlet.class.getClassLoader());
                loaderOwned=true;
            }
            Class<?> cls=Class.forName(className,true,loader);
            if(!MIDlet.class.isAssignableFrom(cls))
                throw new IllegalStateException(className+" is not a MIDlet");
            Constructor<?> ctor=cls.getDeclaredConstructor();
            ctor.setAccessible(true);
            midlet=(MIDlet)ctor.newInstance();
            invokeLifecycle("startApp");
            state=State.ACTIVE;
            display.refresh();
        }catch(Exception e){
            state=State.FAILED;
            host.log("MIDlet","start failed: "+e);
            throw new RuntimeException("MIDlet start failed",e);
        }
    }
    public synchronized void pause(){
        if(midlet==null||state!=State.ACTIVE)return;
        try{invokeLifecycle("pauseApp");}catch(Exception e){host.log("MIDlet","pause: "+e);}
        state=State.PAUSED;
    }
    public synchronized void resume(){
        if(midlet==null||state!=State.PAUSED)return;
        try{invokeLifecycle("startApp");state=State.ACTIVE;display.refresh();}
        catch(Exception e){state=State.FAILED;host.log("MIDlet","resume: "+e);}
    }
    public synchronized void destroy(boolean unconditional){
        if(midlet==null)return;
        try{
            Method m=findLifecycle("destroyApp",boolean.class);
            m.invoke(midlet,unconditional);
        }catch(InvocationTargetException e){
            if(!unconditional){host.log("MIDlet","destroy refused: "+e.getCause());return;}
        }catch(Exception e){host.log("MIDlet","destroy: "+e);}
        state=State.DESTROYED;
        midlet=null;
        if(loader!=null&&loaderOwned&&loader instanceof URLClassLoader u){
            try{u.close();}catch(Exception ignored){}
        }
        loader=null; loaderOwned=false;
    }
    private Method findLifecycle(String name,Class<?>... args) throws Exception {
        Class<?> c=midlet.getClass();
        while(c!=null){
            try{Method m=c.getDeclaredMethod(name,args);m.setAccessible(true);return m;}
            catch(NoSuchMethodException e){c=c.getSuperclass();}
        }
        throw new NoSuchMethodException(name);
    }
    private void invokeLifecycle(String name) throws Exception {
        try{findLifecycle(name).invoke(midlet);}
        catch(InvocationTargetException e){
            if(e.getCause() instanceof Exception ex)throw ex;
            throw e;
        }
    }

    /** Simulated keypad routing: Canvas keys, List navigation, TextBox entry. */
    public void keyEvent(int midpKeyCode,boolean down){
        if(display==null)return;
        Displayable cur=display.getCurrent();
        if(cur instanceof Canvas canvas){canvas.dispatchKey(midpKeyCode,down);return;}
        if(!down)return;
        if(cur instanceof javax.microedition.lcdui.List list){
            if(midpKeyCode==-1||midpKeyCode==Canvas.KEY_NUM2)list.moveCursor(-1);
            else if(midpKeyCode==-2||midpKeyCode==Canvas.KEY_NUM8)list.moveCursor(1);
            else if(midpKeyCode==-5||midpKeyCode==Canvas.KEY_NUM5)list.activate();
            else if(midpKeyCode==Canvas.KEY_SOFT_LEFT&&!list.commands().isEmpty())
                list.commands().get(0);
        }else if(cur instanceof TextBox box){
            if(midpKeyCode==Canvas.KEY_CLEAR)box.typeChar('\b');
            else if(midpKeyCode>=32&&midpKeyCode<127)box.typeChar((char)midpKeyCode);
        }else if(cur instanceof Alert alert){
            if(alert.next!=null)display.setCurrent(alert.next);
        }
        // softkeys on non-Canvas screens fire first/last command
        if(cur!=null&&!(cur instanceof Canvas)
                &&(midpKeyCode==Canvas.KEY_SOFT_LEFT||midpKeyCode==Canvas.KEY_SOFT_RIGHT)
                &&!cur.commands().isEmpty()){
            Command c=midpKeyCode==Canvas.KEY_SOFT_LEFT
                    ?cur.commands().get(0):cur.commands().get(cur.commands().size()-1);
            // CommandListener is package-private to lcdui; route via reflection-free helper below
            fireCommand(cur,c);
        }
    }
    private void fireCommand(Displayable d,Command c){
        try{
            Method m=Displayable.class.getDeclaredMethod("fireCommand",Command.class);
            m.setAccessible(true); m.invoke(d,c);
        }catch(Exception e){host.log("MIDlet","command: "+e);}
    }
    public void flipChanged(boolean open){
        if(!open)pause(); else resume();
    }
    public void onSms(String from,String text,int port){
        if(smsInbox!=null)smsInbox.deliver(from,text);
    }
    public State state(){return state;}
    public HeapBudget heap(){return heap;}
    public Display display(){return display;}
    public MIDlet midlet(){return midlet;}
    public ClassLoader classLoader(){return loader;}
}

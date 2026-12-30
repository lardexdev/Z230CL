package dev.lardex.z230cl.java;

import javax.microedition.media.*;
import javax.microedition.media.control.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** JSR 135 Player over HostBridge audio. Tone sequences and sampled data
 *  (WAV/MIDI/AMR bytes) are handed to the CL audio shim; state machine and
 *  listener events are real. Duration for sampled data is unknown (-1). */
public class MediaPlayer implements Player, VolumeControl, ToneControl {
    private final HostBridge host;
    private final byte[] data; private final String contentType;
    private byte[] toneSequence;
    private int state=UNREALIZED, loopCount=1, volume=100;
    private boolean muted;
    private long startedAt, mediaTimeBase;
    private final List<PlayerListener> listeners=new CopyOnWriteArrayList<>();
    private ScheduledExecutorService timer;

    public MediaPlayer(HostBridge host,byte[] data,String contentType){
        this.host=host;this.data=data;this.contentType=contentType;
    }
    public synchronized void realize() throws MediaException {
        if(state==CLOSED)throw new MediaException("closed");
        if(state==UNREALIZED)state=REALIZED;
    }
    public synchronized void prefetch() throws MediaException {
        realize(); if(state==REALIZED)state=PREFETCHED;
    }
    public synchronized void start() throws MediaException {
        if(state==CLOSED)throw new MediaException("closed");
        prefetch();
        if(state==STARTED)return;
        state=STARTED; startedAt=System.currentTimeMillis();
        if(toneSequence!=null)playToneSequence();
        else if(data!=null)host.playAudio(data,contentType,loopCount);
        fire(PlayerListener.STARTED,null);
        scheduleEnd();
    }
    public synchronized void stop() throws MediaException {
        if(state!=STARTED)return;
        mediaTimeBase=getMediaTime();
        state=PREFETCHED; host.stopAudio();
        fire(PlayerListener.STOPPED,null);
    }
    public synchronized void deallocate(){ if(state==PREFETCHED||state==REALIZED)state=REALIZED; }
    public synchronized void close(){
        if(state==CLOSED)return;
        host.stopAudio(); state=CLOSED;
        if(timer!=null)timer.shutdownNow();
        fire(PlayerListener.CLOSED,null);
    }
    public void setLoopCount(int count){
        if(state==STARTED)throw new IllegalStateException("started");
        loopCount=count;
    }
    public int getState(){return state;}
    public long getDuration(){
        if(toneSequence!=null)return toneDurationMs()*1000L;
        return -1; // unknown for sampled data until shim reports it
    }
    public long getMediaTime(){
        if(state==STARTED)return mediaTimeBase+(System.currentTimeMillis()-startedAt)*1000L;
        return mediaTimeBase;
    }
    public long setMediaTime(long now){ mediaTimeBase=now; startedAt=System.currentTimeMillis(); return now; }
    public String getContentType(){return contentType;}
    public void addPlayerListener(PlayerListener l){listeners.add(l);}
    public void removePlayerListener(PlayerListener l){listeners.remove(l);}
    public Control[] getControls(){return new Control[]{this};}
    public Control getControl(String type){
        if(type.endsWith("VolumeControl")||type.endsWith("ToneControl"))return this;
        return null;
    }
    // VolumeControl
    public int setLevel(int level){volume=Math.max(0,Math.min(100,level));
        fire(PlayerListener.VOLUME_CHANGED,volume);return volume;}
    public int getLevel(){return volume;}
    public void setMute(boolean m){muted=m;}
    public boolean isMuted(){return muted;}
    // ToneControl
    public void setSequence(byte[] sequence){toneSequence=sequence.clone();}
    private void playToneSequence(){
        if(muted)return;
        // Simplified JTS: pairs (note,duration) after header; tempo default 120bpm, res 64.
        byte[] s=toneSequence;
        final int start=(s.length>=2&&s[0]==VERSION)?2:0;
        new Thread(()->{
            int j=start, tempo=120, resolution=64;
            while(j+1<s.length&&state==STARTED){
                int note=s[j], dur=s[j+1]; j+=2;
                if(note==TEMPO){tempo=dur&0xFF;continue;}
                if(note==RESOLUTION){resolution=dur&0xFF;continue;}
                if(note<0)continue;
                int ms=(int)(60000.0/tempo*4.0/resolution*Math.max(1,dur));
                if(note!=SILENCE)host.playTone(note,ms,volume);
                try{Thread.sleep(ms);}catch(InterruptedException e){return;}
            }
        },"z230-tone").start();
    }
    private long toneDurationMs(){
        if(toneSequence==null)return 0;
        long total=0; int tempo=120,resolution=64;
        for(int i=(toneSequence.length>=2&&toneSequence[0]==VERSION)?2:0;i+1<toneSequence.length;i+=2){
            int note=toneSequence[i],dur=toneSequence[i+1];
            if(note==TEMPO)tempo=dur&0xFF;
            else if(note==RESOLUTION)resolution=dur&0xFF;
            else if(note>=0)total+=(long)(60000.0/tempo*4.0/resolution*Math.max(1,dur));
        }
        return total;
    }
    private void scheduleEnd(){
        long dur=getDuration();
        if(dur<=0||loopCount==-1)return;
        if(timer!=null)timer.shutdownNow();
        timer=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"z230-media");t.setDaemon(true);return t;});
        timer.schedule(()->{
            synchronized(MediaPlayer.this){
                if(state==STARTED){state=PREFETCHED;fire(PlayerListener.END_OF_MEDIA,getMediaTime());}
            }
        },dur/1000,TimeUnit.MILLISECONDS);
    }
    private void fire(String event,Object data){
        for(PlayerListener l:listeners)l.playerUpdate(this,event,data);
    }
}

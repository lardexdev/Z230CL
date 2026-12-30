package javax.microedition.media;
public interface PlayerListener {
    String STARTED="started",STOPPED="stopped",END_OF_MEDIA="endOfMedia",
        VOLUME_CHANGED="volumeChanged",ERROR="error",CLOSED="closed",
        RECORD_STARTED="recordStarted",RECORD_STOPPED="recordStopped";
    void playerUpdate(Player player,String event,Object eventData);
}

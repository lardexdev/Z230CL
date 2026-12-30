package javax.microedition.media.control;
import javax.microedition.media.Control;
public interface ToneControl extends Control {
    byte VERSION=1,TEMPO=2,RESOLUTION=3,BLOCK_START=4,BLOCK_END=5,PLAY_BLOCK=6,
        SET_VOLUME=7,REPEAT=8,SILENCE=-1,C4=60;
    void setSequence(byte[] sequence) throws IllegalArgumentException;
}

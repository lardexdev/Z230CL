package javax.microedition.lcdui.game;
import javax.microedition.lcdui.*;
public class GameCanvas extends Canvas {
    public static final int UP_PRESSED=2,DOWN_PRESSED=64,LEFT_PRESSED=4,RIGHT_PRESSED=32,
        FIRE_PRESSED=256,GAME_A_PRESSED=512,GAME_B_PRESSED=1024,GAME_C_PRESSED=2048,GAME_D_PRESSED=4096;
    private final Image buffer=Image.createImage(176,220);
    private int keyState;
    private final boolean suppress;
    protected GameCanvas(boolean suppressKeyEvents){suppress=suppressKeyEvents;}
    public Graphics getGraphics(){return buffer.getGraphics();}
    public void flushGraphics(){
        if(getDisplay()!=null){
            Graphics g=new Graphics(getDisplay().framebuffer(),176,220);
            g.drawImage(buffer,0,0,Graphics.LEFT|Graphics.TOP);
            getDisplay().host().presentFrame(getDisplay().framebuffer().clone());
        }
    }
    public void flushGraphics(int x,int y,int w,int h){flushGraphics();}
    public int getKeyStates(){int s=keyState;keyState=0;return s;}
    @Override protected void paint(Graphics g){g.drawImage(buffer,0,0,Graphics.LEFT|Graphics.TOP);}
    @Override public final void dispatchKey(int code,boolean down){
        int bit=switch(getGameAction(code)){
            case UP->UP_PRESSED; case DOWN->DOWN_PRESSED; case LEFT->LEFT_PRESSED;
            case RIGHT->RIGHT_PRESSED; case FIRE->FIRE_PRESSED; case GAME_A->GAME_A_PRESSED;
            case GAME_B->GAME_B_PRESSED; case GAME_C->GAME_C_PRESSED; case GAME_D->GAME_D_PRESSED;
            default->0; };
        if(down)keyState|=bit;
        if(!suppress)super.dispatchKey(code,down);
    }
}

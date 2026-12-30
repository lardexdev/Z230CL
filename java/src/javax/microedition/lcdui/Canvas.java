package javax.microedition.lcdui;

/** MIDP Canvas: paint into 176x220, key/pointer events from simulated Z230 keypad. */
public abstract class Canvas extends Displayable {
    public static final int UP=1, DOWN=6, LEFT=2, RIGHT=5, FIRE=8,
            GAME_A=9, GAME_B=10, GAME_C=11, GAME_D=12;
    public static final int KEY_NUM0=48,KEY_NUM1=49,KEY_NUM2=50,KEY_NUM3=51,KEY_NUM4=52,
            KEY_NUM5=53,KEY_NUM6=54,KEY_NUM7=55,KEY_NUM8=56,KEY_NUM9=57,KEY_STAR=42,KEY_POUND=35;
    // Samsung softkey codes (also used by J2ME Loader Samsung profile)
    public static final int KEY_SOFT_LEFT=-6, KEY_SOFT_RIGHT=-7, KEY_CLEAR=-8;

    private boolean fullScreen;
    protected Canvas(){}
    protected abstract void paint(Graphics g);
    protected void keyPressed(int keyCode){}
    protected void keyReleased(int keyCode){}
    protected void keyRepeated(int keyCode){}
    protected void pointerPressed(int x,int y){}
    protected void pointerReleased(int x,int y){}
    protected void pointerDragged(int x,int y){}
    protected void showNotify(){}
    protected void hideNotify(){}
    protected void sizeChanged(int w,int h){}

    public void repaint(){ if(display!=null)display.refresh(); }
    public void repaint(int x,int y,int w,int h){ repaint(); }
    public void serviceRepaints(){ repaint(); }
    public void setFullScreenMode(boolean mode){fullScreen=mode; repaint();}
    public boolean isDoubleBuffered(){return true;}
    public boolean hasPointerEvents(){return false;}
    public boolean hasPointerMotionEvents(){return false;}
    public boolean hasRepeatEvents(){return true;}
    @Override public int getWidth(){return 176;}
    @Override public int getHeight(){return fullScreen?220:190;}
    public int getKeyCode(int gameAction){
        return switch(gameAction){
            case UP->KEY_NUM2; case DOWN->KEY_NUM8; case LEFT->KEY_NUM4;
            case RIGHT->KEY_NUM6; case FIRE->KEY_NUM5;
            case GAME_A->KEY_NUM1; case GAME_B->KEY_NUM3;
            case GAME_C->KEY_NUM7; case GAME_D->KEY_NUM9; default->0; };
    }
    public int getGameAction(int keyCode){
        return switch(keyCode){
            case KEY_NUM2,-1->UP; case KEY_NUM8,-2->DOWN;
            case KEY_NUM4,-3->LEFT; case KEY_NUM6,-4->RIGHT;
            case KEY_NUM5,-5->FIRE; case KEY_NUM1->GAME_A; case KEY_NUM3->GAME_B;
            case KEY_NUM7->GAME_C; case KEY_NUM9->GAME_D; default->0; };
    }
    public String getKeyName(int keyCode){
        return switch(keyCode){
            case KEY_SOFT_LEFT->"SoftLeft"; case KEY_SOFT_RIGHT->"SoftRight";
            case KEY_CLEAR->"Clear"; default->String.valueOf((char)keyCode); };
    }
    // runtime entry points
    public void dispatchKey(int code, boolean down){
        // Softkeys fire commands first, like a real handset.
        if(down&&(code==KEY_SOFT_LEFT||code==KEY_SOFT_RIGHT)){
            Command pick=null;
            for(Command c:commands){
                boolean right=c.getCommandType()==Command.BACK||c.getCommandType()==Command.EXIT
                        ||c.getCommandType()==Command.CANCEL;
                if(code==KEY_SOFT_RIGHT&&right)pick=c;
                if(code==KEY_SOFT_LEFT&&!right&&pick==null)pick=c;
            }
            if(pick!=null){fireCommand(pick);return;}
        }
        if(down)keyPressed(code); else keyReleased(code);
    }
    @Override void render(Graphics g){ paint(g); }
}

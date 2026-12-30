package dev.lardex.z230cl.java;

import javax.microedition.lcdui.Canvas;

/** Simulated Z230 keypad keys -> MIDP Canvas key codes. */
public final class KeyMap {
    public enum Key {
        SOFT_LEFT, SOFT_RIGHT, CALL, END, CLEAR,
        UP, DOWN, LEFT, RIGHT, OK,
        NUM0,NUM1,NUM2,NUM3,NUM4,NUM5,NUM6,NUM7,NUM8,NUM9,STAR,POUND,
        VOLUME_UP, VOLUME_DOWN, CAMERA, POWER
    }
    private KeyMap(){}
    public static int toMidp(Key k){
        return switch(k){
            case SOFT_LEFT->Canvas.KEY_SOFT_LEFT;
            case SOFT_RIGHT->Canvas.KEY_SOFT_RIGHT;
            case CLEAR,END->Canvas.KEY_CLEAR;
            case UP->-1; case DOWN->-2; case LEFT->-3; case RIGHT->-4; case OK,CALL->-5;
            case NUM0->Canvas.KEY_NUM0; case NUM1->Canvas.KEY_NUM1; case NUM2->Canvas.KEY_NUM2;
            case NUM3->Canvas.KEY_NUM3; case NUM4->Canvas.KEY_NUM4; case NUM5->Canvas.KEY_NUM5;
            case NUM6->Canvas.KEY_NUM6; case NUM7->Canvas.KEY_NUM7; case NUM8->Canvas.KEY_NUM8;
            case NUM9->Canvas.KEY_NUM9; case STAR->Canvas.KEY_STAR; case POUND->Canvas.KEY_POUND;
            case VOLUME_UP->-36; case VOLUME_DOWN->-37; case CAMERA->-20; case POWER->-11;
        };
    }
    /** Multi-tap text entry for TextBox/TextField (2=abc ... 0=space). */
    public static String multiTap(Key k){
        return switch(k){
            case NUM2->"abc2"; case NUM3->"def3"; case NUM4->"ghi4"; case NUM5->"jkl5";
            case NUM6->"mno6"; case NUM7->"pqrs7"; case NUM8->"tuv8"; case NUM9->"wxyz9";
            case NUM0->" 0"; case NUM1->".,?!1"; case STAR->"*"; case POUND->"#";
            default->"";
        };
    }
}

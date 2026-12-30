package javax.microedition.lcdui;
/** Bitmap-font metrics: 7-row glyphs (ASCII + Latin-1 + common symbols,
 *  see BitmapFont) scaled by size.  Most glyphs advance 6 px at scale 1;
 *  wide glyphs (Æ, ©, fractions, arrows, ...) advance 8.  Real metrics,
 *  tiny font: charWidth/stringWidth sum the actual per-glyph advances,
 *  and uncovered characters measure as the '?' fallback glyph. */
public class Font {
    public static final int FACE_SYSTEM=0, FACE_MONOSPACE=32, FACE_PROPORTIONAL=64;
    public static final int STYLE_PLAIN=0, STYLE_BOLD=1, STYLE_ITALIC=2, STYLE_UNDERLINED=4;
    public static final int SIZE_SMALL=8, SIZE_MEDIUM=0, SIZE_LARGE=16;
    private final int face, style, size;
    private Font(int f,int s,int z){face=f;style=s;size=z;}
    public static Font getFont(int face,int style,int size){return new Font(face,style,size);}
    public static Font getDefaultFont(){return new Font(FACE_SYSTEM,STYLE_PLAIN,SIZE_MEDIUM);}
    public int scale(){ return size==SIZE_LARGE?2:1; }
    public int getHeight(){ return 9*scale(); }
    public int getBaselinePosition(){ return 7*scale(); }
    public int charWidth(char c){ return BitmapFont.advance(c)*scale(); }
    public int stringWidth(String s){
        if(s==null)return 0;
        int w=0; for(int i=0;i<s.length();i++)w+=BitmapFont.advance(s.charAt(i));
        return w*scale();
    }
    public int charsWidth(char[] ch,int o,int l){
        int w=0; for(int i=0;i<l;i++)w+=BitmapFont.advance(ch[o+i]);
        return w*scale();
    }
    public int substringWidth(String s,int o,int l){
        int w=0; for(int i=0;i<l;i++)w+=BitmapFont.advance(s.charAt(o+i));
        return w*scale();
    }
    public int getFace(){return face;} public int getStyle(){return style;} public int getSize(){return size;}
    public boolean isBold(){return (style&STYLE_BOLD)!=0;}
    public boolean isItalic(){return (style&STYLE_ITALIC)!=0;}
    public boolean isUnderlined(){return (style&STYLE_UNDERLINED)!=0;}
    public boolean isPlain(){return style==STYLE_PLAIN;}
}

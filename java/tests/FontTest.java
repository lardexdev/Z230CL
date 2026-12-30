import javax.microedition.lcdui.*;
import java.util.*;

/** BitmapFont coverage: Latin-1 + symbols render as real glyphs (not '?'),
 *  metrics match the drawn advances. */
public class FontTest {
    static int checks;
    static void check(boolean c,String w){checks++;if(!c)throw new AssertionError("FAIL "+w);
        System.out.println("ok - "+w);}

    /** Ink pattern of one char drawn at (0,0), as a comparable string. */
    static String pattern(char c){ return pattern(c,Font.getDefaultFont()); }
    static String pattern(char c,Font f){
        int w=f.charWidth(c)+2, h=f.getHeight()+2;
        int[] px=new int[w*h];
        Graphics g=new Graphics(px,w,h); g.setFont(f); g.setColor(0xFFFFFF);
        g.drawChar(c,0,0,Graphics.LEFT|Graphics.TOP);
        StringBuilder sb=new StringBuilder();
        for(int y=0;y<h;y++){ for(int x=0;x<w;x++) sb.append(px[y*w+x]!=0?'#':'.'); sb.append('/'); }
        return sb.toString();
    }
    static int ink(String pattern){ int n=0; for(char c:pattern.toCharArray()) if(c=='#')n++; return n; }

    public static void main(String[] a){
        Font f=Font.getDefaultFont();
        String q=pattern('?');
        check(ink(q)>0,"'?' fallback glyph has ink");

        // Italian text with accents + euro + star: real glyphs, real widths
        String it="Citt\u00e0 perch\u00e9 \u00e8 cos\u00ec \u20ac5 \u2605";
        int sum=0; for(char c:it.toCharArray()) sum+=f.charWidth(c);
        check(f.stringWidth(it)==sum,"stringWidth == sum of charWidth: "+sum);
        check(f.stringWidth(it)==it.length()*6,"Italian string all advance 6: "+f.stringWidth(it));
        int[] px=new int[176*16];
        Graphics g=new Graphics(px,176,16); g.setColor(0xFFFFFF);
        g.drawString(it,0,0,Graphics.LEFT|Graphics.TOP);
        int totalInk=0; for(int v:px) if(v!=0)totalInk++;
        int perChar=0;
        for(char c:it.toCharArray()){
            String p=pattern(c); perChar+=ink(p);
            if(c!=' ') check(ink(p)>0&&!p.equals(q),"glyph not '?' for U+"+Integer.toHexString(c));
        }
        check(totalInk==perChar,"drawn string ink == sum of glyph ink ("+totalInk+")");
        check(!pattern('\u00e0').equals(pattern('\u00e1')),"a-grave != a-acute");
        check(!pattern('\u00e8').equals(pattern('\u00e9')),"e-grave != e-acute");
        check(!pattern('\u00e0').equals(pattern('a')),"a-grave != a");
        check(!pattern('\u00ec').equals(pattern('i')),"i-grave != i");

        // Every Latin-1 printable: non-empty, not '?', pairwise distinct
        Set<String> seen=new HashSet<>();
        check(ink(pattern('\u00a0'))==0&&f.charWidth('\u00a0')==6,"NBSP blank, advance 6");
        for(int c=0xA1;c<=0xFF;c++){
            String p=pattern((char)c);
            check(ink(p)>0,"Latin-1 U+"+Integer.toHexString(c)+" non-empty");
            check(!p.equals(q),"Latin-1 U+"+Integer.toHexString(c)+" not '?'");
            seen.add(p);
        }
        check(seen.size()==0xFF-0xA1+1,"all 95 Latin-1 glyphs pairwise distinct: "+seen.size());

        // Common symbols beyond Latin-1
        String symbols="\u20ac\u2122\u2190\u2191\u2192\u2193\u2194\u2195"
            +"\u2665\u2605\u2606\u25cf\u25cb\u25a0\u25a1\u25b2\u25b3\u25bc\u25bd\u25c0\u25b6"
            +"\u25c6\u25c7\u2660\u2663\u2666\u266a\u266b\u2713\u2717\u2715"
            +"\u221e\u2248\u2260\u2264\u2265\u221a\u03c0\u03a9\u03b1\u03b2\u0394\u03a3\u03bb"
            +"\u2022\u2026\u2013\u2014\u2018\u2019\u201c\u201d\u2020\u2021\u2039\u203a"
            +"\u0152\u0153\u0160\u0161\u0178\u017d\u017e\u0192\u02c6\u02dc\u263a\u2639";
        Set<String> symSeen=new HashSet<>();
        for(char c:symbols.toCharArray()){
            String p=pattern(c);
            check(ink(p)>0&&!p.equals(q),"symbol U+"+Integer.toHexString(c)+" real glyph");
            symSeen.add(p);
        }
        check(symSeen.size()==symbols.length(),
              "all "+symbols.length()+" symbols pairwise distinct: "+symSeen.size());

        // Widths: narrow vs wide glyphs, substring/chars metrics
        check(f.charWidth('\u00e0')==6&&f.charWidth('\u20ac')==6&&f.charWidth('\u2605')==6,
              "narrow advances 6");
        check(f.charWidth('\u00c6')==8&&f.charWidth('\u00a9')==8&&f.charWidth('\u2190')==8,
              "wide advances 8 (AE, (c), arrow)");
        check(f.substringWidth(it,0,5)==30&&f.charsWidth(it.toCharArray(),6,6)==36,
              "substringWidth/charsWidth with accents");
        check(f.stringWidth("a\u00a0b")==18,"NBSP counted in stringWidth");

        // Fallback only for truly uncovered characters
        check(pattern('\u4e2d').equals(q)&&f.charWidth('\u4e2d')==f.charWidth('?'),
              "uncovered CJK falls back to '?'");
        check(pattern('\u0001').equals(q),"control char falls back to '?'");

        // Anchors honour the measured width, wide glyphs included
        int[] px2=new int[176*16];
        Graphics g2=new Graphics(px2,176,16); g2.setColor(0xFFFFFF);
        String s="\u00c6\u20ac5";
        g2.drawString(s,100,0,Graphics.RIGHT|Graphics.TOP);
        int minX=176,maxX=-1;
        for(int y=0;y<16;y++)for(int x=0;x<176;x++)if(px2[y*176+x]!=0){
            minX=Math.min(minX,x); maxX=Math.max(maxX,x); }
        check(maxX<100&&minX>=100-f.stringWidth(s),
              "RIGHT anchor within measured width ["+minX+".."+maxX+"] w="+f.stringWidth(s));

        // Large size scales metrics and pixels
        Font big=Font.getFont(Font.FACE_SYSTEM,Font.STYLE_PLAIN,Font.SIZE_LARGE);
        check(big.stringWidth(it)==2*f.stringWidth(it),"SIZE_LARGE stringWidth doubles");
        check(ink(pattern('\u00e0',big))==4*ink(pattern('\u00e0')),"SIZE_LARGE glyph ink x4");

        System.out.println("FontTest: "+checks+" checks passed");
    }
}

package javax.microedition.lcdui;

/** Bitmap glyphs for the LCDUI text rasterizer: 7 rows tall, column-major
 *  bits (bit0 = top row).  ASCII and Latin-1 glyphs are 5 px wide
 *  (advance 6); a few wide glyphs/symbols are 7 px wide (advance 8).
 *
 *  Provenance: the Latin-1 (U+00A0..U+00FF) and symbol tables below were
 *  generated programmatically by tools/gen_bitmap_font.py, which
 *  rasterizes the system DejaVu Sans TrueType font and area-downsamples
 *  each glyph into this cell (baseline-consistent; shifted/compressed
 *  only where accents or cedillas would leave the cell).  DejaVu fonts
 *  are under a permissive free license (Bitstream Vera / Arev
 *  derivative, https://dejavu-fonts.github.io/License.html) allowing
 *  use and redistribution of derivatives; only these tiny bitmaps are
 *  embedded, not the font.  Glyphs marked "hand-defined" were drawn by
 *  hand where rasterization was illegible/colliding at 5x7; accented
 *  letters compose a DejaVu-rasterized base letter with a hand-drawn
 *  accent mark (pure rasterization collapses grave/acute/circumflex
 *  into the same bar at this size).
 *  The ASCII table predates this and is preserved verbatim.
 */
final class BitmapFont {
    /** ASCII 32..126, 5x7, column-major bits (bit0=top). */
    static final int[][] GLYPHS = {
 {0,0,0,0,0}, //  
 {0,0,94,0,0}, // !
 {0,6,0,6,0}, // "
 {84,62,117,31,20}, // #
 {76,84,126,84,100}, // $
 {14,26,126,88,112}, // %
 {0,48,78,122,82}, // &
 {0,0,6,0,0}, // '
 {0,0,62,65,0}, // (
 {0,65,62,0,0}, // )
 {18,12,30,12,18}, // *
 {16,16,124,16,16}, // +
 {0,0,64,0,0}, // ,
 {0,16,16,0,0}, // -
 {0,0,64,0,0}, // .
 {0,112,28,2,0}, // /
 {0,60,74,66,60}, // 0
 {0,66,126,64,0}, // 1
 {0,66,98,82,76}, // 2
 {0,66,82,82,108}, // 3
 {0,48,44,126,32}, // 4
 {0,78,74,74,50}, // 5
 {0,60,86,82,114}, // 6
 {0,2,66,58,6}, // 7
 {0,108,82,82,108}, // 8
 {0,78,74,106,60}, // 9
 {0,0,72,0,0}, // :
 {0,0,72,0,0}, // ;
 {0,48,48,80,72}, // <
 {40,40,40,40,0}, // =
 {0,72,80,48,48}, // >
 {0,2,94,6,0}, // ?
 {0,120,4,52,56}, // @
 {0,96,62,62,96}, // A
 {0,126,82,82,108}, // B
 {0,60,66,66,66}, // C
 {0,126,66,66,60}, // D
 {0,126,82,82,82}, // E
 {0,126,18,18,18}, // F
 {0,60,66,82,114}, // G
 {0,126,16,16,126}, // H
 {0,66,126,66,0}, // I
 {0,64,66,126,0}, // J
 {0,126,8,52,66}, // K
 {0,126,64,64,64}, // L
 {0,126,28,28,126}, // M
 {0,126,12,48,126}, // N
 {0,60,66,66,60}, // O
 {0,126,10,10,14}, // P
 {0,60,66,66,60}, // Q
 {0,126,10,26,54}, // R
 {0,76,74,90,114}, // S
 {2,2,126,2,2}, // T
 {0,62,64,64,62}, // U
 {0,6,120,120,6}, // V
 {14,112,8,112,14}, // W
 {0,66,60,60,66}, // X
 {2,4,120,4,2}, // Y
 {0,66,114,78,66}, // Z
 {0,0,127,65,0}, // [
 {2,28,112,0,0}, // backslash
 {0,65,127,0,0}, // ]
 {4,2,2,4,0}, // ^
 {0,0,0,0,0}, // _
 {0,2,0,0,0}, // `
 {0,120,88,88,120}, // a
 {0,127,72,72,48}, // b
 {0,48,72,72,0}, // c
 {0,48,72,72,127}, // d
 {0,48,88,88,88}, // e
 {0,8,126,9,9}, // f
 {0,48,72,72,120}, // g
 {0,127,8,8,120}, // h
 {0,72,121,64,0}, // i
 {0,8,121,0,0}, // j
 {0,127,48,120,72}, // k
 {0,1,127,64,64}, // l
 {0,120,8,120,8}, // m
 {0,120,8,8,120}, // n
 {0,48,72,72,48}, // o
 {0,120,72,72,48}, // p
 {0,48,72,72,120}, // q
 {0,120,8,8,0}, // r
 {0,88,88,88,104}, // s
 {0,8,124,72,72}, // t
 {0,120,64,64,120}, // u
 {0,8,112,112,8}, // v
 {24,96,48,96,24}, // w
 {0,72,120,120,72}, // x
 {0,8,112,48,8}, // y
 {0,72,120,88,72}, // z
 {0,8,119,65,0}, // {
 {0,0,127,0,0}, // |
 {0,65,119,8,0}, // }
 {0,16,16,16,16}, // ~
};

    /** Latin-1 U+00A0..U+00FF, index = char - 0xA0. */
    static final int[][] LATIN1 = {
        {0,0,0,0,0}, // U+00A0 NBSP (DejaVu Sans raster)
        {0,0,122,0,0}, // U+00A1 ¡ (DejaVu Sans raster)
        {0,60,38,34,0}, // U+00A2 ¢ (DejaVu Sans raster)
        {0,124,94,82,0}, // U+00A3 £ (DejaVu Sans raster)
        {34,28,20,28,34}, // U+00A4 ¤ (hand-defined)
        {2,28,120,28,2}, // U+00A5 ¥ (DejaVu Sans raster)
        {0,0,119,0,0}, // U+00A6 ¦ (DejaVu Sans raster)
        {0,94,85,121,0}, // U+00A7 § (DejaVu Sans raster)
        {0,2,0,2,0}, // U+00A8 ¨ (DejaVu Sans raster)
        {62,65,93,85,85,65,62}, // U+00A9 © (hand-defined)
        {0,28,22,30,0}, // U+00AA ª (DejaVu Sans raster)
        {8,20,42,20,34}, // U+00AB « (hand-defined)
        {2,2,2,2,14}, // U+00AC ¬ (hand-defined)
        {0,8,8,8,0}, // U+00AD ­ (hand-defined)
        {62,65,125,85,93,97,62}, // U+00AE ® (hand-defined)
        {0,2,2,2,0}, // U+00AF ¯ (DejaVu Sans raster)
        {0,4,10,4,0}, // U+00B0 ° (DejaVu Sans raster)
        {72,72,124,72,72}, // U+00B1 ± (DejaVu Sans raster)
        {0,16,26,4,0}, // U+00B2 ² (DejaVu Sans raster)
        {0,16,22,14,0}, // U+00B3 ³ (DejaVu Sans raster)
        {0,4,6,2,0}, // U+00B4 ´ (hand-defined)
        {126,48,32,30,0}, // U+00B5 µ (DejaVu Sans raster)
        {0,14,127,63,0}, // U+00B6 ¶ (DejaVu Sans raster)
        {0,0,8,0,0}, // U+00B7 · (hand-defined)
        {0,0,80,112,0}, // U+00B8 ¸ (hand-defined)
        {0,0,30,0,0}, // U+00B9 ¹ (DejaVu Sans raster)
        {0,30,18,30,0}, // U+00BA º (DejaVu Sans raster)
        {34,20,42,20,8}, // U+00BB » (hand-defined)
        {2,78,48,24,38,48,112}, // U+00BC ¼ (DejaVu Sans raster)
        {2,78,32,24,70,104,80}, // U+00BD ½ (DejaVu Sans raster)
        {18,94,40,24,38,48,112}, // U+00BE ¾ (DejaVu Sans raster)
        {0,112,94,64,0}, // U+00BF ¿ (DejaVu Sans raster)
        {64,57,47,58,64}, // U+00C0 À (DejaVu Sans body + hand accent)
        {64,58,47,57,64}, // U+00C1 Á (DejaVu Sans body + hand accent)
        {64,58,45,58,64}, // U+00C2 Â (DejaVu Sans body + hand accent)
        {66,57,45,58,67}, // U+00C3 Ã (DejaVu Sans body + hand accent)
        {64,57,44,57,64}, // U+00C4 Ä (DejaVu Sans body + hand accent)
        {64,59,45,59,64}, // U+00C5 Å (DejaVu Sans body + hand accent)
        {96,56,38,126,90,74,74}, // U+00C6 Æ (DejaVu Sans raster)
        {30,19,97,97,17}, // U+00C7 Ç (DejaVu Sans raster)
        {0,125,87,86,0}, // U+00C8 È (DejaVu Sans body + hand accent)
        {0,126,87,85,0}, // U+00C9 É (DejaVu Sans body + hand accent)
        {0,126,85,86,0}, // U+00CA Ê (DejaVu Sans body + hand accent)
        {2,125,85,86,3}, // U+00CB Ë (DejaVu Sans body + hand accent)
        {0,1,127,2,0}, // U+00CC Ì (DejaVu Sans body + hand accent)
        {0,2,127,1,0}, // U+00CD Í (DejaVu Sans body + hand accent)
        {0,2,125,2,0}, // U+00CE Î (DejaVu Sans body + hand accent)
        {2,1,125,2,3}, // U+00CF Ï (DejaVu Sans body + hand accent)
        {124,126,66,66,60}, // U+00D0 Ð (DejaVu Sans raster)
        {126,29,57,98,127}, // U+00D1 Ñ (DejaVu Sans body + hand accent)
        {56,69,71,70,56}, // U+00D2 Ò (DejaVu Sans body + hand accent)
        {56,70,71,69,56}, // U+00D3 Ó (DejaVu Sans body + hand accent)
        {56,70,69,70,56}, // U+00D4 Ô (DejaVu Sans body + hand accent)
        {58,69,69,70,59}, // U+00D5 Õ (DejaVu Sans body + hand accent)
        {56,69,68,69,56}, // U+00D6 Ö (DejaVu Sans body + hand accent)
        {68,40,16,40,68}, // U+00D7 × (DejaVu Sans raster)
        {124,114,90,102,62}, // U+00D8 Ø (DejaVu Sans raster)
        {60,125,67,126,60}, // U+00D9 Ù (DejaVu Sans body + hand accent)
        {60,126,67,125,60}, // U+00DA Ú (DejaVu Sans body + hand accent)
        {60,126,65,126,60}, // U+00DB Û (DejaVu Sans body + hand accent)
        {62,125,65,126,63}, // U+00DC Ü (DejaVu Sans body + hand accent)
        {0,14,123,13,0}, // U+00DD Ý (DejaVu Sans body + hand accent)
        {124,126,36,60,0}, // U+00DE Þ (DejaVu Sans raster)
        {124,126,94,118,32}, // U+00DF ß (DejaVu Sans raster)
        {0,105,91,122,0}, // U+00E0 à (DejaVu Sans body + hand accent)
        {0,106,91,121,0}, // U+00E1 á (DejaVu Sans body + hand accent)
        {0,106,89,122,0}, // U+00E2 â (DejaVu Sans body + hand accent)
        {2,105,89,122,3}, // U+00E3 ã (DejaVu Sans body + hand accent)
        {0,105,88,121,0}, // U+00E4 ä (DejaVu Sans body + hand accent)
        {0,107,89,123,0}, // U+00E5 å (DejaVu Sans body + hand accent)
        {116,84,120,84,88}, // U+00E6 æ (DejaVu Sans raster)
        {0,30,98,98,0}, // U+00E7 ç (DejaVu Sans raster)
        {0,121,91,90,0}, // U+00E8 è (DejaVu Sans body + hand accent)
        {0,122,91,89,0}, // U+00E9 é (DejaVu Sans body + hand accent)
        {0,122,89,90,0}, // U+00EA ê (DejaVu Sans body + hand accent)
        {2,121,89,90,3}, // U+00EB ë (DejaVu Sans body + hand accent)
        {0,1,123,2,0}, // U+00EC ì (DejaVu Sans body + hand accent)
        {0,2,123,1,0}, // U+00ED í (DejaVu Sans body + hand accent)
        {0,2,121,2,0}, // U+00EE î (DejaVu Sans body + hand accent)
        {2,1,121,2,3}, // U+00EF ï (DejaVu Sans body + hand accent)
        {48,126,70,126,48}, // U+00F0 ð (DejaVu Sans raster)
        {2,121,9,122,3}, // U+00F1 ñ (DejaVu Sans body + hand accent)
        {0,121,75,122,0}, // U+00F2 ò (DejaVu Sans body + hand accent)
        {0,122,75,121,0}, // U+00F3 ó (DejaVu Sans body + hand accent)
        {0,122,73,122,0}, // U+00F4 ô (DejaVu Sans body + hand accent)
        {2,121,73,122,3}, // U+00F5 õ (DejaVu Sans body + hand accent)
        {0,121,72,121,0}, // U+00F6 ö (DejaVu Sans body + hand accent)
        {16,16,124,16,16}, // U+00F7 ÷ (DejaVu Sans raster)
        {88,124,84,124,28}, // U+00F8 ø (DejaVu Sans raster)
        {0,121,67,122,0}, // U+00F9 ù (DejaVu Sans body + hand accent)
        {0,122,67,121,0}, // U+00FA ú (DejaVu Sans body + hand accent)
        {0,122,65,122,0}, // U+00FB û (DejaVu Sans body + hand accent)
        {2,121,65,122,3}, // U+00FC ü (DejaVu Sans body + hand accent)
        {0,78,115,13,0}, // U+00FD ý (DejaVu Sans body + hand accent)
        {127,127,34,62,8}, // U+00FE þ (DejaVu Sans raster)
        {0,77,112,13,0}, // U+00FF ÿ (DejaVu Sans body + hand accent)
    };

    /** Symbol characters covered by SYMBOLS, same order. */
    static final String SYMBOL_CHARS = "€™←↑→↓↔↕♥★☆●○■□▲△▼▽◀▶◆◇♠♣♦♪♫✓✗✕∞≈≠≤≥√πΩαβΔΣλ•…–—‘’“”†‡‹›ŒœŠšŸŽžƒˆ˜☺☹";
    /** Common symbols, parallel to SYMBOL_CHARS. */
    static final int[][] SYMBOLS = {
        {24,60,90,74,66}, // U+20AC € (DejaVu Sans raster)
        {2,14,2,0,14,4,14}, // U+2122 ™ (hand-defined)
        {0,8,28,42,8,8,8}, // U+2190 ← (hand-defined)
        {0,0,4,126,4,0,0}, // U+2191 ↑ (DejaVu Sans raster)
        {8,8,8,42,28,8,0}, // U+2192 → (hand-defined)
        {0,0,32,126,32,0,0}, // U+2193 ↓ (DejaVu Sans raster)
        {28,62,8,8,8,62,28}, // U+2194 ↔ (hand-defined)
        {0,0,36,126,36,0,0}, // U+2195 ↕ (DejaVu Sans raster)
        {30,62,124,62,30}, // U+2665 ♥ (DejaVu Sans raster)
        {8,120,60,120,8}, // U+2605 ★ (DejaVu Sans raster)
        {40,28,10,28,40}, // U+2606 ☆ (hand-defined)
        {60,126,126,126,60}, // U+25CF ● (DejaVu Sans raster)
        {60,66,66,66,60}, // U+25CB ○ (DejaVu Sans raster)
        {126,126,126,126,126}, // U+25A0 ■ (DejaVu Sans raster)
        {126,66,66,66,126}, // U+25A1 □ (DejaVu Sans raster)
        {96,120,126,120,96}, // U+25B2 ▲ (DejaVu Sans raster)
        {96,88,70,88,96}, // U+25B3 △ (DejaVu Sans raster)
        {6,30,126,30,6}, // U+25BC ▼ (DejaVu Sans raster)
        {6,26,98,26,6}, // U+25BD ▽ (DejaVu Sans raster)
        {8,24,60,60,126}, // U+25C0 ◀ (DejaVu Sans raster)
        {126,60,60,24,8}, // U+25B6 ▶ (DejaVu Sans raster)
        {24,60,126,60,24}, // U+25C6 ◆ (DejaVu Sans raster)
        {24,36,66,36,24}, // U+25C7 ◇ (DejaVu Sans raster)
        {24,92,126,92,24}, // U+2660 ♠ (hand-defined)
        {24,94,126,94,24}, // U+2663 ♣ (hand-defined)
        {16,60,126,60,16}, // U+2666 ♦ (DejaVu Sans raster)
        {0,64,126,4,0}, // U+266A ♪ (DejaVu Sans raster)
        {32,32,3,66,126}, // U+266B ♫ (DejaVu Sans raster)
        {32,32,24,12,0}, // U+2713 ✓ (DejaVu Sans raster)
        {96,54,28,60,2}, // U+2717 ✗ (DejaVu Sans raster)
        {36,60,24,60,36}, // U+2715 ✕ (DejaVu Sans raster)
        {56,40,48,40,56}, // U+221E ∞ (DejaVu Sans raster)
        {40,40,40,48,40}, // U+2248 ≈ (DejaVu Sans raster)
        {40,104,56,40,40}, // U+2260 ≠ (DejaVu Sans raster)
        {88,88,88,104,100}, // U+2264 ≤ (DejaVu Sans raster)
        {100,104,88,88,88}, // U+2265 ≥ (DejaVu Sans raster)
        {8,56,112,12,1}, // U+221A √ (DejaVu Sans raster)
        {0,124,12,124,64}, // U+03C0 π (DejaVu Sans raster)
        {124,98,2,98,124}, // U+03A9 Ω (DejaVu Sans raster)
        {56,76,76,120,64}, // U+03B1 α (DejaVu Sans raster)
        {126,127,37,63,0}, // U+03B2 β (DejaVu Sans raster)
        {96,124,70,124,96}, // U+0394 Δ (DejaVu Sans raster)
        {0,102,90,66,0}, // U+03A3 Σ (DejaVu Sans raster)
        {64,114,30,112,64}, // U+03BB λ (DejaVu Sans raster)
        {0,24,24,24,0}, // U+2022 • (DejaVu Sans raster)
        {64,0,64,0,64}, // U+2026 … (DejaVu Sans raster)
        {0,16,16,16,0}, // U+2013 – (DejaVu Sans raster)
        {16,16,16,16,16,16,16}, // U+2014 — (DejaVu Sans raster)
        {0,2,6,0,0}, // U+2018 ‘ (hand-defined)
        {0,0,6,2,0}, // U+2019 ’ (hand-defined)
        {0,4,0,6,0}, // U+201C “ (DejaVu Sans raster)
        {0,6,0,6,0}, // U+201D ” (DejaVu Sans raster)
        {0,4,127,4,0}, // U+2020 † (DejaVu Sans raster)
        {0,36,127,36,0}, // U+2021 ‡ (DejaVu Sans raster)
        {0,8,20,34,0}, // U+2039 ‹ (hand-defined)
        {0,34,20,8,0}, // U+203A › (hand-defined)
        {60,70,66,126,90,74,74}, // U+0152 Œ (DejaVu Sans raster)
        {120,68,76,120,84,84,88}, // U+0153 œ (DejaVu Sans raster)
        {0,93,86,117,0}, // U+0160 Š (DejaVu Sans body + hand accent)
        {0,89,122,105,0}, // U+0161 š (DejaVu Sans body + hand accent)
        {0,13,120,13,0}, // U+0178 Ÿ (DejaVu Sans body + hand accent)
        {64,101,86,77,68}, // U+017D Ž (DejaVu Sans body + hand accent)
        {0,105,122,89,0}, // U+017E ž (DejaVu Sans body + hand accent)
        {0,64,127,3,0}, // U+0192 ƒ (DejaVu Sans raster)
        {0,4,2,4,0}, // U+02C6 ˆ (hand-defined)
        {4,2,2,4,6}, // U+02DC ˜ (hand-defined)
        {62,117,97,117,62}, // U+263A ☺ (DejaVu Sans raster)
        {62,85,81,85,62}, // U+2639 ☹ (DejaVu Sans raster)
    };

    private BitmapFont() {}

    /** Glyph columns for c, or the '?' glyph if c is not covered. */
    static int[] glyph(char c) {
        if (c >= 32 && c < 127) return GLYPHS[c - 32];
        if (c >= 0xA0 && c <= 0xFF) return LATIN1[c - 0xA0];
        if (c == '\t') return GLYPHS[0];            // tab: blank
        int i = SYMBOL_CHARS.indexOf(c);
        return i >= 0 ? SYMBOLS[i] : GLYPHS['?' - 32];
    }

    /** True if c has a real glyph (not the '?' fallback). */
    static boolean hasGlyph(char c) {
        return (c >= 32 && c < 127) || (c >= 0xA0 && c <= 0xFF)
            || c == '\t' || SYMBOL_CHARS.indexOf(c) >= 0;
    }

    /** Horizontal advance in pixels at scale 1 (glyph width + 1 spacing). */
    static int advance(char c) { return glyph(c).length + 1; }
}

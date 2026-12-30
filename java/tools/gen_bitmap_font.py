#!/usr/bin/env python3
"""Generate the Latin-1 + symbol glyph tables in BitmapFont.java.

Provenance: glyphs are rasterized programmatically from the system
DejaVu Sans TrueType font (/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf)
with Pillow, then area-downsampled into the 5x7 (some symbols 7x7)
column-major bitmap cell used by the LCDUI Graphics rasterizer.
DejaVu fonts are distributed under a permissive free license
(Bitstream Vera / Arev derivative; see
https://dejavu-fonts.github.io/License.html) which allows use,
copying and redistribution of derivative works.  Only the resulting
tiny bitmaps are embedded; the font file itself is not redistributed.

The original ASCII 32..126 table in BitmapFont.java is preserved
verbatim (extracted and re-emitted) so existing rendering/metrics
do not change.  A few glyphs that rasterize illegibly at 5x7 are
hand-defined in OVERRIDES below (marked as such in the output).

Usage:
    python3 tools/gen_bitmap_font.py           # rewrite BitmapFont.java
    python3 tools/gen_bitmap_font.py --proof   # print ASCII-art proof + dup report
"""
import re
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

FONT_PATH = "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
SIZE = 200                 # render size (px per em) before downsampling
CELL_H = 7                 # glyph cell height in pixels (rows 0..6)
SCALE = 7.8
BASELINE = 7.0
THRESHOLD = 0.28

# Glyphs rendered 7 px wide (advance 8) instead of 5 (advance 6):
# too wide/detailed to stay legible squeezed into 5 columns.
WIDE = set("Æ¼½¾©®Œœ™←↑→↓↔↕—")

# Common symbols beyond Latin-1: currency, arrows, geometric shapes,
# suits/music, math, typographic punctuation (Windows-1252 printables),
# Latin Extended-A letters used by neighbouring European languages.
SYMBOLS = (
    "€™←↑→↓↔↕♥★☆●○■□▲△▼▽◀▶◆◇♠♣♦♪♫✓✗✕"
    "∞≈≠≤≥√πΩαβΔΣλ•…–—‘’“”†‡‹›ŒœŠšŸŽžƒˆ˜☺☹"
)


# Hand-defined glyphs (rows of '#'/' ', top row first) for characters
# whose DejaVu rasterization is illegible or collides with another
# glyph at this size (verified against --proof output).
OVERRIDES = {
    "¤": [".....", "#...#", ".###.", ".#.#.", ".###.", "#...#", "....."],
    "«": [".....", "..#.#", ".#.#.", "#.#..", ".#.#.", "..#.#", "....."],
    "»": [".....", "#.#..", ".#.#.", "..#.#", ".#.#.", "#.#..", "....."],
    "¬": [".....", "#####", "....#", "....#", ".....", ".....", "....."],
    "\u00ad": [".....", ".....", ".....", ".###.", ".....", ".....", "....."],  # soft hyphen
    "·": [".....", ".....", ".....", "..#..", ".....", ".....", "....."],
    "¸": [".....", ".....", ".....", ".....", "..##.", "...#.", "..##."],
    "´": [".....", "..##.", ".##..", ".....", ".....", ".....", "....."],
    "ˆ": [".....", "..#..", ".#.#.", ".....", ".....", ".....", "....."],
    "˜": [".....", ".##.#", "#..##", ".....", ".....", ".....", "....."],
    "‹": [".....", "...#.", "..#..", ".#...", "..#..", "...#.", "....."],
    "›": [".....", ".#...", "..#..", "...#.", "..#..", ".#...", "....."],
    "‘": [".....", ".##..", "..#..", ".....", ".....", ".....", "....."],
    "’": [".....", "..##.", "..#..", ".....", ".....", ".....", "....."],
    "☆": [".....", "..#..", ".#.#.", "#####", ".#.#.", "#...#", "....."],
    "♠": [".....", "..#..", ".###.", "#####", "#####", "..#..", ".###."],
    "♣": [".....", ".###.", ".###.", "#####", "#####", "..#..", ".###."],
    "©": [".#####.", "#.....#", "#.###.#", "#.#...#", "#.###.#", "#.....#", ".#####."],
    "®": [".#####.", "#.....#", "#.###.#", "#.#.#.#", "#.###.#", "#.#..##", ".#####."],
    "™": [".......", "###.#.#", ".#..###", ".#..#.#", ".......", ".......", "......."],
    "←": [".......", "...#...", "..#....", ".######", "..#....", "...#...", "......."],
    "→": [".......", "...#...", "....#..", "######.", "....#..", "...#...", "......."],
    "↔": [".......", ".#...#.", "##...##", "#######", "##...##", ".#...#.", "......."],
}

# Accented letters: DejaVu rasterization collapses grave/acute/
# circumflex into the same vertical bar at 5x7, so these are composed
# programmatically instead: the base letter is rasterized from DejaVu
# Sans fitted into the body rows (caps 2..6, lowercase 3..6) and a
# hand-drawn 2-row accent mark is stamped into rows 0..1.
ACCENT_MARKS = {
    "grave":      [".##..", "..##."],
    "acute":      ["..##.", ".##.."],
    "circumflex": ["..#..", ".#.#."],
    "tilde":      [".##.#", "#..##"],
    "diaeresis":  [".#.#.", "....."],
    "ring":       [".###.", ".#.#."],
    "caron":      [".#.#.", "..#.."],
}
# char -> (base letter, accent, body top row)
ACCENTED = {}
for _chars, _base, _top in [
        ("ÀÁÂÃÄÅ", "A", 2), ("ÈÉÊË", "E", 2), ("ÌÍÎÏ", "I", 2),
        ("ÒÓÔÕÖ", "O", 2), ("ÙÚÛÜ", "U", 2),
        ("àáâãäå", "a", 3), ("èéêë", "e", 3), ("ìíîï", "ı", 3),
        ("òóôõö", "o", 3), ("ùúûü", "u", 3)]:
    for _ch, _mark in zip(_chars, ["grave", "acute", "circumflex",
                                   "tilde", "diaeresis", "ring"]):
        ACCENTED[_ch] = (_base, _mark, _top)
ACCENTED.update({
    "Ý": ("Y", "acute", 2), "Ÿ": ("Y", "diaeresis", 2),
    "Ñ": ("N", "tilde", 2), "Š": ("S", "caron", 2),
    "Ž": ("Z", "caron", 2),
    "ý": ("y", "acute", 2), "ÿ": ("y", "diaeresis", 2),
    "ñ": ("n", "tilde", 3), "š": ("s", "caron", 3),
    "ž": ("z", "caron", 3),
})


def render_mask(ch):
    """Return (mask ndarray float 0..1, bbox in em coords) for one char.

    Em coordinates: x right, y up, origin on the baseline at the
    glyph's left origin.  bbox = (x_min, y_min, x_max, y_max).
    """
    font = ImageFont.truetype(FONT_PATH, SIZE)
    img = Image.new("L", (SIZE * 3, SIZE * 3), 0)
    d = ImageDraw.Draw(img)
    ox, oy = SIZE, SIZE * 2          # origin: left, baseline
    d.text((ox, oy), ch, font=font, fill=255, anchor="ls")
    a = np.asarray(img, dtype=np.float64) / 255.0
    ys, xs = np.nonzero(a > 0.02)
    if len(xs) == 0:
        return a, None
    bbox = ((xs.min() - ox) / SIZE, (oy - ys.max() - 1) / SIZE,
            (xs.max() + 1 - ox) / SIZE, (oy - ys.min()) / SIZE)
    return a, bbox


def rasterize(ch, width):
    """Rasterize ch into a width x CELL_H boolean grid (rows top-first)."""
    if ch in OVERRIDES:
        rows = OVERRIDES[ch]
        assert len(rows) == CELL_H and all(len(r) == width for r in rows), ch
        return np.array([[c == "#" for c in r] for r in rows])
    if ch in ACCENTED:
        base, mark, body_top = ACCENTED[ch]
        grid = fit_body(base, width, body_top)
        for y, row in enumerate(ACCENT_MARKS[mark]):
            for x, c in enumerate(row):
                if c == "#":
                    grid[y, x] = True
        return grid
    a, bbox = render_mask(ch)
    if bbox is None:                       # e.g. no-break space
        return np.zeros((CELL_H, width), dtype=bool)
    x0, y0, x1, y1 = bbox
    # Horizontal: global scale, compressed only if the glyph is too wide;
    # bbox centred in the cell.
    sx = min(SCALE, width / (x1 - x0)) if x1 > x0 else SCALE
    cx_src = (x0 + x1) / 2.0
    # Vertical: global scale + baseline, shifted/compressed only when the
    # glyph would leave the cell (accents above, cedilla/descenders below).
    sy = SCALE
    top = BASELINE - y1 * sy
    bottom = BASELINE - y0 * sy
    if bottom - top > CELL_H - 0.1:
        sy = (CELL_H - 0.1) / (y1 - y0)
        top, bottom = 0.05, CELL_H - 0.05
    elif top < 0.05:
        bottom += 0.05 - top
        top = 0.05
    elif bottom > CELL_H - 0.05:
        top -= bottom - (CELL_H - 0.05)
        bottom = CELL_H - 0.05
    # Source-pixel rectangle that maps onto the whole target cell.
    # Cell x in [0,width] <- em x = cx_src + (cell_x - width/2)/sx
    # Cell y in [0,CELL_H] <- em y = y1 - (cell_y - top)/sy
    ox, oy = SIZE, SIZE * 2
    return downsample(a, width,
                      ox + (cx_src - (width / 2.0) / sx) * SIZE,
                      oy - (y1 + top / sy) * SIZE,
                      ox + (cx_src + (width / 2.0) / sx) * SIZE,
                      oy - (y1 - (CELL_H - top) / sy) * SIZE)


def fit_body(ch, width, top):
    """Rasterize base letter ch fitted into rows top..CELL_H-1."""
    a, bbox = render_mask(ch)
    x0, y0, x1, y1 = bbox
    height = CELL_H - top
    scale = min(height / (y1 - y0), width / (x1 - x0))
    left = (width - (x1 - x0) * scale) / 2.0
    top_off = top + (height - (y1 - y0) * scale) / 2.0
    ox, oy = SIZE, SIZE * 2
    # em_x(cell_x) = x0 + (cell_x-left)/scale
    # em_y(cell_y) = y1 - (cell_y-top_off)/scale
    return downsample(a, width,
                      ox + (x0 - left / scale) * SIZE,
                      oy - (y1 + top_off / scale) * SIZE,
                      ox + (x0 + (width - left) / scale) * SIZE,
                      oy - (y1 - (CELL_H - top_off) / scale) * SIZE)


def downsample(a, width, src_x0, src_y0, src_x1, src_y1):
    """Area-average downsample of mask a over the source rectangle
    onto a width x CELL_H grid (exact box filter via integral image)."""
    integral = np.zeros((a.shape[0] + 1, a.shape[1] + 1))
    integral[1:, 1:] = np.cumsum(np.cumsum(a, axis=0), axis=1)

    def box_sum(xa, ya, xb, yb):
        xa, ya = max(0.0, xa), max(0.0, ya)
        xb, yb = min(float(a.shape[1]), xb), min(float(a.shape[0]), yb)
        if xb <= xa or yb <= ya:
            return 0.0
        # bilinear interpolation of the integral image at fractional edges
        def integ(x, y):
            xi, yi = int(x), int(y)
            fx, fy = x - xi, y - yi
            xi = min(xi, a.shape[1] - 1)
            yi = min(yi, a.shape[0] - 1)
            return (integral[yi, xi] * (1 - fx) * (1 - fy)
                    + integral[yi, xi + 1] * fx * (1 - fy)
                    + integral[yi + 1, xi] * (1 - fx) * fy
                    + integral[yi + 1, xi + 1] * fx * fy)
        return integ(xb, yb) - integ(xa, yb) - integ(xb, ya) + integ(xa, ya)

    grid = np.zeros((CELL_H, width), dtype=bool)
    pw = (src_x1 - src_x0) / width
    ph = (src_y1 - src_y0) / CELL_H
    for ty in range(CELL_H):
        for tx in range(width):
            cov = box_sum(src_x0 + tx * pw, src_y0 + ty * ph,
                          src_x0 + (tx + 1) * pw, src_y0 + (ty + 1) * ph)
            grid[ty, tx] = cov / (pw * ph) >= THRESHOLD
    return grid


def columns(grid):
    """Boolean grid (rows top-first) -> column-major ints, bit0 = top."""
    return [int(sum(int(grid[y, x]) << y for y in range(CELL_H)))
            for x in range(grid.shape[1])]


def glyph_for(ch):
    width = 7 if ch in WIDE else 5
    return columns(rasterize(ch, width))


def all_glyphs():
    latin1 = [(chr(c), glyph_for(chr(c))) for c in range(0xA0, 0x100)]
    symbols = [(ch, glyph_for(ch)) for ch in SYMBOLS]
    return latin1, symbols


def proof():
    latin1, symbols = all_glyphs()
    seen = {}
    dups = []
    for name, glyphs in (("LATIN-1", latin1), ("SYMBOLS", symbols)):
        print(f"===== {name} =====")
        for ch, cols in glyphs:
            key = tuple(cols)
            if key in seen and any(cols):
                dups.append((seen[key], ch))
            seen.setdefault(key, ch)
            print(f"U+{ord(ch):04X} {ch!r} width={len(cols)} cols={cols}")
            for y in range(CELL_H):
                print("  " + "".join("#" if (c >> y) & 1 else "." for c in cols))
    print("DUPLICATES:", dups)
    empty = [ch for ch, cols in latin1 + symbols if not any(cols)]
    print("EMPTY:", [f"U+{ord(c):04X}" for c in empty])


def java_table(name, glyphs, comment):
    lines = [f"    /** {comment} */",
             f"    static final int[][] {name} = {{"]
    for ch, cols in glyphs:
        src = ("hand-defined" if ch in OVERRIDES else
               "DejaVu Sans body + hand accent" if ch in ACCENTED else
               "DejaVu Sans raster")
        label = "NBSP" if ch == "\u00a0" else ch
        lines.append("        {" + ",".join(str(c) for c in cols)
                     + f"}}, // U+{ord(ch):04X} {label} ({src})")
    lines.append("    };")
    return "\n".join(lines)


def main():
    if "--proof" in sys.argv:
        proof()
        return
    here = Path(__file__).resolve().parent.parent
    path = here / "src/javax/microedition/lcdui/BitmapFont.java"
    old = path.read_text(encoding="utf-8")
    m = re.search(r"static final int\[\]\[\] GLYPHS = \{.*?\n\};", old, re.S)
    if not m:
        sys.exit("ASCII GLYPHS table not found in BitmapFont.java")
    ascii_table = m.group(0)
    latin1, symbols = all_glyphs()
    symbol_chars = "".join(ch for ch, _ in symbols)
    out = f'''package javax.microedition.lcdui;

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
final class BitmapFont {{
    /** ASCII 32..126, 5x7, column-major bits (bit0=top). */
    {ascii_table}

{java_table("LATIN1", latin1, "Latin-1 U+00A0..U+00FF, index = char - 0xA0.")}

    /** Symbol characters covered by SYMBOLS, same order. */
    static final String SYMBOL_CHARS = "{symbol_chars}";
{java_table("SYMBOLS", symbols, "Common symbols, parallel to SYMBOL_CHARS.")}

    private BitmapFont() {{}}

    /** Glyph columns for c, or the '?' glyph if c is not covered. */
    static int[] glyph(char c) {{
        if (c >= 32 && c < 127) return GLYPHS[c - 32];
        if (c >= 0xA0 && c <= 0xFF) return LATIN1[c - 0xA0];
        if (c == '\\t') return GLYPHS[0];            // tab: blank
        int i = SYMBOL_CHARS.indexOf(c);
        return i >= 0 ? SYMBOLS[i] : GLYPHS['?' - 32];
    }}

    /** True if c has a real glyph (not the '?' fallback). */
    static boolean hasGlyph(char c) {{
        return (c >= 32 && c < 127) || (c >= 0xA0 && c <= 0xFF)
            || c == '\\t' || SYMBOL_CHARS.indexOf(c) >= 0;
    }}

    /** Horizontal advance in pixels at scale 1 (glyph width + 1 spacing). */
    static int advance(char c) {{ return glyph(c).length + 1; }}
}}
'''
    path.write_text(out, encoding="utf-8")
    print(f"wrote {path}: {len(latin1)} Latin-1 + {len(symbols)} symbol glyphs")


if __name__ == "__main__":
    main()

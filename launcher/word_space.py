#!/usr/bin/env python3
"""Words that stand apart: gives assets/manrope.ttf a wider space, and touches nothing else in it.

Manrope's own space is 0.20 of the letter size, so on a TV "27 December" ran together. This makes the normal space and
the one that doesn't break 0.26, at every weight. The change is in NOTICE, as the font's licence (OFL 1.1) asks.

  python3 word_space.py                the font in assets, changed in place (again on a changed one: nothing happens)
  python3 word_space.py <from> <to>    another copy, for instance a new version of the font
"""
import struct
import sys
from pathlib import Path

SHARE = 0.26
SPACES = (0x20, 0xA0)


def u16(b, o): return struct.unpack(">H", b[o:o + 2])[0]
def u32(b, o): return struct.unpack(">I", b[o:o + 4])[0]


def tables(b):
    """name -> (where its line in the list is, where it starts, how long)"""
    return {b[12 + 16 * i:16 + 16 * i].decode("ascii"): (12 + 16 * i, u32(b, 20 + 16 * i), u32(b, 24 + 16 * i)) for i in range(u16(b, 4))}


def glyph(b, cmap, char):
    """The glyph for a character, from the font's Windows Unicode list (format 4)."""
    for i in range(u16(b, cmap + 2)):
        if (u16(b, cmap + 4 + 8 * i), u16(b, cmap + 6 + 8 * i)) != (3, 1): continue
        s = cmap + u32(b, cmap + 8 + 8 * i)
        if u16(b, s) != 4: continue
        n = u16(b, s + 6) // 2
        for k in range(n):
            if char > u16(b, s + 14 + 2 * k): continue
            first, delta, at = u16(b, s + 16 + 2 * n + 2 * k), u16(b, s + 16 + 4 * n + 2 * k), s + 16 + 6 * n + 2 * k
            if char < first: return 0
            if u16(b, at) == 0: return (char + delta) & 0xFFFF
            g = u16(b, at + u16(b, at) + 2 * (char - first))
            return (g + delta) & 0xFFFF if g else 0
    return 0


def checksum(b):
    b = bytes(b) + b"\0" * (-len(b) % 4)
    return sum(struct.unpack(">%dI" % (len(b) // 4), b)) & 0xFFFFFFFF


def widen(font, share=SHARE):
    """The same font with its spaces this wide (a share of the letter size)."""
    b = bytearray(font)
    t = tables(b)
    size, own = u16(b, t["head"][1] + 18), u16(b, t["hhea"][1] + 34)  # units in a letter size; glyphs with a width of their own
    for char in SPACES:
        g = glyph(b, t["cmap"][1], char)
        if not 0 < g < own: raise SystemExit("no space of its own in this font: U+%04X" % char)
        struct.pack_into(">H", b, t["hmtx"][1] + 4 * g, round(size * share))
    line, start, length = t["hmtx"]
    struct.pack_into(">I", b, line + 4, checksum(b[start:start + length]))
    head = t["head"][1]
    struct.pack_into(">I", b, head + 8, 0)
    struct.pack_into(">I", b, head + 8, (0xB1B0AFBA - checksum(b)) & 0xFFFFFFFF)
    return bytes(b)


if __name__ == "__main__":
    here = str(Path(__file__).resolve().parent / "assets/manrope.ttf")
    src, dst = (sys.argv[1:3] if len(sys.argv) == 3 else (here, here))
    old = Path(src).read_bytes()
    new = widen(old)
    if new != old or dst != src: Path(dst).write_bytes(new)
    print("%d bytes changed" % sum(a != c for a, c in zip(old, new)))

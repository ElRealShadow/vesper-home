#!/usr/bin/env python3
"""The letter of big names: makes assets/book.ttf from STIX Two Text (SIL OFL 1.1), which comes with every Mac.

One weight, and the letters of Latin, Greek and Cyrillic: 128 KB instead of 419. It's drawn 6.5% larger, as it looks
smaller than Manrope at the same size, and a line of it is as high as one of Manrope's, so nothing on a page moves when
a name changes letter. The change is in NOTICE. Needs hb-subset (brew install harfbuzz).

  python3 book_letter.py /System/Library/Fonts/Supplemental/STIXTwoText.ttf
"""
import struct
import subprocess
import sys
from pathlib import Path

from word_space import checksum, tables, u16

ASSETS = Path(__file__).resolve().parent / "assets"
LETTERS = "20-7E,A0-24F,2B0-36F,370-3FF,400-52F,1E00-1EFF,2010-2027,2030-203A,20AC,2116,2122,2212"
WEIGHT, LARGER = 500, 1.065


def fitted(font, beside):
    """The same letters, larger, with the line of another font."""
    b, o = bytearray(font), tables(beside)
    t = tables(b)
    size = round(u16(b, t["head"][1] + 18) / LARGER)
    up, down, gap = struct.unpack_from(">hhh", beside, o["hhea"][1] + 4)
    line = [round(v * size / u16(beside, o["head"][1] + 18)) for v in (up, down, gap)]
    struct.pack_into(">H", b, t["head"][1] + 18, size)
    struct.pack_into(">hhh", b, t["hhea"][1] + 4, *line)
    struct.pack_into(">hhh", b, t["OS/2"][1] + 68, *line)
    struct.pack_into(">I", b, t["head"][1] + 8, 0)
    for at, start, length in t.values(): struct.pack_into(">I", b, at + 4, checksum(b[start:start + length]))
    struct.pack_into(">I", b, t["head"][1] + 8, (0xB1B0AFBA - checksum(b)) & 0xFFFFFFFF)
    return bytes(b)


if __name__ == "__main__":
    out = ASSETS / "book.ttf"
    subprocess.run(["hb-subset", sys.argv[1], "--unicodes=" + LETTERS, "--variations=wght=%d" % WEIGHT, "--output-file=" + str(out)], check=True)
    out.write_bytes(fitted(out.read_bytes(), (ASSETS / "manrope.ttf").read_bytes()))
    print("%s, %d bytes" % (out, out.stat().st_size))

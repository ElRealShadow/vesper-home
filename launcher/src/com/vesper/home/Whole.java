package com.vesper.home;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/** Small files that are there whole, or not at all (1.10.1): the key for the TV's own debugging, a profile photo. */
final class Whole {
    private Whole() {}

    /** Written beside the one that's there, and swapped when it's done: a TV that loses power halfway keeps the old one. */
    static synchronized void write(File f, byte[] d) throws IOException {
        File next = new File(f.getPath() + ".new");
        try {
            try (FileOutputStream o = new FileOutputStream(next)) {
                o.write(d);
                o.getFD().sync();
            }
            if (!next.renameTo(f)) throw new IOException("rename");
        } finally {
            next.delete(); // gone already when all went well
        }
    }
}

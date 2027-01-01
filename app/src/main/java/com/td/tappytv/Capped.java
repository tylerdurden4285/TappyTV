package com.td.tappytv;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Stops reading when a download is far bigger or slower than it should be, so a broken or hostile source cannot fill the TV. */
final class Capped extends FilterInputStream {
    static final class TooBig extends IOException {
        TooBig() { super("The download is too big"); }
    }

    private final long end;
    private long left;

    Capped(InputStream in, long most, long seconds) {
        super(in);
        left = most;
        end = System.nanoTime() + seconds * 1_000_000_000L;
    }

    @Override public int read() throws IOException {
        int b = super.read();
        if (b >= 0) count(1);
        return b;
    }

    @Override public int read(byte[] to, int from, int length) throws IOException {
        int n = super.read(to, from, length);
        if (n > 0) count(n);
        return n;
    }

    private void count(int n) throws IOException {
        left -= n;
        if (left < 0) throw new TooBig();
        if (System.nanoTime() - end > 0) throw new IOException("The download is too slow");
    }
}

package com.lerun.mock;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

public class OsmPbf {

    public interface H {
        

        boolean wantNode(double lat, double lng);

        void node(long id, double lat, double lng);

        

        void way(long id, long[] refs, int nrefs, String hw);

        void progress(long read, long total);
    }

    private static final int MAX_BLOB = 32 * 1024 * 1024;

    public static void read(File f, H h) throws IOException {
        long total = f.length();
        InputStream raw = new BufferedInputStream(new FileInputStream(f), 1 << 16);
        CountingInputStream in = new CountingInputStream(raw, total, h);
        byte[] lenBuf = new byte[4];
        try {
            while (true) {
                if (!readFully(in, lenBuf, 4)) {
                    break;
                }
                int len = ((lenBuf[0] & 0xff) << 24) | ((lenBuf[1] & 0xff) << 16)
                        | ((lenBuf[2] & 0xff) << 8) | (lenBuf[3] & 0xff);
                if (len <= 0 || len > 64 * 1024) {
                    break;
                }
                byte[] hdr = new byte[len];
                if (!readFully(in, hdr, len)) {
                    break;
                }
                String type = null;
                int datasize = -1;
                Cursor c = new Cursor(hdr, 0, len);
                while (c.has()) {
                    int tag = c.varint32();
                    int fld = tag >>> 3;
                    int wt = tag & 7;
                    if (fld == 1 && wt == 2) {
                        int n = c.len();
                        type = new String(hdr, c.pos, n, "UTF-8");
                        c.pos += n;
                    } else if (fld == 3 && wt == 0) {
                        datasize = c.varint32();
                    } else {
                        c.skip(wt);
                    }
                }
                if (datasize <= 0 || datasize > MAX_BLOB) {
                    break;
                }
                byte[] blob = new byte[datasize];
                if (!readFully(in, blob, datasize)) {
                    break;
                }
                if (type == null) {
                    continue;
                }
                byte[] data = inflate(blob);
                if (data == null) {
                    continue;
                }
                if ("OSMData".equals(type)) {
                    parseBlock(data, h);
                }
            }
        } finally {
            try {
                raw.close();
            } catch (Throwable ignored) {
            }
        }
    }

    

    private static byte[] inflate(byte[] blob) {
        Cursor c = new Cursor(blob, 0, blob.length);
        byte[] zdata = null;
        int rawSize = -1;
        while (c.has()) {
            int tag = c.varint32();
            int fld = tag >>> 3;
            int wt = tag & 7;
            if (fld == 1 && wt == 2) {
                int n = c.len();
                byte[] out = new byte[n];
                System.arraycopy(blob, c.pos, out, 0, n);
                c.pos += n;
                return out;
            } else if (fld == 2 && wt == 0) {
                rawSize = c.varint32();
            } else if (fld == 3 && wt == 2) {
                int n = c.len();
                zdata = new byte[n];
                System.arraycopy(blob, c.pos, zdata, 0, n);
                c.pos += n;
            } else {
                c.skip(wt);
            }
        }
        if (zdata == null) {
            return null;
        }
        try {
            java.util.zip.Inflater inf = new java.util.zip.Inflater();
            inf.setInput(zdata);
            if (rawSize > 0 && rawSize < (64 << 20)) {
                byte[] out = new byte[rawSize];
                int got = 0;
                while (got < rawSize && !inf.finished()) {
                    int n = inf.inflate(out, got, rawSize - got);
                    if (n == 0) {
                        if (inf.needsInput() || inf.needsDictionary()) {
                            break;
                        }
                    }
                    got += n;
                }
                inf.end();
                if (got == rawSize) {
                    return out;
                }
                byte[] cut = new byte[got];
                System.arraycopy(out, 0, cut, 0, got);
                return cut;
            }
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream(zdata.length * 4);
            byte[] buf = new byte[1 << 16];
            while (!inf.finished()) {
                int n = inf.inflate(buf);
                if (n == 0) {
                    if (inf.needsInput() || inf.needsDictionary()) {
                        break;
                    }
                }
                bo.write(buf, 0, n);
            }
            inf.end();
            return bo.toByteArray();
        } catch (Throwable t) {
            return null;
        }
    }

    private static int out_off(byte[] a, int p) {
        return p;
    }

    

    private static void parseBlock(byte[] d, H h) {
        Cursor c = new Cursor(d, 0, d.length);
        byte[] stBuf = null;
        int stOff = 0, stLen = 0;
        java.util.ArrayList<int[]> groups = new java.util.ArrayList<int[]>();
        int granularity = 100;
        long latOff = 0, lonOff = 0;

        while (c.has()) {
            int tag = c.varint32();
            int fld = tag >>> 3;
            int wt = tag & 7;
            if (fld == 1 && wt == 2) {
                int n = c.len();
                stBuf = d;
                stOff = c.pos;
                stLen = n;
                c.pos += n;
            } else if (fld == 2 && wt == 2) {
                int n = c.len();
                groups.add(new int[]{c.pos, n});
                c.pos += n;
            } else if (fld == 17 && wt == 0) {
                granularity = c.varint32();
            } else if (fld == 19 && wt == 0) {
                latOff = c.varint64();
            } else if (fld == 20 && wt == 0) {
                lonOff = c.varint64();
            } else {
                c.skip(wt);
            }
        }
        if (stBuf == null || groups.isEmpty()) {
            return;
        }
        String[] strings = parseStringTable(stBuf, stOff, stLen);

        for (int i = 0; i < groups.size(); i++) {
            int[] g = groups.get(i);
            parseGroup(d, g[0], g[1], strings, granularity, latOff, lonOff, h);
        }
    }

    private static String[] parseStringTable(byte[] d, int off, int len) {
        java.util.ArrayList<String> list = new java.util.ArrayList<String>();
        Cursor c = new Cursor(d, off, off + len);
        while (c.has()) {
            int tag = c.varint32();
            int fld = tag >>> 3;
            int wt = tag & 7;
            if (fld == 1 && wt == 2) {
                int n = c.len();
                list.add(new String(d, c.pos, n, java.nio.charset.Charset.forName("UTF-8")));
                c.pos += n;
            } else {
                c.skip(wt);
            }
        }
        return list.toArray(new String[0]);
    }

    private static void parseGroup(byte[] d, int off, int len, String[] st,
                                   int gran, long latOff, long lonOff, H h) {
        Cursor c = new Cursor(d, off, off + len);
        while (c.has()) {
            int tag = c.varint32();
            int fld = tag >>> 3;
            int wt = tag & 7;
            if (fld == 2 && wt == 2) {          
                int n = c.len();
                parseDense(d, c.pos, n, st, gran, latOff, lonOff, h);
                c.pos += n;
            } else if (fld == 1 && wt == 2) {   
                int n = c.len();
                parseNode(d, c.pos, n, st, gran, latOff, lonOff, h);
                c.pos += n;
            } else if (fld == 3 && wt == 2) {   
                int n = c.len();
                parseWay(d, c.pos, n, st, h);
                c.pos += n;
            } else {
                c.skip(wt);
            }
        }
    }

    private static void parseNode(byte[] d, int off, int len, String[] st,
                                  int gran, long latOff, long lonOff, H h) {
        Cursor c = new Cursor(d, off, off + len);
        long id = 0;
        long rawLat = 0, rawLng = 0;
        while (c.has()) {
            int tag = c.varint32();
            int fld = tag >>> 3;
            int wt = tag & 7;
            if (fld == 1 && wt == 0) {
                id = c.zigzag64();
            } else if (fld == 8 && wt == 0) {
                rawLat = c.zigzag64();
            } else if (fld == 9 && wt == 0) {
                rawLng = c.zigzag64();
            } else {
                c.skip(wt);
            }
        }
        double lat = 1e-9 * (latOff + gran * rawLat);
        double lng = 1e-9 * (lonOff + gran * rawLng);
        if (h.wantNode(lat, lng)) {
            h.node(id, lat, lng);
        }
    }

    private static void parseDense(byte[] d, int off, int len, String[] st,
                                   int gran, long latOff, long lonOff, H h) {
        Cursor c = new Cursor(d, off, off + len);
        long[] ids = new long[64];
        long[] lats = new long[64];
        long[] lngs = new long[64];
        int n = 0;
        while (c.has()) {
            int tag = c.varint32();
            int fld = tag >>> 3;
            int wt = tag & 7;
            if (fld == 1 && wt == 2) {
                int blen = c.len();
                int end = c.pos + blen;
                n = 0;
                long prev = 0;
                while (c.pos < end) {
                    prev += c.zigzag64();
                    if (n == ids.length) {
                        ids = grow(ids);
                        lats = grow(lats);
                        lngs = grow(lngs);
                    }
                    ids[n++] = prev;
                }
            } else if (fld == 8 && wt == 2) {
                int blen = c.len();
                int end = c.pos + blen;
                int k = 0;
                long prev = 0;
                while (c.pos < end) {
                    prev += c.zigzag64();
                    if (k < lats.length) {
                        lats[k++] = prev;
                    }
                }
            } else if (fld == 9 && wt == 2) {
                int blen = c.len();
                int end = c.pos + blen;
                int k = 0;
                long prev = 0;
                while (c.pos < end) {
                    prev += c.zigzag64();
                    if (k < lngs.length) {
                        lngs[k++] = prev;
                    }
                }
            } else {
                c.skip(wt);
            }
        }
        for (int i = 0; i < n; i++) {
            double lat = 1e-9 * (latOff + gran * lats[i]);
            double lng = 1e-9 * (lonOff + gran * lngs[i]);
            if (h.wantNode(lat, lng)) {
                h.node(ids[i], lat, lng);
            }
        }
    }

    private static long[] grow(long[] a) {
        long[] b = new long[a.length * 2];
        System.arraycopy(a, 0, b, 0, a.length);
        return b;
    }

    private static void parseWay(byte[] d, int off, int len, String[] st, H h) {
        Cursor c = new Cursor(d, off, off + len);
        long id = 0;
        int hwIdx = -2;
        long[] refs = new long[32];
        int nrefs = 0;

        while (c.has()) {
            int tag = c.varint32();
            int fld = tag >>> 3;
            int wt = tag & 7;
            if (fld == 1 && wt == 0) {
                id = c.varint64();
            } else if (fld == 2 && wt == 2) {
                int blen = c.len();
                int end = c.pos + blen;
                int k = 0;
                while (c.pos < end) {
                    int idx = c.varint32();
                    if (k == 0 && idx < st.length && "highway".equals(st[idx])) {
                        hwIdx = -1;
                    } else if (k == 1 && hwIdx == -1) {
                        hwIdx = idx;
                    }
                    k++;
                }
            } else if (fld == 8 && wt == 2) {
                int blen = c.len();
                int end = c.pos + blen;
                long prev = 0;
                while (c.pos < end) {
                    prev += c.zigzag64();
                    if (nrefs == refs.length) {
                        long[] b = new long[refs.length * 2];
                        System.arraycopy(refs, 0, b, 0, refs.length);
                        refs = b;
                    }
                    refs[nrefs++] = prev;
                }
            } else {
                c.skip(wt);
            }
        }
        if (hwIdx >= 0 && hwIdx < st.length && nrefs >= 2) {
            h.way(id, refs, nrefs, st[hwIdx]);
        }
    }

    private static boolean readFully(InputStream in, byte[] b, int n) throws IOException {
        int got = 0;
        while (got < n) {
            int r = in.read(b, got, n - got);
            if (r < 0) {
                return false;
            }
            got += r;
        }
        return true;
    }

    

    private static class CountingInputStream extends InputStream {
        private final InputStream in;
        private final long total;
        private final H h;
        private long read;
        private long mark;

        CountingInputStream(InputStream in, long total, H h) {
            this.in = in;
            this.total = total;
            this.h = h;
        }

        public int read() throws IOException {
            int c = in.read();
            if (c >= 0) {
                read++;
                tick();
            }
            return c;
        }

        public int read(byte[] b, int off, int len) throws IOException {
            int n = in.read(b, off, len);
            if (n > 0) {
                read += n;
                tick();
            }
            return n;
        }

        private void tick() {
            if (read - mark > (2 << 20)) {
                mark = read;
                if (h != null) {
                    h.progress(read, total);
                }
            }
        }
    }

    private static class Cursor {
        final byte[] d;
        int pos;
        final int end;

        Cursor(byte[] d, int start, int end) {
            this.d = d;
            this.pos = start;
            this.end = end;
        }

        boolean has() {
            return pos < end;
        }

        int varint32() {
            int result = 0;
            int shift = 0;
            while (shift < 64) {
                int b = d[pos++] & 0xff;
                result |= (b & 0x7f) << shift;
                if ((b & 0x80) == 0) {
                    return result;
                }
                shift += 7;
            }
            return result;
        }

        long varint64() {
            long result = 0;
            int shift = 0;
            while (shift < 64) {
                int b = d[pos++] & 0xff;
                result |= (long) (b & 0x7f) << shift;
                if ((b & 0x80) == 0) {
                    return result;
                }
                shift += 7;
            }
            return result;
        }

        long zigzag64() {
            long v = varint64();
            return (v >>> 1) ^ -(v & 1);
        }

        int len() {
            return varint32();
        }

        void skip(int wt) {
            switch (wt) {
                case 0:
                    varint64();
                    break;
                case 1:
                    pos += 8;
                    break;
                case 2: {
                    int n = varint32();
                    pos += n;
                    break;
                }
                case 5:
                    pos += 4;
                    break;
                default:
                    pos = end;
            }
            if (pos > end) {
                pos = end;
            }
        }
    }
}

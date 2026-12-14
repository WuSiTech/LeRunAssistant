package com.lerun.mock;

import android.content.Context;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TileFetch {

    public interface Sink {
        void onTile(String id, String base64);
    }

    private static final String TPL =
            "https://webrd0%S.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=1&style=8&x=%x&y=%y&z=%z";

    private static ExecutorService pool;
    private static Sink sink;

    public static synchronized void init(Sink s) {
        sink = s;
        if (pool == null) {
            pool = Executors.newFixedThreadPool(6);
        }
    }

    public static File dir(Context c) {
        File d = new File(c.getCacheDir(), "tiles");
        if (!d.exists()) {
            d.mkdirs();
        }
        return d;
    }

    public static void request(final Context ctx, final String id, final int z, final int x, final int y) {
        if (pool == null) {
            init(null);
        }
        pool.execute(new Runnable() {
            public void run() {
                String b64 = null;
                try {
                    b64 = get(ctx, z, x, y);
                } catch (Throwable ignored) {
                }
                Sink s = sink;
                if (s != null) {
                    s.onTile(id, b64);
                }
            }
        });
    }

    private static String get(Context ctx, int z, int x, int y) throws Exception {
        File f = new File(new File(new File(dir(ctx), "" + z), "" + x), y + ".png");
        if (!f.exists() || f.length() < 200) {
            File pd = f.getParentFile();
            if (pd != null && !pd.exists()) {
                pd.mkdirs();
            }
            byte[] data = download(z, x, y);
            if (data == null || data.length < 200) {
                return null;
            }
            FileOutputStream o = new FileOutputStream(f);
            o.write(data);
            o.close();
        }
        byte[] raw = readAll(f);
        if (raw == null || raw.length < 200) {
            return null;
        }
        return "data:image/png;base64," + Base64.encodeToString(raw, Base64.NO_WRAP);
    }

    private static byte[] download(int z, int x, int y) {
        for (int s = 1; s <= 4; s++) {
            HttpURLConnection c = null;
            try {
                String u = TPL.replace("%S", "" + s).replace("%x", "" + x)
                        .replace("%y", "" + y).replace("%z", "" + z);
                c = (HttpURLConnection) new URL(u).openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(12000);
                c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) LeRun/1.0");
                c.setRequestProperty("Referer", "https://www.amap.com/");
                if (c.getResponseCode() != 200) {
                    continue;
                }
                return readAll(c.getInputStream());
            } catch (Throwable ignored) {
            } finally {
                if (c != null) {
                    try {
                        c.disconnect();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        return null;
    }

    private static byte[] readAll(InputStream in) throws Exception {
        if (in == null) {
            return null;
        }
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            bo.write(buf, 0, n);
        }
        in.close();
        return bo.toByteArray();
    }

    private static byte[] readAll(File f) {
        try {
            FileInputStream in = new FileInputStream(f);
            byte[] b = readAll(in);
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    public static long cacheSize(Context c) {
        return size(dir(c));
    }

    private static long size(File d) {
        long s = 0;
        File[] fs = d.listFiles();
        if (fs == null) {
            return 0;
        }
        for (File f : fs) {
            s += f.isDirectory() ? size(f) : f.length();
        }
        return s;
    }

    public static void clear(Context c) {
        del(dir(c));
    }

    private static void del(File d) {
        File[] fs = d.listFiles();
        if (fs != null) {
            for (File f : fs) {
                if (f.isDirectory()) {
                    del(f);
                } else {
                    f.delete();
                }
            }
        }
    }
}

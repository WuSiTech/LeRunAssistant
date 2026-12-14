package com.lerun.mock;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class RouteStore {

    public static final String PREF = "lerun";
    public static final String KEY_SEL = "selected_route";

    public static class Route {
        public String name;
        public List<double[]> pts = new ArrayList<double[]>();
        public double length;
    }

    private RouteStore() {
    }

    private static File dir(Context c) {
        File d = new File(c.getFilesDir(), "routes");
        if (!d.exists()) {
            d.mkdirs();
        }
        return d;
    }

    public static String safeName(String n) {
        if (n == null) {
            return "route";
        }
        String s = n.trim().replaceAll("[\\\\/:*?\"<>|]", "_");
        if (s.length() == 0) {
            s = "route";
        }
        if (s.length() > 24) {
            s = s.substring(0, 24);
        }
        return s;
    }

    public static boolean save(Context c, String name, List<double[]> pts) {
        try {
            JSONArray arr = new JSONArray();
            for (double[] p : pts) {
                JSONArray one = new JSONArray();
                one.put(p[0]);
                one.put(p[1]);
                arr.put(one);
            }
            JSONObject o = new JSONObject();
            o.put("name", name);
            o.put("pts", arr);
            File f = new File(dir(c), safeName(name) + ".json");
            FileOutputStream fos = new FileOutputStream(f);
            OutputStreamWriter w = new OutputStreamWriter(fos, "UTF-8");
            w.write(o.toString());
            w.flush();
            w.close();
            fos.close();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static Route load(Context c, String name) {
        try {
            File f = new File(dir(c), safeName(name) + ".json");
            if (!f.exists()) {
                return null;
            }
            String s = readAll(f);
            JSONObject o = new JSONObject(s);
            Route r = new Route();
            r.name = o.optString("name", name);
            JSONArray arr = o.optJSONArray("pts");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONArray one = arr.getJSONArray(i);
                    r.pts.add(new double[]{one.getDouble(0), one.getDouble(1)});
                }
            }
            r.length = Geo.length(r.pts);
            return r;
        } catch (Throwable t) {
            return null;
        }
    }

    public static List<Route> list(Context c) {
        List<Route> out = new ArrayList<Route>();
        File[] fs = dir(c).listFiles();
        if (fs == null) {
            return out;
        }
        Arrays.sort(fs);
        for (File f : fs) {
            if (!f.getName().endsWith(".json")) {
                continue;
            }
            String nm = f.getName().substring(0, f.getName().length() - 5);
            Route r = load(c, nm);
            if (r != null && r.pts.size() >= 2) {
                out.add(r);
            }
        }
        return out;
    }

    public static void remove(Context c, String name) {
        try {
            new File(dir(c), safeName(name) + ".json").delete();
            if (name != null && name.equals(selectedName(c))) {
                setSelected(c, null);
            }
        } catch (Throwable ignored) {
        }
    }

    public static String selectedName(Context c) {
        SharedPreferences sp = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        return sp.getString(KEY_SEL, null);
    }

    public static void setSelected(Context c, String name) {
        SharedPreferences sp = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        sp.edit().putString(KEY_SEL, name).apply();
    }

    public static Route selected(Context c) {
        String n = selectedName(c);
        if (n == null) {
            return null;
        }
        return load(c, n);
    }

    private static String readAll(File f) throws Exception {
        BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) {
            sb.append(line);
        }
        br.close();
        return sb.toString();
    }
}

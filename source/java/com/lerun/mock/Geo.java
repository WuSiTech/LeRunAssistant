package com.lerun.mock;

import java.util.ArrayList;
import java.util.List;

public final class Geo {

    private static final double PI = 3.1415926535897932384626;
    private static final double AXIS = 6378245.0;
    private static final double EE = 0.00669342162296594323;

    private Geo() {
    }

    public static boolean outOfChina(double lat, double lng) {
        return lng < 72.004 || lng > 137.8347 || lat < 0.8293 || lat > 55.8271;
    }

    private static double transformLat(double x, double y) {
        double ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y
                + 0.2 * Math.sqrt(Math.abs(x));
        ret += (20.0 * Math.sin(6.0 * x * PI) + 20.0 * Math.sin(2.0 * x * PI)) * 2.0 / 3.0;
        ret += (20.0 * Math.sin(y * PI) + 40.0 * Math.sin(y / 3.0 * PI)) * 2.0 / 3.0;
        ret += (160.0 * Math.sin(y / 12.0 * PI) + 320 * Math.sin(y * PI / 30.0)) * 2.0 / 3.0;
        return ret;
    }

    private static double transformLng(double x, double y) {
        double ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y
                + 0.1 * Math.sqrt(Math.abs(x));
        ret += (20.0 * Math.sin(6.0 * x * PI) + 20.0 * Math.sin(2.0 * x * PI)) * 2.0 / 3.0;
        ret += (20.0 * Math.sin(x * PI) + 40.0 * Math.sin(x / 3.0 * PI)) * 2.0 / 3.0;
        ret += (150.0 * Math.sin(x / 12.0 * PI) + 300.0 * Math.sin(x / 30.0 * PI)) * 2.0 / 3.0;
        return ret;
    }

    public static double[] wgs2gcj(double lat, double lng) {
        if (outOfChina(lat, lng)) {
            return new double[]{lat, lng};
        }
        double dLat = transformLat(lng - 105.0, lat - 35.0);
        double dLng = transformLng(lng - 105.0, lat - 35.0);
        double radLat = lat / 180.0 * PI;
        double magic = Math.sin(radLat);
        magic = 1 - EE * magic * magic;
        double sqrtMagic = Math.sqrt(magic);
        dLat = (dLat * 180.0) / ((AXIS * (1 - EE)) / (magic * sqrtMagic) * PI);
        dLng = (dLng * 180.0) / (AXIS / sqrtMagic * Math.cos(radLat) * PI);
        return new double[]{lat + dLat, lng + dLng};
    }

    public static double[] gcj2wgs(double glat, double glng) {
        if (outOfChina(glat, glng)) {
            return new double[]{glat, glng};
        }
        double lat = glat;
        double lng = glng;
        for (int i = 0; i < 8; i++) {
            double[] g = wgs2gcj(lat, lng);
            lat -= (g[0] - glat);
            lng -= (g[1] - glng);
        }
        return new double[]{lat, lng};
    }

    public static double distance(double lat1, double lng1, double lat2, double lng2) {
        double r = 6371000.0;
        double la1 = lat1 * PI / 180.0;
        double la2 = lat2 * PI / 180.0;
        double dLa = (lat2 - lat1) * PI / 180.0;
        double dLo = (lng2 - lng1) * PI / 180.0;
        double h = Math.sin(dLa / 2) * Math.sin(dLa / 2)
                + Math.cos(la1) * Math.cos(la2) * Math.sin(dLo / 2) * Math.sin(dLo / 2);
        return 2 * r * Math.asin(Math.min(1.0, Math.sqrt(h)));
    }

    public static double bearing(double lat1, double lng1, double lat2, double lng2) {
        double la1 = lat1 * PI / 180.0;
        double la2 = lat2 * PI / 180.0;
        double dLo = (lng2 - lng1) * PI / 180.0;
        double y = Math.sin(dLo) * Math.cos(la2);
        double x = Math.cos(la1) * Math.sin(la2) - Math.sin(la1) * Math.cos(la2) * Math.cos(dLo);
        double b = Math.atan2(y, x) * 180.0 / PI;
        return (b + 360.0) % 360.0;
    }

    public static double length(List<double[]> pts) {
        if (pts == null || pts.size() < 2) {
            return 0;
        }
        double d = 0;
        for (int i = 1; i < pts.size(); i++) {
            double[] a = pts.get(i - 1);
            double[] b = pts.get(i);
            d += distance(a[0], a[1], b[0], b[1]);
        }
        return d;
    }

    

    public static List<double[]> densify(List<double[]> src, double step) {
        List<double[]> out = new ArrayList<double[]>();
        if (src == null || src.size() < 2 || step <= 0) {
            return out;
        }
        int n = src.size();
        double[] cum = new double[n];
        cum[0] = 0;
        for (int i = 1; i < n; i++) {
            cum[i] = cum[i - 1] + distance(src.get(i - 1)[0], src.get(i - 1)[1],
                    src.get(i)[0], src.get(i)[1]);
        }
        double total = cum[n - 1];
        out.add(new double[]{src.get(0)[0], src.get(0)[1]});
        int seg = 1;
        for (double d = step; d < total - step * 0.35; d += step) {
            while (seg < n - 1 && cum[seg] < d) {
                seg++;
            }
            double segLen = cum[seg] - cum[seg - 1];
            double t = segLen < 1e-9 ? 0 : (d - cum[seg - 1]) / segLen;
            double[] a = src.get(seg - 1);
            double[] b = src.get(seg);
            out.add(new double[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t});
        }
        double[] last = src.get(n - 1);
        double[] tail = out.get(out.size() - 1);
        if (distance(tail[0], tail[1], last[0], last[1]) < step * 0.5) {
            out.set(out.size() - 1, new double[]{last[0], last[1]});
        } else {
            out.add(new double[]{last[0], last[1]});
        }
        return out;
    }
}

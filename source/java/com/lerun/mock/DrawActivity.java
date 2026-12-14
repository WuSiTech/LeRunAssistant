package com.lerun.mock;

import android.app.Activity;
import android.location.Location;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class DrawActivity extends Activity {

    private WebView web;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        try {
            setContentView(R.layout.activity_draw);
        } catch (Throwable t) {
            finish();
            return;
        }
        web = (WebView) findViewById(R.id.web);
        try {
            WebSettings s = web.getSettings();
            s.setJavaScriptEnabled(true);
            s.setDomStorageEnabled(true);
            s.setAllowFileAccess(true);
            try {
                s.setAllowFileAccessFromFileURLs(true);
                s.setAllowUniversalAccessFromFileURLs(true);
            } catch (Throwable ignored) {
            }
            s.setLoadWithOverviewMode(true);
            s.setUseWideViewPort(true);
        } catch (Throwable ignored) {
        }
        TileFetch.init(new TileFetch.Sink() {
            public void onTile(String id, String base64) {
                jsCb2("__tile", id, base64);
            }
        });
        web.addJavascriptInterface(new Bridge(), "Lerun");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                return true;
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                try {
                    double[] p = centerGcj();
                    
                    List<LpApi.Point> cl = ClockStore.loadPoints(DrawActivity.this);
                    if (cl != null && !cl.isEmpty()) {
                        p = new double[]{cl.get(0).lat, cl.get(0).lng};
                    }
                    v.evaluateJavascript("init(" + p[0] + "," + p[1] + ",17)", null);
                } catch (Throwable ignored) {
                }
            }
        });
        try {
            web.loadUrl("file:///android_asset/draw/index.html");
        } catch (Throwable t) {
            toast("地图加载失败：" + t);
            finish();
        }
    }

    private double[] centerGcj() {
        double[] def = new double[]{39.9087, 116.3975};   
        try {
            LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
            if (lm == null) {
                return def;
            }
            Location best = null;
            try {
                best = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            } catch (Throwable ignored) {
            }
            if (best == null) {
                try {
                    best = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
                } catch (Throwable ignored) {
                }
            }
            if (best == null) {
                return def;
            }
            return Geo.wgs2gcj(best.getLatitude(), best.getLongitude());
        } catch (Throwable t) {
            return def;
        }
    }

    private void toast(String s) {
        try {
            Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
    }

    private static List<double[]> parsePts(JSONArray arr) throws Exception {
        List<double[]> pts = new ArrayList<double[]>();
        for (int i = 0; i < arr.length(); i++) {
            JSONArray one = arr.getJSONArray(i);
            pts.add(new double[]{one.getDouble(0), one.getDouble(1)});
        }
        return pts;
    }

    private void jsCb2(final String fn, final String a, final String b) {
        runOnUiThread(new Runnable() {
            public void run() {
                try {
                    WebView v = web;
                    if (v == null) return;
                    v.evaluateJavascript("window." + fn + " && window." + fn + "("
                            + JSONObject.quote(a) + "," + JSONObject.quote(b == null ? "" : b) + ")", null);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private void jsCb(final String fn, final String json) {
        if (fn == null || json == null) {
            return;
        }
        runOnUiThread(new Runnable() {
            public void run() {
                try {
                    WebView v = web;
                    if (v == null) {
                        return;
                    }
                    v.evaluateJavascript(
                            "window." + fn + " && window." + fn + "(" + JSONObject.quote(json) + ")",
                            null);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    public class Bridge {

        

        @JavascriptInterface
        public String clocks() {
            try {
                List<LpApi.Point> list = ClockStore.loadPoints(DrawActivity.this);
                JSONArray a = new JSONArray();
                for (LpApi.Point p : list) {
                    JSONObject o = new JSONObject();
                    o.put("lat", p.lat);
                    o.put("lng", p.lng);
                    o.put("name", p.name);
                    o.put("id", p.id);
                    a.put(o);
                }
                return a.toString();
            } catch (Throwable t) {
                return "[]";
            }
        }

        @JavascriptInterface
        public void toast(final String s) {
            runOnUiThread(new Runnable() {
                public void run() {
                    DrawActivity.this.toast(s);
                }
            });
        }

        @JavascriptInterface
        public void close() {
            runOnUiThread(new Runnable() {
                public void run() {
                    finish();
                }
            });
        }

        

        @JavascriptInterface
        public String locate() {
            try {
                double[] p = centerGcj();
                if (p == null) {
                    return "";
                }
                return p[0] + "," + p[1];
            } catch (Throwable t) {
                return "";
            }
        }

        

        @JavascriptInterface
        public void tile(final String id, final int z, final int x, final int y) {
            TileFetch.request(DrawActivity.this, id, z, x, y);
        }

        @JavascriptInterface
        public void save(final String json) {
            runOnUiThread(new Runnable() {
                public void run() {
                    try {
                        JSONObject o = new JSONObject(json);
                        String name = o.optString("name", "路线");
                        JSONArray arr = o.getJSONArray("pts");
                        List<double[]> pts = new ArrayList<double[]>();
                        for (int i = 0; i < arr.length(); i++) {
                            JSONArray one = arr.getJSONArray(i);
                            pts.add(new double[]{one.getDouble(0), one.getDouble(1)});
                        }
                        if (pts.size() < 3) {
                            toast("至少需要 3 个点");
                            return;
                        }
                        if (RouteStore.save(DrawActivity.this, name, pts)) {
                            RouteStore.setSelected(DrawActivity.this, name);
                            toast("已保存：" + name + "　" + Math.round(Geo.length(pts)) + " m");
                            finish();
                        } else {
                            toast("保存失败");
                        }
                    } catch (Throwable t) {
                        toast("数据异常：" + t.getMessage());
                    }
                }
            });
        }
    }

    @Override
    public void onBackPressed() {
        try {
            if (web != null) {
                web.stopLoading();
                web.destroy();
                web = null;
            }
        } catch (Throwable ignored) {
        }
        super.onBackPressed();
    }
}

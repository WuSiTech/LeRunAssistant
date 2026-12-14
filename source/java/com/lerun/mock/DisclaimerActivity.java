package com.lerun.mock;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

public class DisclaimerActivity extends Activity {

    private static final int REQ_LOC = 2001;

    private LinearLayout envBox;
    private Button btnAgree;
    private Button btnFix;
    private List<EnvCheck.Item> items;
    private boolean envOk;
    private boolean busy;

    @Override
    protected void onCreate(Bundle b) {
        HookDeploy.selfCheckAsync(this);
        super.onCreate(b);
        Perms.ensure(this);
        try {
            setContentView(R.layout.activity_disclaimer);
        } catch (Throwable t) {
            finish();
            return;
        }

        TextView tv = (TextView) findViewById(R.id.tvBody);
        tv.setText(DISCLAIMER);
        tv.setTextColor(Color.parseColor("#E8EDF5"));

        envBox = (LinearLayout) findViewById(R.id.envBox);
        btnAgree = (Button) findViewById(R.id.btnAgree);
        btnFix = (Button) findViewById(R.id.btnFix);

        btnAgree.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (!EnvCheck.hasLocationPermission(DisclaimerActivity.this)) {
                    
                    askPermissionOrSkip();
                    return;
                }
                goStart();
            }
        });

        if (btnFix != null) {
            btnFix.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    oneKeyFix();
                }
            });
        }
        refreshEnv();
        handleDebug();
    }

    private void handleDebug() {
        try {
            String cmd = getIntent() == null ? null : getIntent().getStringExtra("do");
            if (cmd == null) {
                return;
            }
            if (cmd.contains("deploy")) {
                new Thread(new Runnable() {
                    public void run() {
                        String r;
                        try {
                            r = HookDeploy.install(DisclaimerActivity.this);
                        } catch (Throwable t) {
                            java.io.StringWriter sw = new java.io.StringWriter();
                            t.printStackTrace(new java.io.PrintWriter(sw));
                            r = "EX " + sw.toString();
                        }
                        writeLog("deploy => " + r);
                    }
                }).start();
            }
        } catch (Throwable ignored) {
        }
    }

    private void writeLog(String s) {
        try {
            java.io.File f = new java.io.File(getFilesDir(), "debug.log");
            java.io.FileOutputStream o = new java.io.FileOutputStream(f, true);
            o.write((System.currentTimeMillis() + " " + s + "\n").getBytes("UTF-8"));
            o.close();
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!busy) {
            refreshEnv();
        }
    }

    

    

    private void askPermissionOrSkip() {
        new AlertDialog.Builder(this)
                .setTitle("要不要给定位权限")
                .setMessage("「无 ROOT 模式」不需要定位权限，直接进就能用。\n\n"
                        + "只有旧的「系统模拟定位」那条路才需要精确定位 + 模拟位置授权。")
                .setPositiveButton("跳过，直接进", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        goStart();
                    }
                })
                .setNegativeButton("去授权", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        try {
                            requestPermissions(
                                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, REQ_LOC);
                        } catch (Throwable t) {
                            toast("请在系统设置里授权");
                        }
                    }
                })
                .setCancelable(false)
                .show();
    }

    private void goStart() {
        try {
            startActivity(new Intent(DisclaimerActivity.this, StartActivity.class));
        } catch (Throwable t) {
            toast("启动失败：" + t);
        }
    }

    private void oneKeyFix() {
        if (!EnvCheck.hasLocationPermission(this)) {
            try {
                requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, REQ_LOC);
            } catch (Throwable t) {
                toast("请在系统设置中授予定位权限");
            }
        }
        if (busy) {
            return;
        }
        busy = true;
        if (btnFix != null) {
            btnFix.setEnabled(false);
            btnFix.setText("正在修复…");
        }
        new Thread(new Runnable() {
            public void run() {
                final String m = EnvCheck.grantMockViaRoot(DisclaimerActivity.this);
                runOnUiThread(new Runnable() {
                    public void run() {
                        busy = false;
                        if (btnFix != null) {
                            btnFix.setEnabled(true);
                            btnFix.setText("一键修复环境");
                        }
                        toast(m);
                        refreshEnv();
                    }
                });
            }
        }).start();
    }

    private void refreshEnv() {
        if (envBox == null) {
            return;
        }
        if (envBox == null || envBox.getVisibility() == View.GONE) {
            return;
        }
        envBox.removeAllViews();
        TextView loading = new TextView(this);
        loading.setText("检测中…");
        loading.setTextColor(Color.parseColor("#8C98AB"));
        loading.setTextSize(13);
        envBox.addView(loading);

        new Thread(new Runnable() {
            public void run() {
                final List<EnvCheck.Item> r = EnvCheck.checkAll(DisclaimerActivity.this,
                        NoRootMode.isOn(DisclaimerActivity.this));
                runOnUiThread(new Runnable() {
                    public void run() {
                        items = r;
                        
                        boolean ok = true;
                        for (EnvCheck.Item it : r) {
                            if (!it.required) continue;
                            if ("Root 权限".equals(it.name)) continue;
                            if ("模拟位置授权".equals(it.name)) continue;
                            if (!it.ok) ok = false;
                        }
                        envOk = ok;
                        renderEnv();
                        applyAgree();
                    }
                });
            }
        }).start();
    }

    private void renderEnv() {
        if (envBox == null || items == null) {
            return;
        }
        envBox.removeAllViews();
        for (final EnvCheck.Item it : items) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(6), 0, dp(6));

            TextView dot = new TextView(this);
            dot.setText(it.ok ? "✔" : "✘");
            dot.setTextSize(15);
            dot.setTextColor(Color.parseColor(it.ok ? "#3CC88C" : "#FF5A3C"));
            dot.setWidth(dp(24));
            row.addView(dot);

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView name = new TextView(this);
            name.setText(it.name + (it.required ? "" : "（可选）"));
            name.setTextSize(14);
            name.setTextColor(Color.parseColor("#E8EDF5"));
            col.addView(name);

            TextView hint = new TextView(this);
            hint.setText(it.hint);
            hint.setTextSize(11);
            hint.setTextColor(Color.parseColor("#8C98AB"));
            col.addView(hint);

            row.addView(col);

            if (!it.ok && it.action != EnvCheck.ACT_NONE) {
                TextView fix = new TextView(this);
                fix.setText("去设置");
                fix.setTextSize(12);
                fix.setTextColor(Color.parseColor("#3CC88C"));
                fix.setPadding(dp(10), dp(6), dp(2), dp(6));
                fix.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        EnvCheck.openFix(DisclaimerActivity.this, it.action);
                    }
                });
                row.addView(fix);
            }
            envBox.addView(row);
        }

        TextView sum = new TextView(this);
        sum.setText(envOk ? "环境检测通过，可以进入"
                : "环境不完整，无法进入主界面");
        sum.setTextColor(Color.parseColor(envOk ? "#3CC88C" : "#FFB020"));
        sum.setTextSize(12);
        sum.setPadding(0, dp(10), 0, 0);
        envBox.addView(sum);

        if (!envOk) {
            TextView need = new TextView(this);
            need.setText("缺少：" + EnvCheck.firstMissing(items)
                    + "\n请先点上面的「一键修复环境」。\n"
                    + "如果点完还是缺（比如没有 Magisk），请联系作者 "
                    + HookDeploy.SUPPORT + " 获取对应文件");
            need.setTextColor(Color.parseColor("#FF7A5A"));
            need.setTextSize(12);
            need.setPadding(0, dp(8), 0, 0);
            envBox.addView(need);
        }
    }

    private void applyAgree() {
        if (btnAgree == null) {
            return;
        }
        btnAgree.setEnabled(true);
        btnAgree.setBackgroundResource(R.drawable.btn_primary);
        btnAgree.setTextColor(Color.parseColor("#FFFFFF"));
        btnAgree.setText("我已知晓，继续");
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private void toast(String s) {
        try {
            Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
    }

    private static final String DISCLAIMER =
            "1. 本软件（乐跑助手）仅供学术交流与个人技术研究使用。开发者不对其可用性、稳定性、"
                    + "准确性作任何承诺，也不保证其适用于任何特定用途。\n\n"
                    + "2. 使用本软件所产生的一切后果——包括但不限于账号异常、数据清零、成绩作废、"
                    + "校内处分、民事或刑事责任——均由使用者本人承担，与开发者、作者、分发者、"
                    + "传播者没有任何关系。\n\n"
                    + "3. 本软件完全免费，永久免费，不收取任何费用，也没有任何“高级版”“内部版”"
                    + "“激活码”。任何以本软件名义向你收费的人都是骗子，请立即停止付款、保留证据"
                    + "并拨打 110 报警。\n\n"
                    + "4. 请勿将本软件用于代跑、刷单等任何形式的营利行为，请勿转售、出租或二次分发。\n\n"
                    + "5. 本软件作者：b站-天罗山处。除作者本人发布的渠道外，其余来源均不受信任。\n\n"
                    + "6. 使用本软件意味着你已完整阅读、理解并自愿接受上述全部条款。若不同意，"
                    + "请立即卸载。";
}

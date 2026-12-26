package com.adshield.browser;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.VpnService;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class DashboardActivity extends Activity {
    private static final int BG = Color.parseColor("#0B1220"), CARD = Color.parseColor("#131C2E"),
            ACCENT = Color.parseColor("#3B82F6"), GREEN = Color.parseColor("#22C55E"),
            TEXT = Color.parseColor("#E6EDF7"), MUTED = Color.parseColor("#8A98B3");

    private SharedPreferences prefs;
    private final Handler h = new Handler(Looper.getMainLooper());
    private TextView power, status, sub, blockedTv, totalTv, pctTv;
    private LinearLayout recentBox;
    private FrameLayout powerRing;
    private boolean shownRunning;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("adshield", MODE_PRIVATE);
        Stats.load(prefs);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        build();
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private GradientDrawable round(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private TextView tv(String t, int sp, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(t); v.setTextSize(sp); v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(CARD, 20));
        c.setPadding(dp(18), dp(16), dp(18), dp(16));
        return c;
    }

    private LinearLayout.LayoutParams lp(int w, int hgt, float weight, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, hgt, weight);
        p.topMargin = dp(top);
        return p;
    }

    private void build() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.setFillViewport(true);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), dp(36), dp(20), dp(28));
        sv.addView(col);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView logo = tv("AdShield", 22, TEXT, true);
        head.addView(logo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView ver = tv("v2.2.1", 12, MUTED, false);
        head.addView(ver);
        col.addView(head);

        // Power button
        powerRing = new FrameLayout(this);
        power = tv("⏻", 64, Color.WHITE, false);
        power.setGravity(Gravity.CENTER);
        powerRing.addView(power, new FrameLayout.LayoutParams(-1, -1));
        powerRing.setOnClickListener(v -> toggle());
        LinearLayout.LayoutParams pp = lp(dp(168), dp(168), 0, 36);
        pp.gravity = Gravity.CENTER_HORIZONTAL;
        col.addView(powerRing, pp);

        status = tv("", 20, TEXT, true);
        status.setGravity(Gravity.CENTER);
        col.addView(status, lp(-1, -2, 0, 18));
        sub = tv("", 13, MUTED, false);
        sub.setGravity(Gravity.CENTER);
        col.addView(sub, lp(-1, -2, 0, 4));

        // Stat cards
        LinearLayout row = new LinearLayout(this);
        LinearLayout c1 = card(), c2 = card(), c3 = card();
        blockedTv = tv("0", 24, GREEN, true); c1.addView(blockedTv); c1.addView(tv("Blocked", 12, MUTED, false));
        totalTv = tv("0", 24, TEXT, true); c2.addView(totalTv); c2.addView(tv("Lookups", 12, MUTED, false));
        pctTv = tv("0%", 24, ACCENT, true); c3.addView(pctTv); c3.addView(tv("Ads share", 12, MUTED, false));
        for (LinearLayout c : new LinearLayout[]{c1, c2, c3}) {
            c.setPadding(dp(14), dp(14), dp(14), dp(14));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1f);
            p.rightMargin = c == c3 ? 0 : dp(10);
            row.addView(c, p);
        }
        col.addView(row, lp(-1, -2, 0, 28));

        // Page protection
        LinearLayout pg = card();
        pg.addView(tv("Page protection", 16, TEXT, true));
        TextView d = tv("Pop-up & click-hijack blocker, in-player and YouTube ad skipper, cookie-wall remover. These need to see the page, so they run inside AdShield's protected browser.", 13, MUTED, false);
        pg.addView(d, lp(-1, -2, 0, 6));
        TextView open = tv("Open protected browser", 14, Color.WHITE, true);
        open.setGravity(Gravity.CENTER);
        open.setBackground(round(ACCENT, 14));
        open.setPadding(0, dp(12), 0, dp(12));
        open.setOnClickListener(v -> startActivity(new Intent(this, BrowserActivity.class)));
        pg.addView(open, lp(-1, -2, 0, 14));
        col.addView(pg, lp(-1, -2, 0, 16));

        // Recent
        LinearLayout rc = card();
        rc.addView(tv("Recently blocked", 16, TEXT, true));
        rc.addView(tv("Tap a domain to allow it if something broke.", 12, MUTED, false), lp(-1, -2, 0, 2));
        recentBox = new LinearLayout(this);
        recentBox.setOrientation(LinearLayout.VERTICAL);
        rc.addView(recentBox, lp(-1, -2, 0, 8));
        col.addView(rc, lp(-1, -2, 0, 16));

        TextView tip = tv("If ads still appear in an app, turn off Private DNS in Android Settings → Network.", 12, MUTED, false);
        tip.setGravity(Gravity.CENTER);
        col.addView(tip, lp(-1, -2, 0, 16));
        TextView reset = tv("Reset statistics", 12, ACCENT, false);
        reset.setGravity(Gravity.CENTER);
        reset.setPadding(0, dp(12), 0, 0);
        reset.setOnClickListener(v -> { Stats.reset(); Stats.save(prefs); refresh(true); });
        col.addView(reset);
        setContentView(sv);
    }

    private void toggle() {
        if (AdVpnService.running) {
            startService(new Intent(this, AdVpnService.class).setAction(AdVpnService.STOP));
            h.postDelayed(() -> refresh(true), 400);
        } else {
            Intent i = VpnService.prepare(this);
            if (i != null) startActivityForResult(i, 1); else startVpn();
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent d) {
        if (req == 1 && res == RESULT_OK) startVpn();
    }

    private void startVpn() {
        startService(new Intent(this, AdVpnService.class));
        h.postDelayed(() -> refresh(true), 800);
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() { refresh(false); h.postDelayed(this, 1000); }
    };

    @Override protected void onResume() { super.onResume(); refresh(true); h.post(tick); }
    @Override protected void onPause() { super.onPause(); h.removeCallbacks(tick); Stats.save(prefs); }

    private void refresh(boolean force) {
        boolean on = AdVpnService.running;
        if (force || on != shownRunning) {
            shownRunning = on;
            powerRing.setBackground(circle(on ? GREEN : Color.parseColor("#334155")));
            status.setText(on ? "You're protected" : "Protection is off");
            sub.setText(on ? "Ads & trackers are blocked in every app" : "Tap the button to start blocking");
        }
        int blocked = Stats.blocked.get(), total = Stats.total.get();
        blockedTv.setText(fmt(blocked));
        totalTv.setText(fmt(total));
        pctTv.setText(total == 0 ? "0%" : (blocked * 100 / total) + "%");
        recentBox.removeAllViews();
        String[] r = Stats.recent(8);
        if (r.length == 0) recentBox.addView(tv(on ? "Nothing blocked yet" : "Start protection to see activity", 13, MUTED, false));
        for (String host : r) {
            TextView t = tv(host, 13, TEXT, false);
            t.setPadding(0, dp(7), 0, dp(7));
            t.setSingleLine(true);
            t.setOnClickListener(v -> { Stats.allow.add(host); Stats.save(prefs); refresh(true); });
            recentBox.addView(t);
        }
    }

    private GradientDrawable circle(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    private static String fmt(int n) { return n >= 100000 ? (n / 1000) + "k" : n >= 10000 ? String.format("%.1fk", n / 1000f) : String.valueOf(n); }
}

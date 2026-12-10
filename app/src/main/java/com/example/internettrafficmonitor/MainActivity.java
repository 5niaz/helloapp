package com.example.internettrafficmonitor;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.net.TrafficStats;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;

/** Shows device-wide network byte counters accumulated since the last reboot. */
public class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView totalValue, mobileValue, updatedValue, noteValue;
    private final Runnable refreshTask = new Runnable() {
        @Override public void run() {
            refreshCounters();
            handler.postDelayed(this, 2000);
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildScreen();
        refreshCounters();
    }

    @Override protected void onResume() {
        super.onResume();
        handler.removeCallbacks(refreshTask);
        handler.post(refreshTask);
    }

    @Override protected void onPause() {
        handler.removeCallbacks(refreshTask);
        super.onPause();
    }

    private void buildScreen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(22), dp(28), dp(22), dp(24));
        page.setBackgroundColor(Color.rgb(245, 248, 252));
        scroll.addView(page);

        TextView title = text("Internet Traffic Monitor", 25, Color.rgb(20, 52, 86), true);
        page.addView(title, matchWrap());
        TextView subtitle = text("Device network usage since last reboot", 15, Color.DKGRAY, false);
        subtitle.setPadding(0, dp(6), 0, dp(22));
        page.addView(subtitle, matchWrap());

        totalValue = addCard(page, "TOTAL DATA (Wi-Fi + mobile)");
        mobileValue = addCard(page, "MOBILE DATA");

        Button refresh = new Button(this);
        refresh.setText("Refresh now");
        refresh.setOnClickListener(v -> refreshCounters());
        LinearLayout.LayoutParams bp = matchWrap();
        bp.topMargin = dp(18);
        page.addView(refresh, bp);

        updatedValue = text("", 13, Color.GRAY, false);
        updatedValue.setGravity(Gravity.CENTER);
        updatedValue.setPadding(0, dp(12), 0, dp(6));
        page.addView(updatedValue, matchWrap());

        noteValue = text("", 13, Color.rgb(70, 82, 95), false);
        noteValue.setPadding(0, dp(14), 0, 0);
        page.addView(noteValue, matchWrap());
        setContentView(scroll);
    }

    private TextView addCard(LinearLayout parent, String heading) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(16), dp(18), dp(18));
        card.setBackgroundColor(Color.WHITE);
        LinearLayout.LayoutParams cp = matchWrap();
        cp.bottomMargin = dp(12);
        parent.addView(card, cp);

        TextView label = text(heading, 13, Color.rgb(80, 96, 112), true);
        card.addView(label, matchWrap());
        TextView value = text("Reading…", 20, Color.rgb(20, 52, 86), true);
        value.setPadding(0, dp(9), 0, 0);
        card.addView(value, matchWrap());
        return value;
    }

    private void refreshCounters() {
        long received = TrafficStats.getTotalRxBytes();
        long sent = TrafficStats.getTotalTxBytes();
        long mobileReceived = TrafficStats.getMobileRxBytes();
        long mobileSent = TrafficStats.getMobileTxBytes();

        totalValue.setText(formatPair(received, sent));
        mobileValue.setText(formatPair(mobileReceived, mobileSent));
        updatedValue.setText("Last updated: " + DateFormat.getTimeInstance(DateFormat.MEDIUM, Locale.getDefault()).format(new Date()));
        noteValue.setText("Counters are device-wide and reset when the device reboots. Android may report unavailable counters as —1. This is an estimate from system byte counters, not your carrier's billing total; tethering and some system traffic may be counted differently.");
    }

    private String formatPair(long received, long sent) {
        if (received < 0 || sent < 0) return "Unavailable on this device";
        return "Received  " + formatBytes(received) + "\nSent          " + formatBytes(sent);
    }

    private String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        String[] units = {"KB", "MB", "GB", "TB", "PB"};
        double amount = bytes;
        int unit = -1;
        do { amount /= 1024.0; unit++; } while (amount >= 1024.0 && unit < units.length - 1);
        return String.format(Locale.getDefault(), "%.2f %s", amount, units[unit]);
    }

    private TextView text(String value, int sizeSp, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(value);
        tv.setTextSize(sizeSp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(null, android.graphics.Typeface.BOLD);
        return tv;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}

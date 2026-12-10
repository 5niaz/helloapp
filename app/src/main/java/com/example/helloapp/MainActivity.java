package com.example.helloapp;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Calendar;
import java.util.Locale;

public class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView clockText, gregorianText, jalaliDateText, monthTitle;
    private LinearLayout daysGrid;
    private int viewYear, viewMonth; // Jalali month: 1..12
    private int count = 0;

    private static final String[] MONTHS = {
        "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
    };
    private static final String[] WEEKDAYS = {"ش", "ی", "د", "س", "چ", "پ", "ج"};

    private final Runnable clockTicker = new Runnable() {
        @Override public void run() {
            Calendar now = Calendar.getInstance();
            clockText.setText(toPersianDigits(String.format(Locale.US, "%02d:%02d:%02d",
                    now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), now.get(Calendar.SECOND))));
            gregorianText.setText(toPersianDigits(String.format(Locale.US, "%04d/%02d/%02d",
                    now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1, now.get(Calendar.DAY_OF_MONTH))));
            int[] j = gregorianToJalali(now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1,
                    now.get(Calendar.DAY_OF_MONTH));
            jalaliDateText.setText(toPersianDigits(j[2] + " " + MONTHS[j[1] - 1] + " " + j[0]));
            handler.postDelayed(this, 1000);
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(22), dp(18), dp(24));
        root.setBackgroundColor(Color.rgb(245, 247, 251));
        scroll.addView(root);

        TextView heading = label("ساعت و تقویم", 26, Color.rgb(25, 45, 75), true);
        heading.setGravity(Gravity.CENTER);
        root.addView(heading, params(-1, -2, 0, 0, 0, 18));

        LinearLayout clockCard = card();
        clockCard.setGravity(Gravity.CENTER);
        TextView clockCaption = label("ساعت محلی", 14, Color.rgb(210, 225, 245), false);
        clockText = label("--:--:--", 48, Color.WHITE, true);
        clockText.setGravity(Gravity.CENTER);
        jalaliDateText = label("", 20, Color.WHITE, true);
        jalaliDateText.setGravity(Gravity.CENTER);
        gregorianText = label("", 14, Color.rgb(210, 225, 245), false);
        gregorianText.setGravity(Gravity.CENTER);
        clockCard.addView(clockCaption);
        clockCard.addView(clockText, params(-1, -2, 0, 3, 0, 2));
        clockCard.addView(jalaliDateText, params(-1, -2, 0, 3, 0, 2));
        clockCard.addView(gregorianText, params(-1, -2, 0, 2, 0, 4));
        root.addView(clockCard, params(-1, -2, 0, 0, 0, 18));

        LinearLayout calendarCard = cardLight();
        TextView calendarHeading = label("تقویم شمسی", 19, Color.rgb(30, 55, 85), true);
        calendarHeading.setGravity(Gravity.CENTER);
        calendarCard.addView(calendarHeading, params(-1, -2, 0, 0, 0, 12));

        LinearLayout navigation = new LinearLayout(this);
        navigation.setGravity(Gravity.CENTER);
        navigation.setOrientation(LinearLayout.HORIZONTAL);
        Button next = smallButton("ماه بعد  ‹");
        Button previous = smallButton("›  ماه قبل");
        monthTitle = label("", 17, Color.rgb(30, 55, 85), true);
        monthTitle.setGravity(Gravity.CENTER);
        navigation.addView(previous);
        navigation.addView(monthTitle, new LinearLayout.LayoutParams(0, dp(44), 1));
        navigation.addView(next);
        calendarCard.addView(navigation);

        previous.setOnClickListener(v -> changeMonth(-1));
        next.setOnClickListener(v -> changeMonth(1));

        daysGrid = new LinearLayout(this);
        daysGrid.setOrientation(LinearLayout.VERTICAL);
        calendarCard.addView(daysGrid, params(-1, -2, 0, 8, 0, 0));
        root.addView(calendarCard, params(-1, -2, 0, 0, 0, 18));

        LinearLayout counterCard = cardLight();
        TextView counterTitle = label("نمونه بخش قبلی برنامه", 16, Color.rgb(30, 55, 85), true);
        TextView counterText = label("سلام! تعداد کلیک: ۰", 16, Color.DKGRAY, false);
        counterText.setGravity(Gravity.CENTER);
        Button button = smallButton("کلیک کن");
        button.setOnClickListener(v -> {
            count++;
            counterText.setText("سلام! تعداد کلیک: " + toPersianDigits(String.valueOf(count)));
        });
        counterCard.addView(counterTitle);
        counterCard.addView(counterText, params(-1, -2, 0, 8, 0, 8));
        counterCard.addView(button);
        root.addView(counterCard);

        int[] today = todayJalali();
        viewYear = today[0];
        viewMonth = today[1];
        renderCalendar();
        setContentView(scroll);
        handler.post(clockTicker);
    }

    private void changeMonth(int delta) {
        viewMonth += delta;
        if (viewMonth < 1) { viewMonth = 12; viewYear--; }
        if (viewMonth > 12) { viewMonth = 1; viewYear++; }
        renderCalendar();
    }

    private void renderCalendar() {
        monthTitle.setText(toPersianDigits(MONTHS[viewMonth - 1] + " " + viewYear));
        daysGrid.removeAllViews();

        LinearLayout header = new LinearLayout(this);
        for (String day : WEEKDAYS) {
            TextView cell = label(day, 13, Color.rgb(95, 112, 135), true);
            cell.setGravity(Gravity.CENTER);
            header.addView(cell, new LinearLayout.LayoutParams(0, dp(38), 1));
        }
        daysGrid.addView(header);

        int[] g = jalaliToGregorian(viewYear, viewMonth, 1);
        Calendar first = Calendar.getInstance();
        first.clear();
        first.set(g[0], g[1] - 1, g[2]);
        int offset = first.get(Calendar.DAY_OF_WEEK) % 7; // Saturday = 0
        int length = jalaliMonthLength(viewYear, viewMonth);
        int[] today = todayJalali();

        int day = 1;
        for (int week = 0; week < 6 && day <= length; week++) {
            LinearLayout row = new LinearLayout(this);
            for (int col = 0; col < 7; col++) {
                TextView cell = label("", 15, Color.rgb(35, 50, 70), false);
                cell.setGravity(Gravity.CENTER);
                cell.setBackground(round(Color.TRANSPARENT, 10));
                if ((week > 0 || col >= offset) && day <= length) {
                    final int thisDay = day;
                    cell.setText(toPersianDigits(String.valueOf(day)));
                    if (today[0] == viewYear && today[1] == viewMonth && today[2] == day) {
                        cell.setTextColor(Color.WHITE);
                        cell.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                        cell.setBackground(round(Color.rgb(37, 99, 180), 10));
                    } else if (col == 6) {
                        cell.setTextColor(Color.rgb(205, 75, 75));
                    }
                    day++;
                }
                row.addView(cell, new LinearLayout.LayoutParams(0, dp(42), 1));
            }
            daysGrid.addView(row);
        }
    }

    private int[] todayJalali() {
        Calendar c = Calendar.getInstance();
        return gregorianToJalali(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1,
                c.get(Calendar.DAY_OF_MONTH));
    }

    private int jalaliMonthLength(int y, int m) {
        if (m <= 6) return 31;
        if (m <= 11) return 30;
        return isJalaliLeap(y) ? 30 : 29;
    }

    private boolean isJalaliLeap(int jy) {
        int[] g = jalaliToGregorian(jy + 1, 1, 1);
        int[] g0 = jalaliToGregorian(jy, 1, 1);
        Calendar a = Calendar.getInstance(), b = Calendar.getInstance();
        a.clear(); b.clear();
        a.set(g0[0], g0[1]-1, g0[2]); b.set(g[0], g[1]-1, g[2]);
        return (b.getTimeInMillis() - a.getTimeInMillis()) / 86400000L == 366;
    }

    // Gregorian -> Jalali (official 33-year cycle arithmetic)
    private int[] gregorianToJalali(int gy, int gm, int gd) {
        int[] gdm = {0,31,59,90,120,151,181,212,243,273,304,334};
        int jy;
        if (gy > 1600) { jy = 979; gy -= 1600; }
        else { jy = 0; gy -= 621; }
        int gy2 = (gm > 2) ? gy + 1 : gy;
        int days = 365 * gy + (gy2 + 3) / 4 - (gy2 + 99) / 100
                + (gy2 + 399) / 400 - 80 + gd + gdm[gm - 1];
        jy += 33 * (days / 12053);
        days %= 12053;
        jy += 4 * (days / 1461);
        days %= 1461;
        if (days > 365) {
            jy += (days - 1) / 365;
            days = (days - 1) % 365;
        }
        int jm, jd;
        if (days < 186) { jm = 1 + days / 31; jd = 1 + days % 31; }
        else { jm = 7 + (days - 186) / 30; jd = 1 + (days - 186) % 30; }
        return new int[]{jy, jm, jd};
    }

    // Jalali -> Gregorian
    private int[] jalaliToGregorian(int jy, int jm, int jd) {
        int gy;
        if (jy > 979) { gy = 1600; jy -= 979; }
        else { gy = 621; }
        int days = 365 * jy + (jy / 33) * 8 + ((jy % 33) + 3) / 4 + 78 + jd;
        if (jm < 7) days += (jm - 1) * 31;
        else days += 186 + (jm - 7) * 30;
        gy += 400 * (days / 146097);
        days %= 146097;
        boolean leap = true;
        if (days >= 36525) {
            days--;
            gy += 100 * (days / 36524);
            days %= 36524;
            if (days >= 365) days++;
            else leap = false;
        }
        gy += 4 * (days / 1461);
        days %= 1461;
        if (days >= 366) {
            leap = false;
            days--;
            gy += days / 365;
            days %= 365;
        }
        int[] sal_a = {0,31,(leap ? 29 : 28),31,30,31,30,31,31,30,31,30,31};
        int gm = 1;
        while (gm <= 12 && days >= sal_a[gm]) { days -= sal_a[gm]; gm++; }
        return new int[]{gy, gm, days + 1};
    }

    private String toPersianDigits(String value) {
        return value.replace('0','۰').replace('1','۱').replace('2','۲').replace('3','۳')
                .replace('4','۴').replace('5','۵').replace('6','۶').replace('7','۷')
                .replace('8','۸').replace('9','۹');
    }

    private LinearLayout card() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(18), dp(18), dp(18));
        box.setBackground(round(Color.rgb(27, 57, 91), 18));
        return box;
    }

    private LinearLayout cardLight() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(14), dp(14), dp(14));
        box.setBackground(round(Color.WHITE, 16));
        return box;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private Button smallButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(12);
        b.setAllCaps(false);
        return b;
    }

    private LinearLayout.LayoutParams params(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w < 0 ? w : dp(w), h < 0 ? h : dp(h));
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override protected void onDestroy() {
        handler.removeCallbacks(clockTicker);
        super.onDestroy();
    }
}

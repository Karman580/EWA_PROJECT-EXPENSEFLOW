package com.expenseflow.clone.ui;

import android.content.Context;
import android.content.SharedPreferences;

public final class Prefs {
    private Prefs() {}
    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("prefs", Context.MODE_PRIVATE); }
    public static boolean onboarded(Context c) { return sp(c).getBoolean("onboarded", false); }
    public static void setOnboarded(Context c) { sp(c).edit().putBoolean("onboarded", true).apply(); }
    public static String currency(Context c) { return sp(c).getString("currency", "INR"); }
    public static void setCurrency(Context c, String code) { sp(c).edit().putString("currency", code).apply(); }
    public static long lastBackup(Context c) { return sp(c).getLong("lastBackup", 0); }
    public static void setLastBackup(Context c, long t) { sp(c).edit().putLong("lastBackup", t).apply(); }
}

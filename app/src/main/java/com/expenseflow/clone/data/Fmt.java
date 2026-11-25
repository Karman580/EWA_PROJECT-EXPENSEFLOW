package com.expenseflow.clone.data;

import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/** Money/date formatting and calendar helpers. */
public final class Fmt {
    private Fmt() {}

    public static final String[] CODES = {"INR", "USD", "EUR", "GBP", "JPY", "AED", "AUD", "CAD"};
    public static final String[] SYMBOLS = {"₹", "$", "€", "£", "¥", "AED ", "A$", "C$"};

    public static String symbol(String code) {
        for (int i = 0; i < CODES.length; i++) if (CODES[i].equals(code)) return SYMBOLS[i];
        return code + " ";
    }

    public static String money(double v, String code) {
        // ponytail: Western grouping everywhere, Indian lakh grouping only for INR.
        String p = "INR".equals(code) ? "#,##,##0.##" : "#,##0.##";
        String s = "INR".equals(code) ? indian(Math.abs(v)) : new DecimalFormat(p).format(Math.abs(v));
        return (v < 0 ? "-" : "") + symbol(code) + s;
    }

    private static String indian(double v) {
        long whole = (long) v;
        String frac = String.format(Locale.US, "%.2f", v - whole).substring(1);
        if (frac.equals(".00")) frac = ""; else if (frac.endsWith("0")) frac = frac.substring(0, frac.length() - 1);
        String s = Long.toString(whole);
        if (s.length() > 3) {
            String last3 = s.substring(s.length() - 3), rest = s.substring(0, s.length() - 3);
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < rest.length(); i++) {
                if (i > 0 && (rest.length() - i) % 2 == 0) b.append(',');
                b.append(rest.charAt(i));
            }
            s = b + "," + last3;
        }
        return s + frac;
    }

    public static String date(long t) { return new SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(t); }
    public static String time(long t) { return new SimpleDateFormat("h:mm a", Locale.getDefault()).format(t); }
    public static String dateTime(long t) { return date(t) + ", " + time(t); }

    public static long startOfDay(long t) {
        Calendar c = Calendar.getInstance(); c.setTimeInMillis(t);
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    public static long startOfWeek(long t) {
        Calendar c = Calendar.getInstance(); c.setTimeInMillis(startOfDay(t));
        int back = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7; // Monday = 0
        c.add(Calendar.DAY_OF_YEAR, -back);
        return c.getTimeInMillis();
    }

    public static long startOfMonth(long t) {
        Calendar c = Calendar.getInstance(); c.setTimeInMillis(startOfDay(t));
        c.set(Calendar.DAY_OF_MONTH, 1);
        return c.getTimeInMillis();
    }

    public static long addDays(long t, int d) {
        Calendar c = Calendar.getInstance(); c.setTimeInMillis(t); c.add(Calendar.DAY_OF_YEAR, d); return c.getTimeInMillis();
    }

    public static long addMonths(long t, int m) {
        Calendar c = Calendar.getInstance(); c.setTimeInMillis(t); c.add(Calendar.MONTH, m); return c.getTimeInMillis();
    }

    /** "Today" / "Yesterday" / "12 Aug 2026". */
    public static String dayLabel(long t) {
        long today = startOfDay(System.currentTimeMillis());
        long d = startOfDay(t);
        if (d == today) return "Today";
        if (d == addDays(today, -1)) return "Yesterday";
        return date(t);
    }

    public static String greeting() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return h < 12 ? "Good Morning" : h < 17 ? "Good Afternoon" : "Good Evening";
    }
}

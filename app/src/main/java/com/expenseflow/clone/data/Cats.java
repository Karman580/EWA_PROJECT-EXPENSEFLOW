package com.expenseflow.clone.data;

import android.graphics.Color;

/** Category -> colour/icon-letter mapping (same palette as the original). */
public final class Cats {
    private Cats() {}

    public static final String[] BUILTIN = {"Food", "Outing", "Travel", "Accommodation", "Shopping", "Bills", "Others"};
    public static final int[] COLORS = {0xFF2FBD75, 0xFF0F7A4A, 0xFFE0A51C, 0xFF0B4A34, 0xFF5FD39A, 0xFFA33F22, 0xFF7F8A83};
    public static final String[] EMOJI = {"🍽", "🎟", "🚗", "🏨", "🛍", "🧾", "⋯"};
    private static final int[] CUSTOM = {0xFF2FBD75, 0xFF0F7A4A, 0xFFE0A51C, 0xFF0B4A34, 0xFF5FD39A, 0xFF22A866, 0xFFF2C73D, 0xFF7F8A83};
    public static final int[] PALETTE = {0xFF2FBD75, 0xFF0F7A4A, 0xFFE0A51C, 0xFF0B4A34, 0xFF5FD39A, 0xFFA33F22, 0xFF7F8A83, 0xFFF2C73D, 0xFF22A866};

    public static int color(String c) {
        if (c.contains("Income")) return 0xFF0F7A4A;
        for (int i = 0; i < BUILTIN.length; i++) if (c.contains(BUILTIN[i])) return COLORS[i];
        return CUSTOM[Math.abs(c.hashCode()) % CUSTOM.length];
    }

    public static String emoji(String c) {
        if (c.contains("Income")) return "💰";
        for (int i = 0; i < BUILTIN.length; i++) if (c.contains(BUILTIN[i])) return EMOJI[i];
        return "🏷";
    }

    public static int tint(String c) {
        return Color.argb(40, Color.red(color(c)), Color.green(color(c)), Color.blue(color(c)));
    }
}

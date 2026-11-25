package com.expenseflow.clone.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/** SQLite persistence: transactions, events, custom categories. */
public class Db extends SQLiteOpenHelper {
    private static Db inst;

    public static synchronized Db get(Context c) {
        if (inst == null) inst = new Db(c.getApplicationContext());
        return inst;
    }

    private Db(Context c) { super(c, "expenseflow_clone.db", null, 1); }

    @Override public void onCreate(SQLiteDatabase d) {
        d.execSQL("CREATE TABLE tx(id INTEGER PRIMARY KEY AUTOINCREMENT, amount REAL, category TEXT, expense INTEGER,"
                + " date INTEGER, note TEXT, receipt TEXT, event_id INTEGER DEFAULT 0, currency TEXT DEFAULT 'INR')");
        d.execSQL("CREATE TABLE ev(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, created INTEGER)");
        d.execSQL("CREATE TABLE cat(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT UNIQUE)");
        for (String n : new String[]{"Food", "Travel", "Shopping"}) {
            ContentValues v = new ContentValues(); v.put("name", n); d.insert("cat", null, v);
        }
    }

    @Override public void onUpgrade(SQLiteDatabase d, int o, int n) {}

    // ---- transactions ----
    private static Tx read(Cursor c) {
        Tx t = new Tx();
        t.id = c.getLong(0); t.amount = c.getDouble(1); t.category = c.getString(2); t.expense = c.getInt(3) == 1;
        t.date = c.getLong(4); t.note = c.getString(5) == null ? "" : c.getString(5); t.receipt = c.getString(6);
        t.eventId = c.getLong(7); t.currency = c.getString(8);
        return t;
    }

    private static ContentValues values(Tx t) {
        ContentValues v = new ContentValues();
        v.put("amount", t.amount); v.put("category", t.category); v.put("expense", t.expense ? 1 : 0);
        v.put("date", t.date); v.put("note", t.note); v.put("receipt", t.receipt);
        v.put("event_id", t.eventId); v.put("currency", t.currency);
        return v;
    }

    /** eventId 0 = every transaction (main book); otherwise just that event. Newest first. */
    public List<Tx> transactions(long eventId) {
        List<Tx> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id,amount,category,expense,date,note,receipt,event_id,currency FROM tx"
                + (eventId > 0 ? " WHERE event_id=" + eventId : "") + " ORDER BY date DESC", null)) {
            while (c.moveToNext()) out.add(read(c));
        }
        return out;
    }

    public long save(Tx t) {
        if (t.id > 0) { getWritableDatabase().update("tx", values(t), "id=?", new String[]{"" + t.id}); return t.id; }
        t.id = getWritableDatabase().insert("tx", null, values(t));
        return t.id;
    }

    /** Re-insert with its original id (undo of a delete). */
    public void restore(Tx t) {
        ContentValues v = values(t); v.put("id", t.id);
        getWritableDatabase().insertWithOnConflict("tx", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public void delete(long id) { getWritableDatabase().delete("tx", "id=?", new String[]{"" + id}); }

    // ---- events ----
    public List<Ev> events() {
        List<Ev> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT e.id,e.name,e.created,"
                + "(SELECT COUNT(*) FROM tx WHERE event_id=e.id),"
                + "(SELECT IFNULL(SUM(amount),0) FROM tx WHERE event_id=e.id AND expense=1)"
                + " FROM ev e ORDER BY e.created DESC", null)) {
            while (c.moveToNext()) {
                Ev e = new Ev(); e.id = c.getLong(0); e.name = c.getString(1); e.createdAt = c.getLong(2);
                e.count = c.getInt(3); e.spent = c.getDouble(4); out.add(e);
            }
        }
        return out;
    }

    public long addEvent(String name) {
        ContentValues v = new ContentValues(); v.put("name", name); v.put("created", System.currentTimeMillis());
        return getWritableDatabase().insert("ev", null, v);
    }

    public String eventName(long id) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT name FROM ev WHERE id=?", new String[]{"" + id})) {
            return c.moveToFirst() ? c.getString(0) : "Event";
        }
    }

    /** Transactions stay in the main history, just un-scoped. */
    public void deleteEvent(long id) {
        SQLiteDatabase d = getWritableDatabase();
        d.execSQL("UPDATE tx SET event_id=0 WHERE event_id=" + id);
        d.delete("ev", "id=?", new String[]{"" + id});
    }

    // ---- categories ----
    public List<String> customCategories() {
        List<String> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT name FROM cat ORDER BY id", null)) {
            while (c.moveToNext()) out.add(c.getString(0));
        }
        return out;
    }

    public void addCategory(String n) {
        ContentValues v = new ContentValues(); v.put("name", n);
        getWritableDatabase().insertWithOnConflict("cat", null, v, SQLiteDatabase.CONFLICT_IGNORE);
    }

    public void deleteCategory(String n) { getWritableDatabase().delete("cat", "name=?", new String[]{n}); }

    /** Atomically replace everything (restore). */
    public void replaceAll(List<Tx> txs, List<Ev> evs, List<String> cats) {
        SQLiteDatabase d = getWritableDatabase();
        d.beginTransaction();
        try {
            d.delete("tx", null, null); d.delete("ev", null, null); d.delete("cat", null, null);
            for (Ev e : evs) {
                ContentValues v = new ContentValues(); v.put("id", e.id); v.put("name", e.name); v.put("created", e.createdAt);
                d.insert("ev", null, v);
            }
            for (String n : cats) { ContentValues v = new ContentValues(); v.put("name", n); d.insert("cat", null, v); }
            for (Tx t : txs) { ContentValues v = values(t); v.put("id", t.id); d.insert("tx", null, v); }
            d.setTransactionSuccessful();
        } finally { d.endTransaction(); }
    }
}

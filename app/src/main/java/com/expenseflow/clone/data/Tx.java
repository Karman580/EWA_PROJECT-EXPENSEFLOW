package com.expenseflow.clone.data;

/** One income/expense record. */
public class Tx {
    public long id;
    public double amount;
    public String category = "";
    public boolean expense = true;
    public long date;          // epoch millis
    public String note = "";
    public String receipt;     // file name inside filesDir/receipts, or null
    public long eventId;       // 0 = main workspace
    public String currency = "INR";
}

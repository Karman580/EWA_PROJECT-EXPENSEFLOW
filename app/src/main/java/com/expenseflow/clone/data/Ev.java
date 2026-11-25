package com.expenseflow.clone.data;

/** A named workspace (trip, wedding...) that scopes its own transactions. */
public class Ev {
    public long id;
    public String name;
    public long createdAt;
    public int count;
    public double spent;
}

package com.expenseflow.clone.data;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Writes the PDF report and a minimal .xlsx (no libraries). */
public final class Exporter {
    private Exporter() {}

    public static void pdf(List<Tx> txs, long from, long to, File out) throws IOException {
        PdfDocument doc = new PdfDocument();
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        double inc = 0, exp = 0;
        for (Tx t : txs) if (t.expense) exp += t.amount; else inc += t.amount;
        int page = 1, y = 0, i = 0;
        PdfDocument.Page pg = null; Canvas c = null;
        while (i <= txs.size()) {
            if (pg == null) {
                pg = doc.startPage(new PdfDocument.PageInfo.Builder(595, 842, page).create()); c = pg.getCanvas(); y = 50;
                p.setColor(0xFF0F7A4A); c.drawRect(0, 0, 595, 70, p);
                p.setColor(0xFFFFFFFF); p.setTextSize(22); p.setFakeBoldText(true); c.drawText("ExpenseFlow Report", 36, 44, p);
                p.setFakeBoldText(false); y = 100;
                if (page == 1) {
                    p.setColor(0xFF201E1D); p.setTextSize(12);
                    c.drawText("Period: " + Fmt.date(from) + " – " + Fmt.date(to), 36, y, p); y += 20;
                    c.drawText(String.format(Locale.US, "Total income: %.2f    Total expense: %.2f    Net: %.2f    Transactions: %d", inc, exp, inc - exp, txs.size()), 36, y, p);
                    y += 30;
                }
                p.setColor(0xFFEAF7EF); c.drawRect(30, y - 14, 565, y + 6, p);
                p.setColor(0xFF0B3D2A); p.setFakeBoldText(true); p.setTextSize(11);
                c.drawText("Date", 36, y, p); c.drawText("Category", 130, y, p); c.drawText("Note", 250, y, p); c.drawText("Amount", 480, y, p);
                p.setFakeBoldText(false); y += 22;
            }
            if (i == txs.size()) break;
            Tx t = txs.get(i++);
            p.setColor(0xFF201E1D); p.setTextSize(10);
            c.drawText(Fmt.date(t.date), 36, y, p); c.drawText(t.category, 130, y, p);
            String n = t.note.length() > 38 ? t.note.substring(0, 37) + "…" : t.note; c.drawText(n, 250, y, p);
            p.setColor(t.expense ? 0xFFA33F22 : 0xFF0F7A4A);
            c.drawText((t.expense ? "-" : "+") + String.format(Locale.US, "%.2f", t.amount) + " " + t.currency, 480, y, p);
            y += 18;
            if (y > 800) { doc.finishPage(pg); pg = null; page++; }
        }
        if (pg != null) doc.finishPage(pg);
        try (OutputStream o = new FileOutputStream(out)) { doc.writeTo(o); }
        doc.close();
    }

    public static void xlsx(List<Tx> txs, File out) throws IOException {
        StringBuilder rows = new StringBuilder();
        rows.append(row(1, "Date", "Type", "Category", "Amount", "Currency", "Note"));
        int r = 2;
        for (Tx t : txs) rows.append(row(r++, Fmt.dateTime(t.date), t.expense ? "Expense" : "Income", t.category, "#" + t.amount, t.currency, t.note));
        try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(out))) {
            put(z, "[Content_Types].xml", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                    + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                    + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                    + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/></Types>");
            put(z, "_rels/.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                    + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>");
            put(z, "xl/workbook.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" "
                    + "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets><sheet name=\"Transactions\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>");
            put(z, "xl/_rels/workbook.xml.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                    + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/></Relationships>");
            put(z, "xl/worksheets/sheet1.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>"
                    + rows + "</sheetData></worksheet>");
        }
    }

    // A cell value starting with '#' is numeric; everything else is an inline string.
    private static String row(int n, String... cells) {
        StringBuilder b = new StringBuilder("<row r=\"" + n + "\">");
        for (String c : cells) {
            if (c.startsWith("#")) b.append("<c><v>").append(c.substring(1)).append("</v></c>");
            else b.append("<c t=\"inlineStr\"><is><t>").append(c.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")).append("</t></is></c>");
        }
        return b.append("</row>").toString();
    }

    private static void put(ZipOutputStream z, String name, String body) throws IOException {
        z.putNextEntry(new ZipEntry(name)); z.write(body.getBytes("UTF-8")); z.closeEntry();
    }
}

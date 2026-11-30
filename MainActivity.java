package com.zulwallet.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {

    static final int BG_PAGE = Color.parseColor("#F4F6FB");
    static final int CARD_WHITE = Color.parseColor("#FFFFFF");
    static final int CARD_BORDER = Color.parseColor("#E2E8F0");
    static final int TEXT_PRIMARY = Color.parseColor("#0F172A");
    static final int TEXT_SECONDARY = Color.parseColor("#64748B");
    static final int ACCENT_INDIGO = Color.parseColor("#2563EB");
    static final int ACCENT_GREEN = Color.parseColor("#059669");
    static final int ACCENT_GREEN_SOFT = Color.parseColor("#34D399");
    static final int ACCENT_RED = Color.parseColor("#E11D48");
    static final int ACCENT_RED_SOFT = Color.parseColor("#FB7185");

    final String[] currencies = new String[]{"MYR", "IDR", "USD", "SGD"};
    WalletDb db;
    LinearLayout root;
    String filter = "ALL";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        super.onCreate(savedInstanceState);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Window w = getWindow();
            w.setStatusBarColor(BG_PAGE);
            w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }

        db = new WalletDb(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG_PAGE);
        scroll.setClipToPadding(false);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT_WATCH) {
            scroll.setOnApplyWindowInsetsListener((v, insets) -> {
                v.setPadding(0, insets.getSystemWindowInsetTop(), 0, insets.getSystemWindowInsetBottom());
                return insets;
            });
        } else {
            scroll.setPadding(0, dp(24), 0, dp(24));
        }

        root = column();
        root.setPadding(dp(18), dp(14), dp(18), dp(28));
        scroll.addView(root);
        setContentView(scroll);

        render();
    }

    int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    GradientDrawable roundedBg(int color, int radiusDp, int strokeColor, int strokeDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0) d.setStroke(dp(strokeDp), strokeColor);
        return d;
    }

    GradientDrawable heroGradientBg() {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#0F172A"), Color.parseColor("#1E3A8A"), Color.parseColor("#2563EB")}
        );
        d.setCornerRadius(dp(22));
        return d;
    }

    TextView label(String text, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        return t;
    }

    TextView actionButton(String text, int bgColor, View.OnClickListener listener) {
        TextView btn = label(text, 14, Color.WHITE, true);
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(roundedBg(bgColor, 14, 0, 0));
        btn.setPadding(dp(14), dp(14), dp(14), dp(14));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            btn.setElevation(dp(2));
        }
        btn.setOnClickListener(listener);
        return btn;
    }

    String flagFor(String cur) {
        switch (cur) {
            case "MYR": return "\uD83C\uDDF2\uD83C\uDDFE";
            case "IDR": return "\uD83C\uDDEE\uD83C\uDDE9";
            case "USD": return "\uD83C\uDDFA\uD83C\uDDF8";
            case "SGD": return "\uD83C\uDDF8\uD83C\uDDEC";
            default: return "\uD83D\uDCB3";
        }
    }

    String symbolFor(String cur) {
        switch (cur) {
            case "MYR": return "RM ";
            case "IDR": return "Rp ";
            case "USD": return "$ ";
            case "SGD": return "S$ ";
            default: return cur + " ";
        }
    }

    String formatMoney(double amount, String cur) {
        DecimalFormat df = cur.equals("IDR")
                ? new DecimalFormat("#,##0")
                : new DecimalFormat("#,##0.00");
        return symbolFor(cur) + df.format(amount);
    }

    String formatPlain(double amount) {
        return new DecimalFormat("#,##0.00").format(amount);
    }

    Spinner makeSpinner(String[] items) {
        Spinner s = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, items);
        s.setAdapter(adapter);
        return s;
    }

    void render() {
        root.removeAllViews();

        Map<String, Double> balances = new LinkedHashMap<>();
        double totalIn = 0;
        double totalOut = 0;
        List<TxItem> items = new ArrayList<>();

        Cursor c = db.getReadableDatabase().rawQuery(
                "SELECT rowid, kind, amount, currency, category, note, created FROM tx ORDER BY rowid DESC", null
        );
        while (c.moveToNext()) {
            long rowId = c.getLong(0);
            String kind = c.getString(1);
            double amount = c.getDouble(2);
            String cur = c.getString(3);
            String cat = c.getString(4);
            String note = c.getString(5);
            String created = c.getString(6);

            double curBal = balances.containsKey(cur) ? balances.get(cur) : 0.0;
            if ("IN".equals(kind)) {
                curBal += amount;
                totalIn += amount;
            } else {
                curBal -= amount;
                totalOut += amount;
            }
            balances.put(cur, curBal);

            if ("ALL".equals(filter) || filter.equals(cur)) {
                items.add(new TxItem(rowId, kind, amount, cur, cat, note, created));
            }
        }
        c.close();

        // 1. HEADER
        LinearLayout header = row();
        LinearLayout titleCol = column();
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titleCol.addView(label("\u25C8  ZULWALLET", 22, TEXT_PRIMARY, true));
        TextView subTitle = label("Dompet keuangan pribadi", 13, TEXT_SECONDARY, false);
        subTitle.setPadding(0, dp(2), 0, 0);
        titleCol.addView(subTitle);
        header.addView(titleCol);

        TextView badge = label("\u25CF OFFLINE", 11, ACCENT_INDIGO, true);
        badge.setBackground(roundedBg(Color.parseColor("#DBEAFE"), 50, Color.parseColor("#BFDBFE"), 1));
        badge.setPadding(dp(12), dp(6), dp(12), dp(6));
        header.addView(badge);
        root.addView(header);

        // 2. HERO BALANCE CARD
        LinearLayout hero = column();
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        heroLp.topMargin = dp(16);
        hero.setLayoutParams(heroLp);
        hero.setBackground(heroGradientBg());
        hero.setPadding(dp(20), dp(20), dp(20), dp(20));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            hero.setElevation(dp(6));
        }

        hero.addView(label("TOTAL SALDO TERCATAT", 11, Color.parseColor("#93C5FD"), true));

        String headlineText;
        if (balances.isEmpty()) {
            headlineText = "RM 0.00";
        } else if (balances.size() == 1) {
            Map.Entry<String, Double> only = balances.entrySet().iterator().next();
            headlineText = formatMoney(only.getValue(), only.getKey());
        } else {
            headlineText = balances.size() + " Mata Uang Aktif";
        }
        TextView headline = label(headlineText, 28, Color.WHITE, true);
        headline.setPadding(0, dp(6), 0, dp(16));
        hero.addView(headline);

        LinearLayout statRow = row();
        statRow.addView(statBox("PEMASUKAN", "+ " + formatPlain(totalIn), ACCENT_GREEN_SOFT, 0, dp(6)));
        statRow.addView(statBox("PENGELUARAN", "- " + formatPlain(totalOut), ACCENT_RED_SOFT, dp(6), 0));
        hero.addView(statRow);
        root.addView(hero);

        // 3. ACTION BUTTONS
        LinearLayout btnRow = row();
        LinearLayout.LayoutParams btnRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        btnRowLp.topMargin = dp(14);
        btnRow.setLayoutParams(btnRowLp);

        TextView inBtn = actionButton("+ Pemasukan", ACCENT_GREEN, v -> transaction("IN"));
        LinearLayout.LayoutParams inLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        inLp.rightMargin = dp(6);
        inBtn.setLayoutParams(inLp);
        btnRow.addView(inBtn);

        TextView outBtn = actionButton("\u2212 Pengeluaran", ACCENT_RED, v -> transaction("OUT"));
        LinearLayout.LayoutParams outLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        outLp.leftMargin = dp(6);
        outBtn.setLayoutParams(outLp);
        btnRow.addView(outBtn);
        root.addView(btnRow);

        TextView tfBtn = actionButton("\u21C4  Transfer Antar Mata Uang", ACCENT_INDIGO, v -> transferDialog());
        LinearLayout.LayoutParams tfLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        tfLp.topMargin = dp(10);
        tfBtn.setLayoutParams(tfLp);
        root.addView(tfBtn);

        // 4. WALLET PER CURRENCY
        TextView walletTitle = label("Dompet Mata Uang", 16, TEXT_PRIMARY, true);
        walletTitle.setPadding(0, dp(22), 0, dp(10));
        root.addView(walletTitle);

        if (balances.isEmpty()) {
            root.addView(emptyCard("Belum ada saldo. Ketuk + Pemasukan untuk mulai mencatat."));
        } else {
            for (Map.Entry<String, Double> entry : balances.entrySet()) {
                LinearLayout card = row();
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                );
                clp.bottomMargin = dp(8);
                card.setLayoutParams(clp);
                card.setBackground(roundedBg(CARD_WHITE, 16, CARD_BORDER, 1));
                card.setPadding(dp(16), dp(14), dp(16), dp(14));
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    card.setElevation(dp(1));
                }

                TextView curLabel = label(flagFor(entry.getKey()) + "   " + entry.getKey(), 15, TEXT_PRIMARY, true);
                curLabel.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                card.addView(curLabel);

                int balColor = entry.getValue() >= 0 ? TEXT_PRIMARY : ACCENT_RED;
                card.addView(label(formatMoney(entry.getValue(), entry.getKey()), 16, balColor, true));
                root.addView(card);
            }
        }

        // 5. TRANSACTION HISTORY HEADER + FILTER
        LinearLayout histHeader = row();
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        hlp.topMargin = dp(16);
        hlp.bottomMargin = dp(10);
        histHeader.setLayoutParams(hlp);

        TextView histTitle = label("Riwayat Transaksi", 16, TEXT_PRIMARY, true);
        histTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        histHeader.addView(histTitle);

        String[] filterOpts = new String[]{"ALL", "MYR", "IDR", "USD", "SGD"};
        String[] filterLabels = new String[]{"Semua", "MYR", "IDR", "USD", "SGD"};
        LinearLayout filterPill = row();
        filterPill.setBackground(roundedBg(CARD_WHITE, 12, CARD_BORDER, 1));
        filterPill.setPadding(dp(8), dp(2), dp(4), dp(2));

        Spinner filterSpinner = new Spinner(this);
        ArrayAdapter<String> filterAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, filterLabels);
        filterSpinner.setAdapter(filterAdapter);
        for (int i = 0; i < filterOpts.length; i++) {
            if (filterOpts[i].equals(filter)) {
                filterSpinner.setSelection(i, false);
                break;
            }
        }
        filterSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                String next = filterOpts[pos];
                if (!next.equals(filter)) {
                    filter = next;
                    render();
                }
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        filterPill.addView(filterSpinner);
        histHeader.addView(filterPill);
        root.addView(histHeader);

        // 6. TRANSACTION LIST
        if (items.isEmpty()) {
            root.addView(emptyCard("Belum ada transaksi untuk filter ini."));
        } else {
            for (TxItem item : items) {
                LinearLayout card = row();
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                );
                clp.bottomMargin = dp(8);
                card.setLayoutParams(clp);
                card.setBackground(roundedBg(CARD_WHITE, 16, CARD_BORDER, 1));
                card.setPadding(dp(14), dp(12), dp(14), dp(12));
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    card.setElevation(dp(1));
                }

                boolean isIn = "IN".equals(item.kind);
                TextView icon = label(isIn ? "\u2193" : "\u2191", 16, isIn ? ACCENT_GREEN : ACCENT_RED, true);
                icon.setGravity(Gravity.CENTER);
                icon.setBackground(roundedBg(
                        Color.parseColor(isIn ? "#ECFDF5" : "#FFF1F2"), 12, 0, 0
                ));
                LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(40), dp(40));
                iconLp.rightMargin = dp(12);
                icon.setLayoutParams(iconLp);
                card.addView(icon);

                LinearLayout info = column();
                info.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                info.addView(label(item.category + " \u2022 " + item.note, 14, TEXT_PRIMARY, true));
                TextView meta = label(item.created + " \u2022 " + item.currency, 12, TEXT_SECONDARY, false);
                meta.setPadding(0, dp(3), 0, 0);
                info.addView(meta);
                card.addView(info);

                String prefix = isIn ? "+ " : "- ";
                TextView amt = label(prefix + formatMoney(item.amount, item.currency), 14, isIn ? ACCENT_GREEN : ACCENT_RED, true);
                amt.setPadding(dp(8), 0, 0, 0);
                card.addView(amt);

                card.setOnLongClickListener(v -> {
                    new AlertDialog.Builder(this)
                            .setTitle("Hapus transaksi?")
                            .setMessage(item.category + " (" + prefix + formatMoney(item.amount, item.currency) + ")")
                            .setNegativeButton("Batal", null)
                            .setPositiveButton("Hapus", (d, w) -> {
                                db.getWritableDatabase().delete("tx", "rowid=?", new String[]{String.valueOf(item.rowId)});
                                render();
                            })
                            .show();
                    return true;
                });
                root.addView(card);
            }
        }

        // 7. FOOTER
        TextView footer = label("Tahan lama transaksi untuk menghapus \u2022 ZULWALLET 1.1", 12, TEXT_SECONDARY, false);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(20), 0, dp(8));
        root.addView(footer);
    }

    LinearLayout statBox(String title, String value, int valueColor, int marginLeft, int marginRight) {
        LinearLayout box = column();
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = marginLeft;
        lp.rightMargin = marginRight;
        box.setLayoutParams(lp);
        box.setBackground(roundedBg(Color.parseColor("#24FFFFFF"), 14, Color.parseColor("#33FFFFFF"), 1));
        box.setPadding(dp(12), dp(10), dp(12), dp(10));
        box.addView(label(title, 10, Color.parseColor("#CBD5E1"), true));
        TextView v = label(value, 15, valueColor, true);
        v.setPadding(0, dp(4), 0, 0);
        box.addView(v);
        return box;
    }

    TextView emptyCard(String message) {
        TextView t = label(message, 13, TEXT_SECONDARY, false);
        t.setGravity(Gravity.CENTER);
        t.setBackground(roundedBg(CARD_WHITE, 16, CARD_BORDER, 1));
        t.setPadding(dp(16), dp(20), dp(16), dp(20));
        return t;
    }

    void transaction(String kind) {
        LinearLayout box = column();
        box.setPadding(dp(20), dp(12), dp(20), dp(4));

        EditText amount = new EditText(this);
        amount.setHint("Jumlah (contoh: 200)");
        amount.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        box.addView(amount);

        Spinner cur = makeSpinner(currencies);
        box.addView(cur);

        String[] cats = "IN".equals(kind)
                ? new String[]{"Gaji", "Bisnis", "Hadiah", "Lainnya"}
                : new String[]{"Makanan", "Transportasi", "Belanja", "Tagihan", "Kesehatan", "Lainnya"};
        Spinner cat = makeSpinner(cats);
        box.addView(cat);

        EditText note = new EditText(this);
        note.setHint("Catatan (opsional)");
        box.addView(note);

        new AlertDialog.Builder(this)
                .setTitle("IN".equals(kind) ? "Tambah Pemasukan" : "Tambah Pengeluaran")
                .setView(box)
                .setNegativeButton("Batal", null)
                .setPositiveButton("Simpan", (d, w) -> {
                    try {
                        double a = Double.parseDouble(amount.getText().toString().replace(",", "").trim());
                        if (a <= 0) throw new Exception();
                        String c = cur.getSelectedItem().toString();
                        String n = note.getText().toString().trim();
                        insertTx(kind, a, c, cat.getSelectedItem().toString(), n.isEmpty() ? "Tanpa catatan" : n);
                        filter = "ALL";
                        render();
                    } catch (Exception e) {
                        new AlertDialog.Builder(this)
                                .setMessage("Masukkan jumlah yang valid dan lebih dari nol.")
                                .setPositiveButton("OK", null)
                                .show();
                    }
                })
                .show();
    }

    void transferDialog() {
        LinearLayout box = column();
        box.setPadding(dp(20), dp(12), dp(20), dp(4));

        box.addView(label("Dari mata uang", 12, TEXT_SECONDARY, true));
        Spinner fromCur = makeSpinner(currencies);
        box.addView(fromCur);

        EditText fromAmt = new EditText(this);
        fromAmt.setHint("Jumlah keluar");
        fromAmt.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        box.addView(fromAmt);

        TextView toLbl = label("Ke mata uang", 12, TEXT_SECONDARY, true);
        toLbl.setPadding(0, dp(8), 0, 0);
        box.addView(toLbl);
        Spinner toCur = makeSpinner(currencies);
        toCur.setSelection(1);
        box.addView(toCur);

        EditText toAmt = new EditText(this);
        toAmt.setHint("Jumlah diterima");
        toAmt.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        box.addView(toAmt);

        EditText note = new EditText(this);
        note.setHint("Catatan transfer (opsional)");
        box.addView(note);

        new AlertDialog.Builder(this)
                .setTitle("Transfer Antar Mata Uang")
                .setView(box)
                .setNegativeButton("Batal", null)
                .setPositiveButton("Simpan", (d, w) -> {
                    try {
                        double aOut = Double.parseDouble(fromAmt.getText().toString().replace(",", "").trim());
                        double aIn = Double.parseDouble(toAmt.getText().toString().replace(",", "").trim());
                        if (aOut <= 0 || aIn <= 0) throw new Exception();
                        String cFrom = fromCur.getSelectedItem().toString();
                        String cTo = toCur.getSelectedItem().toString();
                        String n = note.getText().toString().trim();
                        String baseNote = n.isEmpty() ? (cFrom + " \u2192 " + cTo) : n;
                        insertTx("OUT", aOut, cFrom, "Transfer", "Ke " + cTo + " (" + baseNote + ")");
                        insertTx("IN", aIn, cTo, "Transfer", "Dari " + cFrom + " (" + baseNote + ")");
                        filter = "ALL";
                        render();
                    } catch (Exception e) {
                        new AlertDialog.Builder(this)
                                .setMessage("Isi jumlah keluar dan jumlah diterima dengan angka lebih dari nol.")
                                .setPositiveButton("OK", null)
                                .show();
                    }
                })
                .show();
    }

    void insertTx(String kind, double amount, String currency, String category, String note) {
        ContentValues cv = new ContentValues();
        cv.put("kind", kind);
        cv.put("amount", amount);
        cv.put("currency", currency);
        cv.put("category", category);
        cv.put("note", note);
        cv.put("created", new SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(new Date()));
        db.getWritableDatabase().insert("tx", null, cv);
    }

    static class TxItem {
        long rowId;
        String kind, currency, category, note, created;
        double amount;

        TxItem(long rowId, String kind, double amount, String currency, String category, String note, String created) {
            this.rowId = rowId;
            this.kind = kind;
            this.amount = amount;
            this.currency = currency;
            this.category = category;
            this.note = note;
            this.created = created;
        }
    }

    static class WalletDb extends SQLiteOpenHelper {
        WalletDb(Context c) {
            super(c, "zulwallet.db", null, 1);
        }

        @Override
        public void onCreate(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS tx (id INTEGER PRIMARY KEY AUTOINCREMENT, kind TEXT, amount REAL, currency TEXT, category TEXT, note TEXT, created TEXT)");
        }

        @Override
        public void onUpgrade(SQLiteDatabase db, int oldV, int newV) {
        }
    }
}

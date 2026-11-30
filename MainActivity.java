package com.zulwallet.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.app.Activity;
import android.app.Dialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {

    static final int BG_PAGE = Color.parseColor("#F3F6FC");
    static final int CARD_WHITE = Color.parseColor("#FFFFFF");
    static final int CARD_BORDER = Color.parseColor("#E6ECF5");
    static final int TEXT_PRIMARY = Color.parseColor("#0F172A");
    static final int TEXT_SECONDARY = Color.parseColor("#64748B");
    static final int BLUE_PRIMARY = Color.parseColor("#2563EB");
    static final int BLUE_DARK = Color.parseColor("#1E3A8A");
    static final int PURPLE_ACCENT = Color.parseColor("#6D28D9");
    static final int GREEN_ACCENT = Color.parseColor("#059669");
    static final int RED_ACCENT = Color.parseColor("#E11D48");
    static final int AMBER_ACCENT = Color.parseColor("#F59E0B");
    static final int CYAN_ACCENT = Color.parseColor("#0284C7");

    final String[] currencies = new String[]{"MYR", "IDR", "USD", "SGD"};
    final List<ChatMsg> aiHistory = new ArrayList<>();

    WalletDb db;
    SharedPreferences prefs;

    FrameLayout appShell;
    LinearLayout mainColumn;
    ScrollView mainScroll;
    LinearLayout pageContainer;
    LinearLayout bottomNavHost;
    LinearLayout pinOverlay;

    int statusBarInset = 0;
    int navBarInset = 0;

    int activeTab = 0; // 0=Home, 1=Activity, 2=Profile
    String filterCurrency = "ALL";
    String searchQuery = "";
    boolean pinUnlocked = false;
    String pinInput = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        super.onCreate(savedInstanceState);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            Window w = getWindow();
            w.setStatusBarColor(Color.parseColor("#1D4ED8"));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                w.getDecorView().setSystemUiVisibility(0);
            }
        }

        db = new WalletDb(this);
        prefs = getSharedPreferences("zulwallet_prefs", MODE_PRIVATE);

        if (aiHistory.isEmpty()) {
            aiHistory.add(new ChatMsg(false,
                    "Halo! Saya ZUL AI.\nSaya bisa bantu analisis keuanganmu, hitung kurs, atau catat transaksi langsung lewat chat.\n\nCoba ketik: \"makan siang 15 MYR\" atau pilih tombol cepat di bawah."));
        }

        appShell = new FrameLayout(this);
        appShell.setBackgroundColor(BG_PAGE);

        mainColumn = column();
        mainColumn.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ));

        mainScroll = new ScrollView(this);
        mainScroll.setFillViewport(true);
        mainScroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ));
        mainScroll.setBackgroundColor(BG_PAGE);

        pageContainer = column();
        mainScroll.addView(pageContainer);
        mainColumn.addView(mainScroll);

        bottomNavHost = column();
        mainColumn.addView(bottomNavHost);

        appShell.addView(mainColumn);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT_WATCH) {
            appShell.setOnApplyWindowInsetsListener((v, insets) -> {
                statusBarInset = insets.getSystemWindowInsetTop();
                navBarInset = insets.getSystemWindowInsetBottom();
                if (pinUnlocked) render();
                return insets;
            });
        } else {
            statusBarInset = dp(24);
        }

        setContentView(appShell);

        String savedPin = prefs.getString("pin_code", "");
        if (savedPin.isEmpty()) {
            pinUnlocked = true;
            render();
        }
        showSplashAnimation(!savedPin.isEmpty());
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (activeTab != 0) {
            activeTab = 0;
            render();
        } else {
            super.onBackPressed();
        }
    }

    // ==================== INTRO / SPLASH ANIMATION ====================

    void showSplashAnimation(boolean requirePinAfter) {
        FrameLayout splash = new FrameLayout(this);
        splash.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ));
        splash.setBackground(gradientBg(
                new int[]{
                        Color.parseColor("#0B1120"),
                        Color.parseColor("#1E3A8A"),
                        Color.parseColor("#4C1D95")
                },
                0, GradientDrawable.Orientation.TL_BR
        ));
        splash.setClickable(true);
        splash.setFocusable(true);

        LinearLayout centerBox = column();
        centerBox.setGravity(Gravity.CENTER);
        centerBox.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ));

        FrameLayout logoStack = new FrameLayout(this);
        logoStack.setLayoutParams(new LinearLayout.LayoutParams(dp(150), dp(150)));

        View pulseRing = new View(this);
        pulseRing.setLayoutParams(new FrameLayout.LayoutParams(dp(100), dp(100), Gravity.CENTER));
        pulseRing.setBackground(roundedBg(Color.TRANSPARENT, 80, Color.parseColor("#8060A5FA"), 2));
        pulseRing.setAlpha(0f);
        logoStack.addView(pulseRing);

        FrameLayout glassBadge = new FrameLayout(this);
        glassBadge.setLayoutParams(new FrameLayout.LayoutParams(dp(96), dp(96), Gravity.CENTER));
        glassBadge.setBackground(roundedBg(Color.parseColor("#24FFFFFF"), 30, Color.parseColor("#66FFFFFF"), 1));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            glassBadge.setElevation(dp(10));
        }

        IconView walletLogo = new IconView(this, IconView.TYPE_WALLET, Color.WHITE, Color.TRANSPARENT);
        walletLogo.setLayoutParams(new FrameLayout.LayoutParams(dp(58), dp(58), Gravity.CENTER));
        glassBadge.addView(walletLogo);

        glassBadge.setScaleX(0.45f);
        glassBadge.setScaleY(0.45f);
        glassBadge.setAlpha(0f);
        logoStack.addView(glassBadge);
        centerBox.addView(logoStack);

        TextView title = label("ZULWALLET", 26, Color.WHITE, true);
        title.setLetterSpacing(0.14f);
        title.setAlpha(0f);
        title.setTranslationY(dp(18));
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        tLp.topMargin = dp(8);
        title.setLayoutParams(tLp);
        centerBox.addView(title);

        TextView sub = label("Dompet Keuangan & AI Pintar", 13, Color.parseColor("#BFDBFE"), false);
        sub.setAlpha(0f);
        sub.setTranslationY(dp(14));
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        sLp.topMargin = dp(6);
        sub.setLayoutParams(sLp);
        centerBox.addView(sub);

        FrameLayout barTrack = new FrameLayout(this);
        LinearLayout.LayoutParams btLp = new LinearLayout.LayoutParams(dp(160), dp(5));
        btLp.topMargin = dp(28);
        barTrack.setLayoutParams(btLp);
        barTrack.setBackground(roundedBg(Color.parseColor("#29FFFFFF"), 20, 0, 0));
        barTrack.setAlpha(0f);

        View barFill = new View(this);
        barFill.setLayoutParams(new FrameLayout.LayoutParams(dp(160), ViewGroup.LayoutParams.MATCH_PARENT));
        barFill.setBackground(gradientBg(
                new int[]{Color.parseColor("#34D399"), Color.parseColor("#38BDF8"), Color.parseColor("#A78BFA")},
                20, GradientDrawable.Orientation.LEFT_RIGHT
        ));
        barFill.setPivotX(0f);
        barFill.setScaleX(0f);
        barTrack.addView(barFill);
        centerBox.addView(barTrack);

        splash.addView(centerBox);
        appShell.addView(splash);

        ObjectAnimator logoAnim = ObjectAnimator.ofPropertyValuesHolder(
                glassBadge,
                PropertyValuesHolder.ofFloat("scaleX", 0.45f, 1f),
                PropertyValuesHolder.ofFloat("scaleY", 0.45f, 1f),
                PropertyValuesHolder.ofFloat("alpha", 0f, 1f)
        );
        logoAnim.setDuration(620);
        logoAnim.setInterpolator(new OvershootInterpolator(1.6f));
        logoAnim.start();

        ObjectAnimator pulseAnim = ObjectAnimator.ofPropertyValuesHolder(
                pulseRing,
                PropertyValuesHolder.ofFloat("scaleX", 0.9f, 1.55f),
                PropertyValuesHolder.ofFloat("scaleY", 0.9f, 1.55f),
                PropertyValuesHolder.ofFloat("alpha", 0.85f, 0f)
        );
        pulseAnim.setStartDelay(220);
        pulseAnim.setDuration(950);
        pulseAnim.setInterpolator(new DecelerateInterpolator());
        pulseAnim.start();

        title.animate().alpha(1f).translationY(0f).setStartDelay(260).setDuration(460)
                .setInterpolator(new DecelerateInterpolator()).start();
        sub.animate().alpha(1f).translationY(0f).setStartDelay(420).setDuration(440)
                .setInterpolator(new DecelerateInterpolator()).start();

        barTrack.animate().alpha(1f).setStartDelay(400).setDuration(250).start();
        ObjectAnimator barAnim = ObjectAnimator.ofFloat(barFill, "scaleX", 0f, 1f);
        barAnim.setStartDelay(450);
        barAnim.setDuration(950);
        barAnim.setInterpolator(new DecelerateInterpolator(1.5f));
        barAnim.start();

        splash.postDelayed(() -> {
            if (requirePinAfter && !pinUnlocked) {
                showPinLockScreen();
                if (pinOverlay != null) {
                    appShell.bringChildToFront(splash);
                }
            } else {
                mainColumn.setAlpha(0f);
                mainColumn.setTranslationY(dp(16));
                mainColumn.animate().alpha(1f).translationY(0f).setDuration(360)
                        .setInterpolator(new DecelerateInterpolator()).start();
            }

            splash.animate()
                    .alpha(0f)
                    .scaleX(1.08f)
                    .scaleY(1.08f)
                    .setDuration(400)
                    .setInterpolator(new DecelerateInterpolator())
                    .setListener(new AnimatorListenerAdapter() {
                        @Override
                        public void onAnimationEnd(Animator animation) {
                            appShell.removeView(splash);
                        }
                    }).start();
        }, 1550);
    }

    // ==================== ZUL AI ASSISTANT (GLASS CHAT) ====================

    void showAiAssistantDialog() {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout outer = column();
        outer.setPadding(dp(14), dp(24), dp(14), dp(24));

        LinearLayout glass = column();
        GradientDrawable glassBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{
                        Color.parseColor("#EB0F172A"),
                        Color.parseColor("#E61E1B4B"),
                        Color.parseColor("#EB172554")
                }
        );
        glassBg.setCornerRadius(dp(26));
        glassBg.setStroke(dp(1), Color.parseColor("#55A5B4FC"));
        glass.setBackground(glassBg);
        glass.setPadding(dp(16), dp(14), dp(16), dp(14));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            glass.setElevation(dp(18));
        }

        // Top Header
        LinearLayout hdr = row();
        IconView aiIco = new IconView(this, IconView.TYPE_AI, Color.parseColor("#38BDF8"), Color.parseColor("#2B38BDF8"));
        aiIco.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
        hdr.addView(aiIco);

        LinearLayout titleCol = column();
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titleCol.setPadding(dp(10), 0, dp(8), 0);
        titleCol.addView(label("ZUL AI", 17, Color.WHITE, true));
        titleCol.addView(label("Asisten Keuangan Pintar \u2022 Offline", 11, Color.parseColor("#93C5FD"), false));
        hdr.addView(titleCol);

        TextView closeBtn = label("\u2715", 16, Color.parseColor("#CBD5E1"), true);
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setBackground(roundedBg(Color.parseColor("#1FFFFFFF"), 50, Color.parseColor("#33FFFFFF"), 1));
        closeBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(34), dp(34)));
        closeBtn.setOnClickListener(v -> dialog.dismiss());
        hdr.addView(closeBtn);
        glass.addView(hdr);

        // Chat Scroll Area
        ScrollView chatScroll = new ScrollView(this);
        LinearLayout.LayoutParams cslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(330)
        );
        cslp.topMargin = dp(12);
        chatScroll.setLayoutParams(cslp);
        chatScroll.setFillViewport(true);

        LinearLayout chatList = column();
        chatList.setPadding(0, dp(4), 0, dp(8));
        chatScroll.addView(chatList);
        glass.addView(chatScroll);

        Runnable renderMessages = () -> {
            chatList.removeAllViews();
            for (ChatMsg m : aiHistory) {
                LinearLayout rowWrap = row();
                rowWrap.setGravity(m.isUser ? Gravity.END : Gravity.START);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                );
                rlp.bottomMargin = dp(8);
                rowWrap.setLayoutParams(rlp);

                TextView bubble = label(m.text, 13, Color.WHITE, false);
                bubble.setMaxWidth(dp(255));
                bubble.setPadding(dp(13), dp(10), dp(13), dp(10));
                if (m.isUser) {
                    bubble.setBackground(gradientBg(
                            new int[]{Color.parseColor("#2563EB"), Color.parseColor("#7C3AED")},
                            16, GradientDrawable.Orientation.TL_BR
                    ));
                } else {
                    bubble.setBackground(roundedBg(
                            Color.parseColor("#1FFFFFFF"), 16, Color.parseColor("#38FFFFFF"), 1
                    ));
                }
                rowWrap.addView(bubble);
                chatList.addView(rowWrap);
            }
            chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
        };
        renderMessages.run();

        // Quick Prompt Chips
        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout.LayoutParams chlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        chlp.topMargin = dp(8);
        chlp.bottomMargin = dp(10);
        chipScroll.setLayoutParams(chlp);

        LinearLayout chipRow = row();
        String[] quickPrompts = {
                "Analisis keuanganku",
                "Boros di mana?",
                "Cek target & budget",
                "Konversi 100 MYR ke IDR",
                "Makan siang 15 MYR"
        };

        EditText msgInput = new EditText(this);
        msgInput.setHint("Tanya AI atau catat: makan 15 MYR...");
        msgInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        msgInput.setTextColor(Color.WHITE);
        msgInput.setHintTextColor(Color.parseColor("#8FA3C8"));
        msgInput.setBackground(roundedBg(Color.parseColor("#1EFFFFFF"), 22, Color.parseColor("#3DFFFFFF"), 1));
        msgInput.setPadding(dp(14), dp(10), dp(14), dp(10));
        msgInput.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final Runnable[] sendAction = new Runnable[1];
        sendAction[0] = () -> {
            String q = msgInput.getText().toString().trim();
            if (q.isEmpty()) return;
            msgInput.setText("");
            aiHistory.add(new ChatMsg(true, q));
            ChatMsg typing = new ChatMsg(false, "ZUL AI sedang menganalisis...");
            aiHistory.add(typing);
            renderMessages.run();

            chatList.postDelayed(() -> {
                aiHistory.remove(typing);
                String reply = processAiQuery(q);
                aiHistory.add(new ChatMsg(false, reply));
                renderMessages.run();
            }, 380);
        };

        for (String qp : quickPrompts) {
            TextView chip = label(qp, 11, Color.parseColor("#E0E7FF"), true);
            chip.setBackground(roundedBg(Color.parseColor("#263B82F6"), 50, Color.parseColor("#5560A5FA"), 1));
            chip.setPadding(dp(12), dp(7), dp(12), dp(7));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            );
            clp.rightMargin = dp(6);
            chip.setLayoutParams(clp);
            chip.setOnClickListener(v -> {
                msgInput.setText(qp);
                sendAction[0].run();
            });
            chipRow.addView(chip);
        }
        chipScroll.addView(chipRow);
        glass.addView(chipScroll);

        // Input Row
        LinearLayout inputRow = row();
        inputRow.addView(msgInput);

        TextView sendBtn = label("\u27A4", 16, Color.WHITE, true);
        sendBtn.setGravity(Gravity.CENTER);
        sendBtn.setBackground(gradientBg(
                new int[]{Color.parseColor("#06B6D4"), Color.parseColor("#3B82F6"), Color.parseColor("#7C3AED")},
                50, GradientDrawable.Orientation.TL_BR
        ));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(42), dp(42));
        slp.leftMargin = dp(8);
        sendBtn.setLayoutParams(slp);
        sendBtn.setOnClickListener(v -> sendAction[0].run());
        inputRow.addView(sendBtn);
        glass.addView(inputRow);

        outer.addView(glass);
        dialog.setContentView(outer);

        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            w.setDimAmount(0.45f);
            if (Build.VERSION.SDK_INT >= 31) {
                w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                w.setBackgroundBlurRadius(32);
            }
        }

        glass.setAlpha(0f);
        glass.setScaleX(0.93f);
        glass.setScaleY(0.93f);
        dialog.setOnShowListener(d -> {
            setBackgroundBlur(true);
            glass.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220).start();
        });
        dialog.setOnDismissListener(d -> setBackgroundBlur(false));
        dialog.show();
    }

    String processAiQuery(String rawInput) {
        String lower = rawInput.toLowerCase(Locale.getDefault()).trim();
        WalletSummary summary = loadSummary();
        String disp = getDisplayCurrency();

        // 1. Cek permintaan konversi kurs (contoh: "konversi 100 myr ke idr")
        if (lower.contains("konversi") || lower.contains("kurs") || lower.contains("tukar")) {
            Double num = extractAmount(lower);
            List<String> foundCurs = extractCurrencies(lower);
            if (num != null && foundCurs.size() >= 2) {
                double res = convertCurrency(num, foundCurs.get(0), foundCurs.get(1));
                return "Hasil Konversi:\n" + formatMoney(num, foundCurs.get(0)) + " = " + formatMoney(res, foundCurs.get(1))
                        + "\n\n(Kurs bisa diubah kapan saja di menu Profile > Atur Kurs)";
            }
            return String.format(Locale.getDefault(),
                    "Kurs saat ini:\n\u2022 1 MYR = %.0f IDR\n\u2022 1 USD = %.2f MYR\n\u2022 1 SGD = %.2f MYR\n\nContoh: \"konversi 50 MYR ke IDR\"",
                    prefs.getFloat("rate_myr_idr", 3650f),
                    prefs.getFloat("rate_usd_myr", 4.45f),
                    prefs.getFloat("rate_sgd_myr", 3.32f));
        }

        // 2. Cek catat transaksi otomatis lewat bahasa alami
        Double parsedAmt = extractAmount(lower);
        boolean isIncomeWord = containsAny(lower, "gaji", "masuk", "terima", "dapat", "bonus", "untung", "jual", "hadiah", "topup", "tambah saldo");
        boolean isExpenseWord = containsAny(lower, "beli", "bayar", "makan", "minum", "kopi", "bensin", "minyak", "grab", "parkir", "belanja", "keluar", "tagihan", "listrik", "wifi", "internet", "obat", "sewa", "jajan", "nonton", "game", "pulsa");

        if (parsedAmt != null && parsedAmt > 0 && (isIncomeWord || isExpenseWord)) {
            String kind = isIncomeWord && !isExpenseWord ? "IN" : "OUT";
            List<String> curs = extractCurrencies(lower);
            String cur = curs.isEmpty() ? disp : curs.get(0);
            String cat = detectCategory(lower, kind);

            insertTx(kind, parsedAmt, cur, cat, rawInput);
            render();
            WalletSummary updated = loadSummary();
            return (kind.equals("IN") ? "\u2705 Pemasukan dicatat!" : "\u2705 Pengeluaran dicatat!")
                    + "\n\u2022 Jumlah: " + formatMoney(parsedAmt, cur)
                    + "\n\u2022 Kategori: " + cat
                    + "\n\u2022 Total aset kini: " + formatMoney(updated.totalAssetConverted, disp);
        }

        // 3. Cek pertanyaan kategori paling boros
        if (containsAny(lower, "boros", "terbesar", "paling banyak", "habis")) {
            if (summary.expenseByCat.isEmpty()) {
                return "Belum ada data pengeluaran yang tercatat. Mulai catat pengeluaran supaya saya bisa mendeteksi pos paling boros.";
            }
            String topCat = "";
            double topVal = -1;
            for (Map.Entry<String, Double> e : summary.expenseByCat.entrySet()) {
                if (e.getValue() > topVal) {
                    topVal = e.getValue();
                    topCat = e.getKey();
                }
            }
            int pct = summary.totalOutConverted > 0 ? (int) Math.round(topVal / summary.totalOutConverted * 100.0) : 0;
            return "Pengeluaran terbesar ada di kategori \"" + topCat + "\":\n\u2022 Total: " + formatMoney(topVal, disp) + " (" + pct + "% dari pengeluaran)\n\nTips: Coba tetapkan batas mingguan khusus untuk " + topCat + " agar arus kas lebih aman.";
        }

        // 4. Cek budget & target tabungan
        if (containsAny(lower, "budget", "batas", "target", "tabungan")) {
            double goal = prefs.getFloat("savings_goal", 1000f);
            double budget = prefs.getFloat("monthly_budget", 500f);
            double sisaGoal = Math.max(0, goal - summary.totalAssetConverted);
            double sisaBudget = budget - summary.totalOutConverted;
            int goalPct = goal > 0 ? (int) Math.min(100, Math.max(0, summary.totalAssetConverted / goal * 100.0)) : 0;
            int budPct = budget > 0 ? (int) Math.min(100, Math.max(0, summary.totalOutConverted / budget * 100.0)) : 0;

            String budgetStatus = sisaBudget >= 0
                    ? "Sisa budget: " + formatMoney(sisaBudget, disp) + " (" + budPct + "% terpakai)"
                    : "Melebihi budget sebesar " + formatMoney(Math.abs(sisaBudget), disp) + "!";
            return "Status Target & Budget (" + disp + "):\n"
                    + "\u2022 Target tabungan: " + goalPct + "% tercapai\n"
                    + "  Kurang " + formatMoney(sisaGoal, disp) + " lagi.\n"
                    + "\u2022 " + budgetStatus;
        }

        // 5. Analisis keuangan menyeluruh
        if (containsAny(lower, "analisis", "kondisi", "saran", "tips", "sehat", "saldo", "aset", "laporan")) {
            if (summary.allItems.isEmpty()) {
                return "Dompet masih kosong. Catat pemasukan atau pengeluaran pertama (misal ketik: \"gaji masuk 2500 MYR\") agar saya bisa menganalisis kesehatan keuanganmu.";
            }
            double rate = summary.totalInConverted > 0
                    ? ((summary.totalInConverted - summary.totalOutConverted) / summary.totalInConverted) * 100.0
                    : 0;
            String grade = rate >= 30 ? "Sangat Sehat \uD83D\uDFE2" : (rate >= 10 ? "Cukup Aman \uD83D\uDFE1" : "Perlu Penghematan \uD83D\uDD34");
            String advice = rate >= 30
                    ? "Pertahankan! Kamu bisa alokasikan sebagian surplus ke Target Tabungan."
                    : (rate >= 10 ? "Rasio hemat masih bisa dinaikkan ke minimal 20-30% dengan menekan pengeluaran non-primer."
                    : "Pengeluaran terlalu mendekati atau melebihi pemasukan. Prioritaskan kebutuhan pokok dulu.");

            return "Analisis ZUL AI (" + disp + "):\n"
                    + "\u2022 Total Aset: " + formatMoney(summary.totalAssetConverted, disp) + "\n"
                    + "\u2022 Pemasukan: " + formatMoney(summary.totalInConverted, disp) + "\n"
                    + "\u2022 Pengeluaran: " + formatMoney(summary.totalOutConverted, disp) + "\n"
                    + "\u2022 Rasio Hemat: " + String.format(Locale.getDefault(), "%.0f%%", Math.max(0, rate)) + " (" + grade + ")\n\n"
                    + "Saran: " + advice;
        }

        // 6. Default Help
        return "Saya siap membantu! Coba perintah seperti:\n"
                + "\u2022 \"makan siang 15 MYR\" (catat keluar)\n"
                + "\u2022 \"gaji masuk 3000 MYR\" (catat masuk)\n"
                + "\u2022 \"analisis keuanganku\"\n"
                + "\u2022 \"boros di mana?\"\n"
                + "\u2022 \"konversi 100 MYR ke IDR\"";
    }

    boolean containsAny(String text, String... words) {
        for (String w : words) {
            if (text.contains(w)) return true;
        }
        return false;
    }

    Double extractAmount(String text) {
        Matcher m = Pattern.compile("(\\d+(?:[.,]\\d+)?)\\s*(k|rb|ribu|jt|juta)?").matcher(text);
        if (m.find()) {
            String raw = m.group(1);
            String unit = m.group(2);
            try {
                double val;
                if (raw.matches("\\d{1,3}(\\.\\d{3})+")) {
                    val = Double.parseDouble(raw.replace(".", ""));
                } else {
                    val = Double.parseDouble(raw.replace(",", "."));
                }
                if (unit != null) {
                    if (unit.equals("k") || unit.equals("rb") || unit.equals("ribu")) val *= 1000.0;
                    else if (unit.equals("jt") || unit.equals("juta")) val *= 1000000.0;
                }
                return val;
            } catch (Exception ignored) {}
        }
        return null;
    }

    List<String> extractCurrencies(String text) {
        List<String> list = new ArrayList<>();
        Matcher m = Pattern.compile("\\b(myr|rm|idr|rp|rupiah|usd|dolar|dollar|sgd)\\b").matcher(text);
        while (m.find()) {
            String tok = m.group(1);
            String cur;
            if (tok.equals("rm") || tok.equals("myr")) cur = "MYR";
            else if (tok.equals("rp") || tok.equals("idr") || tok.equals("rupiah")) cur = "IDR";
            else if (tok.equals("usd") || tok.equals("dolar") || tok.equals("dollar")) cur = "USD";
            else cur = "SGD";
            if (!list.contains(cur)) list.add(cur);
        }
        return list;
    }

    String detectCategory(String lower, String kind) {
        if ("IN".equals(kind)) {
            if (containsAny(lower, "gaji")) return "Gaji";
            if (containsAny(lower, "jual", "bisnis", "untung")) return "Bisnis";
            if (containsAny(lower, "bonus", "hadiah")) return "Hadiah";
            if (containsAny(lower, "invest", "saham", "emas")) return "Investasi";
            return "Lainnya";
        }
        if (containsAny(lower, "makan", "minum", "kopi", "jajan", "nasi", "ayam", "roti")) return "Makanan";
        if (containsAny(lower, "bensin", "minyak", "grab", "parkir", "tol", "bus", "kereta")) return "Transportasi";
        if (containsAny(lower, "belanja", "baju", "sepatu", "shopee", "tiktok")) return "Belanja";
        if (containsAny(lower, "tagihan", "listrik", "air", "wifi", "internet", "sewa", "pulsa")) return "Tagihan";
        if (containsAny(lower, "obat", "dokter", "klinik", "vitamin")) return "Kesehatan";
        if (containsAny(lower, "nonton", "game", "bioskop", "hiburan")) return "Hiburan";
        return "Lainnya";
    }

    // ==================== GLASSMORPHISM DIALOG ENGINE ====================

    void setBackgroundBlur(boolean enabled) {
        if (Build.VERSION.SDK_INT >= 31 && mainColumn != null) {
            mainColumn.setRenderEffect(enabled
                    ? RenderEffect.createBlurEffect(18f, 18f, Shader.TileMode.CLAMP)
                    : null);
        }
    }

    Dialog createGlassDialog(String title, String subtitle, View content,
                             String neutralText, Runnable onNeutral,
                             String primaryText, Runnable onPrimary) {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout outer = column();
        outer.setPadding(dp(18), dp(18), dp(18), dp(18));

        LinearLayout glass = column();
        GradientDrawable glassBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{
                        Color.parseColor("#E6131C3A"),
                        Color.parseColor("#D91E2952"),
                        Color.parseColor("#E02A1B54")
                }
        );
        glassBg.setCornerRadius(dp(26));
        glassBg.setStroke(dp(1), Color.parseColor("#55FFFFFF"));
        glass.setBackground(glassBg);
        glass.setPadding(dp(20), dp(16), dp(20), dp(18));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            glass.setElevation(dp(16));
        }

        View handle = new View(this);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(42), dp(4));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = dp(14);
        handle.setLayoutParams(hlp);
        handle.setBackground(roundedBg(Color.parseColor("#44FFFFFF"), 20, 0, 0));
        glass.addView(handle);

        if (title != null && !title.isEmpty()) {
            glass.addView(label(title, 18, Color.WHITE, true));
        }
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = label(subtitle, 12, Color.parseColor("#B8C7E8"), false);
            sub.setPadding(0, dp(3), 0, 0);
            glass.addView(sub);
        }

        ScrollView contentScroll = new ScrollView(this);
        LinearLayout.LayoutParams cslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        cslp.topMargin = dp(14);
        contentScroll.setLayoutParams(cslp);
        contentScroll.addView(content);
        glass.addView(contentScroll);

        if (primaryText != null || neutralText != null) {
            LinearLayout btnRow = row();
            LinearLayout.LayoutParams brlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            );
            brlp.topMargin = dp(18);
            btnRow.setLayoutParams(brlp);

            TextView cancelBtn = label("Batal", 13, Color.parseColor("#CBD5E1"), true);
            cancelBtn.setGravity(Gravity.CENTER);
            cancelBtn.setBackground(roundedBg(Color.parseColor("#1AFFFFFF"), 14, Color.parseColor("#33FFFFFF"), 1));
            cancelBtn.setPadding(dp(12), dp(12), dp(12), dp(12));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            clp.rightMargin = dp(6);
            cancelBtn.setLayoutParams(clp);
            cancelBtn.setOnClickListener(v -> dialog.dismiss());
            btnRow.addView(cancelBtn);

            if (neutralText != null) {
                TextView nBtn = label(neutralText, 12, Color.parseColor("#FCA5A5"), true);
                nBtn.setGravity(Gravity.CENTER);
                nBtn.setBackground(roundedBg(Color.parseColor("#29EF4444"), 14, Color.parseColor("#55FCA5A5"), 1));
                nBtn.setPadding(dp(10), dp(12), dp(10), dp(12));
                LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                nlp.leftMargin = dp(4);
                nlp.rightMargin = dp(4);
                nBtn.setLayoutParams(nlp);
                nBtn.setOnClickListener(v -> {
                    if (onNeutral != null) onNeutral.run();
                });
                btnRow.addView(nBtn);
            }

            if (primaryText != null) {
                TextView pBtn = label(primaryText, 13, Color.WHITE, true);
                pBtn.setGravity(Gravity.CENTER);
                pBtn.setBackground(gradientBg(
                        new int[]{Color.parseColor("#06B6D4"), Color.parseColor("#3B82F6"), Color.parseColor("#7C3AED")},
                        14, GradientDrawable.Orientation.LEFT_RIGHT
                ));
                pBtn.setPadding(dp(12), dp(12), dp(12), dp(12));
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f);
                plp.leftMargin = dp(6);
                pBtn.setLayoutParams(plp);
                pBtn.setOnClickListener(v -> {
                    if (onPrimary != null) onPrimary.run();
                });
                btnRow.addView(pBtn);
            }
            glass.addView(btnRow);
        }

        outer.addView(glass);
        dialog.setContentView(outer);

        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setDimAmount(0.45f);
            if (Build.VERSION.SDK_INT >= 31) {
                w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                w.setBackgroundBlurRadius(32);
            }
        }

        glass.setAlpha(0f);
        glass.setScaleX(0.92f);
        glass.setScaleY(0.92f);
        dialog.setOnShowListener(d -> {
            setBackgroundBlur(true);
            glass.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200).start();
        });
        dialog.setOnDismissListener(d -> setBackgroundBlur(false));
        return dialog;
    }

    EditText glassInput(String hint, String initial, int inputType) {
        EditText et = new EditText(this);
        et.setHint(hint);
        if (initial != null) et.setText(initial);
        et.setInputType(inputType);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        et.setTextColor(Color.WHITE);
        et.setHintTextColor(Color.parseColor("#8FA3C8"));
        et.setBackground(roundedBg(Color.parseColor("#1EFFFFFF"), 14, Color.parseColor("#3DFFFFFF"), 1));
        et.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.bottomMargin = dp(10);
        et.setLayoutParams(lp);
        return et;
    }

    Spinner glassSpinner(String[] items) {
        Spinner s = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, items) {
            @Override
            public View getView(int pos, View convertView, ViewGroup parent) {
                TextView tv = (TextView) super.getView(pos, convertView, parent);
                tv.setTextColor(Color.WHITE);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                tv.setTypeface(Typeface.DEFAULT_BOLD);
                tv.setPadding(dp(8), dp(6), dp(8), dp(6));
                return tv;
            }

            @Override
            public View getDropDownView(int pos, View convertView, ViewGroup parent) {
                TextView tv = (TextView) super.getDropDownView(pos, convertView, parent);
                tv.setTextColor(Color.WHITE);
                tv.setBackgroundColor(Color.parseColor("#16213E"));
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                tv.setPadding(dp(16), dp(12), dp(16), dp(12));
                return tv;
            }
        };
        s.setAdapter(adapter);
        s.setBackground(roundedBg(Color.parseColor("#1EFFFFFF"), 14, Color.parseColor("#3DFFFFFF"), 1));
        s.setPadding(dp(10), dp(6), dp(10), dp(6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.bottomMargin = dp(10);
        s.setLayoutParams(lp);
        return s;
    }

    LinearLayout glassOptionRow(String title, String rightBadge, boolean selected, View.OnClickListener listener) {
        LinearLayout item = row();
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.bottomMargin = dp(8);
        item.setLayoutParams(lp);
        item.setBackground(roundedBg(
                selected ? Color.parseColor("#3B3B82F6") : Color.parseColor("#1AFFFFFF"),
                16,
                selected ? Color.parseColor("#9960A5FA") : Color.parseColor("#30FFFFFF"),
                1
        ));
        item.setPadding(dp(14), dp(13), dp(14), dp(13));
        item.setOnClickListener(listener);

        TextView t = label(title, 14, Color.WHITE, true);
        t.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        item.addView(t);

        if (rightBadge != null && !rightBadge.isEmpty()) {
            item.addView(label(rightBadge, 12, selected ? Color.parseColor("#93C5FD") : Color.parseColor("#94A3B8"), true));
        }
        return item;
    }

    TextView glassFieldLabel(String text) {
        TextView t = label(text, 11, Color.parseColor("#93C5FD"), true);
        t.setPadding(dp(2), dp(2), 0, dp(5));
        return t;
    }

    // ==================== PREFS & RATES ====================

    String getDisplayCurrency() {
        return prefs.getString("display_cur", "MYR");
    }

    boolean isBalanceHidden() {
        return prefs.getBoolean("hide_balance", false);
    }

    double getRateToMyr(String cur) {
        switch (cur) {
            case "MYR": return 1.0;
            case "IDR": return 1.0 / prefs.getFloat("rate_myr_idr", 3650f);
            case "USD": return prefs.getFloat("rate_usd_myr", 4.45f);
            case "SGD": return prefs.getFloat("rate_sgd_myr", 3.32f);
            default: return 1.0;
        }
    }

    double convertCurrency(double amount, String from, String to) {
        if (from.equals(to)) return amount;
        double inMyr = amount * getRateToMyr(from);
        if ("MYR".equals(to)) return inMyr;
        return inMyr / getRateToMyr(to);
    }

    // ==================== DATA LOADING ====================

    WalletSummary loadSummary() {
        WalletSummary s = new WalletSummary();
        String disp = getDisplayCurrency();
        Cursor c = db.getReadableDatabase().rawQuery(
                "SELECT rowid, kind, amount, currency, category, note, created FROM tx ORDER BY rowid DESC", null
        );
        while (c.moveToNext()) {
            long id = c.getLong(0);
            String kind = c.getString(1);
            double amt = c.getDouble(2);
            String cur = c.getString(3);
            String cat = c.getString(4);
            String note = c.getString(5);
            String created = c.getString(6);

            TxItem item = new TxItem(id, kind, amt, cur, cat, note, created);
            s.allItems.add(item);

            double curBal = s.balances.containsKey(cur) ? s.balances.get(cur) : 0.0;
            double converted = convertCurrency(amt, cur, disp);
            if ("IN".equals(kind)) {
                curBal += amt;
                s.totalInConverted += converted;
            } else {
                curBal -= amt;
                s.totalOutConverted += converted;
                double catSum = s.expenseByCat.containsKey(cat) ? s.expenseByCat.get(cat) : 0.0;
                s.expenseByCat.put(cat, catSum + converted);
            }
            s.balances.put(cur, curBal);
        }
        c.close();
        s.totalAssetConverted = s.totalInConverted - s.totalOutConverted;
        return s;
    }

    // ==================== RENDER ROOT ====================

    void render() {
        pageContainer.removeAllViews();
        bottomNavHost.removeAllViews();

        WalletSummary summary = loadSummary();

        if (activeTab == 0) {
            renderHome(summary);
        } else if (activeTab == 1) {
            renderActivityTab(summary);
        } else {
            renderProfileTab(summary);
        }
        renderBottomNav();
    }

    // ==================== HOME TAB ====================

    void renderHome(WalletSummary summary) {
        String dispCur = getDisplayCurrency();
        boolean hidden = isBalanceHidden();

        FrameLayout heroWrapper = new FrameLayout(this);

        LinearLayout heroBg = column();
        heroBg.setBackground(gradientBg(
                new int[]{Color.parseColor("#1D4ED8"), Color.parseColor("#3B82F6"), Color.parseColor("#4C1D95")},
                0, GradientDrawable.Orientation.TL_BR
        ));
        heroBg.setPadding(dp(16), statusBarInset + dp(12), dp(16), dp(68));

        LinearLayout topRow = row();

        LinearLayout regionPill = row();
        regionPill.setBackground(roundedBg(Color.parseColor("#33FFFFFF"), 50, Color.parseColor("#55FFFFFF"), 1));
        regionPill.setPadding(dp(10), dp(6), dp(12), dp(6));
        regionPill.addView(label(flagFor(dispCur) + "  " + dispCur + " \u25BE", 12, Color.WHITE, true));
        regionPill.setOnClickListener(v -> showCurrencySelector());
        topRow.addView(regionPill);

        LinearLayout searchPill = row();
        LinearLayout.LayoutParams splp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        splp.leftMargin = dp(10);
        searchPill.setLayoutParams(splp);
        searchPill.setBackground(roundedBg(Color.WHITE, 50, 0, 0));
        searchPill.setPadding(dp(14), dp(8), dp(12), dp(8));
        searchPill.addView(label("\uD83D\uDD0D  Cari transaksi...", 12, TEXT_SECONDARY, false));
        searchPill.setOnClickListener(v -> {
            activeTab = 1;
            render();
        });
        topRow.addView(searchPill);
        heroBg.addView(topRow);

        LinearLayout balRow = row();
        LinearLayout.LayoutParams brlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        brlp.topMargin = dp(18);
        balRow.setLayoutParams(brlp);

        LinearLayout balCol = column();
        balCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout labelRow = row();
        labelRow.addView(label("Total aset  ", 13, Color.parseColor("#E0E7FF"), false));
        TextView eyeBtn = label(hidden ? "\uD83D\uDE48" : "\uD83D\uDC41\uFE0F", 14, Color.WHITE, false);
        eyeBtn.setPadding(dp(4), dp(2), dp(8), dp(2));
        eyeBtn.setOnClickListener(v -> {
            prefs.edit().putBoolean("hide_balance", !hidden).apply();
            render();
        });
        labelRow.addView(eyeBtn);
        balCol.addView(labelRow);

        LinearLayout amtRow = row();
        amtRow.setPadding(0, dp(4), 0, 0);
        String balText = hidden ? symbolFor(dispCur) + "\u2022\u2022\u2022\u2022\u2022" : formatMoney(summary.totalAssetConverted, dispCur);
        amtRow.addView(label(balText, 27, Color.WHITE, true));

        boolean pinActive = !prefs.getString("pin_code", "").isEmpty();
        TextView shieldIcon = label(pinActive ? " \uD83D\uDEE1\uFE0F" : " \uD83D\uDD13", 16, Color.WHITE, false);
        shieldIcon.setOnClickListener(v -> showPinSetupDialog());
        amtRow.addView(shieldIcon);
        balCol.addView(amtRow);
        balRow.addView(balCol);

        TextView addMoneyBtn = label("Tambah saldo  \u203A", 12, Color.WHITE, true);
        addMoneyBtn.setBackground(roundedBg(Color.parseColor("#2AFFFFFF"), 50, Color.parseColor("#99FFFFFF"), 1));
        addMoneyBtn.setPadding(dp(14), dp(9), dp(14), dp(9));
        addMoneyBtn.setOnClickListener(v -> transactionDialog("IN"));
        balRow.addView(addMoneyBtn);

        heroBg.addView(balRow);
        heroWrapper.addView(heroBg);

        LinearLayout quickCard = row();
        FrameLayout.LayoutParams qclp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        qclp.gravity = Gravity.BOTTOM;
        qclp.leftMargin = dp(16);
        qclp.rightMargin = dp(16);
        qclp.topMargin = statusBarInset + dp(138);
        quickCard.setLayoutParams(qclp);
        quickCard.setBackground(roundedBg(CARD_WHITE, 20, CARD_BORDER, 1));
        quickCard.setPadding(dp(8), dp(14), dp(8), dp(14));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            quickCard.setElevation(dp(6));
        }

        quickCard.addView(quickIconButton("Pemasukan", IconView.TYPE_MONEY_BAG, Color.parseColor("#FEF3C7"), AMBER_ACCENT, v -> transactionDialog("IN")));
        quickCard.addView(quickIconButton("Pengeluaran", IconView.TYPE_RECEIPT, Color.parseColor("#FFE4E6"), RED_ACCENT, v -> transactionDialog("OUT")));
        quickCard.addView(quickIconButton("Transfer", IconView.TYPE_TRANSFER, Color.parseColor("#EDE9FE"), PURPLE_ACCENT, v -> transferDialog()));
        quickCard.addView(quickIconButton("Konversi", IconView.TYPE_EXCHANGE, Color.parseColor("#E0F2FE"), CYAN_ACCENT, v -> showConverterDialog()));

        heroWrapper.addView(quickCard);
        pageContainer.addView(heroWrapper);

        LinearLayout body = column();
        body.setPadding(dp(16), dp(14), dp(16), dp(24));

        LinearLayout twinRow = row();
        twinRow.addView(buildGoalCard(summary, dispCur, hidden));
        View gap = new View(this);
        gap.setLayoutParams(new LinearLayout.LayoutParams(dp(10), 1));
        twinRow.addView(gap);
        twinRow.addView(buildBudgetCard(summary, dispCur, hidden));
        body.addView(twinRow);

        // ZUL AI INTERACTIVE BANNER
        LinearLayout aiBanner = row();
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        blp.topMargin = dp(14);
        aiBanner.setLayoutParams(blp);
        aiBanner.setBackground(gradientBg(
                new int[]{Color.parseColor("#1E1B4B"), Color.parseColor("#312E81"), Color.parseColor("#1D4ED8")},
                18, GradientDrawable.Orientation.TL_BR
        ));
        aiBanner.setPadding(dp(16), dp(14), dp(14), dp(14));
        aiBanner.setOnClickListener(v -> showAiAssistantDialog());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            aiBanner.setElevation(dp(3));
        }

        LinearLayout bInfo = column();
        bInfo.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bInfo.addView(label("Tanya ZUL AI  \u2728", 15, Color.WHITE, true));
        TextView tipLbl = label("Catat transaksi lewat chat & analisis otomatis", 12, Color.parseColor("#C7D2FE"), false);
        tipLbl.setPadding(0, dp(3), 0, 0);
        bInfo.addView(tipLbl);
        aiBanner.addView(bInfo);

        IconView aiBannerIco = new IconView(this, IconView.TYPE_AI, Color.parseColor("#38BDF8"), Color.parseColor("#2BFFFFFF"));
        aiBannerIco.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        aiBanner.addView(aiBannerIco);
        body.addView(aiBanner);

        TextView recTitle = label("Fitur Canggih", 15, TEXT_PRIMARY, true);
        recTitle.setPadding(0, dp(18), 0, dp(10));
        body.addView(recTitle);

        LinearLayout recGrid = row();
        recGrid.setBackground(roundedBg(CARD_WHITE, 18, CARD_BORDER, 1));
        recGrid.setPadding(dp(6), dp(14), dp(6), dp(14));
        recGrid.addView(gridFeatureButton("ZUL AI", IconView.TYPE_AI, PURPLE_ACCENT, v -> showAiAssistantDialog()));
        recGrid.addView(gridFeatureButton("Kunci PIN", IconView.TYPE_SHIELD, BLUE_PRIMARY, v -> showPinSetupDialog()));
        recGrid.addView(gridFeatureButton("Laporan", IconView.TYPE_CHART, GREEN_ACCENT, v -> showAnalyticsDialog(summary)));
        recGrid.addView(gridFeatureButton("Export Data", IconView.TYPE_EXPORT, AMBER_ACCENT, v -> exportSummary(summary)));
        body.addView(recGrid);

        TextView wTitle = label("Dompet Mata Uang", 15, TEXT_PRIMARY, true);
        wTitle.setPadding(0, dp(18), 0, dp(10));
        body.addView(wTitle);

        if (summary.balances.isEmpty()) {
            body.addView(emptyCard("Belum ada saldo. Ketuk tombol + di bawah atau tanya ZUL AI."));
        } else {
            for (Map.Entry<String, Double> entry : summary.balances.entrySet()) {
                LinearLayout card = row();
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                );
                clp.bottomMargin = dp(8);
                card.setLayoutParams(clp);
                card.setBackground(roundedBg(CARD_WHITE, 16, CARD_BORDER, 1));
                card.setPadding(dp(14), dp(12), dp(14), dp(12));

                TextView curLbl = label(flagFor(entry.getKey()) + "   " + entry.getKey(), 14, TEXT_PRIMARY, true);
                curLbl.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                card.addView(curLbl);

                String valStr = hidden ? symbolFor(entry.getKey()) + "\u2022\u2022\u2022\u2022" : formatMoney(entry.getValue(), entry.getKey());
                card.addView(label(valStr, 15, entry.getValue() >= 0 ? TEXT_PRIMARY : RED_ACCENT, true));
                body.addView(card);
            }
        }

        LinearLayout recentHdr = row();
        LinearLayout.LayoutParams rhlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        rhlp.topMargin = dp(12);
        rhlp.bottomMargin = dp(8);
        recentHdr.setLayoutParams(rhlp);

        TextView rTitle = label("Transaksi Terbaru", 15, TEXT_PRIMARY, true);
        rTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        recentHdr.addView(rTitle);

        TextView seeAll = label("Lihat semua \u203A", 12, BLUE_PRIMARY, true);
        seeAll.setOnClickListener(v -> {
            activeTab = 1;
            render();
        });
        recentHdr.addView(seeAll);
        body.addView(recentHdr);

        if (summary.allItems.isEmpty()) {
            body.addView(emptyCard("Belum ada riwayat transaksi."));
        } else {
            int limit = Math.min(5, summary.allItems.size());
            for (int i = 0; i < limit; i++) {
                body.addView(buildTxCard(summary.allItems.get(i)));
            }
        }

        pageContainer.addView(body);
    }

    LinearLayout buildGoalCard(WalletSummary summary, String dispCur, boolean hidden) {
        double goal = prefs.getFloat("savings_goal", 1000f);
        double pct = goal > 0 ? Math.max(0, Math.min(100, (summary.totalAssetConverted / goal) * 100.0)) : 0;

        LinearLayout card = column();
        card.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.setBackground(roundedBg(CARD_WHITE, 16, CARD_BORDER, 1));
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.setOnClickListener(v -> showGoalBudgetDialog(true));

        LinearLayout top = row();
        IconView ico = new IconView(this, IconView.TYPE_GOAL, GREEN_ACCENT, Color.parseColor("#DCFCE7"));
        ico.setLayoutParams(new LinearLayout.LayoutParams(dp(34), dp(34)));
        top.addView(ico);

        LinearLayout txt = column();
        txt.setPadding(dp(8), 0, 0, 0);
        txt.addView(label("Target Tabungan", 12, TEXT_PRIMARY, true));
        String targetStr = hidden ? "\u2022\u2022\u2022\u2022" : formatMoney(goal, dispCur);
        txt.addView(label(targetStr, 11, TEXT_SECONDARY, false));
        top.addView(txt);
        card.addView(top);

        card.addView(progressBar((int) pct, GREEN_ACCENT, false));
        TextView pctLbl = label(String.format(Locale.getDefault(), "%.0f%% tercapai", pct), 10, GREEN_ACCENT, true);
        pctLbl.setPadding(0, dp(4), 0, 0);
        card.addView(pctLbl);
        return card;
    }

    LinearLayout buildBudgetCard(WalletSummary summary, String dispCur, boolean hidden) {
        double budget = prefs.getFloat("monthly_budget", 500f);
        double pct = budget > 0 ? Math.max(0, Math.min(100, (summary.totalOutConverted / budget) * 100.0)) : 0;
        int barColor = pct >= 85 ? RED_ACCENT : (pct >= 60 ? AMBER_ACCENT : BLUE_PRIMARY);

        LinearLayout card = column();
        card.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.setBackground(roundedBg(CARD_WHITE, 16, CARD_BORDER, 1));
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.setOnClickListener(v -> showGoalBudgetDialog(false));

        LinearLayout top = row();
        IconView ico = new IconView(this, IconView.TYPE_BUDGET, barColor, Color.parseColor("#DBEAFE"));
        ico.setLayoutParams(new LinearLayout.LayoutParams(dp(34), dp(34)));
        top.addView(ico);

        LinearLayout txt = column();
        txt.setPadding(dp(8), 0, 0, 0);
        txt.addView(label("Budget Keluar", 12, TEXT_PRIMARY, true));
        String bStr = hidden ? "\u2022\u2022\u2022\u2022" : formatMoney(budget, dispCur);
        txt.addView(label(bStr, 11, TEXT_SECONDARY, false));
        top.addView(txt);
        card.addView(top);

        card.addView(progressBar((int) pct, barColor, false));
        TextView pctLbl = label(String.format(Locale.getDefault(), "%.0f%% terpakai", pct), 10, barColor, true);
        pctLbl.setPadding(0, dp(4), 0, 0);
        card.addView(pctLbl);
        return card;
    }

    View progressBar(int percent, int color, boolean darkBg) {
        FrameLayout track = new FrameLayout(this);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(6)
        );
        tlp.topMargin = dp(10);
        track.setLayoutParams(tlp);
        track.setBackground(roundedBg(
                Color.parseColor(darkBg ? "#33FFFFFF" : "#E2E8F0"), 20, 0, 0
        ));

        LinearLayout fillWrap = row();
        fillWrap.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ));
        int p = Math.max(0, Math.min(100, percent));
        if (p > 0) {
            View fill = new View(this);
            fill.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, p));
            fill.setBackground(roundedBg(color, 20, 0, 0));
            fillWrap.addView(fill);
        }
        if (p < 100) {
            View rest = new View(this);
            rest.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 100 - p));
            fillWrap.addView(rest);
        }
        track.addView(fillWrap);
        return track;
    }

    // ==================== ACTIVITY TAB ====================

    void renderActivityTab(WalletSummary summary) {
        LinearLayout top = column();
        top.setBackground(gradientBg(
                new int[]{Color.parseColor("#1D4ED8"), Color.parseColor("#4338CA")},
                0, GradientDrawable.Orientation.LEFT_RIGHT
        ));
        top.setPadding(dp(16), statusBarInset + dp(14), dp(16), dp(18));
        top.addView(label("Riwayat Transaksi", 20, Color.WHITE, true));

        EditText searchBox = new EditText(this);
        searchBox.setHint("Cari kategori atau catatan...");
        searchBox.setText(searchQuery);
        searchBox.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        searchBox.setTextColor(TEXT_PRIMARY);
        searchBox.setHintTextColor(TEXT_SECONDARY);
        searchBox.setSingleLine(true);
        searchBox.setBackground(roundedBg(Color.WHITE, 50, 0, 0));
        searchBox.setPadding(dp(16), dp(10), dp(16), dp(10));
        LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        sblp.topMargin = dp(12);
        searchBox.setLayoutParams(sblp);
        top.addView(searchBox);
        pageContainer.addView(top);

        LinearLayout body = column();
        body.setPadding(dp(16), dp(12), dp(16), dp(24));

        LinearLayout pills = row();
        String[] opts = {"ALL", "MYR", "IDR", "USD", "SGD"};
        for (String opt : opts) {
            boolean sel = opt.equals(filterCurrency);
            TextView pill = label("ALL".equals(opt) ? "Semua" : opt, 12, sel ? Color.WHITE : TEXT_PRIMARY, true);
            pill.setBackground(roundedBg(sel ? BLUE_PRIMARY : CARD_WHITE, 50, CARD_BORDER, sel ? 0 : 1));
            pill.setPadding(dp(12), dp(6), dp(12), dp(6));
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            );
            plp.rightMargin = dp(6);
            pill.setLayoutParams(plp);
            pill.setOnClickListener(v -> {
                filterCurrency = opt;
                render();
            });
            pills.addView(pill);
        }
        body.addView(pills);

        LinearLayout listWrap = column();
        LinearLayout.LayoutParams lwlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lwlp.topMargin = dp(12);
        listWrap.setLayoutParams(lwlp);
        body.addView(listWrap);

        Runnable populateList = () -> {
            listWrap.removeAllViews();
            String q = searchQuery.toLowerCase(Locale.getDefault()).trim();
            int count = 0;
            for (TxItem item : summary.allItems) {
                boolean curMatch = "ALL".equals(filterCurrency) || filterCurrency.equals(item.currency);
                boolean qMatch = q.isEmpty()
                        || item.category.toLowerCase(Locale.getDefault()).contains(q)
                        || item.note.toLowerCase(Locale.getDefault()).contains(q)
                        || item.currency.toLowerCase(Locale.getDefault()).contains(q);
                if (curMatch && qMatch) {
                    listWrap.addView(buildTxCard(item));
                    count++;
                }
            }
            if (count == 0) {
                listWrap.addView(emptyCard("Tidak ada transaksi yang cocok."));
            }
        };
        populateList.run();

        searchBox.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s.toString();
                populateList.run();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        pageContainer.addView(body);
    }

    // ==================== PROFILE / SETTINGS TAB ====================

    void renderProfileTab(WalletSummary summary) {
        LinearLayout top = column();
        top.setBackground(gradientBg(
                new int[]{Color.parseColor("#1D4ED8"), Color.parseColor("#4C1D95")},
                0, GradientDrawable.Orientation.TL_BR
        ));
        top.setPadding(dp(18), statusBarInset + dp(18), dp(18), dp(22));
        top.addView(label("ZULWALLET Pro", 22, Color.WHITE, true));
        TextView sub = label("Pengaturan keamanan, AI, kurs, & manajemen data", 12, Color.parseColor("#DBEAFE"), false);
        sub.setPadding(0, dp(4), 0, 0);
        top.addView(sub);
        pageContainer.addView(top);

        LinearLayout body = column();
        body.setPadding(dp(16), dp(14), dp(16), dp(24));

        body.addView(settingRow(
                "ZUL AI Assistant",
                "Catat transaksi otomatis & analisis pintar",
                IconView.TYPE_AI, PURPLE_ACCENT, v -> showAiAssistantDialog()
        ));
        boolean pinActive = !prefs.getString("pin_code", "").isEmpty();
        body.addView(settingRow(
                "Kunci PIN Aplikasi",
                pinActive ? "Aktif (4 digit)" : "Nonaktif \u2022 Ketuk untuk aktifkan",
                IconView.TYPE_SHIELD, BLUE_PRIMARY, v -> showPinSetupDialog()
        ));
        body.addView(settingRow(
                "Target Tabungan",
                formatMoney(prefs.getFloat("savings_goal", 1000f), getDisplayCurrency()),
                IconView.TYPE_GOAL, GREEN_ACCENT, v -> showGoalBudgetDialog(true)
        ));
        body.addView(settingRow(
                "Batas Budget Bulanan",
                formatMoney(prefs.getFloat("monthly_budget", 500f), getDisplayCurrency()),
                IconView.TYPE_BUDGET, AMBER_ACCENT, v -> showGoalBudgetDialog(false)
        ));
        body.addView(settingRow(
                "Atur Kurs Konversi",
                String.format(Locale.getDefault(), "1 MYR = %.0f IDR", prefs.getFloat("rate_myr_idr", 3650f)),
                IconView.TYPE_EXCHANGE, CYAN_ACCENT, v -> showRateSettingsDialog()
        ));
        body.addView(settingRow(
                "Export & Bagikan Laporan",
                summary.allItems.size() + " transaksi tersimpan",
                IconView.TYPE_EXPORT, BLUE_DARK, v -> exportSummary(summary)
        ));

        TextView ver = label("ZULWALLET 2.3 \u2022 Smart AI Edition", 11, TEXT_SECONDARY, false);
        ver.setGravity(Gravity.CENTER);
        ver.setPadding(0, dp(18), 0, dp(8));
        body.addView(ver);

        pageContainer.addView(body);
    }

    LinearLayout settingRow(String title, String subtitle, int iconType, int color, View.OnClickListener listener) {
        LinearLayout card = row();
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.bottomMargin = dp(10);
        card.setLayoutParams(lp);
        card.setBackground(roundedBg(CARD_WHITE, 16, CARD_BORDER, 1));
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        card.setOnClickListener(listener);

        IconView ico = new IconView(this, iconType, color, Color.parseColor("#EFF6FF"));
        ico.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
        card.addView(ico);

        LinearLayout info = column();
        info.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        info.setPadding(dp(12), 0, dp(8), 0);
        info.addView(label(title, 14, TEXT_PRIMARY, true));
        info.addView(label(subtitle, 12, TEXT_SECONDARY, false));
        card.addView(info);

        card.addView(label("\u203A", 20, TEXT_SECONDARY, true));
        return card;
    }

    // ==================== BOTTOM NAVIGATION BAR ====================

    void renderBottomNav() {
        LinearLayout bar = row();
        bar.setBackgroundColor(CARD_WHITE);
        bar.setPadding(dp(6), dp(8), dp(6), navBarInset + dp(8));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            bar.setElevation(dp(10));
        }

        View topLine = new View(this);
        topLine.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
        topLine.setBackgroundColor(CARD_BORDER);
        bottomNavHost.addView(topLine);

        bar.addView(navItem("Home", IconView.TYPE_HOME, activeTab == 0, v -> {
            activeTab = 0;
            render();
        }));
        bar.addView(navItem("Transfer", IconView.TYPE_TRANSFER, false, v -> transferDialog()));

        LinearLayout centerWrap = column();
        centerWrap.setGravity(Gravity.CENTER);
        centerWrap.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        FrameLayout fab = new FrameLayout(this);
        fab.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        fab.setBackground(gradientBg(
                new int[]{Color.parseColor("#06B6D4"), Color.parseColor("#3B82F6"), Color.parseColor("#8B5CF6")},
                50, GradientDrawable.Orientation.TL_BR
        ));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            fab.setElevation(dp(4));
        }
        IconView plusIcon = new IconView(this, IconView.TYPE_PLUS, Color.WHITE, Color.TRANSPARENT);
        plusIcon.setLayoutParams(new FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER));
        fab.addView(plusIcon);
        fab.setOnClickListener(v -> showQuickAddMenu());
        centerWrap.addView(fab);
        bar.addView(centerWrap);

        bar.addView(navItem("Activity", IconView.TYPE_ACTIVITY, activeTab == 1, v -> {
            activeTab = 1;
            render();
        }));
        bar.addView(navItem("Profile", IconView.TYPE_PROFILE, activeTab == 2, v -> {
            activeTab = 2;
            render();
        }));

        bottomNavHost.addView(bar);
    }

    LinearLayout navItem(String text, int iconType, boolean active, View.OnClickListener listener) {
        LinearLayout wrap = column();
        wrap.setGravity(Gravity.CENTER);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        wrap.setOnClickListener(listener);

        int color = active ? BLUE_PRIMARY : TEXT_SECONDARY;
        IconView ico = new IconView(this, iconType, color, Color.TRANSPARENT);
        ico.setLayoutParams(new LinearLayout.LayoutParams(dp(24), dp(24)));
        wrap.addView(ico);

        TextView lbl = label(text, 10, color, active);
        lbl.setPadding(0, dp(3), 0, 0);
        wrap.addView(lbl);
        return wrap;
    }

    // ==================== ICON BUTTON BUILDERS ====================

    LinearLayout quickIconButton(String title, int iconType, int tileBg, int iconColor, View.OnClickListener listener

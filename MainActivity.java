package com.zulwallet.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.AlarmClock;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.BackgroundColorSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {

    // Diisi otomatis oleh GitHub Actions dari Secrets (ZUL_AI_KEY)
    static final String EMBEDDED_AI_KEY = "__ZUL_AI_KEY__";

    static final int REQ_CAMERA = 9001;
    static final int REQ_GALLERY = 9002;
    static final int REQ_FILE = 9003;
    static final int REQ_VOICE_DICTATE = 9004;
    static final int REQ_VOICE_LIVE = 9005;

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
    final Handler mainHandler = new Handler(Looper.getMainLooper());

    WalletDb db;
    SharedPreferences prefs;
    TextToSpeech tts;
    boolean ttsReady = false;
    long speakingMsgId = -1;
    boolean autoSpeakNextReply = false;

    FrameLayout appShell;
    LinearLayout mainColumn;
    ScrollView mainScroll;
    LinearLayout pageContainer;
    LinearLayout aiInputHost;
    LinearLayout bottomNavHost;
    LinearLayout pinOverlay;

    int statusBarInset = 0;
    boolean imeVisible = false;

    int activeTab = 0; // 0=Home, 1=Activity, 2=Profile, 3=ZUL AI
    String filterCurrency = "ALL";
    String searchQuery = "";
    boolean pinUnlocked = false;
    String pinInput = "";

    boolean aiThinking = false;
    boolean aiImageTaskActive = false;
    boolean forceImageMode = false;
    Attachment pendingAttachment = null;
    String draftPrompt = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        super.onCreate(savedInstanceState);

        System.setProperty("http.keepAlive", "false");

        Window w = getWindow();
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            w.setStatusBarColor(Color.parseColor("#1D4ED8"));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                w.getDecorView().setSystemUiVisibility(0);
            }
        }

        db = new WalletDb(this);
        prefs = getSharedPreferences("zulwallet_prefs", MODE_PRIVATE);

        initTts();

        appShell = new FrameLayout(this);
        appShell.setBackgroundColor(BG_PAGE);

        mainColumn = column();
        mainColumn.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ));

        mainScroll = new ScrollView(this);
        mainScroll.setFillViewport(true);
        mainScroll.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        mainScroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ));
        mainScroll.setBackgroundColor(BG_PAGE);

        pageContainer = column();
        mainScroll.addView(pageContainer);
        mainColumn.addView(mainScroll);

        aiInputHost = column();
        mainColumn.addView(aiInputHost);

        bottomNavHost = column();
        mainColumn.addView(bottomNavHost);

        appShell.addView(mainColumn);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT_WATCH) {
            appShell.setOnApplyWindowInsetsListener((v, insets) -> {
                int top = insets.getSystemWindowInsetTop();
                int bottom = insets.getSystemWindowInsetBottom();
                boolean isImeNow = bottom > dp(120);

                mainColumn.setPadding(0, 0, 0, bottom);

                if (activeTab == 3) {
                    bottomNavHost.setVisibility(isImeNow ? View.GONE : View.VISIBLE);
                    if (isImeNow && !imeVisible) {
                        mainScroll.post(() -> mainScroll.fullScroll(View.FOCUS_DOWN));
                    }
                } else {
                    bottomNavHost.setVisibility(View.VISIBLE);
                }
                imeVisible = isImeNow;

                if (top != statusBarInset) {
                    statusBarInset = top;
                    if (pinUnlocked && !isImeNow) {
                        render();
                    }
                }
                return insets.consumeSystemWindowInsets();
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

    @Override
    protected void onDestroy() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        stopSpeaking();
        if (activeTab != 0) {
            activeTab = 0;
            render();
        } else {
            super.onBackPressed();
        }
    }

    // ==================== TEXT-TO-SPEECH & VOICE INTERACTION ====================

    void initTts() {
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int res = tts.setLanguage(new Locale("id", "ID"));
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(Locale.getDefault());
                }
                tts.setSpeechRate(1.02f);
                ttsReady = true;
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String utteranceId) {}
                    @Override public void onDone(String utteranceId) {
                        mainHandler.post(() -> {
                            speakingMsgId = -1;
                            if (activeTab == 3 && !aiThinking) render();
                        });
                    }
                    @Override public void onError(String utteranceId) {
                        mainHandler.post(() -> {
                            speakingMsgId = -1;
                            if (activeTab == 3 && !aiThinking) render();
                        });
                    }
                });
            }
        });
    }

    String cleanTextForSpeech(String text) {
        if (text == null) return "";
        String s = text.replaceAll("(?s)```.*?```", " Kode program ditampilkan di layar. ");
        s = s.replaceAll("[*#`_~>]", " ");
        s = s.replaceAll("https?://\\S+", " tautan ");
        s = s.replaceAll("\\s+", " ").trim();
        if (s.length() > 3000) s = s.substring(0, 3000);
        return s;
    }

    void toggleSpeakMessage(long msgId, String text) {
        if (speakingMsgId == msgId) {
            stopSpeaking();
            render();
            return;
        }
        speakText(msgId, text);
    }

    void speakText(long msgId, String text) {
        if (!ttsReady || tts == null) {
            Toast.makeText(this, "Mesin suara belum siap di HP ini", Toast.LENGTH_SHORT).show();
            return;
        }
        String clean = cleanTextForSpeech(text);
        if (clean.isEmpty()) return;
        tts.stop();
        speakingMsgId = msgId;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            tts.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "zul_tts_" + msgId);
        } else {
            tts.speak(clean, TextToSpeech.QUEUE_FLUSH, null);
        }
        if (activeTab == 3 && !aiThinking) render();
    }

    void stopSpeaking() {
        if (tts != null) tts.stop();
        speakingMsgId = -1;
    }

    void launchVoiceInput(boolean liveInteractive) {
        stopSpeaking();
        try {
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID");
            i.putExtra(RecognizerIntent.EXTRA_PROMPT, liveInteractive
                    ? "Bicara dengan ZUL AI (jawaban akan dibacakan)..."
                    : "Ucapkan pertanyaanmu...");
            startActivityForResult(i, liveInteractive ? REQ_VOICE_LIVE : REQ_VOICE_DICTATE);
        } catch (Exception e) {
            Toast.makeText(this, "Pengenalan suara tidak tersedia di perangkat ini", Toast.LENGTH_SHORT).show();
        }
    }

    // ==================== CAMERA / GALLERY / FILE / VOICE RESULT HANDLER ====================

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;

        try {
            if (requestCode == REQ_VOICE_DICTATE || requestCode == REQ_VOICE_LIVE) {
                ArrayList<String> results = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                if (results != null && !results.isEmpty()) {
                    String spoken = results.get(0).trim();
                    if (!spoken.isEmpty()) {
                        activeTab = 3;
                        if (requestCode == REQ_VOICE_LIVE) {
                            autoSpeakNextReply = true;
                            sendOmniPrompt(spoken);
                        } else {
                            draftPrompt = draftPrompt.isEmpty() ? spoken : (draftPrompt + " " + spoken);
                            render();
                        }
                    }
                }
                return;
            }

            if (requestCode == REQ_CAMERA) {
                Bundle extras = data.getExtras();
                if (extras != null) {
                    Object obj = extras.get("data");
                    if (obj instanceof Bitmap) {
                        attachBitmap((Bitmap) obj, "Foto_Kamera.jpg");
                        return;
                    }
                }
                Toast.makeText(this, "Gagal mengambil foto kamera", Toast.LENGTH_SHORT).show();
            } else if (requestCode == REQ_GALLERY) {
                Uri uri = data.getData();
                if (uri != null) {
                    Bitmap bmp = decodeScaledBitmap(uri, 1024);
                    if (bmp != null) {
                        attachBitmap(bmp, getDisplayName(uri, "Gambar.jpg"));
                    } else {
                        Toast.makeText(this, "Tidak bisa membaca gambar", Toast.LENGTH_SHORT).show();
                    }
                }
            } else if (requestCode == REQ_FILE) {
                Uri uri = data.getData();
                if (uri != null) {
                    String name = getDisplayName(uri, "File");
                    String mime = getContentResolver().getType(uri);
                    if (mime == null) mime = guessMimeFromName(name);
                    if (mime.startsWith("image/")) {
                        Bitmap bmp = decodeScaledBitmap(uri, 1024);
                        if (bmp != null) {
                            attachBitmap(bmp, name);
                            return;
                        }
                    }
                    byte[] bytes = readUriBytes(uri, 4 * 1024 * 1024);
                    if (bytes == null || bytes.length == 0) {
                        Toast.makeText(this, "File kosong atau terlalu besar (maks 4 MB)", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Attachment att = new Attachment();
                    att.isImage = false;
                    att.name = name;
                    att.mimeType = mime;
                    att.bytes = bytes;
                    if (isTextMime(mime, name)) {
                        String txt = new String(bytes, StandardCharsets.UTF_8);
                        if (txt.length() > 16000) txt = txt.substring(0, 16000) + "\n...(terpotong)";
                        att.textContent = txt;
                    }
                    pendingAttachment = att;
                    activeTab = 3;
                    render();
                }
            }
        } catch (Exception e) {
            Toast.makeText(this, "Gagal memproses: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    void attachBitmap(Bitmap bmp, String name) {
        byte[] jpeg = bitmapToJpeg(bmp, 86);
        String savedPath = saveBytesToAppStorage(jpeg, "att_", ".jpg");
        Attachment att = new Attachment();
        att.isImage = true;
        att.name = name;
        att.mimeType = "image/jpeg";
        att.bytes = jpeg;
        att.localPath = savedPath;
        pendingAttachment = att;
        activeTab = 3;
        render();
    }

    void attachExistingImageForEdit(String path) {
        try {
            Bitmap bmp = BitmapFactory.decodeFile(path);
            if (bmp == null) {
                Toast.makeText(this, "File gambar tidak ditemukan", Toast.LENGTH_SHORT).show();
                return;
            }
            bmp = scaleBitmapMax(bmp, 1024);
            byte[] jpeg = bitmapToJpeg(bmp, 88);
            Attachment att = new Attachment();
            att.isImage = true;
            att.name = "Edit_Gambar.jpg";
            att.mimeType = "image/jpeg";
            att.bytes = jpeg;
            att.localPath = path;
            pendingAttachment = att;
            forceImageMode = true;
            activeTab = 3;
            render();
            Toast.makeText(this, "Ketik perintah edit gambar lalu kirim", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Gagal memuat gambar", Toast.LENGTH_SHORT).show();
        }
    }

    void launchCamera() {
        try {
            startActivityForResult(new Intent(MediaStore.ACTION_IMAGE_CAPTURE), REQ_CAMERA);
        } catch (Exception e) {
            Toast.makeText(this, "Kamera tidak tersedia di perangkat ini", Toast.LENGTH_SHORT).show();
        }
    }

    void launchGallery() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("image/*");
            startActivityForResult(i, REQ_GALLERY);
        } catch (Exception e) {
            Toast.makeText(this, "Tidak bisa membuka galeri", Toast.LENGTH_SHORT).show();
        }
    }

    void launchFilePicker() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, REQ_FILE);
        } catch (Exception e) {
            Toast.makeText(this, "Tidak bisa membuka pemilih file", Toast.LENGTH_SHORT).show();
        }
    }

    Bitmap decodeScaledBitmap(Uri uri, int maxSide) {
        try (InputStream is = getContentResolver().openInputStream(uri)) {
            if (is == null) return null;
            Bitmap raw = BitmapFactory.decodeStream(is);
            if (raw == null) return null;
            return scaleBitmapMax(raw, maxSide);
        } catch (Exception e) {
            return null;
        }
    }

    Bitmap scaleBitmapMax(Bitmap src, int maxSide) {
        int w = src.getWidth();
        int h = src.getHeight();
        if (w <= maxSide && h <= maxSide) return src;
        float ratio = Math.min((float) maxSide / w, (float) maxSide / h);
        return Bitmap.createScaledBitmap(src, Math.max(1, Math.round(w * ratio)), Math.max(1, Math.round(h * ratio)), true);
    }

    byte[] bitmapToJpeg(Bitmap bmp, int quality) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.JPEG, quality, baos);
        return baos.toByteArray();
    }

    byte[] readUriBytes(Uri uri, int maxBytes) {
        try (InputStream is = getContentResolver().openInputStream(uri)) {
            if (is == null) return null;
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n, total = 0;
            while ((n = is.read(buf)) != -1) {
                total += n;
                if (total > maxBytes) return null;
                baos.write(buf, 0, n);
            }
            return baos.toByteArray();
        } catch (Exception e) {
            return null;
        }
    }

    String getDisplayName(Uri uri, String fallback) {
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String n = c.getString(idx);
                    if (n != null && !n.trim().isEmpty()) return n;
                }
            }
        } catch (Exception ignored) {}
        return fallback;
    }

    String guessMimeFromName(String name) {
        String low = name.toLowerCase(Locale.US);
        if (low.endsWith(".pdf")) return "application/pdf";
        if (low.endsWith(".png")) return "image/png";
        if (low.endsWith(".jpg") || low.endsWith(".jpeg")) return "image/jpeg";
        if (low.endsWith(".webp")) return "image/webp";
        if (low.endsWith(".txt") || low.endsWith(".java") || low.endsWith(".js")
                || low.endsWith(".html") || low.endsWith(".css") || low.endsWith(".json")
                || low.endsWith(".csv") || low.endsWith(".xml") || low.endsWith(".py")
                || low.endsWith(".md")) return "text/plain";
        return "application/octet-stream";
    }

    boolean isTextMime(String mime, String name) {
        if (mime != null && (mime.startsWith("text/") || mime.contains("json") || mime.contains("xml") || mime.contains("javascript"))) {
            return true;
        }
        String low = name.toLowerCase(Locale.US);
        return low.endsWith(".txt") || low.endsWith(".md") || low.endsWith(".csv")
                || low.endsWith(".json") || low.endsWith(".java") || low.endsWith(".py")
                || low.endsWith(".html") || low.endsWith(".css") || low.endsWith(".js")
                || low.endsWith(".yml") || low.endsWith(".yaml") || low.endsWith(".xml");
    }

    String saveBytesToAppStorage(byte[] data, String prefix, String ext) {
        try {
            File f = new File(getFilesDir(), prefix + System.currentTimeMillis() + ext);
            try (FileOutputStream fos = new FileOutputStream(f)) {
                fos.write(data);
            }
            return f.getAbsolutePath();
        } catch (Exception e) {
            return null;
        }
    }

    Uri saveImageToGallery(Bitmap bmp, String titlePrefix) {
        try {
            ContentResolver cr = getContentResolver();
            ContentValues cv = new ContentValues();
            String fileName = titlePrefix + "_" + System.currentTimeMillis() + ".jpg";
            cv.put(MediaStore.Images.Media.DISPLAY_NAME, fileName);
            cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            if (Build.VERSION.SDK_INT >= 29) {
                cv.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/ZULWALLET");
            }
            Uri uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
            if (uri != null) {
                try (OutputStream os = cr.openOutputStream(uri)) {
                    if (os != null) {
                        bmp.compress(Bitmap.CompressFormat.JPEG, 94, os);
                        return uri;
                    }
                }
            }
        } catch (Exception ignored) {}
        return null;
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

        TextView sub = label("Super Wallet & ZUL AI Voice", 13, Color.parseColor("#BFDBFE"), false);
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
        logoAnim.setDuration(600);
        logoAnim.setInterpolator(new OvershootInterpolator(1.6f));
        logoAnim.start();

        ObjectAnimator pulseAnim = ObjectAnimator.ofPropertyValuesHolder(
                pulseRing,
                PropertyValuesHolder.ofFloat("scaleX", 0.9f, 1.55f),
                PropertyValuesHolder.ofFloat("scaleY", 0.9f, 1.55f),
                PropertyValuesHolder.ofFloat("alpha", 0.85f, 0f)
        );
        pulseAnim.setStartDelay(200);
        pulseAnim.setDuration(900);
        pulseAnim.setInterpolator(new DecelerateInterpolator());
        pulseAnim.start();

        title.animate().alpha(1f).translationY(0f).setStartDelay(240).setDuration(440)
                .setInterpolator(new DecelerateInterpolator()).start();
        sub.animate().alpha(1f).translationY(0f).setStartDelay(380).setDuration(420)
                .setInterpolator(new DecelerateInterpolator()).start();

        barTrack.animate().alpha(1f).setStartDelay(360).setDuration(240).start();
        ObjectAnimator barAnim = ObjectAnimator.ofFloat(barFill, "scaleX", 0f, 1f);
        barAnim.setStartDelay(400);
        barAnim.setDuration(900);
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
                mainColumn.animate().alpha(1f).translationY(0f).setDuration(350)
                        .setInterpolator(new DecelerateInterpolator()).start();
            }

            splash.animate()
                    .alpha(0f)
                    .scaleX(1.08f)
                    .scaleY(1.08f)
                    .setDuration(380)
                    .setInterpolator(new DecelerateInterpolator())
                    .setListener(new AnimatorListenerAdapter() {
                        @Override
                        public void onAnimationEnd(Animator animation) {
                            appShell.removeView(splash);
                        }
                    }).start();
        }, 1450);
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

            TextView cancelBtn = label("Tutup", 13, Color.parseColor("#CBD5E1"), true);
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

    // ==================== BUILT-IN IMAGE VIEWER & FILTER STUDIO ====================

    void showImageStudioDialog(String imgPath) {
        final Bitmap original = BitmapFactory.decodeFile(imgPath);
        if (original == null) {
            Toast.makeText(this, "Gambar tidak ditemukan", Toast.LENGTH_SHORT).show();
            return;
        }

        final Bitmap[] currentBmp = new Bitmap[]{original.copy(Bitmap.Config.ARGB_8888, true)};
        final int[] rotation = new int[]{0};
        final int[] activeFilter = new int[]{0};
        final String[] overlayText = new String[]{""};

        LinearLayout box = column();

        ImageView preview = new ImageView(this);
        preview.setAdjustViewBounds(true);
        preview.setMaxHeight(dp(290));
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.setBackground(roundedBg(Color.parseColor("#0B1120"), 16, Color.parseColor("#44FFFFFF"), 1));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            preview.setClipToOutline(true);
        }
        preview.setImageBitmap(currentBmp[0]);
        box.addView(preview);

        Runnable applyEdits = () -> {
            Bitmap src = original;
            if (rotation[0] % 360 != 0) {
                Matrix m = new Matrix();
                m.postRotate(rotation[0]);
                src = Bitmap.createBitmap(src, 0, 0, src.getWidth(), src.getHeight(), m, true);
            }
            Bitmap out = Bitmap.createBitmap(src.getWidth(), src.getHeight(), Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            ColorMatrix cm = new ColorMatrix();
            if (activeFilter[0] == 1) {
                cm.set(new float[]{1.15f, 0, 0, 0, 18, 0, 1.15f, 0, 0, 18, 0, 0, 1.15f, 0, 18, 0, 0, 0, 1, 0});
            } else if (activeFilter[0] == 2) {
                cm.set(new float[]{1.35f, 0, 0, 0, -35, 0, 1.35f, 0, 0, -35, 0, 0, 1.35f, 0, -35, 0, 0, 0, 1, 0});
            } else if (activeFilter[0] == 3) {
                cm.setSaturation(0f);
            } else if (activeFilter[0] == 4) {
                cm.set(new float[]{1.18f, 0, 0, 0, 12, 0, 1.04f, 0, 0, 4, 0, 0, 0.88f, 0, -10, 0, 0, 0, 1, 0});
            } else if (activeFilter[0] == 5) {
                cm.set(new float[]{0.92f, 0, 0, 0, -8, 0, 1.02f, 0, 0, 4, 0, 0, 1.24f, 0, 16, 0, 0, 0, 1, 0});
            }
            p.setColorFilter(new ColorMatrixColorFilter(cm));
            c.drawBitmap(src, 0, 0, p);

            if (!overlayText[0].isEmpty()) {
                Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
                tp.setColor(Color.WHITE);
                tp.setTypeface(Typeface.DEFAULT_BOLD);
                float tSize = Math.max(24f, out.getWidth() * 0.065f);
                tp.setTextSize(tSize);
                tp.setTextAlign(Paint.Align.CENTER);
                tp.setShadowLayer(8f, 0f, 3f, Color.BLACK);
                c.drawText(overlayText[0], out.getWidth() / 2f, out.getHeight() - tSize * 0.9f, tp);
            }
            currentBmp[0] = out;
            preview.setImageBitmap(out);
        };

        TextView fLbl = glassFieldLabel("FILTER INSTAN");
        fLbl.setPadding(dp(2), dp(12), 0, dp(6));
        box.addView(fLbl);

        String[] filters = {"Asli", "Cerah", "Kontras", "B&W", "Hangat", "Sinematik"};
        LinearLayout fRow1 = row();
        LinearLayout fRow2 = row();
        LinearLayout.LayoutParams r2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        r2Lp.topMargin = dp(6);
        fRow2.setLayoutParams(r2Lp);

        for (int i = 0; i < filters.length; i++) {
            final int idx = i;
            TextView pill = label(filters[i], 11, Color.WHITE, true);
            pill.setGravity(Gravity.CENTER);
            pill.setBackground(roundedBg(Color.parseColor("#24FFFFFF"), 12, Color.parseColor("#44FFFFFF"), 1));
            pill.setPadding(dp(8), dp(8), dp(8), dp(8));
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            plp.setMargins(dp(3), 0, dp(3), 0);
            pill.setLayoutParams(plp);
            pill.setOnClickListener(v -> {
                activeFilter[0] = idx;
                applyEdits.run();
            });
            if (i < 3) fRow1.addView(pill);
            else fRow2.addView(pill);
        }
        box.addView(fRow1);
        box.addView(fRow2);

        TextView tLbl = glassFieldLabel("TEKS PADA GAMBAR (OPSIONAL)");
        tLbl.setPadding(dp(2), dp(12), 0, dp(5));
        box.addView(tLbl);

        EditText captionInput = glassInput("Ketik teks watermark/judul...", "", InputType.TYPE_CLASS_TEXT);
        captionInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                overlayText[0] = s.toString().trim();
                applyEdits.run();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        box.addView(captionInput);

        LinearLayout toolRow = row();
        TextView rotBtn = label("\uD83D\uDD04 Putar 90\u00B0", 12, Color.WHITE, true);
        rotBtn.setGravity(Gravity.CENTER);
        rotBtn.setBackground(roundedBg(Color.parseColor("#263B82F6"), 12, Color.parseColor("#6693C5FD"), 1));
        rotBtn.setPadding(dp(10), dp(10), dp(10), dp(10));
        LinearLayout.LayoutParams rotLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        rotLp.rightMargin = dp(6);
        rotBtn.setLayoutParams(rotLp);
        rotBtn.setOnClickListener(v -> {
            rotation[0] = (rotation[0] + 90) % 360;
            applyEdits.run();
        });
        toolRow.addView(rotBtn);

        TextView aiEditBtn = label("\u2728 Edit dgn AI", 12, Color.WHITE, true);
        aiEditBtn.setGravity(Gravity.CENTER);
        aiEditBtn.setBackground(gradientBg(
                new int[]{Color.parseColor("#6D28D9"), BLUE_PRIMARY}, 12, GradientDrawable.Orientation.LEFT_RIGHT
        ));
        aiEditBtn.setPadding(dp(10), dp(10), dp(10), dp(10));
        aiEditBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        toolRow.addView(aiEditBtn);
        box.addView(toolRow);

        final Dialog[] ref = new Dialog[1];
        aiEditBtn.setOnClickListener(v -> {
            byte[] jpg = bitmapToJpeg(currentBmp[0], 88);
            String newPath = saveBytesToAppStorage(jpg, "edit_", ".jpg");
            ref[0].dismiss();
            if (newPath != null) attachExistingImageForEdit(newPath);
        });

        ref[0] = createGlassDialog(
                "Studio Edit Gambar",
                "Ubah filter, putar, tambah teks, atau edit dengan ZUL AI",
                box,
                "Bagikan", () -> {
                    Uri u = saveImageToGallery(currentBmp[0], "ZULAI");
                    if (u != null) {
                        Intent share = new Intent(Intent.ACTION_SEND);
                        share.setType("image/jpeg");
                        share.putExtra(Intent.EXTRA_STREAM, u);
                        share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivity(Intent.createChooser(share, "Bagikan Gambar"));
                    } else {
                        Toast.makeText(this, "Gagal menyiapkan gambar", Toast.LENGTH_SHORT).show();
                    }
                },
                "Simpan Galeri", () -> {
                    Uri u = saveImageToGallery(currentBmp[0], "ZULAI");
                    Toast.makeText(this, u != null ? "Tersimpan di Galeri (Pictures/ZULWALLET)" : "Gagal menyimpan gambar", Toast.LENGTH_SHORT).show();
                    if (u != null) ref[0].dismiss();
                }
        );
        ref[0].show();
    }

    // ==================== LIVE HTML / APP RUNNER (WEBVIEW) ====================

    void showHtmlPreviewDialog(String htmlCode) {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout root = column();
        root.setBackgroundColor(Color.parseColor("#0F172A"));
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ));

        LinearLayout topBar = row();
        topBar.setBackground(gradientBg(
                new int[]{Color.parseColor("#1D4ED8"), Color.parseColor("#6D28D9")},
                0, GradientDrawable.Orientation.LEFT_RIGHT
        ));
        topBar.setPadding(dp(14), dp(12), dp(14), dp(12));

        TextView title = label("\u25B6\uFE0F ZUL AI Live Preview", 15, Color.WHITE, true);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topBar.addView(title);

        TextView closeBtn = label("Tutup \u2715", 12, Color.WHITE, true);
        closeBtn.setBackground(roundedBg(Color.parseColor("#33FFFFFF"), 50, Color.parseColor("#66FFFFFF"), 1));
        closeBtn.setPadding(dp(12), dp(6), dp(12), dp(6));
        closeBtn.setOnClickListener(v -> dialog.dismiss());
        topBar.addView(closeBtn);
        root.addView(topBar);

        WebView web = new WebView(this);
        web.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ));
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setUseWideViewPort(true);
        ws.setLoadWithOverviewMode(true);
        web.setWebChromeClient(new WebChromeClient());
        web.loadDataWithBaseURL(null, htmlCode, "text/html", "UTF-8", null);
        root.addView(web);

        dialog.setContentView(root);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            w.setBackgroundDrawable(new ColorDrawable(Color.parseColor("#0F172A")));
        }
        dialog.show();
    }

    String extractHtmlCode(String text) {
        if (text == null) return null;
        Matcher m1 = Pattern.compile("(?is)```html\\s*(.*?)```").matcher(text);
        if (m1.find()) return m1.group(1).trim();
        Matcher m2 = Pattern.compile("(?is)(<!DOCTYPE html>.*?</html>|<html.*?</html>)").matcher(text);
        if (m2.find()) return m2.group(1).trim();
        return null;
    }

    // ==================== PREFS & AI KEY ====================

    String getDisplayCurrency() {
        return prefs.getString("display_cur", "MYR");
    }

    boolean isBalanceHidden() {
        return prefs.getBoolean("hide_balance", false);
    }

    String getActiveAiKey() {
        String manual = prefs.getString("zul_ai_key", "").trim();
        if (!manual.isEmpty()) return manual;
        if (!"__ZUL_AI_KEY__".equals(EMBEDDED_AI_KEY) && !EMBEDDED_AI_KEY.trim().isEmpty()) {
            return EMBEDDED_AI_KEY.trim();
        }
        return "";
    }

    String getProviderLabel(String key) {
        if (key == null || key.isEmpty()) return "";
        if (key.startsWith("sk-")) return "ChatGPT";
        String m = prefs.getString("cached_gemini_model", "").trim();
        return m.isEmpty() ? "ZUL AI Pro" : "ZUL AI \u2022 " + m.replace("-latest", "");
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

    List<ChatMsg> loadChatMessages() {
        List<ChatMsg> list = new ArrayList<>();
        Cursor c = db.getReadableDatabase().rawQuery(
                "SELECT id, role, text, created, img_path FROM ai_chat ORDER BY id ASC", null
        );
        while (c.moveToNext()) {
            list.add(new ChatMsg(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4)));
        }
        c.close();
        return list;
    }

    long saveChatMessage(String role, String text, String imgPath) {
        ContentValues cv = new ContentValues();
        cv.put("role", role);
        cv.put("text", text);
        cv.put("created", new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()));
        cv.put("img_path", imgPath);
        return db.getWritableDatabase().insert("ai_chat", null, cv);
    }

    // ==================== RENDER ROOT ====================

    void render() {
        pageContainer.removeAllViews();
        aiInputHost.removeAllViews();
        bottomNavHost.removeAllViews();
        bottomNavHost.setVisibility(View.VISIBLE);

        // Adapt status bar & background cleanly for ZUL AI minimalist white theme
        boolean isAi = (activeTab == 3);
        mainScroll.setBackgroundColor(isAi ? CARD_WHITE : BG_PAGE);
        appShell.setBackgroundColor(isAi ? CARD_WHITE : BG_PAGE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            Window w = getWindow();
            w.setStatusBarColor(isAi ? Color.WHITE : Color.parseColor("#1D4ED8"));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                w.getDecorView().setSystemUiVisibility(isAi ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR : 0);
            }
        }

        WalletSummary summary = loadSummary();

        if (activeTab == 0) {
            renderHome(summary);
        } else if (activeTab == 1) {
            renderActivityTab(summary);
        } else if (activeTab == 2) {
            renderProfileTab(summary);
        } else {
            renderAiTab(summary);
        }
        renderBottomNav();
    }

    // ==================== ZUL AI MINIMALIST CHAT & VOICE UI (v3.4) ====================

    void renderAiTab(WalletSummary summary) {
        String activeKey = getActiveAiKey();
        boolean ready = !activeKey.isEmpty();
        List<ChatMsg> history = loadChatMessages();
        boolean isEmpty = history.isEmpty() && !aiThinking;

        // 1. Minimalist Floating Top Bar (Matches Ref 1 & 2)
        LinearLayout topBar = row();
        topBar.setBackgroundColor(CARD_WHITE);
        topBar.setPadding(dp(14), statusBarInset + dp(10), dp(14), dp(10));

        // Left circular menu button (=)
        FrameLayout menuBtn = circleIconButton(IconView.TYPE_MENU, TEXT_PRIMARY, v -> showAiQuickMenu());
        topBar.addView(menuBtn);

        if (isEmpty) {
            // Center-left soft blue pill (ZUL AI badge)
            LinearLayout badgePill = row();
            LinearLayout.LayoutParams bplp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            );
            bplp.leftMargin = dp(10);
            badgePill.setLayoutParams(bplp);
            badgePill.setBackground(roundedBg(Color.parseColor("#EFF6FF"), 50, 0, 0));
            badgePill.setPadding(dp(12), dp(8), dp(14), dp(8));
            badgePill.setOnClickListener(v -> showAiActivationDialog());

            IconView starIco = new IconView(this, IconView.TYPE_AI, BLUE_PRIMARY, Color.TRANSPARENT);
            LinearLayout.LayoutParams silp = new LinearLayout.LayoutParams(dp(16), dp(16));
            silp.rightMargin = dp(6);
            starIco.setLayoutParams(silp);
            badgePill.addView(starIco);
            badgePill.addView(label(ready ? "ZUL AI Pro" : "Aktifkan AI", 13, BLUE_PRIMARY, true));
            topBar.addView(badgePill);

            View spacer = new View(this);
            spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
            topBar.addView(spacer);

            // Right circular voice-interact / new-chat button
            FrameLayout rightBtn = circleIconButton(IconView.TYPE_NEW_CHAT, TEXT_PRIMARY, v -> {
                stopSpeaking();
                pendingAttachment = null;
                forceImageMode = false;
                render();
            });
            topBar.addView(rightBtn);
        } else {
            View spacer = new View(this);
            spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
            topBar.addView(spacer);

            // Right grouped pill: New Chat + More Menu (Matches Ref 2)
            LinearLayout rightPill = row();
            rightPill.setBackground(roundedBg(CARD_WHITE, 50, Color.parseColor("#E5E7EB"), 1));
            rightPill.setPadding(dp(8), dp(6), dp(8), dp(6));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                rightPill.setElevation(dp(2));
            }

            IconView newChatIco = new IconView(this, IconView.TYPE_NEW_CHAT, TEXT_PRIMARY, Color.TRANSPARENT);
            LinearLayout.LayoutParams nclp = new LinearLayout.LayoutParams(dp(24), dp(24));
            nclp.setMargins(dp(6), dp(2), dp(10), dp(2));
            newChatIco.setLayoutParams(nclp);
            newChatIco.setOnClickListener(v -> {
                stopSpeaking();
                db.getWritableDatabase().delete("ai_chat", null, null);
                pendingAttachment = null;
                forceImageMode = false;
                render();
            });
            rightPill.addView(newChatIco);

            TextView moreIco = label("\u22EE", 19, TEXT_PRIMARY, true);
            moreIco.setPadding(dp(6), 0, dp(8), 0);
            moreIco.setOnClickListener(v -> showAiQuickMenu());
            rightPill.addView(moreIco);

            topBar.addView(rightPill);
        }

        pageContainer.addView(topBar);

        // 2. Main Chat Body
        LinearLayout body = column();
        body.setBackgroundColor(CARD_WHITE);
        body.setPadding(dp(16), dp(8), dp(16), dp(18));

        if (isEmpty) {
            // Clean spacious empty state with bottom quick-action rows (Matches Ref 1)
            LinearLayout spacerCol = column();
            spacerCol.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams sclp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(240)
            );
            spacerCol.setLayoutParams(sclp);

            IconView heroStar = new IconView(this, IconView.TYPE_AI, BLUE_PRIMARY, Color.parseColor("#EFF6FF"));
            heroStar.setLayoutParams(new LinearLayout.LayoutParams(dp(56), dp(56)));
            spacerCol.addView(heroStar);

            TextView greet = label("Ada yang bisa ZUL AI bantu?", 20, TEXT_PRIMARY, true);
            greet.setPadding(0, dp(14), 0, dp(4));
            spacerCol.addView(greet);

            TextView sub = label(
                    ready ? getProviderLabel(activeKey) + " \u2022 Suara, Kamera & Gambar siap"
                            : "Ketuk 'Aktifkan AI' di atas untuk memasang kunci",
                    12, TEXT_SECONDARY, false
            );
            spacerCol.addView(sub);
            body.addView(spacerCol);

            // 3 Minimalist Quick Actions above input (Matches Ref 1)
            body.addView(minimalSuggestionRow("\uD83C\uDF93", "Pelajari sesuatu", v -> {
                draftPrompt = "Jelaskan secara singkat tentang ";
                render();
            }));
            body.addView(minimalSuggestionRow("\uD83D\uDDBC\uFE0F", "Buat gambar", v -> {
                forceImageMode = true;
                render();
            }));
            body.addView(minimalSuggestionRow("\u270F\uFE0F", "Tulis atau edit", v -> {
                draftPrompt = "Bantu saya menulis ";
                render();
            }));
        } else {
            // Minimalist Chat Stream (Matches Ref 2)
            for (ChatMsg m : history) {
                boolean isUser = "user".equals(m.role);
                LinearLayout wrap = column();
                LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                );
                wlp.bottomMargin = dp(18);
                wrap.setLayoutParams(wlp);

                if (isUser) {
                    wrap.setGravity(Gravity.END);
                    LinearLayout bubble = column();
                    LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    );
                    blp.leftMargin = dp(52);
                    bubble.setLayoutParams(blp);
                    bubble.setPadding(dp(15), dp(11), dp(15), dp(11));
                    bubble.setBackground(roundedBg(Color.parseColor("#EFF3F9"), 22, 0, 0));

                    if (m.imgPath != null && new File(m.imgPath).exists()) {
                        bubble.addView(buildBubbleImageView(m.imgPath, dp(200)));
                    }
                    if (m.text != null && !m.text.isEmpty()) {
                        TextView ut = label(m.text, 15, TEXT_PRIMARY, false);
                        ut.setLineSpacing(dp(2), 1.12f);
                        if (m.imgPath != null) ut.setPadding(0, dp(8), 0, 0);
                        bubble.addView(ut);
                    }
                    wrap.addView(bubble);
                } else {
                    // Clean full-width AI response directly on white background (Matches Ref 2)
                    LinearLayout aiCol = column();
                    aiCol.setLayoutParams(new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    ));

                    final boolean hasImg = m.imgPath != null && new File(m.imgPath).exists();
                    if (hasImg) {
                        aiCol.addView(buildBubbleImageView(m.imgPath, dp(280)));
                    }

                    if (m.text != null && !m.text.isEmpty()) {
                        renderRichAiContent(aiCol, m.text, hasImg);
                    }

                    // Minimalist Action Row (TTS Speaker, Copy, Edit/Save, Run HTML, Share)
                    LinearLayout footerRow = row();
                    LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    );
                    flp.topMargin = dp(10);
                    footerRow.setLayoutParams(flp);

                    boolean isSpeakingThis = (speakingMsgId == m.id);
                    TextView ttsBtn = label(isSpeakingThis ? "\u23F9\uFE0F Stop" : "\uD83D\uDD0A Dengar", 12,
                            isSpeakingThis ? RED_ACCENT : TEXT_SECONDARY, true);
                    ttsBtn.setBackground(roundedBg(isSpeakingThis ? Color.parseColor("#FFE4E6") : Color.parseColor("#F3F4F6"), 50, 0, 0));
                    ttsBtn.setPadding(dp(11), dp(6), dp(11), dp(6));
                    ttsBtn.setOnClickListener(v -> toggleSpeakMessage(m.id, m.text));
                    footerRow.addView(ttsBtn);

                    if (hasImg) {
                        TextView editImgBtn = label("\uD83C\uDFA8 Edit", 12, Color.WHITE, true);
                        editImgBtn.setBackground(roundedBg(BLUE_PRIMARY, 50, 0, 0));
                        editImgBtn.setPadding(dp(11), dp(6), dp(11), dp(6));
                        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                        );
                        elp.leftMargin = dp(6);
                        editImgBtn.setLayoutParams(elp);
                        editImgBtn.setOnClickListener(v -> showImageStudioDialog(m.imgPath));
                        footerRow.addView(editImgBtn);

                        TextView saveBtn = label("\uD83D\uDCBE Simpan", 12, GREEN_ACCENT, true);
                        saveBtn.setBackground(roundedBg(Color.parseColor("#ECFDF5"), 50, 0, 0));
                        saveBtn.setPadding(dp(10), dp(6), dp(10), dp(6));
                        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                        );
                        slp.leftMargin = dp(6);
                        saveBtn.setLayoutParams(slp);
                        saveBtn.setOnClickListener(v -> {
                            Bitmap b = BitmapFactory.decodeFile(m.imgPath);
                            if (b != null) {
                                Uri u = saveImageToGallery(b, "ZULAI");
                                Toast.makeText(this, u != null ? "Gambar disimpan ke Galeri" : "Gagal menyimpan", Toast.LENGTH_SHORT).show();
                            }
                        });
                        footerRow.addView(saveBtn);
                    } else {
                        TextView copyBtn = label("\uD83D\uDCCB Salin", 12, TEXT_SECONDARY, true);
                        copyBtn.setBackground(roundedBg(Color.parseColor("#F3F4F6"), 50, 0, 0));
                        copyBtn.setPadding(dp(10), dp(6), dp(10), dp(6));
                        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                        );
                        clp.leftMargin = dp(6);
                        copyBtn.setLayoutParams(clp);
                        copyBtn.setOnClickListener(v -> {
                            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                            if (cm != null) {
                                cm.setPrimaryClip(ClipData.newPlainText("ZUL AI", m.text));
                                Toast.makeText(this, "Teks disalin", Toast.LENGTH_SHORT).show();
                            }
                        });
                        footerRow.addView(copyBtn);
                    }

                    final String htmlSnippet = extractHtmlCode(m.text);
                    if (htmlSnippet != null) {
                        TextView runBtn = label("\u25B6\uFE0F Jalankan", 12, Color.WHITE, true);
                        runBtn.setBackground(gradientBg(
                                new int[]{GREEN_ACCENT, CYAN_ACCENT}, 50, GradientDrawable.Orientation.LEFT_RIGHT
                        ));
                        runBtn.setPadding(dp(12), dp(6), dp(12), dp(6));
                        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                        );
                        rlp.leftMargin = dp(6);
                        runBtn.setLayoutParams(rlp);
                        runBtn.setOnClickListener(v -> showHtmlPreviewDialog(htmlSnippet));
                        footerRow.addView(runBtn);
                    }

                    TextView shareBtn = label("\uD83D\uDCE4", 13, TEXT_SECONDARY, true);
                    shareBtn.setBackground(roundedBg(Color.parseColor("#F3F4F6"), 50, 0, 0));
                    shareBtn.setPadding(dp(10), dp(5), dp(10), dp(5));
                    LinearLayout.LayoutParams shlp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    );
                    shlp.leftMargin = dp(6);
                    shareBtn.setLayoutParams(shlp);
                    shareBtn.setOnClickListener(v -> {
                        if (hasImg) {
                            Bitmap b = BitmapFactory.decodeFile(m.imgPath);
                            Uri u = b != null ? saveImageToGallery(b, "ZULAI") : null;
                            if (u != null) {
                                Intent s = new Intent(Intent.ACTION_SEND);
                                s.setType("image/jpeg");
                                s.putExtra(Intent.EXTRA_STREAM, u);
                                s.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                                startActivity(Intent.createChooser(s, "Bagikan Gambar ZUL AI"));
                                return;
                            }
                        }
                        Intent s = new Intent(Intent.ACTION_SEND);
                        s.setType("text/plain");
                        s.putExtra(Intent.EXTRA_TEXT, m.text);
                        startActivity(Intent.createChooser(s, "Bagikan hasil ZUL AI"));
                    });
                    footerRow.addView(shareBtn);

                    aiCol.addView(footerRow);
                    wrap.addView(aiCol);
                }
                body.addView(wrap);
            }
        }

        // MODERN ANIMATED Z SEARCH LOADER CARD
        if (aiThinking) {
            body.addView(buildModernZLoaderCard(aiImageTaskActive));
        }

        pageContainer.addView(body);

        // 3. Floating Pill Input Bar (Matches Ref 1 & 2)
        LinearLayout inputOuter = column();
        inputOuter.setBackgroundColor(CARD_WHITE);
        inputOuter.setPadding(dp(12), dp(6), dp(12), dp(10));

        if (pendingAttachment != null || forceImageMode) {
            LinearLayout attBar = row();
            attBar.setBackground(roundedBg(Color.parseColor("#EFF6FF"), 16, Color.parseColor("#BFDBFE"), 1));
            attBar.setPadding(dp(10), dp(8), dp(10), dp(8));
            LinearLayout.LayoutParams abLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            );
            abLp.bottomMargin = dp(8);
            attBar.setLayoutParams(abLp);

            if (pendingAttachment != null) {
                if (pendingAttachment.isImage && pendingAttachment.localPath != null) {
                    Bitmap thumb = BitmapFactory.decodeFile(pendingAttachment.localPath);
                    if (thumb != null) {
                        ImageView iv = new ImageView(this);
                        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                        iv.setImageBitmap(thumb);
                        iv.setBackground(roundedBg(Color.WHITE, 10, CARD_BORDER, 1));
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) iv.setClipToOutline(true);
                        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(dp(40), dp(40));
                        tlp.rightMargin = dp(10);
                        iv.setLayoutParams(tlp);
                        iv.setOnClickListener(v -> showImageStudioDialog(pendingAttachment.localPath));
                        attBar.addView(iv);
                    }
                }
                LinearLayout infoCol = column();
                infoCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                String prefix = pendingAttachment.isImage ? "\uD83D\uDDBC\uFE0F " : "\uD83D\uDCCE ";
                infoCol.addView(label(prefix + pendingAttachment.name, 12, BLUE_DARK, true));
                String subTxt = forceImageMode
                        ? "Mode Edit Gambar AI aktif"
                        : (pendingAttachment.isImage ? "Ketuk thumbnail untuk filter, atau kirim" : "File siap dianalisis ZUL AI");
                infoCol.addView(label(subTxt, 10, TEXT_SECONDARY, false));
                attBar.addView(infoCol);
            } else {
                TextView modeChip = label("\uD83C\uDFA8 Mode Buat Gambar AI Aktif", 12, PURPLE_ACCENT, true);
                modeChip.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                attBar.addView(modeChip);
            }

            TextView rmBtn = label("\u2715", 13, RED_ACCENT, true);
            rmBtn.setGravity(Gravity.CENTER);
            rmBtn.setBackground(roundedBg(Color.parseColor("#FFE4E6"), 50, 0, 0));
            rmBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(26), dp(26)));
            rmBtn.setOnClickListener(v -> {
                pendingAttachment = null;
                forceImageMode = false;
                render();
            });
            attBar.addView(rmBtn);
            inputOuter.addView(attBar);
        }

        // The Floating White Pill Container
        LinearLayout pillBar = row();
        pillBar.setBackground(roundedBg(CARD_WHITE, 28, Color.parseColor("#E2E8F0"), 1));
        pillBar.setPadding(dp(8), dp(6), dp(6), dp(6));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            pillBar.setElevation(dp(4));
        }

        // Left: (+) Attachment Button
        TextView attachBtn = label("+", 24, TEXT_PRIMARY, false);
        attachBtn.setGravity(Gravity.CENTER);
        attachBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(38), dp(38)));
        attachBtn.setOnClickListener(v -> showAttachMenuDialog());
        pillBar.addView(attachBtn);

        // Center: Text Input
        EditText promptBox = new EditText(this);
        promptBox.setHint(forceImageMode
                ? (pendingAttachment != null ? "Perintah edit gambar..." : "Deskripsikan gambar...")
                : (isEmpty ? "Tanya ZUL AI" : "Balas ke ZUL AI"));
        if (!draftPrompt.isEmpty()) {
            promptBox.setText(draftPrompt);
            promptBox.setSelection(draftPrompt.length());
            draftPrompt = "";
        }
        promptBox.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        promptBox.setTextColor(TEXT_PRIMARY);
        promptBox.setHintTextColor(Color.parseColor("#94A3B8"));
        promptBox.setFocusable(true);
        promptBox.setFocusableInTouchMode(true);
        promptBox.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        promptBox.setMaxLines(4);
        promptBox.setBackgroundColor(Color.TRANSPARENT);
        promptBox.setPadding(dp(6), dp(8), dp(6), dp(8));
        promptBox.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        promptBox.setOnClickListener(v -> {
            v.requestFocus();
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(v, InputMethodManager.SHOW_IMPLICIT);
        });
        pillBar.addView(promptBox);

        // Right 1: Microphone Icon (Speech-to-Text Dictation)
        IconView micBtn = new IconView(this, IconView.TYPE_MIC, TEXT_PRIMARY, Color.TRANSPARENT);
        LinearLayout.LayoutParams micLp = new LinearLayout.LayoutParams(dp(36), dp(36));
        micLp.rightMargin = dp(4);
        micBtn.setLayoutParams(micLp);
        micBtn.setOnClickListener(v -> launchVoiceInput(false));
        pillBar.addView(micBtn);

        // Right 2: Blue Circle Action Button (Waveform for Live Voice / Up-Arrow for Send)
        FrameLayout actionCircle = new FrameLayout(this);
        actionCircle.setLayoutParams(new LinearLayout.LayoutParams(dp(38), dp(38)));
        actionCircle.setBackground(roundedBg(BLUE_PRIMARY, 50, 0, 0));

        IconView waveIcon = new IconView(this, IconView.TYPE_WAVE, Color.WHITE, Color.TRANSPARENT);
        waveIcon.setLayoutParams(new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));

        IconView sendIcon = new IconView(this, IconView.TYPE_SEND_UP, Color.WHITE, Color.TRANSPARENT);
        sendIcon.setLayoutParams(new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));

        boolean hasContentInit = !promptBox.getText().toString().trim().isEmpty() || pendingAttachment != null;
        waveIcon.setVisibility(hasContentInit ? View.GONE : View.VISIBLE);
        sendIcon.setVisibility(hasContentInit ? View.VISIBLE : View.GONE);

        actionCircle.addView(waveIcon);
        actionCircle.addView(sendIcon);

        promptBox.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                boolean hasText = s.toString().trim().length() > 0 || pendingAttachment != null;
                waveIcon.setVisibility(hasText ? View.GONE : View.VISIBLE);
                sendIcon.setVisibility(hasText ? View.VISIBLE : View.GONE);
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        actionCircle.setOnClickListener(v -> {
            String text = promptBox.getText().toString().trim();
            if (text.isEmpty() && pendingAttachment == null) {
                // Interactive Voice Mode (Speak -> AI replies -> AI speaks aloud!)
                launchVoiceInput(true);
            } else if (!aiThinking) {
                promptBox.setText("");
                sendOmniPrompt(text.isEmpty() ? "Analisis lampiran ini." : text);
            }
        });

        pillBar.addView(actionCircle);
        inputOuter.addView(pillBar);
        aiInputHost.addView(inputOuter);

        mainScroll.post(() -> mainScroll.fullScroll(View.FOCUS_DOWN));
    }

    FrameLayout circleIconButton(int iconType, int iconColor, View.OnClickListener listener) {
        FrameLayout btn = new FrameLayout(this);
        btn.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
        btn.setBackground(roundedBg(CARD_WHITE, 50, Color.parseColor("#E5E7EB"), 1));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            btn.setElevation(dp(2));
        }
        IconView ico = new IconView(this, iconType, iconColor, Color.TRANSPARENT);
        ico.setLayoutParams(new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        btn.addView(ico);
        btn.setOnClickListener(listener);
        return btn;
    }

    LinearLayout minimalSuggestionRow(String emoji, String text, View.OnClickListener listener) {
        LinearLayout r = row();
        r.setPadding(dp(6), dp(12), dp(6), dp(12));
        r.setOnClickListener(listener);

        TextView e = label(emoji, 18, TEXT_PRIMARY, false);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(dp(34), ViewGroup.LayoutParams.WRAP_CONTENT);
        e.setLayoutParams(elp);
        r.addView(e);

        r.addView(label(text, 15, Color.parseColor("#334155"), false));
        return r;
    }

    // Rich Markdown + Styled Code Blocks (Matches Ref 2)
    void renderRichAiContent(LinearLayout container, String rawText, boolean hasImgAbove) {
        Pattern codePattern = Pattern.compile("(?s)```([a-zA-Z0-9_+-]*)\\s*\\n?(.*?)```");
        Matcher matcher = codePattern.matcher(rawText);
        int lastEnd = 0;
        boolean firstBlock = true;

        while (matcher.find()) {
            String before = rawText.substring(lastEnd, matcher.start()).trim();
            if (!before.isEmpty()) {
                TextView tv = createFormattedProseView(before);
                if (firstBlock && hasImgAbove) tv.setPadding(0, dp(10), 0, 0);
                else if (!firstBlock) tv.setPadding(0, dp(10), 0, 0);
                container.addView(tv);
                firstBlock = false;
            }

            String lang = matcher.group(1).trim().toUpperCase(Locale.US);
            if (lang.isEmpty()) lang = "CODE";
            String code = matcher.group(2).trim();
            container.addView(buildStyledCodeCard(lang, code));
            firstBlock = false;
            lastEnd = matcher.end();
        }

        String tail = rawText.substring(lastEnd).trim();
        if (!tail.isEmpty()) {
            TextView tv = createFormattedProseView(tail);
            if (firstBlock && hasImgAbove) tv.setPadding(0, dp(10), 0, 0);
            else if (!firstBlock) tv.setPadding(0, dp(10), 0, 0);
            container.addView(tv);
        }
    }

    TextView createFormattedProseView(String text) {
        SpannableStringBuilder ssb = new SpannableStringBuilder();
        Pattern token = Pattern.compile("(\\*\\*(.+?)\\*\\*|`([^`]+)`)");
        Matcher m = token.matcher(text);
        int idx = 0;
        while (m.find()) {
            if (m.start() > idx) {
                ssb.append(text.substring(idx, m.start()));
            }
            if (m.group(2) != null) {
                int s = ssb.length();
                ssb.append(m.group(2));
                ssb.setSpan(new StyleSpan(Typeface.BOLD), s, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else if (m.group(3) != null) {
                int s = ssb.length();
                ssb.append(" ").append(m.group(3)).append(" ");
                ssb.setSpan(new BackgroundColorSpan(Color.parseColor("#F1F5F9")), s, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ssb.setSpan(new TypefaceSpan("monospace"), s, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            idx = m.end();
        }
        if (idx < text.length()) {
            ssb.append(text.substring(idx));
        }

        TextView tv = new TextView(this);
        tv.setText(ssb);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        tv.setTextColor(TEXT_PRIMARY);
        tv.setLineSpacing(dp(3), 1.15f);
        return tv;
    }

    LinearLayout buildStyledCodeCard(String lang, String code) {
        LinearLayout card = column();
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        clp.topMargin = dp(10);
        clp.bottomMargin = dp(6);
        card.setLayoutParams(clp);
        card.setBackground(roundedBg(Color.parseColor("#F4F6F9"), 16, Color.parseColor("#E5E7EB"), 1));
        card.setPadding(dp(14), dp(10), dp(14), dp(12));

        LinearLayout hdr = row();
        TextView langLbl = label(lang, 11, TEXT_SECONDARY, true);
        langLbl.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        hdr.addView(langLbl);

        TextView copyCodeBtn = label("\uD83D\uDCCB Salin", 11, TEXT_PRIMARY, true);
        copyCodeBtn.setPadding(dp(8), dp(4), dp(4), dp(4));
        copyCodeBtn.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("Code", code));
                Toast.makeText(this, "Kode disalin", Toast.LENGTH_SHORT).show();
            }
        });
        hdr.addView(copyCodeBtn);
        card.addView(hdr);

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        hlp.topMargin = dp(8);
        hsv.setLayoutParams(hlp);

        TextView codeTv = new TextView(this);
        codeTv.setText(code);
        codeTv.setTypeface(Typeface.MONOSPACE);
        codeTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        codeTv.setTextColor(Color.parseColor("#1E293B"));
        codeTv.setLineSpacing(dp(2), 1.1f);
        hsv.addView(codeTv);
        card.addView(hsv);

        return card;
    }

    void showAiQuickMenu() {
        LinearLayout box = column();
        final Dialog[] ref = new Dialog[1];

        boolean autoTts = prefs.getBoolean("auto_tts_mode", false);
        box.addView(glassOptionRow("\uD83D\uDD0A  Bacakan Jawaban Otomatis (TTS)", autoTts ? "\u2713 Aktif" : "Mati", autoTts, v -> {
            prefs.edit().putBoolean("auto_tts_mode", !autoTts).apply();
            ref[0].dismiss();
            Toast.makeText(this, !autoTts ? "Suara otomatis diaktifkan" : "Suara otomatis dimatikan", Toast.LENGTH_SHORT).show();
        }));
        box.addView(glassOptionRow("\uD83C\uDF99\uFE0F  Mulai Interaksi Suara", "Bicara", false, v -> {
            ref[0].dismiss();
            launchVoiceInput(true);
        }));
        box.addView(glassOptionRow("\uD83D\uDD11  Pengaturan Kunci AI", getProviderLabel(getActiveAiKey()), false, v -> {
            ref[0].dismiss();
            showAiActivationDialog();
        }));
        box.addView(glassOptionRow("\uD83D\uDDD1\uFE0F  Obrolan Baru (Reset)", "\u203A", false, v -> {
            stopSpeaking();
            db.getWritableDatabase().delete("ai_chat", null, null);
            pendingAttachment = null;
            forceImageMode = false;
            ref[0].dismiss();
            render();
        }));
        box.addView(glassOptionRow("\uD83C\uDFE0  Kembali ke Dompet", "\u203A", false, v -> {
            stopSpeaking();
            ref[0].dismiss();
            activeTab = 0;
            render();
        }));

        ref[0] = createGlassDialog("Menu ZUL AI", "Atur suara, kunci AI, dan navigasi", box, null, null, null, null);
        ref[0].show();
    }

    ImageView buildBubbleImageView(String path, int maxHeightPx) {
        ImageView iv = new ImageView(this);
        iv.setAdjustViewBounds(true);
        iv.setMaxHeight(maxHeightPx);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setBackground(roundedBg(Color.parseColor("#0F172A"), 16, Color.parseColor("#E2E8F0"), 1));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            iv.setClipToOutline(true);
        }
        Bitmap bmp = BitmapFactory.decodeFile(path);
        if (bmp != null) iv.setImageBitmap(bmp);
        iv.setOnClickListener(v -> showImageStudioDialog(path));
        return iv;
    }

    LinearLayout buildModernZLoaderCard(boolean isImageTask) {
        LinearLayout card = column();
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        clp.topMargin = dp(4);
        clp.bottomMargin = dp(8);
        card.setLayoutParams(clp);

        GradientDrawable cardBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{
                        Color.parseColor("#0F172A"),
                        Color.parseColor("#1E2952"),
                        Color.parseColor("#311B69")
                }
        );
        cardBg.setCornerRadius(dp(20));
        cardBg.setStroke(dp(1), Color.parseColor("#6638BDF8"));
        card.setBackground(cardBg);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            card.setElevation(dp(4));
        }

        LinearLayout topRow = row();

        ZSearchLoaderView zLoader = new ZSearchLoaderView(this);
        LinearLayout.LayoutParams zlp = new LinearLayout.LayoutParams(dp(56), dp(56));
        zlp.rightMargin = dp(12);
        zLoader.setLayoutParams(zlp);
        topRow.addView(zLoader);

        LinearLayout textCol = column();
        textCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView titleTv = label(
                isImageTask ? "ZUL AI sedang menggambar..." : "ZUL AI sedang mencari...",
                14, Color.WHITE, true
        );
        textCol.addView(titleTv);

        TextView subTv = label(
                isImageTask ? "Merender detail visual & warna modern" : "Memindai jawaban terbaik untukmu",
                11, Color.parseColor("#BAE6FD"), false
        );
        subTv.setPadding(0, dp(3), 0, 0);
        textCol.addView(subTv);

        ZShimmerBarView shimmer = new ZShimmerBarView(this);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(5)
        );
        sLp.topMargin = dp(9);
        shimmer.setLayoutParams(sLp);
        textCol.addView(shimmer);

        final String[] phrases = isImageTask
                ? new String[]{
                        "ZUL AI sedang menggambar...",
                        "Memproses komposisi & cahaya...",
                        "Menyempurnakan detail gambar..."
                }
                : new String[]{
                        "ZUL AI sedang mencari...",
                        "Menganalisis permintaanmu...",
                        "Menyusun jawaban paling akurat..."
                };
        final int[] step = new int[]{0};
        Runnable cycleText = new Runnable() {
            @Override
            public void run() {
                if (!aiThinking || !titleTv.isAttachedToWindow()) return;
                step[0] = (step[0] + 1) % phrases.length;
                titleTv.setText(phrases[step[0]]);
                titleTv.postDelayed(this, 1800);
            }
        };
        titleTv.postDelayed(cycleText, 1800);

        topRow.addView(textCol);
        card.addView(topRow);
        return card;
    }

    void showAttachMenuDialog() {
        LinearLayout box = column();
        final Dialog[] ref = new Dialog[1];

        box.addView(glassOptionRow("\uD83D\uDCF7  Kamera HP", "Foto langsung", false, v -> {
            ref[0].dismiss();
            launchCamera();
        }));
        box.addView(glassOptionRow("\uD83D\uDDBC\uFE0F  Pilih Gambar dari Galeri", "Analisis / Edit", false, v -> {
            ref[0].dismiss();
            launchGallery();
        }));
        box.addView(glassOptionRow("\uD83D\uDCCE  Kirim File / Dokumen", "PDF, TXT, Kode", false, v -> {
            ref[0].dismiss();
            launchFilePicker();
        }));
        box.addView(glassOptionRow("\uD83C\uDFA8  Buat / Edit Gambar AI", forceImageMode ? "\u2713 Aktif" : "AI Studio", forceImageMode, v -> {
            forceImageMode = !forceImageMode;
            ref[0].dismiss();
            render();
        }));

        ref[0] = createGlassDialog("Lampirkan & Studio Gambar", "Kirim foto, file, atau buat gambar dengan ZUL AI", box, null, null, null, null);
        ref[0].show();
    }

    // ==================== ZUL AI OMNI CLOUD ENGINE ====================

    boolean isImageGenOrEditRequest(String text, Attachment att) {
        if (forceImageMode) return true;
        String low = text.toLowerCase(Locale.getDefault());
        if (low.contains("html") || low.contains("kode") || low.contains("coding")) return false;
        if (att != null && att.isImage) {
            return low.contains("edit gambar") || low.contains("edit foto")
                    || low.contains("ubah gambar") || low.contains("ubah foto")
                    || low.contains("ganti latar") || low.contains("ganti background")
                    || low.contains("hapus background") || low.contains("hapus latar")
                    || low.contains("ubah jadi") || low.contains("jadikan ")
                    || low.contains("tambahkan ") || low.contains("ubah warna");
        }
        return low.contains("buat gambar") || low.contains("buatkan gambar")
                || low.contains("bikin gambar") || low.contains("bikinkan gambar")
                || low.contains("generate image") || low.contains("create image")
                || low.contains("gambarin") || low.contains("lukiskan")
                || low.startsWith("gambar ") || low.contains("buat ilustrasi")
                || low.contains("buatkan ilustrasi") || low.contains("buat logo")
                || low.contains("buatkan logo");
    }

    void sendOmniPrompt(String userText) {
        stopSpeaking();
        final Attachment attSnapshot = pendingAttachment;
        final boolean isImgTask = isImageGenOrEditRequest(userText, attSnapshot);
        final boolean shouldSpeakReply = autoSpeakNextReply || prefs.getBoolean("auto_tts_mode", false);
        autoSpeakNextReply = false;

        String displayUserText = userText;
        String userImgPath = null;
        if (attSnapshot != null) {
            if (attSnapshot.isImage) {
                userImgPath = attSnapshot.localPath;
            } else {
                displayUserText = "\uD83D\uDCCE [" + attSnapshot.name + "]\n" + userText;
            }
        }

        saveChatMessage("user", displayUserText, userImgPath);
        pendingAttachment = null;
        forceImageMode = false;

        final String key = getActiveAiKey();
        if (key.isEmpty()) {
            saveChatMessage("model", runBasicOfflineFallback(userText), null);
            render();
            return;
        }

        aiThinking = true;
        aiImageTaskActive = isImgTask;
        render();

        final WalletSummary snapshot = loadSummary();
        final List<ChatMsg> history = loadChatMessages();
        final String dispCur = getDisplayCurrency();

        new Thread(() -> {
            AiReply reply;
            if (isImgTask) {
                reply = callCloudImageGenOrEdit(key, userText, attSnapshot);
            } else {
                String rawReply = callCloudLlm(key, snapshot, dispCur, history, attSnapshot);
                reply = new AiReply(executeOmniActions(rawReply), null);
            }
            mainHandler.post(() -> {
                aiThinking = false;
                aiImageTaskActive = false;
                long newId = saveChatMessage("model", reply.text, reply.imgPath);
                render();
                if (shouldSpeakReply && reply.text != null && !reply.text.isEmpty()) {
                    speakText(newId, reply.text);
                }
            });
        }).start();
    }

    // -------------------- IMAGE GENERATION & EDITING --------------------

    AiReply callCloudImageGenOrEdit(String key, String prompt, Attachment att) {
        if (key.startsWith("sk-")) {
            return callOpenAiImage(key, prompt);
        }
        return callGeminiImageGenOrEdit(key, prompt, att);
    }

    AiReply callGeminiImageGenOrEdit(String apiKey, String prompt, Attachment att) {
        List<String> imgModels = discoverGeminiImageModels(apiKey);
        if (imgModels.isEmpty()) {
            imgModels.add("gemini-2.5-flash-image");
            imgModels.add("gemini-2.0-flash-preview-image-generation");
        }

        String lastErr = "Server pembuatan gambar sedang sibuk.";
        List<String> tried = new ArrayList<>();
        int count = 0;
        for (String model : imgModels) {
            if (tried.contains(model)) continue;
            tried.add(model);
            count++;
            AiReply r = requestGeminiImageModel(apiKey, model, prompt, att);
            if (r.imgPath != null) return r;
            lastErr = r.text;
            if (count >= 4) break;
        }

        if (att == null || !att.isImage) {
            List<String> imagenModels = discoverImagenModels(apiKey);
            for (String m : imagenModels) {
                tried.add(m);
                AiReply r = requestImagenPredict(apiKey, m, prompt);
                if (r.imgPath != null) return r;
                lastErr = r.text;
                break;
            }
        }

        return new AiReply(
                lastErr + "\n\nTip: Kamu juga bisa mengetuk foto yang dilampirkan untuk memakai **Studio Edit Filter** langsung tanpa batas kuota.\n(Model dicoba: " + joinList(tried) + ")",
                null
        );
    }

    List<String> discoverGeminiImageModels(String apiKey) {
        List<String> list = new ArrayList<>();
        HttpURLConnection conn = null;
        try {
            System.setProperty("http.keepAlive", "false");
            URL url = new URL("https://generativelanguage.googleapis.com/v1beta/models?key=" + apiKey);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(12000);
            conn.setReadTimeout(15000);
            conn.setUseCaches(false);
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("Connection", "close");
            conn.setRequestProperty("User-Agent", "ZULWALLET/3.4 (Android)");

            if (conn.getResponseCode() >= 200 && conn.getResponseCode() < 300) {
                JSONArray models = new JSONObject(readStream(conn.getInputStream())).optJSONArray("models");
                if (models != null) {
                    for (int i = 0; i < models.length(); i++) {
                        JSONObject obj = models.getJSONObject(i);
                        String name = obj.optString("name", "");
                        JSONArray methods = obj.optJSONArray("supportedGenerationMethods");
                        boolean canGen = false;
                        if (methods != null) {
                            for (int j = 0; j < methods.length(); j++) {
                                if ("generateContent".equals(methods.optString(j))) {
                                    canGen = true;
                                    break;
                                }
                            }
                        }
                        if (!canGen || !name.startsWith("models/gemini")) continue;
                        String shortName = name.substring("models/".length());
                        if (shortName.toLowerCase(Locale.US).contains("image")) {
                            list.add(shortName);
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
        Collections.sort(list, Collections.reverseOrder());
        return list;
    }

    List<String> discoverImagenModels(String apiKey) {
        List<String> list = new ArrayList<>();
        HttpURLConnection conn = null;
        try {
            System.setProperty("http.keepAlive", "false");
            URL url = new URL("https://generativelanguage.googleapis.com/v1beta/models?key=" + apiKey);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(12000);
            conn.setReadTimeout(15000);
            conn.setUseCaches(false);
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("Connection", "close");
            conn.setRequestProperty("User-Agent", "ZULWALLET/3.4 (Android)");

            if (conn.getResponseCode() >= 200 && conn.getResponseCode() < 300) {
                JSONArray models = new JSONObject(readStream(conn.getInputStream())).optJSONArray("models");
                if (models != null) {
                    for (int i = 0; i < models.length(); i++) {
                        String name = models.getJSONObject(i).optString("name", "");
                        if (name.startsWith("models/imagen")) {
                            list.add(name.substring("models/".length()));
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
        Collections.sort(list, Collections.reverseOrder());
        return list;
    }

    AiReply requestGeminiImageModel(String apiKey, String model, String prompt, Attachment att) {
        HttpURLConnection conn = null;
        try {
            System.setProperty("http.keepAlive", "false");
            URL url = new URL("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent?key=" + apiKey);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(45000);
            conn.setDoOutput(true);
            conn.setUseCaches(false);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("Connection", "close");
            conn.setRequestProperty("User-Agent", "ZULWALLET/3.4 (Android)");

            JSONArray parts = new JSONArray();
            parts.put(new JSONObject().put("text", prompt));
            if (att != null && att.isImage && att.bytes != null) {
                JSONObject inline = new JSONObject();
                inline.put("mime_type", att.mimeType != null ? att.mimeType : "image/jpeg");
                inline.put("data", Base64.encodeToString(att.bytes, Base64.NO_WRAP));
                parts.put(new JSONObject().put("inline_data", inline));
            }

            JSONObject content = new JSONObject();
            content.put("role", "user");
            content.put("parts", parts);

            JSONObject genCfg = new JSONObject();
            genCfg.put("responseModalities", new JSONArray().put("TEXT").put("IMAGE"));

            JSONObject root = new JSONObject();
            root.put("contents", new JSONArray().put(content));
            root.put("generationConfig", genCfg);

            byte[] outBytes = root.toString().getBytes(StandardCharsets.UTF_8);
            conn.setFixedLengthStreamingMode(outBytes.length);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(outBytes);
                os.flush();
            }

            int code = conn.getResponseCode();
            String resp = readStream(code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream());
            if (code >= 200 && code < 300) {
                JSONObject json = new JSONObject(resp);
                JSONArray cands = json.optJSONArray("candidates");
                if (cands != null && cands.length() > 0) {
                    JSONObject cObj = cands.getJSONObject(0).optJSONObject("content");
                    if (cObj != null) {
                        JSONArray rParts = cObj.optJSONArray("parts");
                        StringBuilder textOut = new StringBuilder();
                        String savedPath = null;
                        if (rParts != null) {
                            for (int i = 0; i < rParts.length(); i++) {
                                JSONObject p = rParts.getJSONObject(i);
                                if (p.has("text")) {
                                    textOut.append(p.optString("text", "")).append("\n");
                                }
                                JSONObject inl = p.optJSONObject("inlineData");
                                if (inl == null) inl = p.optJSONObject("inline_data");
                                if (inl != null && inl.has("data")) {
                                    byte[] imgBytes = Base64.decode(inl.getString("data"), Base64.DEFAULT);
                                    savedPath = saveBytesToAppStorage(imgBytes, "ai_", ".png");
                                }
                            }
                        }
                        if (savedPath != null) {
                            String caption = textOut.toString().trim();
                            if (caption.isEmpty()) caption = "\u2728 Gambar selesai dibuat oleh ZUL AI.";
                            return new AiReply(caption, savedPath);
                        }
                        if (textOut.length() > 0) {
                            return new AiReply(textOut.toString().trim(), null);
                        }
                    }
                }
                return new AiReply("Model " + model + " tidak mengembalikan gambar.", null);
            }
            String err = resp;
            try { err = new JSONObject(resp).getJSONObject("error").optString("message", resp); } catch (Exception ignored) {}
            return new AiReply("Gagal membuat gambar (" + code + "): " + err, null);
        } catch (Exception e) {
            return new AiReply("Koneksi pembuatan gambar terganggu: " + e.getMessage(), null);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    AiReply requestImagenPredict(String apiKey, String model, String prompt) {
        HttpURLConnection conn = null;
        try {
            System.setProperty("http.keepAlive", "false");
            URL url = new URL("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":predict?key=" + apiKey);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(45000);
            conn.setDoOutput(true);
            conn.setUseCaches(false);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("Connection", "close");

            JSONObject root = new JSONObject();
            root.put("instances", new JSONArray().put(new JSONObject().put("prompt", prompt)));
            root.put("parameters", new JSONObject().put("sampleCount", 1));

            byte[] outBytes = root.toString().getBytes(StandardCharsets.UTF_8);
            conn.setFixedLengthStreamingMode(outBytes.length);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(outBytes);
                os.flush();
            }

            int code = conn.getResponseCode();
            String resp = readStream(code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream());
            if (code >= 200 && code < 300) {
                JSONArray preds = new JSONObject(resp).optJSONArray("predictions");
                if (preds != null && preds.length() > 0) {
                    String b64 = preds.getJSONObject(0).optString("bytesBase64Encoded", "");
                    if (!b64.isEmpty()) {
                        byte[] imgBytes = Base64.decode(b64, Base64.DEFAULT);
                        String path = saveBytesToAppStorage(imgBytes, "ai_", ".png");
                        if (path != null) {
                            return new AiReply("\u2728 Gambar selesai dibuat oleh ZUL AI.", path);
                        }
                    }
                }
            }
            String err = resp;
            try { err = new JSONObject(resp).getJSONObject("error").optString("message", resp); } catch (Exception ignored) {}
            return new AiReply("Gagal membuat gambar (" + code + "): " + err, null);
        } catch (Exception e) {
            return new AiReply("Koneksi pembuatan gambar terganggu: " + e.getMessage(), null);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    AiReply callOpenAiImage(String apiKey, String prompt) {
        HttpURLConnection conn = null;
        try {
            System.setProperty("http.keepAlive", "false");
            URL url = new URL("https://api.openai.com/v1/images/generations");
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(45000);
            conn.setDoOutput(true);
            conn.setUseCaches(false);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Authorization", "Bearer " + apiKey);
            conn.setRequestProperty("Connection", "close");

            JSONObject body = new JSONObject();
            body.put("model", "dall-e-3");
            body.put("prompt", prompt);
            body.put("n", 1);
            body.put("size", "1024x1024");
            body.put("response_format", "b64_json");

            byte[] outBytes = body.toString().getBytes(StandardCharsets.UTF_8);
            conn.setFixedLengthStreamingMode(outBytes.length);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(outBytes);
                os.flush();
            }

            int code = conn.getResponseCode();
            String resp = readStream(code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream());
            if (code >= 200 && code < 300) {
                JSONArray data = new JSONObject(resp).optJSONArray("data");
                if (data != null && data.length() > 0) {
                    String b64 = data.getJSONObject(0).optString("b64_json", "");
                    if (!b64.isEmpty()) {
                        byte[] imgBytes = Base64.decode(b64, Base64.DEFAULT);
                        String path = saveBytesToAppStorage(imgBytes, "ai_", ".png");
                        if (path != null) {
                            return new AiReply("\u2728 Gambar selesai dibuat oleh ChatGPT.", path);
                        }
                    }
                }
            }
            String err = resp;
            try { err = new JSONObject(resp).getJSONObject("error").optString("message", resp); } catch (Exception ignored) {}
            return new AiReply("Gagal membuat gambar ChatGPT (" + code + "): " + err, null);
        } catch (Exception e) {
            return new AiReply("Koneksi gambar ChatGPT terganggu: " + e.getMessage(), null);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    // -------------------- MULTIMODAL CHAT --------------------

    List<ChatMsg> buildCleanHistory(List<ChatMsg> history) {
        List<ChatMsg> clean = new ArrayList<>();
        int start = Math.max(0, history.size() - 10);
        for (int i = start; i < history.size(); i++) {
            ChatMsg m = history.get(i);
            if (!"user".equals(m.role) && m.text != null && (m.text.startsWith("Gagal terhubung")
                    || m.text.startsWith("Tidak ada koneksi")
                    || m.text.startsWith("Otak ZUL AI Omni belum diaktivasi"))) {
                continue;
            }
            String safeText = m.text == null ? "" : m.text;
            if (!clean.isEmpty() && clean.get(clean.size() - 1).role.equals(m.role)) {
                ChatMsg prev = clean.get(clean.size() - 1);
                clean.set(clean.size() - 1, new ChatMsg(m.id, m.role, prev.text + "\n" + safeText, m.created, m.imgPath));
            } else {
                clean.add(new ChatMsg(m.id, m.role, safeText, m.created, m.imgPath));
            }
        }
        while (!clean.isEmpty() && !"user".equals(clean.get(0).role)) {
            clean.remove(0);
        }
        return clean;
    }

    String buildSystemPrompt(WalletSummary summary, String dispCur) {
        StringBuilder sb = new StringBuilder();
        sb.append("Kamu adalah ZUL AI, asisten AI serba bisa tanpa batas di dalam aplikasi Android ZULWALLET. ");
        sb.append("Kamu bisa menjawab pertanyaan apa saja dari segala bidang (sains, coding, bisnis, trading, bahasa, hiburan, analisis foto/struk/dokumen, cerita, resep, matematika, nasihat hidup, dll) dalam Bahasa Indonesia yang jelas, ramah, cerdas, dan langsung ke inti. ");
        sb.append("Kamu BUKAN hanya asisten dompet; perlakukan semua permintaan user dengan penuh kemampuan. ");
        sb.append("Jika user meminta dibuatkan aplikasi mini, game, kalkulator, atau website, berikan kode lengkap dalam satu file HTML+CSS+JS di dalam blok ```html ... ``` agar user bisa langsung menjalankannya di WebView aplikasi! ");
        sb.append("\n\nData dompet user saat ini (hanya sebutkan jika relevan): ")
                .append("Mata uang utama=").append(dispCur)
                .append(", Total Aset=").append(formatMoney(summary.totalAssetConverted, dispCur))
                .append(", Pemasukan=").append(formatMoney(summary.totalInConverted, dispCur))
                .append(", Pengeluaran=").append(formatMoney(summary.totalOutConverted, dispCur))
                .append(", Target=").append(prefs.getFloat("savings_goal", 1000f))
                .append(", Budget=").append(prefs.getFloat("monthly_budget", 500f)).append(".");
        sb.append("\n\nAKSI OTOMATIS (hanya sertakan di baris paling akhir jika user MEMINTA aksi berikut):\n")
                .append("- Catat transaksi dompet: [[TX:IN atau OUT:ANGKA:MYR/IDR/USD/SGD:KATEGORI:CATATAN]]\n")
                .append("- Ubah target tabungan: [[GOAL:ANGKA]]\n")
                .append("- Ubah budget bulanan: [[BUDGET:ANGKA]]\n")
                .append("- Catat utang/piutang: [[DEBT:UTANG atau PIUTANG:NAMA:ANGKA:MYR/IDR/USD/SGD]]\n")
                .append("- Tambah tugas/to-do: [[TODO:ISI TUGAS]]\n")
                .append("- Pasang alarm HP (format 24 jam): [[ALARM:JAM:MENIT:LABEL]]\n")
                .append("- Cari di Google: [[SEARCH:KATA KUNCI]]\n")
                .append("- Buka YouTube: [[YOUTUBE:KATA KUNCI]]\n")
                .append("- Buka Google Maps: [[MAPS:LOKASI]]\n")
                .append("- Kirim pesan WhatsApp: [[WA:ISI PESAN]]\n")
                .append("- Buka link website: [[OPEN_URL:https://...]]");
        return sb.toString();
    }

    String callCloudLlm(String key, WalletSummary summary, String dispCur, List<ChatMsg> history, Attachment att) {
        String sysPrompt = buildSystemPrompt(summary, dispCur);
        List<ChatMsg> cleanHistory = buildCleanHistory(history);

        if (key.startsWith("sk-")) {
            return callOpenAiApi(key, sysPrompt, cleanHistory, att);
        }
        return callGeminiWithAutoSwitch(key, sysPrompt, cleanHistory, att);
    }

    String callGeminiWithAutoSwitch(String apiKey, String sysPrompt, List<ChatMsg> history, Attachment att) {
        String cached = prefs.getString("cached_gemini_model", "").trim();
        List<String> tried = new ArrayList<>();
        String lastError = "Tidak ada koneksi internet atau server Gemini sedang sibuk.";

        if (!cached.isEmpty()) {
            tried.add(cached);
            ModelCallResult r = callGeminiModel(apiKey, cached, sysPrompt, history, att);
            if (r.ok) return r.text;
            lastError = r.text;
            if (!r.retryOtherModel) return r.text;
        }

        List<String> discovered = discoverGeminiModels(apiKey);
        if (discovered.isEmpty()) {
            discovered.add("gemini-3.8-flash");
        }

        int attempts = 0;
        for (String model : discovered) {
            if (tried.contains(model)) continue;
            tried.add(model);
            attempts++;
            ModelCallResult r = callGeminiModel(apiKey, model, sysPrompt, history, att);
            if (r.ok) {
                prefs.edit().putString("cached_gemini_model", model).apply();
                return r.text;
            }
            lastError = r.text;
            if (!r.retryOtherModel) return r.text;
            if (attempts >= 4) break;
        }

        return lastError + "\n\n(Model dicoba: " + joinList(tried) + ")";
    }

    List<String> discoverGeminiModels(String apiKey) {
        List<String> liteList = new ArrayList<>();
        List<String> flashList = new ArrayList<>();
        List<String> otherList = new ArrayList<>();
        HttpURLConnection conn = null;
        try {
            System.setProperty("http.keepAlive", "false");
            URL url = new URL("https://generativelanguage.googleapis.com/v1beta/models?key=" + apiKey);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(12000);
            conn.setReadTimeout(15000);
            conn.setUseCaches(false);
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("Connection", "close");
            conn.setRequestProperty("User-Agent", "ZULWALLET/3.4 (Android)");

            int code = conn.getResponseCode();
            if (code >= 200 && code < 300) {
                String resp = readStream(conn.getInputStream());
                JSONArray models = new JSONObject(resp).optJSONArray("models");
                if (models != null) {
                    for (int i = 0; i < models.length(); i++) {
                        JSONObject obj = models.getJSONObject(i);
                        String name = obj.optString("name", "");
                        JSONArray methods = obj.optJSONArray("supportedGenerationMethods");
                        boolean canGen = false;
                        if (methods != null) {
                            for (int j = 0; j < methods.length(); j++) {
                                if ("generateContent".equals(methods.optString(j))) {
                                    canGen = true;
                                    break;
                                }
                            }
                        }
                        if (!canGen || !name.startsWith("models/gemini")) continue;
                        String shortName = name.substring("models/".length());
                        String low = shortName.toLowerCase(Locale.US);
                        if (low.contains("image") || low.contains("tts") || low.contains("audio")
                                || low.contains("embedding") || low.contains("vision")
                                || low.contains("robotics") || low.contains("computer-use")
                                || low.contains("deep-research") || low.contains("aqa")
                                || low.contains("veo") || low.contains("imagen")) {
                            continue;
                        }
                        if (low.contains("flash") && low.contains("lite")) {
                            liteList.add(shortName);
                        } else if (low.contains("flash")) {
                            flashList.add(shortName);
                        } else {
                            otherList.add(shortName);
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
        Collections.sort(liteList, Collections.reverseOrder());
        Collections.sort(flashList, Collections.reverseOrder());
        Collections.sort(otherList, Collections.reverseOrder());

        List<String> ranked = new ArrayList<>();
        ranked.addAll(liteList);
        ranked.addAll(flashList);
        ranked.addAll(otherList);
        return ranked;
    }

    ModelCallResult callGeminiModel(String apiKey, String model, String sysPrompt, List<ChatMsg> history, Attachment att) {
        HttpURLConnection conn = null;
        try {
            System.setProperty("http.keepAlive", "false");
            URL url = new URL("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent?key=" + apiKey);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(14000);
            conn.setReadTimeout(att != null ? 38000 : 24000);
            conn.setDoOutput(true);
            conn.setUseCaches(false);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("Connection", "close");
            conn.setRequestProperty("User-Agent", "ZULWALLET/3.4 (Android)");

            JSONObject root = new JSONObject();
            JSONObject sysPart = new JSONObject().put("text", sysPrompt);
            root.put("system_instruction", new JSONObject().put("parts", new JSONArray().put(sysPart)));

            JSONArray contents = new JSONArray();
            for (int i = 0; i < history.size(); i++) {
                ChatMsg m = history.get(i);
                JSONObject item = new JSONObject();
                item.put("role", "user".equals(m.role) ? "user" : "model");
                JSONArray parts = new JSONArray();

                boolean isLast = (i == history.size() - 1) && "user".equals(m.role);
                String msgText = m.text;
                if (isLast && att != null && att.textContent != null) {
                    msgText = msgText + "\n\n--- ISI FILE (" + att.name + ") ---\n" + att.textContent;
                }
                parts.put(new JSONObject().put("text", msgText));

                if (isLast && att != null && att.bytes != null && att.textContent == null) {
                    JSONObject inline = new JSONObject();
                    inline.put("mime_type", att.mimeType != null ? att.mimeType : "image/jpeg");
                    inline.put("data", Base64.encodeToString(att.bytes, Base64.NO_WRAP));
                    parts.put(new JSONObject().put("inline_data", inline));
                }

                item.put("parts", parts);
                contents.put(item);
            }
            root.put("contents", contents);

            byte[] outBytes = root.toString().getBytes(StandardCharsets.UTF_8);
            conn.setFixedLengthStreamingMode(outBytes.length);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(outBytes);
                os.flush();
            }

            int code = conn.getResponseCode();
            String resp = readStream(code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream());
            if (code >= 200 && code < 300) {
                JSONObject json = new JSONObject(resp);
                JSONArray cands = json.optJSONArray("candidates");
                if (cands != null && cands.length() > 0) {
                    JSONObject content = cands.getJSONObject(0).optJSONObject("content");
                    if (content != null) {
                        JSONArray parts = content.optJSONArray("parts");
                        if (parts != null && parts.length() > 0) {
                            return new ModelCallResult(true, false, parts.getJSONObject(0).optString("text", "Maaf, tidak ada jawaban."));
                        }
                    }
                }
                return new ModelCallResult(false, true, "ZUL AI tidak mendapat respons dari " + model + ".");
            }

            String err = resp;
            try { err = new JSONObject(resp).getJSONObject("error").optString("message", resp); } catch (Exception ignored) {}
            boolean canSwitch = (code == 404 || code == 429 || code == 500 || code == 502 || code == 503 || code == 504);
            return new ModelCallResult(false, canSwitch, "Gagal terhubung ke Gemini AI (" + code + "): " + err);
        } catch (IOException e) {
            return new ModelCallResult(false, true, "Tidak ada koneksi internet atau server sedang sibuk.\nDetail: " + e.getMessage());
        } catch (Exception e) {
            return new ModelCallResult(false, false, "Gagal memproses respons Gemini AI: " + e.getMessage());
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    String callOpenAiApi(String apiKey, String sysPrompt, List<ChatMsg> history, Attachment att) {
        String lastErr = "Tidak ada koneksi internet atau server ChatGPT sedang sibuk.";
        for (int attempt = 1; attempt <= 2; attempt++) {
            HttpURLConnection conn = null;
            try {
                System.setProperty("http.keepAlive", "false");
                URL url = new URL("https://api.openai.com/v1/chat/completions");
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(35000);
                conn.setDoOutput(true);
                conn.setUseCaches(false);
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setRequestProperty("Accept", "application/json");
                conn.setRequestProperty("Authorization", "Bearer " + apiKey);
                conn.setRequestProperty("Connection", "close");
                conn.setRequestProperty("User-Agent", "ZULWALLET/3.4 (Android)");

                JSONArray msgs = new JSONArray();
                msgs.put(new JSONObject().put("role", "system").put("content", sysPrompt));
                for (int i = 0; i < history.size(); i++) {
                    ChatMsg m = history.get(i);
                    boolean isLast = (i == history.size() - 1) && "user".equals(m.role);
                    if (isLast && att != null && att.isImage && att.bytes != null) {
                        JSONArray contentArr = new JSONArray();
                        contentArr.put(new JSONObject().put("type", "text").put("text", m.text));
                        String dataUri = "data:image/jpeg;base64," + Base64.encodeToString(att.bytes, Base64.NO_WRAP);
                        contentArr.put(new JSONObject()
                                .put("type", "image_url")
                                .put("image_url", new JSONObject().put("url", dataUri)));
                        msgs.put(new JSONObject().put("role", "user").put("content", contentArr));
                    } else {
                        String txt = m.text;
                        if (isLast && att != null && att.textContent != null) {
                            txt = txt + "\n\n--- ISI FILE (" + att.name + ") ---\n" + att.textContent;
                        }
                        msgs.put(new JSONObject()
                                .put("role", "user".equals(m.role) ? "user" : "assistant")
                                .put("content", txt));
                    }
                }

                JSONObject body = new JSONObject();
                body.put("model", "gpt-4o-mini");
                body.put("messages", msgs);

                byte[] outBytes = body.toString().getBytes(StandardCharsets.UTF_8);
                conn.setFixedLengthStreamingMode(outBytes.length);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(outBytes);
                    os.flush();
                }

                int code = conn.getResponseCode();
                String resp = readStream(code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream());
                if (code >= 200 && code < 300) {
                    JSONArray choices = new JSONObject(resp).optJSONArray("choices");
                    if (choices != null && choices.length() > 0) {
                        return choices.getJSONObject(0).getJSONObject("message").optString("content", "Tidak ada jawaban.");
                    }
                    return "ChatGPT tidak mengembalikan jawaban. Coba kirim ulang.";
                }
                String err = resp;
                try { err = new JSONObject(resp).getJSONObject("error").optString("message", resp); } catch (Exception ignored) {}
                if (code == 429) {
                    return "Gagal terhubung ke ChatGPT (429): " + err + "\n\nCatatan: API ChatGPT (OpenAI) membutuhkan saldo kredit di platform.openai.com/settings/organization/billing.";
                }
                return "Gagal terhubung ke ChatGPT (" + code + "): " + err;
            } catch (IOException e) {
                lastErr = "Tidak ada koneksi internet atau server ChatGPT sedang sibuk.\nDetail: " + e.getMessage();
                if (attempt == 1) {
                    try { Thread.sleep(700); } catch (InterruptedException ignored) {}
                }
            } catch (Exception e) {
                return "Gagal memproses respons ChatGPT: " + e.getMessage();
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
        return lastErr;
    }

    String joinList(List<String> list) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(list.get(i));
        }
        return sb.toString();
    }

    String readStream(InputStream is) {
        if (is == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
        } catch (Exception ignored) {}
        return sb.toString();
    }

    String executeOmniActions(String text) {
        if (text == null) return "";
        StringBuilder log = new StringBuilder();

        Matcher mTx = Pattern.compile("\\[\\[TX:(IN|OUT):([0-9.]+):(MYR|IDR|USD|SGD):([^:\\]]+):([^\\]]+)\\]\\]").matcher(text);
        while (mTx.find()) {
            try {
                String kind = mTx.group(1);
                double amt = Double.parseDouble(mTx.group(2));
                String cur = mTx.group(3);
                String cat = mTx.group(4).trim();
                String note = mTx.group(5).trim();
                if (amt > 0) {
                    insertTx(kind, amt, cur, cat, note);
                    log.append("\n\u2705 Dicatat ke dompet: ").append("IN".equals(kind) ? "+" : "-")
                            .append(formatMoney(amt, cur)).append(" (").append(cat).append(")");
                }
            } catch (Exception ignored) {}
        }
        text = mTx.replaceAll("");

        Matcher mGoal = Pattern.compile("\\[\\[GOAL:([0-9.]+)\\]\\]").matcher(text);
        while (mGoal.find()) {
            try {
                float val = Float.parseFloat(mGoal.group(1));
                if (val > 0) {
                    prefs.edit().putFloat("savings_goal", val).apply();
                    log.append("\n\u2705 Target tabungan diubah ke ").append(formatMoney(val, getDisplayCurrency()));
                }
            } catch (Exception ignored) {}
        }
        text = mGoal.replaceAll("");

        Matcher mBud = Pattern.compile("\\[\\[BUDGET:([0-9.]+)\\]\\]").matcher(text);
        while (mBud.find()) {
            try {
                float val = Float.parseFloat(mBud.group(1));
                if (val > 0) {
                    prefs.edit().putFloat("monthly_budget", val).apply();
                    log.append("\n\u2705 Budget bulanan diubah ke ").append(formatMoney(val, getDisplayCurrency()));
                }
            } catch (Exception ignored) {}
        }
        text = mBud.replaceAll("");

        Matcher mDebt = Pattern.compile("\\[\\[DEBT:(UTANG|PIUTANG):([^:\\]]+):([0-9.]+):(MYR|IDR|USD|SGD)\\]\\]").matcher(text);
        while (mDebt.find()) {
            try {
                ContentValues cv = new ContentValues();
                cv.put("kind", mDebt.group(1));
                cv.put("person", mDebt.group(2).trim());
                cv.put("amount", Double.parseDouble(mDebt.group(3)));
                cv.put("currency", mDebt.group(4));
                cv.put("created", new SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(new Date()));
                db.getWritableDatabase().insert("debts", null, cv);
                log.append("\n\u2705 Dicatat ").append(mDebt.group(1)).append(" ").append(mDebt.group(2).trim());
            } catch (Exception ignored) {}
        }
        text = mDebt.replaceAll("");

        Matcher mTodo = Pattern.compile("\\[\\[TODO:([^\\]]+)\\]\\]").matcher(text);
        while (mTodo.find()) {
            ContentValues cv = new ContentValues();
            cv.put("task", mTodo.group(1).trim());
            cv.put("done", 0);
            cv.put("created", new SimpleDateFormat("dd MMM", Locale.getDefault()).format(new Date()));
            db.getWritableDatabase().insert("todos", null, cv);
            log.append("\n\u2705 Tugas ditambahkan: ").append(mTodo.group(1).trim());
        }
        text = mTodo.replaceAll("");

        Matcher mAlarm = Pattern.compile("\\[\\[ALARM:(\\d{1,2}):(\\d{1,2}):([^\\]]+)\\]\\]").matcher(text);
        if (mAlarm.find()) {
            try {
                int hour = Integer.parseInt(mAlarm.group(1));
                int min = Integer.parseInt(mAlarm.group(2));
                String lbl = mAlarm.group(3).trim();
                Intent i = new Intent(AlarmClock.ACTION_SET_ALARM);
                i.putExtra(AlarmClock.EXTRA_HOUR, hour);
                i.putExtra(AlarmClock.EXTRA_MINUTES, min);
                i.putExtra(AlarmClock.EXTRA_MESSAGE, lbl);
                startActivity(i);
                log.append("\n\u23F0 Membuka aplikasi Jam untuk alarm ").append(String.format(Locale.getDefault(), "%02d:%02d", hour, min));
            } catch (Exception ignored) {}
        }
        text = mAlarm.replaceAll("");

        Matcher mSearch = Pattern.compile("\\[\\[SEARCH:([^\\]]+)\\]\\]").matcher(text);
        if (mSearch.find()) {
            String q = mSearch.group(1).trim();
            openExternalUrl("https://www.google.com/search?q=" + urlEnc(q));
            log.append("\n\uD83D\uDD0D Membuka pencarian Google: ").append(q);
        }
        text = mSearch.replaceAll("");

        Matcher mYt = Pattern.compile("\\[\\[YOUTUBE:([^\\]]+)\\]\\]").matcher(text);
        if (mYt.find()) {
            String q = mYt.group(1).trim();
            openExternalUrl("https://www.youtube.com/results?search_query=" + urlEnc(q));
            log.append("\n\u25B6\uFE0F Membuka YouTube: ").append(q);
        }
        text = mYt.replaceAll("");

        Matcher mMaps = Pattern.compile("\\[\\[MAPS:([^\\]]+)\\]\\]").matcher(text);
        if (mMaps.find()) {
            String q = mMaps.group(1).trim();
            openExternalUrl("https://www.google.com/maps/search/?api=1&query=" + urlEnc(q));
            log.append("\n\uD83D\uDCCD Membuka Google Maps: ").append(q);
        }
        text = mMaps.replaceAll("");

        Matcher mWa = Pattern.compile("\\[\\[WA:([^\\]]+)\\]\\]").matcher(text);
        if (mWa.find()) {
            String msg = mWa.group(1).trim();
            openExternalUrl("https://wa.me/?text=" + urlEnc(msg));
            log.append("\n\uD83D\uDCAC Membuka WhatsApp dengan pesan siap kirim");
        }
        text = mWa.replaceAll("");

        Matcher mUrl = Pattern.compile("\\[\\[OPEN_URL:(https?://[^\\]]+)\\]\\]").matcher(text);
        if (mUrl.find()) {
            String u = mUrl.group(1).trim();
            openExternalUrl(u);
            log.append("\n\uD83C\uDF10 Membuka: ").append(u);
        }
        text = mUrl.replaceAll("");

        return text.trim() + log.toString();
    }

    void openExternalUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            Toast.makeText(this, "Tidak ada aplikasi untuk membuka tautan", Toast.LENGTH_SHORT).show();
        }
    }

    String urlEnc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    String runBasicOfflineFallback(String raw) {
        return "Otak ZUL AI Omni belum diaktivasi.\n\n"
                + "Agar ZUL AI bisa menjawab dan melakukan APA SAJA tanpa batas:\n"
                + "1. Buka tab Profile \u2192 Aktivasi ZUL AI (Gemini / ChatGPT) lalu tempel API Key Gemini (AIza...) atau ChatGPT (sk-...), ATAU\n"
                + "2. Simpan kuncinya di GitHub Secrets dengan nama ZUL_AI_KEY lalu build ulang.";
    }

    void showAiActivationDialog() {
        LinearLayout box = column();
        box.addView(glassFieldLabel("API KEY GEMINI (AIza...) ATAU CHATGPT (sk-...)"));
        EditText keyInput = glassInput("Tempel kunci AIza... atau sk-...", prefs.getString("zul_ai_key", ""),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        box.addView(keyInput);

        TextView note = label(
                !"__ZUL_AI_KEY__".equals(EMBEDDED_AI_KEY) && !EMBEDDED_AI_KEY.isEmpty()
                        ? "\u2705 Kunci bawaan dari GitHub Secrets sudah tertanam (" + getProviderLabel(EMBEDDED_AI_KEY) + "). Kolom ini opsional untuk menggantinya."
                        : "\u2022 Gemini (Gratis): aistudio.google.com/apikey\n\u2022 ChatGPT (OpenAI): platform.openai.com/api-keys",
                11, Color.parseColor("#CBD5E1"), false
        );
        box.addView(note);

        final Dialog[] ref = new Dialog[1];
        ref[0] = createGlassDialog("Aktivasi ZUL AI Omni", "Pilih Gemini atau ChatGPT sesuai kunci", box, null, null, "Simpan", () -> {
            String k = keyInput.getText().toString().trim();
            prefs.edit()
                    .putString("zul_ai_key", k)
                    .remove("cached_gemini_model")
                    .apply();
            Toast.makeText(this, k.isEmpty() ? "Kunci manual dihapus" : "Aktif: " + getProviderLabel(k), Toast.LENGTH_SHORT).show();
            ref[0].dismiss();
            render();
        });
        ref[0].show();
    }

    // ==================== MODERN ANIMATED "Z" SEARCH ENGINE VIEWS ====================

    class ZSearchLoaderView extends View {
        final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint pulsePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint zPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint lensPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF oval = new RectF();
        final Path zPath = new Path();
        long startTime = System.currentTimeMillis();
        boolean running = false;

        ZSearchLoaderView(Context c) {
            super(c);
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeCap(Paint.Cap.ROUND);
            pulsePaint.setStyle(Paint.Style.STROKE);
            zPaint.setStyle(Paint.Style.STROKE);
            zPaint.setStrokeCap(Paint.Cap.ROUND);
            zPaint.setStrokeJoin(Paint.Join.ROUND);
            dotPaint.setStyle(Paint.Style.FILL);
            lensPaint.setStyle(Paint.Style.STROKE);
            lensPaint.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            running = true;
            startTime = System.currentTimeMillis();
            postInvalidateOnAnimation();
        }

        @Override
        protected void onDetachedFromWindow() {
            running = false;
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            float s = Math.min(w, h);
            if (s <= 0) return;

            float cx = w / 2f;
            float cy = h / 2f;
            float elapsed = (System.currentTimeMillis() - startTime) / 1000f;

            dotPaint.setShader(null);
            dotPaint.setColor(Color.parseColor("#2638BDF8"));
            canvas.drawCircle(cx, cy, s * 0.36f, dotPaint);

            for (int k = 0; k < 2; k++) {
                float p = (elapsed * 0.72f + k * 0.5f) % 1.0f;
                float r = s * (0.24f + p * 0.24f);
                int alpha = Math.round((1f - p) * 140f);
                pulsePaint.setColor(Color.argb(alpha, 56, 189, 248));
                pulsePaint.setStrokeWidth(s * 0.028f);
                canvas.drawCircle(cx, cy, r, pulsePaint);
            }

            float rotAngle = (elapsed * 220f) % 360f;
            float ringR = s * 0.41f;
            oval.set(cx - ringR, cy - ringR, cx + ringR, cy + ringR);

            canvas.save();
            canvas.rotate(rotAngle, cx, cy);
            ringPaint.setStrokeWidth(s * 0.07f);
            ringPaint.setShader(new SweepGradient(
                    cx, cy,
                    new int[]{
                            Color.TRANSPARENT,
                            Color.parseColor("#3306B6D4"),
                            Color.parseColor("#38BDF8"),
                            Color.parseColor("#818CF8"),
                            Color.parseColor("#E879F9")
                    },
                    new float[]{0f, 0.30f, 0.65f, 0.88f, 1f}
            ));
            canvas.drawArc(oval, 0f, 320f, false, ringPaint);

            dotPaint.setColor(Color.WHITE);
            canvas.drawCircle(cx + ringR, cy, s * 0.055f, dotPaint);
            dotPaint.setColor(Color.parseColor("#6638BDF8"));
            canvas.drawCircle(cx + ringR, cy, s * 0.10f, dotPaint);
            canvas.restore();

            float searchAngleRad = (float) Math.toRadians((elapsed * 115f) % 360f);
            float hx1 = cx + (float) Math.cos(searchAngleRad) * (ringR + s * 0.02f);
            float hy1 = cy + (float) Math.sin(searchAngleRad) * (ringR + s * 0.02f);
            float hx2 = cx + (float) Math.cos(searchAngleRad) * (ringR + s * 0.095f);
            float hy2 = cy + (float) Math.sin(searchAngleRad) * (ringR + s * 0.095f);
            lensPaint.setColor(Color.parseColor("#A5F3FC"));
            lensPaint.setStrokeWidth(s * 0.055f);
            canvas.drawLine(hx1, hy1, hx2, hy2, lensPaint);

            float breathe = 1f + 0.07f * (float) Math.sin(elapsed * 4.2f);
            float tilt = 4.5f * (float) Math.sin(elapsed * 2.4f);
            float zw = s * 0.17f;
            float zh = s * 0.19f;

            zPath.reset();
            zPath.moveTo(cx - zw, cy - zh);
            zPath.lineTo(cx + zw, cy - zh);
            zPath.lineTo(cx - zw, cy + zh);
            zPath.lineTo(cx + zw, cy + zh);

            float shift = ((elapsed * 1.4f) % 2f) - 0.5f;
            zPaint.setStrokeWidth(s * 0.088f);
            zPaint.setShader(new LinearGradient(
                    cx - zw + shift * s * 0.4f, cy - zh,
                    cx + zw + shift * s * 0.4f, cy + zh,
                    new int[]{Color.parseColor("#38BDF8"), Color.WHITE, Color.parseColor("#C084FC")},
                    new float[]{0f, 0.5f, 1f},
                    Shader.TileMode.CLAMP
            ));

            canvas.save();
            canvas.scale(breathe, breathe, cx, cy);
            canvas.rotate(tilt, cx, cy);
            canvas.drawPath(zPath, zPaint);
            canvas.restore();

            if (running) postInvalidateOnAnimation();
        }
    }

    class ZShimmerBarView extends View {
        final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF rect = new RectF();
        long startTime = System.currentTimeMillis();
        boolean running = false;

        ZShimmerBarView(Context c) {
            super(c);
            trackPaint.setColor(Color.parseColor("#29FFFFFF"));
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            running = true;
            startTime = System.currentTimeMillis();
            postInvalidateOnAnimation();
        }

        @Override
        protected void onDetachedFromWindow() {
            running = false;
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;

            float r = h / 2f;
            rect.set(0, 0, w, h);
            canvas.drawRoundRect(rect, r, r, trackPaint);

            float elapsed = (System.currentTimeMillis() - startTime) / 1000f;
            float phase = (elapsed * 0.85f) % 1.4f - 0.4f;
            float segW = w * 0.42f;
            float left = phase * w;
            float right = left + segW;

            barPaint.setShader(new LinearGradient(
                    left, 0, right, 0,
                    new int[]{Color.TRANSPARENT, Color.parseColor("#38BDF8"), Color.parseColor("#A855F7"), Color.TRANSPARENT},
                    new float[]{0f, 0.35f, 0.65f, 1f},
                    Shader.TileMode.CLAMP
            ));
            rect.set(Math.max(0, left), 0, Math.min(w, right), h);
            canvas.drawRoundRect(rect, r, r, barPaint);

            if (running) postInvalidateOnAnimation();
        }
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
        searchPill.addView(label("\u2728  Tanya ZUL AI atau bicara...", 12, BLUE_PRIMARY, true));
        searchPill.setOnClickListener(v -> {
            activeTab = 3;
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

        LinearLayout banner = row();
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        blp.topMargin = dp(14);
        banner.setLayoutParams(blp);
        banner.setBackground(gradientBg(
                new int[]{Color.parseColor("#EDE9FE"), Color.parseColor("#DBEAFE")},
                18, GradientDrawable.Orientation.LEFT_RIGHT
        ));
        banner.setPadding(dp(16), dp(14), dp(14), dp(14));
        banner.setOnClickListener(v -> {
            activeTab = 3;
            render();
        });

        LinearLayout bInfo = column();
        bInfo.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bInfo.addView(label("\u2728 ZUL AI Voice & Studio", 14, PURPLE_ACCENT, true));
        TextView tipLbl = label("Obrolan suara, kamera, file, buat & edit gambar, hingga game live", 12, Color.parseColor("#334155"), false);
        tipLbl.setPadding(0, dp(3), 0, 0);
        bInfo.addView(tipLbl);
        banner.addView(bInfo);

        IconView aiIco = new IconView(this, IconView.TYPE_AI, Color.WHITE, PURPLE_ACCENT);
        aiIco.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(42)));
        banner.addView(aiIco);
        body.addView(banner);

        TextView recTitle = label("Fitur Canggih", 15, TEXT_PRIMARY, true);
        recTitle.setPadding(0, dp(18), 0, dp(10));
        body.addView(recTitle);

        LinearLayout recGrid = row();
        recGrid.setBackground(roundedBg(CARD_WHITE, 18, CARD_BORDER, 1));
        recGrid.setPadding(dp(6), dp(14), dp(6), dp(14));
        recGrid.addView(gridFeatureButton("Kunci PIN", IconView.TYPE_SHIELD, BLUE_PRIMARY, v -> showPinSetupDialog()));
        recGrid.addView(gridFeatureButton("Laporan", IconView.TYPE_CHART, GREEN_ACCENT, v -> showAnalyticsDialog(summary)));
        recGrid.addView(gridFeatureButton("Kurs Mata Uang", IconView.TYPE_EXCHANGE, AMBER_ACCENT, v -> showConverterDialog()));
        recGrid.addView(gridFeatureButton("Export Data", IconView.TYPE_EXPORT, PURPLE_ACCENT, v -> exportSummary(summary)));
        body.addView(recGrid);

        TextView wTitle = label("Dompet Mata Uang", 15, TEXT_PRIMARY, true);
        wTitle.setPadding(0, dp(18), 0, dp(10));
        body.addView(wTitle);

        if (summary.balances.isEmpty()) {
            body.addView(emptyCard("Belum ada saldo. Ketuk tombol + di bawah untuk mulai mencatat."));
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
        TextView sub = label("Pengaturan ZUL AI, keamanan, kurs, & data", 12, Color.parseColor("#DBEAFE"), false);
        sub.setPadding(0, dp(4), 0, 0);
        top.addView(sub);
        pageContainer.addView(top);

        LinearLayout body = column();
        body.setPadding(dp(16), dp(14), dp(16), dp(24));

        String activeKey = getActiveAiKey();
        body.addView(settingRow(
                "Aktivasi ZUL AI (Gemini / ChatGPT)",
                activeKey.isEmpty() ? "Belum aktif \u2022 Ketuk untuk pasang kunci" : "Aktif \u2022 " + getProviderLabel(activeKey),
                IconView.TYPE_AI, PURPLE_ACCENT, v -> showAiActivationDialog()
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
                IconView.TYPE_EXPORT, PURPLE_ACCENT, v -> exportSummary(summary)
        ));

        TextView ver = label("ZULWALLET 3.4 \u2022 Modern AI Chat, Voice & TTS", 11, TEXT_SECONDARY, false);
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
        bar.setPadding(dp(6), dp(8), dp(6), dp(8));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            bar.setElevation(dp(10));
        }

        View topLine = new View(this);
        topLine.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
        topLine.setBackgroundColor(CARD_BORDER);
        bottomNavHost.addView(topLine);

        bar.addView(navItem("Home", IconView.TYPE_HOME, activeTab == 0, v -> {
            stopSpeaking();
            activeTab = 0;
            render();
        }));
        bar.addView(navItem("ZUL AI", IconView.TYPE_AI, activeTab == 3, v -> {
            activeTab = 3;
            render();
        }));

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
            stopSpeaking();
            activeTab = 1;
            render();
        }));
        bar.addView(navItem("Profile", IconView.TYPE_PROFILE, activeTab == 2, v -> {
            stopSpeaking();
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

        int color = active ? (iconType == IconView.TYPE_AI ? PURPLE_ACCENT : BLUE_PRIMARY) : TEXT_SECONDARY;
        IconView ico = new IconView(this, iconType, color, Color.TRANSPARENT);
        ico.setLayoutParams(new LinearLayout.LayoutParams(dp(24), dp(24)));
        wrap.addView(ico);

        TextView lbl = label(text, 10, color, active);
        lbl.setPadding(0, dp(3), 0, 0);
        wrap.addView(lbl);
        return wrap;
    }

    // ==================== ICON BUTTON BUILDERS ====================

    LinearLayout quickIconButton(String title, int iconType, int tileBg, int iconColor, View.OnClickListener listener) {
        LinearLayout wrap = column();
        wrap.setGravity(Gravity.CENTER_HORIZONTAL);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        wrap.setOnClickListener(listener);

        IconView ico = new IconView(this, iconType, iconColor, tileBg);
        ico.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        wrap.addView(ico);

        TextView lbl = label(title, 11, TEXT_PRIMARY, true);
        lbl.setGravity(Gravity.CENTER);
        lbl.setPadding(0, dp(7), 0, 0);
        wrap.addView(lbl);
        return wrap;
    }

    LinearLayout gridFeatureButton(String title, int iconType, int iconColor, View.OnClickListener listener) {
        LinearLayout wrap = column();
        wrap.setGravity(Gravity.CENTER_HORIZONTAL);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        wrap.setOnClickListener(listener);

        IconView ico = new IconView(this, iconType, iconColor, Color.parseColor("#F1F5F9"));
        ico.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(42)));
        wrap.addView(ico);

        TextView lbl = label(title, 10, TEXT_PRIMARY, false);
        lbl.setGravity(Gravity.CENTER);
        lbl.setPadding(0, dp(6), 0, 0);
        wrap.addView(lbl);
        return wrap;
    }

    LinearLayout buildTxCard(TxItem item) {
        LinearLayout card = row();
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        clp.bottomMargin = dp(8);
        card.setLayoutParams(clp);
        card.setBackground(roundedBg(CARD_WHITE, 16, CARD_BORDER, 1));
        card.setPadding(dp(12), dp(11), dp(12), dp(11));

        boolean isIn = "IN".equals(item.kind);
        IconView ico = new IconView(
                this,
                isIn ? IconView.TYPE_MONEY_BAG : IconView.TYPE_RECEIPT,
                isIn ? GREEN_ACCENT : RED_ACCENT,
                Color.parseColor(isIn ? "#ECFDF5" : "#FFF1F2")
        );
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(38), dp(38));
        ilp.rightMargin = dp(10);
        ico.setLayoutParams(ilp);
        card.addView(ico);

        LinearLayout info = column();
        info.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        info.addView(label(item.category + " \u2022 " + item.note, 13, TEXT_PRIMARY, true));
        TextView meta = label(item.created + " \u2022 " + item.currency, 11, TEXT_SECONDARY, false);
        meta.setPadding(0, dp(2), 0, 0);
        info.addView(meta);
        card.addView(info);

        String prefix = isIn ? "+ " : "- ";
        card.addView(label(prefix + formatMoney(item.amount, item.currency), 13, isIn ? GREEN_ACCENT : RED_ACCENT, true));

        card.setOnLongClickListener(v -> {
            LinearLayout box = column();
            box.addView(label(item.category + " (" + prefix + formatMoney(item.amount, item.currency) + ")", 14, Color.WHITE, true));
            TextView sub = label("Transaksi yang dihapus tidak dapat dikembalikan.", 12, Color.parseColor("#CBD5E1"), false);
            sub.setPadding(0, dp(6), 0, 0);
            box.addView(sub);

            final Dialog[] ref = new Dialog[1];
            ref[0] = createGlassDialog("Hapus Transaksi?", null, box, null, null, "Hapus", () -> {
                db.getWritableDatabase().delete("tx", "rowid=?", new String[]{String.valueOf(item.rowId)});
                ref[0].dismiss();
                render();
            });
            ref[0].show();
            return true;
        });
        return card;
    }

    // ==================== GLASS DIALOGS ====================

    void showQuickAddMenu() {
        LinearLayout box = column();
        final Dialog[] ref = new Dialog[1];

        box.addView(glassOptionRow("\u2728  Buka ZUL AI Omni", "\u203A", false, v -> {
            ref[0].dismiss();
            activeTab = 3;
            render();
        }));
        box.addView(glassOptionRow("\uD83C\uDF99\uFE0F  Interaksi Suara ZUL AI", "\u203A", false, v -> {
            ref[0].dismiss();
            activeTab = 3;
            render();
            launchVoiceInput(true);
        }));
        box.addView(glassOptionRow("\uD83C\uDFA8  Buat / Edit Gambar AI", "\u203A", false, v -> {
            ref[0].dismiss();
            activeTab = 3;
            forceImageMode = true;
            render();
        }));
        box.addView(glassOptionRow("\uD83D\uDCB0  Tambah Pemasukan", "\u203A", false, v -> {
            ref[0].dismiss();
            transactionDialog("IN");
        }));
        box.addView(glassOptionRow("\uD83E\uDDFE  Tambah Pengeluaran", "\u203A", false, v -> {
            ref[0].dismiss();
            transactionDialog("OUT");
        }));
        box.addView(glassOptionRow("\u2708\uFE0F  Transfer Antar Mata Uang", "\u203A", false, v -> {
            ref[0].dismiss();
            transferDialog();
        }));

        ref[0] = createGlassDialog("Aksi Cepat", "Pilih fitur atau transaksi", box, null, null, null, null);
        ref[0].show();
    }

    void showCurrencySelector() {
        String current = getDisplayCurrency();
        LinearLayout box = column();
        final Dialog[] ref = new Dialog[1];

        for (String c : currencies) {
            boolean isSel = c.equals(current);
            box.addView(glassOptionRow(flagFor(c) + "   " + c, isSel ? "\u2713 Aktif" : "", isSel, v -> {
                prefs.edit().putString("display_cur", c).apply();
                ref[0].dismiss();
                render();
            }));
        }

        ref[0] = createGlassDialog("Pilih Mata Uang Utama", "Total aset akan dikonversi ke mata uang ini", box, null, null, null, null);
        ref[0].show();
    }

    void showConverterDialog() {
        LinearLayout box = column();
        box.addView(glassFieldLabel("NOMINAL"));
        EditText amtInput = glassInput("Contoh: 100", "100", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        box.addView(amtInput);

        LinearLayout spRow = row();
        Spinner spFrom = glassSpinner(currencies);
        spFrom.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        spRow.addView(spFrom);

        TextView arrow = label("  \u2192  ", 18, Color.parseColor("#93C5FD"), true);
        spRow.addView(arrow);

        Spinner spTo = glassSpinner(currencies);
        spTo.setSelection(1);
        spTo.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        spRow.addView(spTo);
        box.addView(spRow);

        TextView resView = label("", 22, Color.WHITE, true);
        resView.setGravity(Gravity.CENTER);
        resView.setBackground(roundedBg(Color.parseColor("#2B3B82F6"), 16, Color.parseColor("#6693C5FD"), 1));
        resView.setPadding(dp(12), dp(16), dp(12), dp(16));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        rlp.topMargin = dp(10);
        resView.setLayoutParams(rlp);
        box.addView(resView);

        Runnable calc = () -> {
            try {
                double val = Double.parseDouble(amtInput.getText().toString().replace(",", "").trim());
                String f = spFrom.getSelectedItem().toString();
                String t = spTo.getSelectedItem().toString();
                resView.setText(formatMoney(convertCurrency(val, f, t), t));
            } catch (Exception e) {
                resView.setText("0");
            }
        };
        calc.run();

        amtInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { calc.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });
        AdapterView.OnItemSelectedListener spListen = new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { calc.run(); }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        };
        spFrom.setOnItemSelectedListener(spListen);
        spTo.setOnItemSelectedListener(spListen);

        final Dialog[] ref = new Dialog[1];
        ref[0] = createGlassDialog("Konversi Mata Uang", "Hitung kurs instan offline", box,
                "Ubah Kurs", () -> {
                    ref[0].dismiss();
                    showRateSettingsDialog();
                },
                "Selesai", () -> ref[0].dismiss());
        ref[0].show();
    }

    void showRateSettingsDialog() {
        LinearLayout box = column();
        box.addView(glassFieldLabel("1 MYR KE IDR"));
        EditText idrRate = glassInput("3650", String.valueOf(prefs.getFloat("rate_myr_idr", 3650f)),
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        box.addView(idrRate);

        box.addView(glassFieldLabel("1 USD KE MYR"));
        EditText usdRate = glassInput("4.45", String.valueOf(prefs.getFloat("rate_usd_myr", 4.45f)),
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        box.addView(usdRate);

        box.addView(glassFieldLabel("1 SGD KE MYR"));
        EditText sgdRate = glassInput("3.32", String.valueOf(prefs.getFloat("rate_sgd_myr", 3.32f)),
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        box.addView(sgdRate);

        final Dialog[] ref = new Dialog[1];
        ref[0] = createGlassDialog("Pengaturan Kurs", "Sesuaikan nilai tukar mata uang", box, null, null, "Simpan", () -> {
            try {
                float rIdr = Float.parseFloat(idrRate.getText().toString().trim());
                float rUsd = Float.parseFloat(usdRate.getText().toString().trim());
                float rSgd = Float.parseFloat(sgdRate.getText().toString().trim());
                if (rIdr > 0 && rUsd > 0 && rSgd > 0) {
                    prefs.edit()
                            .putFloat("rate_myr_idr", rIdr)
                            .putFloat("rate_usd_myr", rUsd)
                            .putFloat("rate_sgd_myr", rSgd)
                            .apply();
                    ref[0].dismiss();
                    render();
                }
            } catch (Exception ignored) {
                Toast.makeText(this, "Masukkan angka kurs yang valid", Toast.LENGTH_SHORT).show();
            }
        });
        ref[0].show();
    }

    void showGoalBudgetDialog(boolean isGoal) {
        String disp = getDisplayCurrency();
        float curVal = isGoal ? prefs.getFloat("savings_goal", 1000f) : prefs.getFloat("monthly_budget", 500f);

        LinearLayout box = column();
        box.addView(glassFieldLabel("NOMINAL DALAM " + disp));
        EditText input = glassInput("Masukkan nominal", String.valueOf(curVal),
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        box.addView(input);

        final Dialog[] ref = new Dialog[1];
        ref[0] = createGlassDialog(
                isGoal ? "Target Tabungan" : "Budget Pengeluaran",
                isGoal ? "Tentukan target saldo impian Anda" : "Atur batas pengeluaran bulanan",
                box, null, null, "Simpan", () -> {
                    try {
                        float val = Float.parseFloat(input.getText().toString().trim());
                        if (val > 0) {
                            prefs.edit().putFloat(isGoal ? "savings_goal" : "monthly_budget", val).apply();
                            ref[0].dismiss();
                            render();
                        }
                    } catch (Exception ignored) {
                        Toast.makeText(this, "Masukkan angka lebih dari 0", Toast.LENGTH_SHORT).show();
                    }
                });
        ref[0].show();
    }

    void showAnalyticsDialog(WalletSummary summary) {
        String disp = getDisplayCurrency();
        LinearLayout box = column();

        LinearLayout statCard = row();
        statCard.setBackground(roundedBg(Color.parseColor("#1AFFFFFF"), 14, Color.parseColor("#33FFFFFF"), 1));
        statCard.setPadding(dp(12), dp(12), dp(12), dp(12));

        LinearLayout inCol = column();
        inCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        inCol.addView(label("PEMASUKAN", 10, Color.parseColor("#93C5FD"), true));
        inCol.addView(label(formatMoney(summary.totalInConverted, disp), 14, Color.parseColor("#34D399"), true));
        statCard.addView(inCol);

        LinearLayout outCol = column();
        outCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        outCol.addView(label("PENGELUARAN", 10, Color.parseColor("#93C5FD"), true));
        outCol.addView(label(formatMoney(summary.totalOutConverted, disp), 14, Color.parseColor("#FB7185"), true));
        statCard.addView(outCol);
        box.addView(statCard);

        TextView catHdr = label("PENGELUARAN PER KATEGORI", 11, Color.parseColor("#93C5FD"), true);
        catHdr.setPadding(0, dp(14), 0, dp(4));
        box.addView(catHdr);

        if (summary.expenseByCat.isEmpty()) {
            TextView empty = label("Belum ada data pengeluaran.", 12, Color.parseColor("#CBD5E1"), false);
            empty.setPadding(0, dp(6), 0, 0);
            box.addView(empty);
        } else {
            for (Map.Entry<String, Double> e : summary.expenseByCat.entrySet()) {
                int pct = summary.totalOutConverted > 0 ? (int) Math.round((e.getValue() / summary.totalOutConverted) * 100.0) : 0;
                LinearLayout rowItem = row();
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                );
                rlp.topMargin = dp(8);
                rowItem.setLayoutParams(rlp);
                TextView k = label(e.getKey() + " (" + pct + "%)", 12, Color.WHITE, true);
                k.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                rowItem.addView(k);
                rowItem.addView(label(formatMoney(e.getValue(), disp), 12, Color.parseColor("#CBD5E1"), false));
                box.addView(rowItem);
                box.addView(progressBar(pct, Color.parseColor("#38BDF8"), true));
            }
        }

        final Dialog[] ref = new Dialog[1];
        ref[0] = createGlassDialog("Laporan & Grafik", "Ringkasan arus kas dalam " + disp, box, null, null, "Tutup", () -> ref[0].dismiss());
        ref[0].show();
    }

    void exportSummary(WalletSummary summary) {
        String disp = getDisplayCurrency();
        StringBuilder sb = new StringBuilder();
        sb.append("=== LAPORAN ZULWALLET ===\n");
        sb.append("Total Aset (").append(disp).append("): ").append(formatMoney(summary.totalAssetConverted, disp)).append("\n");
        sb.append("Pemasukan: ").append(formatMoney(summary.totalInConverted, disp)).append("\n");
        sb.append("Pengeluaran: ").append(formatMoney(summary.totalOutConverted, disp)).append("\n\n");
        sb.append("Riwayat Transaksi:\n");
        for (TxItem t : summary.allItems) {
            sb.append(t.created).append(" | ")
                    .append("IN".equals(t.kind) ? "+" : "-")
                    .append(formatMoney(t.amount, t.currency))
                    .append(" | ").append(t.category).append(" - ").append(t.note).append("\n");
        }
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, "Laporan Keuangan ZULWALLET");
        send.putExtra(Intent.EXTRA_TEXT, sb.toString());
        startActivity(Intent.createChooser(send, "Bagikan Laporan ZULWALLET"));
    }

    // ==================== PIN LOCK FEATURE ====================

    void showPinSetupDialog() {
        String existing = prefs.getString("pin_code", "");
        LinearLayout box = column();
        box.addView(glassFieldLabel("KODE PIN (4 ANGKA)"));
        EditText pinEdit = glassInput("Masukkan 4 digit PIN baru", "",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        box.addView(pinEdit);

        final Dialog[] ref = new Dialog[1];
        Runnable disablePin = existing.isEmpty() ? null : () -> {
            prefs.edit().remove("pin_code").apply();
            Toast.makeText(this, "Kunci PIN dimatikan", Toast.LENGTH_SHORT).show();
            ref[0].dismiss();
            render();
        };

        ref[0] = createGlassDialog(
                existing.isEmpty() ? "Aktifkan Kunci PIN" : "Ubah / Matikan PIN",
                "Lindungi catatan keuangan Anda saat aplikasi dibuka",
                box,
                existing.isEmpty() ? null : "Matikan", disablePin,
                "Simpan PIN", () -> {
                    String p = pinEdit.getText().toString().trim();
                    if (p.length() == 4) {
                        prefs.edit().putString("pin_code", p).apply();
                        Toast.makeText(this, "Kunci PIN diaktifkan", Toast.LENGTH_SHORT).show();
                        ref[0].dismiss();
                        render();
                    } else {
                        Toast.makeText(this, "PIN harus tepat 4 angka", Toast.LENGTH_SHORT).show();
                    }
                });
        ref[0].show();
    }

    void showPinLockScreen() {
        if (pinOverlay != null) appShell.removeView(pinOverlay);
        pinInput = "";

        pinOverlay = column();
        pinOverlay.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ));
        pinOverlay.setBackground(gradientBg(
                new int[]{Color.parseColor("#0F172A"), Color.parseColor("#1E3A8A"), Color.parseColor("#4C1D95")},
                0, GradientDrawable.Orientation.TL_BR
        ));
        pinOverlay.setGravity(Gravity.CENTER);
        pinOverlay.setPadding(dp(28), dp(40), dp(28), dp(40));

        IconView shield = new IconView(this, IconView.TYPE_SHIELD, Color.WHITE, Color.parseColor("#33FFFFFF"));
        shield.setLayoutParams(new LinearLayout.LayoutParams(dp(64), dp(64)));
        pinOverlay.addView(shield);

        TextView title = label("ZULWALLET Terkunci", 20, Color.WHITE, true);
        title.setPadding(0, dp(16), 0, dp(6));
        pinOverlay.addView(title);

        TextView dots = label("\u25CB   \u25CB   \u25CB   \u25CB", 26, Color.WHITE, true);
        dots.setPadding(0, dp(10), 0, dp(24));
        pinOverlay.addView(dots);

        TextView msg = label("Masukkan 4 digit PIN Anda", 12, Color.parseColor("#BFDBFE"), false);
        msg.setPadding(0, 0, 0, dp(18));
        pinOverlay.addView(msg);

        String[][] keys = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"C", "0", "\u232B"}};
        for (String[] rKeys : keys) {
            LinearLayout kr = row();
            kr.setGravity(Gravity.CENTER);
            for (String k : rKeys) {
                TextView btn = label(k, 22, Color.WHITE, true);
                btn.setGravity(Gravity.CENTER);
                btn.setBackground(roundedBg(Color.parseColor("#24FFFFFF"), 50, Color.parseColor("#44FFFFFF"), 1));
                LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(dp(68), dp(68));
                klp.setMargins(dp(8), dp(6), dp(8), dp(6));
                btn.setLayoutParams(klp);
                btn.setOnClickListener(v -> {
                    if ("C".equals(k)) pinInput = "";
                    else if ("\u232B".equals(k)) {
                        if (!pinInput.isEmpty()) pinInput = pinInput.substring(0, pinInput.length() - 1);
                    } else if (pinInput.length() < 4) {
                        pinInput += k;
                    }
                    StringBuilder dStr = new StringBuilder();
                    for (int i = 0; i < 4; i++) {
                        dStr.append(i < pinInput.length() ? "\u25CF" : "\u25CB");
                        if (i < 3) dStr.append("   ");
                    }
                    dots.setText(dStr.toString());

                    if (pinInput.length() == 4) {
                        String saved = prefs.getString("pin_code", "");
                        if (pinInput.equals(saved)) {
                            pinUnlocked = true;
                            appShell.removeView(pinOverlay);
                            pinOverlay = null;
                            render();
                        } else {
                            pinInput = "";
                            dots.setText("\u25CB   \u25CB   \u25CB   \u25CB");
                            msg.setText("PIN salah, coba lagi!");
                            msg.setTextColor(Color.parseColor("#FDA4AF"));
                        }
                    }
                });
                kr.addView(btn);
            }
            pinOverlay.addView(kr);
        }
        appShell.addView(pinOverlay);
    }

    // ==================== TRANSACTIONS ====================

    void transactionDialog(String kind) {
        boolean isIn = "IN".equals(kind);
        LinearLayout box = column();

        box.addView(glassFieldLabel("JUMLAH"));
        EditText amount = glassInput("Contoh: 200", "", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        box.addView(amount);

        box.addView(glassFieldLabel("MATA UANG"));
        Spinner cur = glassSpinner(currencies);
        box.addView(cur);

        box.addView(glassFieldLabel("KATEGORI"));
        String[] cats = isIn
                ? new String[]{"Gaji", "Bisnis", "Hadiah", "Investasi", "Lainnya"}
                : new String[]{"Makanan", "Transportasi", "Belanja", "Tagihan", "Kesehatan", "Hiburan", "Lainnya"};
        Spinner cat = glassSpinner(cats);
        box.addView(cat);

        box.addView(glassFieldLabel("CATATAN"));
        EditText note = glassInput("Catatan (opsional)", "", InputType.TYPE_CLASS_TEXT);
        box.addView(note);

        final Dialog[] ref = new Dialog[1];
        ref[0] = createGlassDialog(
                isIn ? "Tambah Pemasukan" : "Tambah Pengeluaran",
                isIn ? "Catat dana masuk ke dompet Anda" : "Catat pengeluaran baru",
                box, null, null, "Simpan", () -> {
                    try {
                        double a = Double.parseDouble(amount.getText().toString().replace(",", "").trim());
                        if (a <= 0) throw new Exception();
                        String c = cur.getSelectedItem().toString();
                        String n = note.getText().toString().trim();
                        insertTx(kind, a, c, cat.getSelectedItem().toString(), n.isEmpty() ? "Tanpa catatan" : n);
                        ref[0].dismiss();
                        render();
                    } catch (Exception e) {
                        Toast.makeText(this, "Masukkan jumlah valid lebih dari 0", Toast.LENGTH_SHORT).show();
                    }
                });
        ref[0].show();
    }

    void transferDialog() {
        LinearLayout box = column();

        box.addView(glassFieldLabel("DARI MATA UANG"));
        Spinner fromCur = glassSpinner(currencies);
        box.addView(fromCur);

        EditText fromAmt = glassInput("Jumlah keluar", "", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        box.addView(fromAmt);

        box.addView(glassFieldLabel("KE MATA UANG"));
        Spinner toCur = glassSpinner(currencies);
        toCur.setSelection(1);
        box.addView(toCur);

        EditText toAmt = glassInput("Jumlah diterima (otomatis jika kosong)", "", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        box.addView(toAmt);

        box.addView(glassFieldLabel("CATATAN"));
        EditText note = glassInput("Catatan transfer (opsional)", "", InputType.TYPE_CLASS_TEXT);
        box.addView(note);

        final Dialog[] ref = new Dialog[1];
        ref[0] = createGlassDialog("Transfer Antar Mata Uang", "Pindahkan saldo dengan konversi otomatis", box, null, null, "Transfer", () -> {
            try {
                double aOut = Double.parseDouble(fromAmt.getText().toString().replace(",", "").trim());
                if (aOut <= 0) throw new Exception();
                String cFrom = fromCur.getSelectedItem().toString();
                String cTo = toCur.getSelectedItem().toString();
                String toTxt = toAmt.getText().toString().replace(",", "").trim();
                double aIn = toTxt.isEmpty() ? convertCurrency(aOut, cFrom, cTo) : Double.parseDouble(toTxt);
                if (aIn <= 0) throw new Exception();
                String n = note.getText().toString().trim();
                String base = n.isEmpty() ? (cFrom + " \u2192 " + cTo) : n;
                insertTx("OUT", aOut, cFrom, "Transfer", "Ke " + cTo + " (" + base + ")");
                insertTx("IN", aIn, cTo, "Transfer", "Dari " + cFrom + " (" + base + ")");
                ref[0].dismiss();
                render();
            } catch (Exception e) {
                Toast.makeText(this, "Isi jumlah transfer dengan benar", Toast.LENGTH_SHORT).show();
            }
        });
        ref[0].show();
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

    // ==================== CUSTOM VECTOR ICON ENGINE ====================

    class IconView extends View {
        static final int TYPE_MONEY_BAG = 1;
        static final int TYPE_RECEIPT = 2;
        static final int TYPE_TRANSFER = 3;
        static final int TYPE_EXCHANGE = 4;
        static final int TYPE_SHIELD = 5;
        static final int TYPE_CHART = 6;
        static final int TYPE_EXPORT = 7;
        static final int TYPE_GOAL = 8;
        static final int TYPE_BUDGET = 9;
        static final int TYPE_HOME = 10;
        static final int TYPE_ACTIVITY = 11;
        static final int TYPE_PROFILE = 12;
        static final int TYPE_PLUS = 13;
        static final int TYPE_WALLET = 14;
        static final int TYPE_AI = 15;
        static final int TYPE_MENU = 16;
        static final int TYPE_MIC = 17;
        static final int TYPE_WAVE = 18;
        static final int TYPE_NEW_CHAT = 19;
        static final int TYPE_SEND_UP = 20;

        final int type;
        final int fgColor;
        final int bgColor;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF rect = new RectF();

        IconView(Context c, int type, int fgColor, int bgColor) {
            super(c);
            this.type = type;
            this.fgColor = fgColor;
            this.bgColor = bgColor;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            float s = Math.min(w, h);
            float cx = w / 2f;
            float cy = h / 2f;

            if (bgColor != Color.TRANSPARENT) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(bgColor);
                rect.set(0, 0, w, h);
                canvas.drawRoundRect(rect, s * 0.30f, s * 0.30f, p);
            }

            float u = s * (bgColor == Color.TRANSPARENT ? 0.38f : 0.25f);
            p.setColor(fgColor);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);

            if (type == TYPE_MENU) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.095f);
                canvas.drawLine(cx - u * 0.72f, cy - u * 0.28f, cx + u * 0.72f, cy - u * 0.28f, p);
                canvas.drawLine(cx - u * 0.72f, cy + u * 0.28f, cx + u * 0.32f, cy + u * 0.28f, p);
            } else if (type == TYPE_MIC) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.068f);
                rect.set(cx - u * 0.28f, cy - u * 0.78f, cx + u * 0.28f, cy + u * 0.12f);
                canvas.drawRoundRect(rect, u * 0.28f, u * 0.28f, p);
                rect.set(cx - u * 0.56f, cy - u * 0.32f, cx + u * 0.56f, cy + u * 0.42f);
                canvas.drawArc(rect, 0, 180, false, p);
                canvas.drawLine(cx, cy + u * 0.42f, cx, cy + u * 0.78f, p);
                canvas.drawLine(cx - u * 0.34f, cy + u * 0.78f, cx + u * 0.34f, cy + u * 0.78f, p);
            } else if (type == TYPE_WAVE) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.095f);
                canvas.drawLine(cx - u * 0.68f, cy - u * 0.24f, cx - u * 0.68f, cy + u * 0.24f, p);
                canvas.drawLine(cx - u * 0.23f, cy - u * 0.68f, cx - u * 0.23f, cy + u * 0.68f, p);
                canvas.drawLine(cx + u * 0.23f, cy - u * 0.42f, cx + u * 0.23f, cy + u * 0.42f, p);
                canvas.drawLine(cx + u * 0.68f, cy - u * 0.20f, cx + u * 0.68f, cy + u * 0.20f, p);
            } else if (type == TYPE_SEND_UP) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.11f);
                canvas.drawLine(cx, cy + u * 0.68f, cx, cy - u * 0.64f, p);
                canvas.drawLine(cx - u * 0.52f, cy - u * 0.14f, cx, cy - u * 0.66f, p);
                canvas.drawLine(cx + u * 0.52f, cy - u * 0.14f, cx, cy - u * 0.66f, p);
            } else if (type == TYPE_NEW_CHAT) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.08f);
                rect.set(cx - u * 0.72f, cy - u * 0.52f, cx + u * 0.52f, cy + u * 0.72f);
                canvas.drawRoundRect(rect, u * 0.22f, u * 0.22f, p);
                canvas.drawLine(cx - u * 0.1f, cy + u * 0.1f, cx + u * 0.72f, cy - u * 0.72f, p);
            } else if (type == TYPE_AI) {
                p.setStyle(Paint.Style.FILL);
                Path star = new Path();
                star.moveTo(cx, cy - u * 0.92f);
                star.quadTo(cx, cy, cx + u * 0.92f, cy);
                star.quadTo(cx, cy, cx, cy + u * 0.92f);
                star.quadTo(cx, cy, cx - u * 0.92f, cy);
                star.quadTo(cx, cy, cx, cy - u * 0.92f);
                star.close();
                canvas.drawPath(star, p);

                float sx = cx + u * 0.58f;
                float sy = cy - u * 0.58f;
                float sr = u * 0.28f;
                Path mini = new Path();
                mini.moveTo(sx, sy - sr);
                mini.quadTo(sx, sy, sx + sr, sy);
                mini.quadTo(sx, sy, sx, sy + sr);
                mini.quadTo(sx, sy, sx - sr, sy);
                mini.quadTo(sx, sy, sx, sy - sr);
                mini.close();
                canvas.drawPath(mini, p);
            } else if (type == TYPE_WALLET) {
                p.setStyle(Paint.Style.FILL);
                rect.set(cx - u * 0.92f, cy - u * 0.68f, cx + u * 0.85f, cy + u * 0.72f);
                canvas.drawRoundRect(rect, u * 0.26f, u * 0.26f, p);
                p.setColor(Color.parseColor("#10B981"));
                rect.set(cx + u * 0.18f, cy - u * 0.24f, cx + u * 0.96f, cy + u * 0.28f);
                canvas.drawRoundRect(rect, u * 0.18f, u * 0.18f, p);
                p.setColor(Color.WHITE);
                canvas.drawCircle(cx + u * 0.48f, cy + u * 0.02f, u * 0.11f, p);
            } else if (type == TYPE_MONEY_BAG) {
                p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy + u * 0.25f, u * 0.82f, p);
                Path top = new Path();
                top.moveTo(cx - u * 0.45f, cy - u * 0.9f);
                top.lineTo(cx + u * 0.45f, cy - u * 0.9f);
                top.lineTo(cx + u * 0.22f, cy - u * 0.4f);
                top.lineTo(cx - u * 0.22f, cy - u * 0.4f);
                top.close();
                canvas.drawPath(top, p);
                p.setColor(Color.WHITE);
                p.setTextSize(u * 0.95f);
                p.setTypeface(Typeface.DEFAULT_BOLD);
                p.setTextAlign(Paint.Align.CENTER);
                canvas.drawText("$", cx, cy + u * 0.58f, p);
            } else if (type == TYPE_RECEIPT) {
                p.setStyle(Paint.Style.FILL);
                rect.set(cx - u * 0.72f, cy - u * 0.85f, cx + u * 0.72f, cy + u * 0.85f);
                canvas.drawRoundRect(rect, u * 0.22f, u * 0.22f, p);
                p.setColor(Color.WHITE);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.055f);
                canvas.drawLine(cx - u * 0.38f, cy - u * 0.25f, cx + u * 0.38f, cy - u * 0.25f, p);
                canvas.drawLine(cx - u * 0.38f, cy + u * 0.20f, cx + u * 0.15f, cy + u * 0.20f, p);
            } else if (type == TYPE_TRANSFER) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.065f);
                Path plane = new Path();
                plane.moveTo(cx - u * 0.85f, cy - u * 0.15f);
                plane.lineTo(cx + u * 0.85f, cy - u * 0.75f);
                plane.lineTo(cx + u * 0.15f, cy + u * 0.85f);
                plane.lineTo(cx - u * 0.12f, cy + u * 0.12f);
                plane.close();
                canvas.drawPath(plane, p);
            } else if (type == TYPE_EXCHANGE) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.065f);
                canvas.drawLine(cx - u * 0.75f, cy - u * 0.32f, cx + u * 0.75f, cy - u * 0.32f, p);
                canvas.drawLine(cx + u * 0.38f, cy - u * 0.68f, cx + u * 0.75f, cy - u * 0.32f, p);
                canvas.drawLine(cx + u * 0.75f, cy + u * 0.32f, cx - u * 0.75f, cy + u * 0.32f, p);
                canvas.drawLine(cx - u * 0.38f, cy + u * 0.68f, cx - u * 0.75f, cy + u * 0.32f, p);
            } else if (type == TYPE_SHIELD) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.065f);
                Path sh = new Path();
                sh.moveTo(cx, cy - u * 0.9f);
                sh.lineTo(cx + u * 0.75f, cy - u * 0.55f);
                sh.lineTo(cx + u * 0.75f, cy + u * 0.1f);
                sh.quadTo(cx + u * 0.7f, cy + u * 0.68f, cx, cy + u * 0.95f);
                sh.quadTo(cx - u * 0.7f, cy + u * 0.68f, cx - u * 0.75f, cy + u * 0.1f);
                sh.lineTo(cx - u * 0.75f, cy - u * 0.55f);
                sh.close();
                canvas.drawPath(sh, p);
                canvas.drawLine(cx - u * 0.28f, cy + u * 0.05f, cx - u * 0.05f, cy + u * 0.3f, p);
                canvas.drawLine(cx - u * 0.05f, cy + u * 0.3f, cx + u * 0.35f, cy - u * 0.22f, p);
            } else if (type == TYPE_CHART) {
                p.setStyle(Paint.Style.FILL);
                float bw = u * 0.34f;
                rect.set(cx - u * 0.75f, cy + u * 0.05f, cx - u * 0.75f + bw, cy + u * 0.8f);
                canvas.drawRoundRect(rect, bw * 0.3f, bw * 0.3f, p);
                rect.set(cx - bw / 2f, cy - u * 0.75f, cx + bw / 2f, cy + u * 0.8f);
                canvas.drawRoundRect(rect, bw * 0.3f, bw * 0.3f, p);
                rect.set(cx + u * 0.75f - bw, cy - u * 0.35f, cx + u * 0.75f, cy + u * 0.8f);
                canvas.drawRoundRect(rect, bw * 0.3f, bw * 0.3f, p);
            } else if (type == TYPE_EXPORT) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.065f);
                canvas.drawLine(cx, cy + u * 0.35f, cx, cy - u * 0.75f, p);
                canvas.drawLine(cx - u * 0.38f, cy - u * 0.38f, cx, cy - u * 0.75f, p);
                canvas.drawLine(cx + u * 0.38f, cy - u * 0.38f, cx, cy - u * 0.75f, p);
                Path tray = new Path();
                tray.moveTo(cx - u * 0.75f, cy + u * 0.25f);
                tray.lineTo(cx - u * 0.75f, cy + u * 0.75f);
                tray.lineTo(cx + u * 0.75f, cy + u * 0.75f);
                tray.lineTo(cx + u * 0.75f, cy + u * 0.25f);
                canvas.drawPath(tray, p);
            } else if (type == TYPE_GOAL) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.065f);
                canvas.drawCircle(cx, cy, u * 0.82f, p);
                canvas.drawCircle(cx, cy, u * 0.42f, p);
                p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy, u * 0.16f, p);
            } else if (type == TYPE_BUDGET) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.065f);
                rect.set(cx - u * 0.85f, cy - u * 0.6f, cx + u * 0.85f, cy + u * 0.6f);
                canvas.drawRoundRect(rect, u * 0.22f, u * 0.22f, p);
                canvas.drawLine(cx - u * 0.85f, cy - u * 0.15f, cx + u * 0.85f, cy - u * 0.15f, p);
            } else if (type == TYPE_HOME) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.09f);
                Path hPath = new Path();
                hPath.moveTo(cx - u * 0.85f, cy - u * 0.05f);
                hPath.lineTo(cx, cy - u * 0.85f);
                hPath.lineTo(cx + u * 0.85f, cy - u * 0.05f);
                hPath.moveTo(cx - u * 0.6f, cy - u * 0.1f);
                hPath.lineTo(cx - u * 0.6f, cy + u * 0.78f);
                hPath.lineTo(cx + u * 0.6f, cy + u * 0.78f);
                hPath.lineTo(cx + u * 0.6f, cy - u * 0.1f);
                canvas.drawPath(hPath, p);
            } else if (type == TYPE_ACTIVITY) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.085f);
                rect.set(cx - u * 0.72f, cy - u * 0.82f, cx + u * 0.72f, cy + u * 0.82f);
                canvas.drawRoundRect(rect, u * 0.18f, u * 0.18f, p);
                canvas.drawLine(cx - u * 0.35f, cy - u * 0.25f, cx + u * 0.35f, cy - u * 0.25f, p);
                canvas.drawLine(cx - u * 0.35f, cy + u * 0.22f, cx + u * 0.2f, cy + u * 0.22f, p);
            } else if (type == TYPE_PROFILE) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.085f);
                canvas.drawCircle(cx, cy - u * 0.32f, u * 0.38f, p);
                rect.set(cx - u * 0.72f, cy + u * 0.2f, cx + u * 0.72f, cy + u * 1.15f);
                canvas.drawArc(rect, 190, 160, false, p);
            } else if (type == TYPE_PLUS) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.12f);
                canvas.drawLine(cx, cy - u * 0.75f, cx, cy + u * 0.75f, p);
                canvas.drawLine(cx - u * 0.75f, cy, cx + u * 0.75f, cy, p);
            }
        }
    }

    // ==================== UI HELPERS ====================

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

    GradientDrawable gradientBg(int[] colors, int radiusDp, GradientDrawable.Orientation orientation) {
        GradientDrawable d = new GradientDrawable(orientation, colors);
        if (radiusDp > 0) d.setCornerRadius(dp(radiusDp));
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

    TextView emptyCard(String message) {
        TextView t = label(message, 12, TEXT_SECONDARY, false);
        t.setGravity(Gravity.CENTER);
        t.setBackground(roundedBg(CARD_WHITE, 16, CARD_BORDER, 1));
        t.setPadding(dp(16), dp(20), dp(16), dp(20));
        return t;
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

    static class Attachment {
        boolean isImage;
        String name, mimeType, localPath, textContent;
        byte[] bytes;
    }

    static class AiReply {
        String text, imgPath;

        AiReply(String text, String imgPath) {
            this.text = text;
            this.imgPath = imgPath;
        }
    }

    static class ModelCallResult {
        boolean ok;
        boolean retryOtherModel;
        String text;

        ModelCallResult(boolean ok, boolean retryOtherModel, String text) {
            this.ok = ok;
            this.retryOtherModel = retryOtherModel;
            this.text = text;
        }
    }

    static class WalletSummary {
        Map<String, Double> balances = new LinkedHashMap<>();
        Map<String, Double> expenseByCat = new LinkedHashMap<>();
        List<TxItem> allItems = new ArrayList<>();
        double totalInConverted = 0;
        double totalOutConverted = 0;
        double totalAssetConverted = 0;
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

    static class ChatMsg {
        long id;
        String role, text, created, imgPath;

        ChatMsg(long id, String role, String text, String created, String imgPath) {
            this.id = id;
            this.role = role;
            this.text = text;
            this.created = created;
            this.imgPath = imgPath;
        }
    }

    static class WalletDb extends SQLiteOpenHelper {
        WalletDb(Context c) {
            super(c, "zulwallet.db", null, 1);
        }

        @Override
        public void onCreate(SQLiteDatabase db) {
            ensureTables(db);
        }

        @Override
        public void onOpen(SQLiteDatabase db) {
            super.onOpen(db);
            ensureTables(db);
        }

        void ensureTables(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS tx (id INTEGER PRIMARY KEY AUTOINCREMENT, kind TEXT, amount REAL, currency TEXT, category TEXT, note TEXT, created TEXT)");
            db.execSQL("CREATE TABLE IF NOT EXISTS ai_chat (id INTEGER PRIMARY KEY AUTOINCREMENT, role TEXT, text TEXT, created TEXT, img_path TEXT)");
            try {
                db.execSQL("ALTER TABLE ai_chat ADD COLUMN img_path TEXT");
            } catch (Exception ignored) {}
            db.execSQL("CREATE TABLE IF NOT EXISTS debts (id INTEGER PRIMARY KEY AUTOINCREMENT, kind TEXT, person TEXT, amount REAL, currency TEXT, created TEXT)");
            db.execSQL("CREATE TABLE IF NOT EXISTS todos (id INTEGER PRIMARY KEY AUTOINCREMENT, task TEXT, done INTEGER, created TEXT)");
        }

        @Override
        public void onUpgrade(SQLiteDatabase db, int oldV, int newV) {
        }
    }
}

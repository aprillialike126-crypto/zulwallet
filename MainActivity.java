package com.zulwallet.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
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
import android.graphics.RadialGradient;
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
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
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
import java.io.FileInputStream;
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

    static final int REQ_CAMERA = 101;
    static final int REQ_GALLERY = 102;
    static final int REQ_FILE = 103;
    static final int REQ_EDIT_PICK = 104;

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

    // ZUL AI State & Multimodal Attachments
    boolean aiThinking = false;
    boolean aiThinkingImageMode = false;
    boolean imageModeActive = false;
    String draftPrompt = "";
    String pendingAttachPath = null;
    String pendingAttachMime = null;
    String pendingAttachName = null;
    boolean pendingAttachIsImage = false;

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

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;

        try {
            if (requestCode == REQ_CAMERA) {
                Bundle extras = data.getExtras();
                if (extras != null && extras.get("data") instanceof Bitmap) {
                    Bitmap bmp = (Bitmap) extras.get("data");
                    String path = saveBitmapToAppMedia(bmp, "cam_");
                    if (path != null) {
                        setPendingAttachment(path, "image/jpeg", "Foto Kamera.jpg", true);
                        activeTab = 3;
                        render();
                    }
                }
            } else if (requestCode == REQ_GALLERY) {
                Uri uri = data.getData();
                if (uri != null) {
                    String path = copyAndResizeImageUri(uri, "gal_");
                    if (path != null) {
                        String name = getFileNameFromUri(uri, "Gambar.jpg");
                        setPendingAttachment(path, "image/jpeg", name, true);
                        activeTab = 3;
                        render();
                    } else {
                        Toast.makeText(this, "Gagal membaca gambar", Toast.LENGTH_SHORT).show();
                    }
                }
            } else if (requestCode == REQ_FILE) {
                Uri uri = data.getData();
                if (uri != null) {
                    String mime = getContentResolver().getType(uri);
                    if (mime == null) mime = "application/octet-stream";
                    String name = getFileNameFromUri(uri, "Dokumen");
                    if (mime.startsWith("image/")) {
                        String path = copyAndResizeImageUri(uri, "img_");
                        if (path != null) {
                            setPendingAttachment(path, "image/jpeg", name, true);
                            activeTab = 3;
                            render();
                        }
                    } else {
                        String path = copyFileUriToAppMedia(uri, name);
                        if (path != null) {
                            setPendingAttachment(path, mime, name, false);
                            activeTab = 3;
                            render();
                        }
                    }
                }
            } else if (requestCode == REQ_EDIT_PICK) {
                Uri uri = data.getData();
                if (uri != null) {
                    String path = copyAndResizeImageUri(uri, "studio_");
                    if (path != null) {
                        showPhotoStudioEditor(path);
                    }
                }
            }
        } catch (Exception e) {
            Toast.makeText(this, "Gagal memuat lampiran: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    void setPendingAttachment(String path, String mime, String name, boolean isImage) {
        pendingAttachPath = path;
        pendingAttachMime = mime;
        pendingAttachName = name;
        pendingAttachIsImage = isImage;
    }

    void clearPendingAttachment() {
        pendingAttachPath = null;
        pendingAttachMime = null;
        pendingAttachName = null;
        pendingAttachIsImage = false;
    }

    // ==================== MEDIA & FILE HELPERS ====================

    File getMediaDir() {
        File dir = new File(getFilesDir(), "zul_media");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    String saveBitmapToAppMedia(Bitmap bmp, String prefix) {
        try {
            File f = new File(getMediaDir(), prefix + System.currentTimeMillis() + ".jpg");
            try (FileOutputStream fos = new FileOutputStream(f)) {
                bmp.compress(Bitmap.CompressFormat.JPEG, 90, fos);
                fos.flush();
            }
            return f.getAbsolutePath();
        } catch (Exception e) {
            return null;
        }
    }

    String saveBytesToAppMedia(byte[] data, String prefix, String ext) {
        try {
            File f = new File(getMediaDir(), prefix + System.currentTimeMillis() + ext);
            try (FileOutputStream fos = new FileOutputStream(f)) {
                fos.write(data);
                fos.flush();
            }
            return f.getAbsolutePath();
        } catch (Exception e) {
            return null;
        }
    }

    String copyAndResizeImageUri(Uri uri, String prefix) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream is = getContentResolver().openInputStream(uri)) {
                if (is == null) return null;
                BitmapFactory.decodeStream(is, null, bounds);
            }
            int maxDim = 1280;
            int sample = 1;
            int w = bounds.outWidth;
            int h = bounds.outHeight;
            while (w / sample > maxDim * 2 || h / sample > maxDim * 2) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap bmp;
            try (InputStream is2 = getContentResolver().openInputStream(uri)) {
                if (is2 == null) return null;
                bmp = BitmapFactory.decodeStream(is2, null, opts);
            }
            if (bmp == null) return null;
            if (bmp.getWidth() > maxDim || bmp.getHeight() > maxDim) {
                float ratio = Math.min((float) maxDim / bmp.getWidth(), (float) maxDim / bmp.getHeight());
                Bitmap scaled = Bitmap.createScaledBitmap(
                        bmp,
                        Math.max(1, Math.round(bmp.getWidth() * ratio)),
                        Math.max(1, Math.round(bmp.getHeight() * ratio)),
                        true
                );
                if (scaled != bmp) bmp.recycle();
                bmp = scaled;
            }
            String path = saveBitmapToAppMedia(bmp, prefix);
            bmp.recycle();
            return path;
        } catch (Exception e) {
            return null;
        }
    }

    String copyFileUriToAppMedia(Uri uri, String displayName) {
        try {
            String safeName = displayName.replaceAll("[^a-zA-Z0-9._-]", "_");
            File f = new File(getMediaDir(), "file_" + System.currentTimeMillis() + "_" + safeName);
            int maxBytes = 4 * 1024 * 1024; // 4 MB limit
            int total = 0;
            try (InputStream is = getContentResolver().openInputStream(uri);
                 FileOutputStream fos = new FileOutputStream(f)) {
                if (is == null) return null;
                byte[] buf = new byte[8192];
                int n;
                while ((n = is.read(buf)) > 0) {
                    total += n;
                    if (total > maxBytes) {
                        Toast.makeText(this, "Ukuran file maksimal 4 MB", Toast.LENGTH_SHORT).show();
                        f.delete();
                        return null;
                    }
                    fos.write(buf, 0, n);
                }
            }
            return f.getAbsolutePath();
        } catch (Exception e) {
            return null;
        }
    }

    String getFileNameFromUri(Uri uri, String fallback) {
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

    Bitmap loadScaledBitmap(String path, int maxDim) {
        if (path == null || path.isEmpty()) return null;
        File f = new File(path);
        if (!f.exists()) return null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, bounds);
            int sample = 1;
            while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            return BitmapFactory.decodeFile(path, opts);
        } catch (Exception e) {
            return null;
        }
    }

    byte[] readFileBytes(String path) {
        try (FileInputStream fis = new FileInputStream(path);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = fis.read(buf)) > 0) bos.write(buf, 0, n);
            return bos.toByteArray();
        } catch (Exception e) {
            return null;
        }
    }

    boolean isTextLikeFile(String mime, String name) {
        String m = mime == null ? "" : mime.toLowerCase(Locale.US);
        String n = name == null ? "" : name.toLowerCase(Locale.US);
        return m.startsWith("text/") || m.contains("json") || m.contains("xml") || m.contains("javascript")
                || n.endsWith(".txt") || n.endsWith(".md") || n.endsWith(".csv") || n.endsWith(".json")
                || n.endsWith(".java") || n.endsWith(".kt") || n.endsWith(".py") || n.endsWith(".js")
                || n.endsWith(".html") || n.endsWith(".css") || n.endsWith(".xml") || n.endsWith(".yml")
                || n.endsWith(".yaml") || n.endsWith(".sql") || n.endsWith(".c") || n.endsWith(".cpp");
    }

    Uri saveImageToPublicGallery(String localPath) {
        Bitmap bmp = loadScaledBitmap(localPath, 2048);
        if (bmp == null) return null;
        try {
            String filename = "ZULAI_" + System.currentTimeMillis() + ".jpg";
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Images.Media.DISPLAY_NAME, filename);
            cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cv.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/ZULWALLET");
                cv.put(MediaStore.Images.Media.IS_PENDING, 1);
            }
            ContentResolver cr = getContentResolver();
            Uri uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
            if (uri != null) {
                try (OutputStream os = cr.openOutputStream(uri)) {
                    if (os != null) bmp.compress(Bitmap.CompressFormat.JPEG, 95, os);
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cv.clear();
                    cv.put(MediaStore.Images.Media.IS_PENDING, 0);
                    cr.update(uri, cv, null, null);
                }
            }
            bmp.recycle();
            return uri;
        } catch (Exception e) {
            bmp.recycle();
            return null;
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

        TextView sub = label("Super Wallet & ZUL AI Vision Studio", 13, Color.parseColor("#BFDBFE"), false);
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

    // ==================== FUTURISTIC ANIMATED "Z" SEARCH ENGINE ====================

    LinearLayout buildZulThinkingCard(boolean isImageTask) {
        LinearLayout card = row();
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        clp.topMargin = dp(4);
        clp.bottomMargin = dp(8);
        clp.rightMargin = dp(16);
        card.setLayoutParams(clp);

        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{
                        Color.parseColor("#0F172A"),
                        Color.parseColor("#1E1B4B"),
                        Color.parseColor("#312E81")
                }
        );
        bg.setCornerRadius(dp(22));
        bg.setStroke(dp(1), Color.parseColor("#66818CF8"));
        card.setBackground(bg);
        card.setPadding(dp(14), dp(14), dp(16), dp(14));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            card.setElevation(dp(6));
        }

        // Animated glowing Z-Search orb
        ZulSearchOrbView zOrb = new ZulSearchOrbView(this);
        LinearLayout.LayoutParams zlp = new LinearLayout.LayoutParams(dp(56), dp(56));
        zlp.rightMargin = dp(12);
        zOrb.setLayoutParams(zlp);
        card.addView(zOrb);

        // Animated status text + neon shimmer bar
        LinearLayout infoCol = column();
        infoCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout topLine = row();
        topLine.addView(label("ZUL AI", 13, Color.WHITE, true));

        TextView pill = label(isImageTask ? "  \u25CF STUDIO GAMBAR  " : "  \u25CF SEARCHING  ", 9, Color.parseColor("#67E8F9"), true);
        pill.setBackground(roundedBg(Color.parseColor("#2906B6D4"), 50, Color.parseColor("#6638BDF8"), 1));
        pill.setPadding(dp(4), dp(2), dp(4), dp(2));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        plp.leftMargin = dp(8);
        pill.setLayoutParams(plp);
        topLine.addView(pill);
        infoCol.addView(topLine);

        final String[] statuses = isImageTask
                ? new String[]{"Merancang komposisi visual...", "Memproses piksel & warna AI...", "Menyempurnakan detail gambar..."}
                : new String[]{"Memindai informasi terbaik...", "Menganalisis permintaanmu...", "Menyusun jawaban cerdas..."};

        TextView statusTxt = label(statuses[0], 12, Color.parseColor("#C7D2FE"), false);
        statusTxt.setPadding(0, dp(4), 0, dp(8));
        infoCol.addView(statusTxt);

        ZulShimmerBar shimmer = new ZulShimmerBar(this, statusTxt, statuses);
        shimmer.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(5)));
        infoCol.addView(shimmer);

        card.addView(infoCol);
        return card;
    }

    class ZulSearchOrbView extends View {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF ringRect = new RectF();
        final RectF innerRect = new RectF();
        final Path zPath = new Path();
        ValueAnimator animator;
        float phase = 0f;

        ZulSearchOrbView(Context c) {
            super(c);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (animator != null) animator.cancel();
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(1900);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(a -> {
                phase = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            if (animator != null) {
                animator.cancel();
                animator = null;
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            float s = Math.min(w, h);
            float cx = w / 2f;
            float cy = h / 2f;
            float rad = s * 0.44f;
            float pulse = (float) Math.sin(phase * Math.PI * 2.0);

            // 1. Soft pulsing cosmic radial aura
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new RadialGradient(
                    cx, cy, rad * (1.05f + 0.10f * pulse),
                    new int[]{
                            Color.parseColor("#6638BDF8"),
                            Color.parseColor("#338B5CF6"),
                            Color.TRANSPARENT
                    },
                    new float[]{0f, 0.58f, 1f},
                    Shader.TileMode.CLAMP
            ));
            canvas.drawCircle(cx, cy, rad * 1.12f, paint);
            paint.setShader(null);

            // 2. Dark glass orb center
            paint.setColor(Color.parseColor("#CC111827"));
            canvas.drawCircle(cx, cy, rad * 0.80f, paint);

            // 3. Rotating neon sweep search ring
            ringRect.set(cx - rad * 0.90f, cy - rad * 0.90f, cx + rad * 0.90f, cy + rad * 0.90f);
            canvas.save();
            canvas.rotate(phase * 360f, cx, cy);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(s * 0.065f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setShader(new SweepGradient(
                    cx, cy,
                    new int[]{
                            Color.TRANSPARENT,
                            Color.parseColor("#06B6D4"),
                            Color.parseColor("#3B82F6"),
                            Color.parseColor("#A855F7"),
                            Color.parseColor("#F0ABFC")
                    },
                    new float[]{0f, 0.35f, 0.62f, 0.85f, 1f}
            ));
            canvas.drawArc(ringRect, 20f, 300f, false, paint);
            paint.setShader(null);

            // Glowing orbiting search spark on ring tip
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.WHITE);
            float tipAngle = (float) Math.toRadians(320.0);
            float tx = cx + (float) Math.cos(tipAngle) * (rad * 0.90f);
            float ty = cy + (float) Math.sin(tipAngle) * (rad * 0.90f);
            canvas.drawCircle(tx, ty, s * 0.055f, paint);
            canvas.restore();

            // 4. Counter-rotating subtle radar arc
            innerRect.set(cx - rad * 0.68f, cy - rad * 0.68f, cx + rad * 0.68f, cy + rad * 0.68f);
            canvas.save();
            canvas.rotate(-phase * 360f, cx, cy);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(s * 0.032f);
            paint.setColor(Color.parseColor("#6638BDF8"));
            canvas.drawArc(innerRect, 0f, 110f, false, paint);
            canvas.drawArc(innerRect, 180f, 90f, false, paint);
            canvas.restore();

            // 5. Stylized futuristic "Z" with breathing motion & sweeping search highlight
            float zScale = 0.95f + 0.07f * pulse;
            float zr = rad * 0.42f * zScale;
            zPath.reset();
            zPath.moveTo(cx - zr * 0.88f, cy - zr * 0.82f);
            zPath.lineTo(cx + zr * 0.92f, cy - zr * 0.82f);
            zPath.lineTo(cx - zr * 0.92f, cy + zr * 0.82f);
            zPath.lineTo(cx + zr * 0.88f, cy + zr * 0.82f);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(s * 0.095f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);

            float sweepOffset = (phase * 2f - 0.5f) * s;
            paint.setShader(new LinearGradient(
                    cx - zr + sweepOffset, cy - zr,
                    cx + zr + sweepOffset, cy + zr,
                    new int[]{
                            Color.parseColor("#38BDF8"),
                            Color.WHITE,
                            Color.parseColor("#C084FC"),
                            Color.parseColor("#38BDF8")
                    },
                    null,
                    Shader.TileMode.MIRROR
            ));
            canvas.drawPath(zPath, paint);
            paint.setShader(null);
        }
    }

    class ZulShimmerBar extends View {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF track = new RectF();
        final RectF bar = new RectF();
        final TextView statusLabel;
        final String[] statuses;
        ValueAnimator animator;
        float pos = 0f;
        int tickCount = 0;

        ZulShimmerBar(Context c, TextView statusLabel, String[] statuses) {
            super(c);
            this.statusLabel = statusLabel;
            this.statuses = statuses;
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (animator != null) animator.cancel();
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(1400);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(a -> {
                pos = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationRepeat(Animator animation) {
                    tickCount++;
                    if (statusLabel != null && statuses != null && statuses.length > 0) {
                        statusLabel.setText(statuses[tickCount % statuses.length]);
                    }
                }
            });
            animator.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            if (animator != null) {
                animator.cancel();
                animator = null;
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            float r = h / 2f;

            paint.setShader(null);
            paint.setColor(Color.parseColor("#29FFFFFF"));
            track.set(0, 0, w, h);
            canvas.drawRoundRect(track, r, r, paint);

            float segW = w * 0.42f;
            float left = -segW + pos * (w + segW);
            bar.set(Math.max(0, left), 0, Math.min(w, left + segW), h);
            paint.setShader(new LinearGradient(
                    left, 0, left + segW, 0,
                    new int[]{Color.TRANSPARENT, Color.parseColor("#38BDF8"), Color.parseColor("#A855F7"), Color.TRANSPARENT},
                    null, Shader.TileMode.CLAMP
            ));
            canvas.drawRoundRect(bar, r, r, paint);
            paint.setShader(null);
        }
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

    // ==================== ATTACHMENT PICKER & PHOTO STUDIO EDITOR ====================

    void showAttachmentPicker() {
        LinearLayout box = column();
        final Dialog[] ref = new Dialog[1];

        box.addView(glassOptionRow("\uD83D\uDCF7  Kamera HP", "Foto langsung", false, v -> {
            ref[0].dismiss();
            try {
                Intent cam = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                startActivityForResult(cam, REQ_CAMERA);
            } catch (Exception e) {
                Toast.makeText(this, "Tidak bisa membuka kamera", Toast.LENGTH_SHORT).show();
            }
        }));

        box.addView(glassOptionRow("\uD83D\uDDBC\uFE0F  Pilih Gambar dari Galeri", "Analisis / Edit", false, v -> {
            ref[0].dismiss();
            Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
            pick.setType("image/*");
            startActivityForResult(Intent.createChooser(pick, "Pilih Gambar"), REQ_GALLERY);
        }));

        box.addView(glassOptionRow("\uD83D\uDCCE  Kirim File / Dokumen", "PDF, TXT, Kode", false, v -> {
            ref[0].dismiss();
            Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
            pick.setType("*/*");
            startActivityForResult(Intent.createChooser(pick, "Pilih File"), REQ_FILE);
        }));

        box.addView(glassOptionRow(
                imageModeActive ? "\uD83C\uDFA8  Matikan Mode Gambar AI" : "\uD83C\uDFA8  Buat / Edit Gambar dengan AI",
                imageModeActive ? "Aktif" : "AI Studio",
                imageModeActive,
                v -> {
                    imageModeActive = !imageModeActive;
                    ref[0].dismiss();
                    render();
                }
        ));

        box.addView(glassOptionRow("\u2702\uFE0F  Studio Edit Foto Cepat", "Filter & Putar", false, v -> {
            ref[0].dismiss();
            if (pendingAttachIsImage && pendingAttachPath != null) {
                showPhotoStudioEditor(pendingAttachPath);
            } else {
                Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
                pick.setType("image/*");
                startActivityForResult(Intent.createChooser(pick, "Pilih Foto untuk Diedit"), REQ_EDIT_PICK);
            }
        }));

        ref[0] = createGlassDialog("Lampiran & Studio Gambar", "Kirim foto, file, atau buat/edit gambar", box, null, null, null, null);
        ref[0].show();
    }

    void showImageViewerDialog(String imagePath) {
        Bitmap bmp = loadScaledBitmap(imagePath, 1600);
        if (bmp == null) {
            Toast.makeText(this, "Gambar tidak ditemukan", Toast.LENGTH_SHORT).show();
            return;
        }
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout root = column();
        root.setBackgroundColor(Color.parseColor("#0B1120"));
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ));

        LinearLayout topBar = row();
        topBar.setBackground(gradientBg(
                new int[]{Color.parseColor("#1E3A8A"), Color.parseColor("#6D28D9")},
                0, GradientDrawable.Orientation.LEFT_RIGHT
        ));
        topBar.setPadding(dp(14), dp(12), dp(14), dp(12));
        TextView ttl = label("\uD83D\uDDBC\uFE0F Pratinjau Gambar", 15, Color.WHITE, true);
        ttl.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topBar.addView(ttl);

        TextView closeBtn = label("Tutup \u2715", 12, Color.WHITE, true);
        closeBtn.setBackground(roundedBg(Color.parseColor("#33FFFFFF"), 50, Color.parseColor("#66FFFFFF"), 1));
        closeBtn.setPadding(dp(12), dp(6), dp(12), dp(6));
        closeBtn.setOnClickListener(v -> dialog.dismiss());
        topBar.addView(closeBtn);
        root.addView(topBar);

        ImageView iv = new ImageView(this);
        iv.setImageBitmap(bmp);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setPadding(dp(10), dp(10), dp(10), dp(10));
        iv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(iv);

        LinearLayout actions = row();
        actions.setPadding(dp(12), dp(10), dp(12), dp(16));
        actions.setBackgroundColor(Color.parseColor("#111827"));

        actions.addView(viewerActionBtn("\u2728 Edit AI", PURPLE_ACCENT, v -> {
            dialog.dismiss();
            setPendingAttachment(imagePath, "image/jpeg", "Edit Gambar.jpg", true);
            imageModeActive = true;
            activeTab = 3;
            render();
            Toast.makeText(this, "Ketik perintah edit gambarmu di kolom bawah", Toast.LENGTH_SHORT).show();
        }));
        actions.addView(viewerActionBtn("\u2702\uFE0F Filter", CYAN_ACCENT, v -> {
            dialog.dismiss();
            showPhotoStudioEditor(imagePath);
        }));
        actions.addView(viewerActionBtn("\uD83D\uDCBE Simpan", GREEN_ACCENT, v -> {
            Uri saved = saveImageToPublicGallery(imagePath);
            Toast.makeText(this, saved != null ? "Disimpan ke Galeri (Pictures/ZULWALLET)" : "Gagal menyimpan", Toast.LENGTH_SHORT).show();
        }));
        actions.addView(viewerActionBtn("\uD83D\uDCE4 Kirim", BLUE_PRIMARY, v -> {
            Uri uri = saveImageToPublicGallery(imagePath);
            if (uri != null) {
                Intent sh = new Intent(Intent.ACTION_SEND);
                sh.setType("image/jpeg");
                sh.putExtra(Intent.EXTRA_STREAM, uri);
                sh.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(Intent.createChooser(sh, "Bagikan Gambar"));
            }
        }));
        root.addView(actions);

        dialog.setContentView(root);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            w.setBackgroundDrawable(new ColorDrawable(Color.parseColor("#0B1120")));
        }
        dialog.show();
    }

    TextView viewerActionBtn(String text, int color, View.OnClickListener listener) {
        TextView b = label(text, 11, Color.WHITE, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(roundedBg(color, 12, Color.parseColor("#44FFFFFF"), 1));
        b.setPadding(dp(8), dp(11), dp(8), dp(11));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = dp(4);
        lp.rightMargin = dp(4);
        b.setLayoutParams(lp);
        b.setOnClickListener(listener);
        return b;
    }

    void showPhotoStudioEditor(String sourcePath) {
        final Bitmap original = loadScaledBitmap(sourcePath, 1280);
        if (original == null) {
            Toast.makeText(this, "Gagal membuka foto", Toast.LENGTH_SHORT).show();
            return;
        }
        final int[] rotation = {0};
        final int[] activeFilter = {0};
        final Bitmap[] currentResult = {original};

        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout root = column();
        root.setBackgroundColor(Color.parseColor("#0B1120"));
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ));

        LinearLayout topBar = row();
        topBar.setBackground(gradientBg(
                new int[]{Color.parseColor("#1D4ED8"), Color.parseColor("#7C3AED")},
                0, GradientDrawable.Orientation.LEFT_RIGHT
        ));
        topBar.setPadding(dp(14), dp(12), dp(14), dp(12));
        TextView ttl = label("\u2702\uFE0F ZUL Photo Studio", 15, Color.WHITE, true);
        ttl.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topBar.addView(ttl);

        TextView closeBtn = label("Batal", 12, Color.WHITE, true);
        closeBtn.setBackground(roundedBg(Color.parseColor("#33FFFFFF"), 50, Color.parseColor("#66FFFFFF"), 1));
        closeBtn.setPadding(dp(12), dp(6), dp(12), dp(6));
        closeBtn.setOnClickListener(v -> dialog.dismiss());
        topBar.addView(closeBtn);
        root.addView(topBar);

        ImageView preview = new ImageView(this);
        preview.setImageBitmap(original);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.setPadding(dp(10), dp(10), dp(10), dp(10));
        preview.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(preview);

        Runnable applyEdits = () -> {
            Bitmap edited = renderFilteredBitmap(original, activeFilter[0], rotation[0]);
            if (currentResult[0] != original && currentResult[0] != null) {
                currentResult[0].recycle();
            }
            currentResult[0] = edited;
            preview.setImageBitmap(edited);
        };

        // Filter strip
        HorizontalScrollView filterScroll = new HorizontalScrollView(this);
        filterScroll.setBackgroundColor(Color.parseColor("#111827"));
        filterScroll.setPadding(dp(10), dp(10), dp(10), dp(6));
        LinearLayout filterRow = row();
        String[] filterNames = {"Normal", "Cerah", "Kontras", "B&W", "Sepia", "Hangat", "Neon Cool", "Putar 90\u00B0"};
        for (int i = 0; i < filterNames.length; i++) {
            final int idx = i;
            TextView chip = label(filterNames[i], 12, Color.WHITE, true);
            chip.setBackground(roundedBg(Color.parseColor("#24FFFFFF"), 14, Color.parseColor("#55FFFFFF"), 1));
            chip.setPadding(dp(13), dp(8), dp(13), dp(8));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            );
            clp.rightMargin = dp(8);
            chip.setLayoutParams(clp);
            chip.setOnClickListener(v -> {
                if (idx == 7) {
                    rotation[0] = (rotation[0] + 90) % 360;
                } else {
                    activeFilter[0] = idx;
                }
                applyEdits.run();
            });
            filterRow.addView(chip);
        }
        filterScroll.addView(filterRow);
        root.addView(filterScroll);

        LinearLayout bottomBtns = row();
        bottomBtns.setBackgroundColor(Color.parseColor("#111827"));
        bottomBtns.setPadding(dp(12), dp(8), dp(12), dp(16));

        bottomBtns.addView(viewerActionBtn("\uD83D\uDCBE Simpan Galeri", GREEN_ACCENT, v -> {
            String savedPath = saveBitmapToAppMedia(currentResult[0], "edited_");
            if (savedPath != null && saveImageToPublicGallery(savedPath) != null) {
                Toast.makeText(this, "Foto hasil edit disimpan ke Galeri!", Toast.LENGTH_SHORT).show();
            }
        }));
        bottomBtns.addView(viewerActionBtn("\u2728 Kirim ke ZUL AI", PURPLE_ACCENT, v -> {
            String savedPath = saveBitmapToAppMedia(currentResult[0], "edited_");
            dialog.dismiss();
            if (savedPath != null) {
                setPendingAttachment(savedPath, "image/jpeg", "Foto Edit.jpg", true);
                activeTab = 3;
                render();
                Toast.makeText(this, "Foto siap dikirim / diedit lebih lanjut dengan AI", Toast.LENGTH_SHORT).show();
            }
        }));
        root.addView(bottomBtns);

        dialog.setContentView(root);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            w.setBackgroundDrawable(new ColorDrawable(Color.parseColor("#0B1120")));
        }
        dialog.show();
    }

    Bitmap renderFilteredBitmap(Bitmap src, int filterIdx, int degrees) {
        Bitmap rotated = src;
        if (degrees != 0) {
            Matrix m = new Matrix();
            m.postRotate(degrees);
            rotated = Bitmap.createBitmap(src, 0, 0, src.getWidth(), src.getHeight(), m, true);
        }
        Bitmap out = Bitmap.createBitmap(rotated.getWidth(), rotated.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        ColorMatrix cm = new ColorMatrix();
        if (filterIdx == 1) { // Cerah
            cm.set(new float[]{
                    1.15f, 0, 0, 0, 22,
                    0, 1.15f, 0, 0, 22,
                    0, 0, 1.15f, 0, 22,
                    0, 0, 0, 1, 0
            });
        } else if (filterIdx == 2) { // Kontras
            cm.set(new float[]{
                    1.35f, 0, 0, 0, -35,
                    0, 1.35f, 0, 0, -35,
                    0, 0, 1.35f, 0, -35,
                    0, 0, 0, 1, 0
            });
        } else if (filterIdx == 3) { // B&W
            cm.setSaturation(0f);
        } else if (filterIdx == 4) { // Sepia
            cm.set(new float[]{
                    0.393f, 0.769f, 0.189f, 0, 0,
                    0.349f, 0.686f, 0.168f, 0, 0,
                    0.272f, 0.534f, 0.131f, 0, 0,
                    0, 0, 0, 1, 0
            });
        } else if (filterIdx == 5) { // Hangat
            cm.set(new float[]{
                    1.18f, 0, 0, 0, 12,
                    0, 1.04f, 0, 0, 4,
                    0, 0, 0.88f, 0, -8,
                    0, 0, 0, 1, 0
            });
        } else if (filterIdx == 6) { // Neon Cool
            cm.set(new float[]{
                    0.92f, 0, 0, 0, -5,
                    0, 1.08f, 0, 0, 10,
                    0, 0, 1.28f, 0, 22,
                    0, 0, 0, 1, 0
            });
        }
        p.setColorFilter(new ColorMatrixColorFilter(cm));
        c.drawBitmap(rotated, 0, 0, p);
        if (rotated != src) rotated.recycle();
        return out;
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
        if (key.startsWith("sk-")) return "ChatGPT (OpenAI)";
        String m = prefs.getString("cached_gemini_model", "").trim();
        return m.isEmpty() ? "Gemini AI (Auto)" : "Gemini \u2022 " + m;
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
                "SELECT id, role, text, created, media_path FROM ai_chat ORDER BY id ASC", null
        );
        while (c.moveToNext()) {
            list.add(new ChatMsg(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4)));
        }
        c.close();
        return list;
    }

    void saveChatMessage(String role, String text, String mediaPath) {
        ContentValues cv = new ContentValues();
        cv.put("role", role);
        cv.put("text", text == null ? "" : text);
        cv.put("created", new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()));
        cv.put("media_path", mediaPath == null ? "" : mediaPath);
        db.getWritableDatabase().insert("ai_chat", null, cv);
    }

    // ==================== RENDER ROOT ====================

    void render() {
        pageContainer.removeAllViews();
        aiInputHost.removeAllViews();
        bottomNavHost.removeAllViews();
        bottomNavHost.setVisibility(View.VISIBLE);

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

    // ==================== ZUL AI OMNI TAB ====================

    void renderAiTab(WalletSummary summary) {
        String activeKey = getActiveAiKey();
        boolean ready = !activeKey.isEmpty();

        LinearLayout top = column();
        top.setBackground(gradientBg(
                new int[]{Color.parseColor("#0F172A"), Color.parseColor("#1D4ED8"), Color.parseColor("#6D28D9")},
                0, GradientDrawable.Orientation.TL_BR
        ));
        top.setPadding(dp(16), statusBarInset + dp(14), dp(16), dp(16));

        LinearLayout headerRow = row();
        LinearLayout titleCol = column();
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titleCol.addView(label("\u2728 ZUL AI Omni", 20, Color.WHITE, true));
        TextView modeLbl = label(
                ready ? "\u25CF Aktif \u2022 " + getProviderLabel(activeKey) : "\u25CF Belum diaktivasi (Pasang Gemini / ChatGPT di Profil)",
                11, ready ? Color.parseColor("#6EE7B7") : Color.parseColor("#FDE68A"), true
        );
        modeLbl.setPadding(0, dp(3), 0, 0);
        titleCol.addView(modeLbl);
        headerRow.addView(titleCol);

        TextView clearBtn = label("\uD83D\uDDD1\uFE0F Reset", 11, Color.WHITE, true);
        clearBtn.setBackground(roundedBg(Color.parseColor("#24FFFFFF"), 50, Color.parseColor("#44FFFFFF"), 1));
        clearBtn.setPadding(dp(11), dp(7), dp(11), dp(7));
        clearBtn.setOnClickListener(v -> {
            db.getWritableDatabase().delete("ai_chat", null, null);
            clearPendingAttachment();
            imageModeActive = false;
            render();
        });
        headerRow.addView(clearBtn);
        top.addView(headerRow);
        pageContainer.addView(top);

        LinearLayout body = column();
        body.setPadding(dp(14), dp(12), dp(14), dp(16));

        List<ChatMsg> history = loadChatMessages();
        if (history.isEmpty()) {
            LinearLayout welcome = column();
            welcome.setBackground(roundedBg(CARD_WHITE, 20, CARD_BORDER, 1));
            welcome.setPadding(dp(16), dp(16), dp(16), dp(16));
            welcome.addView(label("Tanya, kirim foto/file, atau buat gambar \u2728", 16, TEXT_PRIMARY, true));
            TextView wSub = label(
                    "Ketuk tombol + di kolom bawah untuk membuka Kamera HP, pilih gambar/file, atau masuk ke Mode Buat & Edit Gambar AI.",
                    12, TEXT_SECONDARY, false
            );
            wSub.setPadding(0, dp(6), 0, dp(12));
            welcome.addView(wSub);

            String[] suggestions = new String[]{
                    "Buatkan gambar kucing astronot futuristik di bulan",
                    "Buatkan game tebak angka interaktif (HTML)",
                    "Jelaskan cara belajar bahasa Inggris cepat",
                    "Catat keluar 20 MYR makan siang & analisis saldo"
            };
            for (String sug : suggestions) {
                TextView chip = label("\u2728  " + sug, 12, BLUE_DARK, true);
                chip.setBackground(roundedBg(Color.parseColor("#EFF6FF"), 14, Color.parseColor("#BFDBFE"), 1));
                chip.setPadding(dp(12), dp(10), dp(12), dp(10));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                );
                clp.bottomMargin = dp(7);
                chip.setLayoutParams(clp);
                chip.setOnClickListener(v -> sendOmniPrompt(sug));
                welcome.addView(chip);
            }
            body.addView(welcome);
        } else {
            for (ChatMsg m : history) {
                boolean isUser = "user".equals(m.role);
                LinearLayout wrap = column();
                LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                );
                wlp.bottomMargin = dp(10);
                wrap.setLayoutParams(wlp);
                wrap.setGravity(isUser ? Gravity.END : Gravity.START);

                LinearLayout bubble = column();
                boolean hasImg = m.mediaPath != null && !m.mediaPath.isEmpty() && new File(m.mediaPath).exists();

                if (isUser) {
                    LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    );
                    blp.leftMargin = dp(48);
                    bubble.setLayoutParams(blp);
                    bubble.setPadding(dp(12), dp(10), dp(12), dp(10));
                    bubble.setBackground(gradientBg(
                            new int[]{BLUE_PRIMARY, PURPLE_ACCENT}, 18, GradientDrawable.Orientation.TL_BR
                    ));
                    if (hasImg) {
                        Bitmap thumb = loadScaledBitmap(m.mediaPath, 600);
                        if (thumb != null) {
                            ImageView iv = new ImageView(this);
                            iv.setImageBitmap(thumb);
                            iv.setAdjustViewBounds(true);
                            iv.setMaxHeight(dp(180));
                            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                            LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(dp(180), ViewGroup.LayoutParams.WRAP_CONTENT);
                            ivLp.bottomMargin = dp(6);
                            iv.setLayoutParams(ivLp);
                            iv.setOnClickListener(v -> showImageViewerDialog(m.mediaPath));
                            bubble.addView(iv);
                        }
                    }
                    if (m.text != null && !m.text.isEmpty()) {
                        bubble.addView(label(m.text, 13, Color.WHITE, false));
                    }
                } else {
                    LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    );
                    blp.rightMargin = dp(20);
                    bubble.setLayoutParams(blp);
                    bubble.setPadding(dp(14), dp(12), dp(14), dp(12));
                    bubble.setBackground(roundedBg(CARD_WHITE, 18, CARD_BORDER, 1));

                    if (hasImg) {
                        Bitmap img = loadScaledBitmap(m.mediaPath, 900);
                        if (img != null) {
                            ImageView iv = new ImageView(this);
                            iv.setImageBitmap(img);
                            iv.setAdjustViewBounds(true);
                            iv.setMaxHeight(dp(260));
                            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                            LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                            );
                            ivLp.bottomMargin = dp(8);
                            iv.setLayoutParams(ivLp);
                            iv.setOnClickListener(v -> showImageViewerDialog(m.mediaPath));
                            bubble.addView(iv);
                        }
                    }

                    if (m.text != null && !m.text.isEmpty()) {
                        TextView txt = label(m.text, 13, TEXT_PRIMARY, false);
                        txt.setLineSpacing(dp(2), 1.08f);
                        bubble.addView(txt);
                    }

                    LinearLayout footerRow = row();
                    LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    );
                    flp.topMargin = dp(10);
                    footerRow.setLayoutParams(flp);

                    if (hasImg) {
                        TextView editBtn = label("\u2702\uFE0F Edit / Simpan", 11, Color.WHITE, true);
                        editBtn.setBackground(gradientBg(
                                new int[]{PURPLE_ACCENT, BLUE_PRIMARY}, 10, GradientDrawable.Orientation.LEFT_RIGHT
                        ));
                        editBtn.setPadding(dp(10), dp(5), dp(10), dp(5));
                        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                        );
                        elp.rightMargin = dp(6);
                        editBtn.setLayoutParams(elp);
                        editBtn.setOnClickListener(v -> showImageViewerDialog(m.mediaPath));
                        footerRow.addView(editBtn);
                    }

                    TextView copyBtn = label("\uD83D\uDCCB Salin", 11, BLUE_PRIMARY, true);
                    copyBtn.setBackground(roundedBg(Color.parseColor("#EFF6FF"), 10, Color.parseColor("#BFDBFE"), 1));
                    copyBtn.setPadding(dp(10), dp(5), dp(10), dp(5));
                    copyBtn.setOnClickListener(v -> {
                        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(ClipData.newPlainText("ZUL AI", m.text));
                            Toast.makeText(this, "Teks disalin", Toast.LENGTH_SHORT).show();
                        }
                    });
                    footerRow.addView(copyBtn);

                    final String htmlSnippet = extractHtmlCode(m.text);
                    if (htmlSnippet != null) {
                        TextView runBtn = label("\u25B6\uFE0F Jalankan", 11, Color.WHITE, true);
                        runBtn.setBackground(gradientBg(
                                new int[]{GREEN_ACCENT, CYAN_ACCENT}, 10, GradientDrawable.Orientation.LEFT_RIGHT
                        ));
                        runBtn.setPadding(dp(11), dp(5), dp(11), dp(5));
                        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                        );
                        rlp.leftMargin = dp(6);
                        runBtn.setLayoutParams(rlp);
                        runBtn.setOnClickListener(v -> showHtmlPreviewDialog(htmlSnippet));
                        footerRow.addView(runBtn);
                    }

                    TextView shareBtn = label("\uD83D\uDCE4 Bagikan", 11, PURPLE_ACCENT, true);
                    shareBtn.setBackground(roundedBg(Color.parseColor("#F5F3FF"), 10, Color.parseColor("#DDD6FE"), 1));
                    shareBtn.setPadding(dp(9), dp(5), dp(9), dp(5));
                    LinearLayout.LayoutParams shlp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    );
                    shlp.leftMargin = dp(6);
                    shareBtn.setLayoutParams(shlp);
                    shareBtn.setOnClickListener(v -> {
                        Intent s = new Intent(Intent.ACTION_SEND);
                        s.setType("text/plain");
                        s.putExtra(Intent.EXTRA_TEXT, m.text);
                        startActivity(Intent.createChooser(s, "Bagikan hasil ZUL AI"));
                    });
                    footerRow.addView(shareBtn);

                    TextView timeLbl = label("  " + m.created, 10, TEXT_SECONDARY, false);
                    footerRow.addView(timeLbl);
                    bubble.addView(footerRow);
                }
                wrap.addView(bubble);
                body.addView(wrap);
            }
        }

        // Animated Modern Z-Search Thinking Card
        if (aiThinking) {
            body.addView(buildZulThinkingCard(aiThinkingImageMode));
        }

        pageContainer.addView(body);

        // Fixed Bottom Chat Input Host (Preview Strip + Attachment + Prompt + Send)
        View divider = new View(this);
        divider.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
        divider.setBackgroundColor(CARD_BORDER);
        aiInputHost.addView(divider);

        // Optional Image Mode Banner / Pending Attachment Strip
        if (imageModeActive || pendingAttachPath != null) {
            LinearLayout strip = column();
            strip.setBackgroundColor(Color.parseColor("#F8FAFC"));
            strip.setPadding(dp(12), dp(8), dp(12), dp(4));

            if (imageModeActive) {
                LinearLayout modeRow = row();
                modeRow.setBackground(roundedBg(Color.parseColor("#EDE9FE"), 12, Color.parseColor("#C4B5FD"), 1));
                modeRow.setPadding(dp(10), dp(6), dp(10), dp(6));
                LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                );
                mlp.bottomMargin = dp(6);
                modeRow.setLayoutParams(mlp);

                TextView mTxt = label("\uD83C\uDFA8 Mode Buat / Edit Gambar AI Aktif", 11, PURPLE_ACCENT, true);
                mTxt.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                modeRow.addView(mTxt);

                TextView mClose = label("\u2715", 12, PURPLE_ACCENT, true);
                mClose.setPadding(dp(8), dp(2), dp(4), dp(2));
                mClose.setOnClickListener(v -> {
                    imageModeActive = false;
                    render();
                });
                modeRow.addView(mClose);
                strip.addView(modeRow);
            }

            if (pendingAttachPath != null) {
                LinearLayout attRow = row();
                attRow.setBackground(roundedBg(CARD_WHITE, 14, CARD_BORDER, 1));
                attRow.setPadding(dp(8), dp(7), dp(10), dp(7));

                if (pendingAttachIsImage) {
                    Bitmap thumb = loadScaledBitmap(pendingAttachPath, 200);
                    if (thumb != null) {
                        ImageView iv = new ImageView(this);
                        iv.setImageBitmap(thumb);
                        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(40), dp(40));
                        ilp.rightMargin = dp(10);
                        iv.setLayoutParams(ilp);
                        iv.setOnClickListener(v -> showPhotoStudioEditor(pendingAttachPath));
                        attRow.addView(iv);
                    }
                } else {
                    TextView fileBadge = label("\uD83D\uDCC4", 18, BLUE_PRIMARY, false);
                    fileBadge.setGravity(Gravity.CENTER);
                    fileBadge.setBackground

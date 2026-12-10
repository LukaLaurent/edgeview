package com.novafox.edgeview;

import android.Manifest;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebViewDatabase;
import android.widget.FrameLayout;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

@SuppressLint("SetJavaScriptEnabled")
public class MainActivity extends Activity {
    private static final int PICK_FILES = 1;
    private static final int ASK_MICROPHONE = 2;
    private static final float HIDDEN = -20000f;

    private final Map<String, Page> pages = new HashMap<>();
    private SharedPreferences prefs;
    private volatile String stateText = "";
    private JSONObject settings = new JSONObject();
    private String active = "";
    private boolean hasSites;

    private Root root;
    private FrameLayout stage;
    private View shade;
    private View hint;
    private WebView panel;
    private boolean open;
    private float shown;
    private float sheetHeight;
    private float safeTop;
    private ValueAnimator slide;

    private View video;
    private WebChromeClient.CustomViewCallback videoCallback;
    private ValueCallback<Uri[]> fileCallback;
    private PermissionRequest microphone;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences("edgeview", MODE_PRIVATE);
        getWindow().setDecorFitsSystemWindows(false);

        root = new Root(this, new Root.Pull() {
            @Override
            public boolean allowed() {
                return !open && video == null;
            }

            @Override
            public void move(float distance) {
                cancelSlide();
                if (shown <= 0) hideKeyboard();
                place(Math.min(distance * 1.6f, sheet()));
            }

            @Override
            public void end(boolean show) {
                if (show) openPanel();
                else closePanel();
            }
        });
        root.setBackgroundColor(getColor(R.color.charcoal));

        stage = new FrameLayout(this);
        root.addView(stage, full());

        hint = new View(this);
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(Color.argb(150, 255, 255, 255));
        pill.setStroke(dp(1), Color.argb(70, 0, 0, 0));
        pill.setCornerRadius(dp(3));
        hint.setBackground(pill);
        hint.setAlpha(0);
        root.addView(hint, new FrameLayout.LayoutParams(dp(48), dp(6), Gravity.TOP | Gravity.CENTER_HORIZONTAL));

        shade = new View(this);
        shade.setBackgroundColor(Color.BLACK);
        shade.setAlpha(0);
        shade.setVisibility(View.GONE);
        root.addView(shade, full());

        stateText = prefs.getString("state", "");
        buildPanel();
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            applyInsets(insets);
            return WindowInsets.CONSUMED;
        });
        setContentView(root);
        hideBars();

        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::goBack);
        }
        applyState(stateText);
    }

    private void buildPanel() {
        panel = new WebView(this);
        panel.setBackgroundColor(Color.TRANSPARENT);
        panel.setOverScrollMode(View.OVER_SCROLL_NEVER);
        panel.setTranslationY(HIDDEN);
        panel.getSettings().setJavaScriptEnabled(true);
        panel.getSettings().setTextZoom(100);
        panel.addJavascriptInterface(new Bridge(), "Native");
        panel.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                sendSafeTop();
                if (!hasSites) openPanel();
            }

            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                App.log("Menu process stopped");
                cancelSlide();
                root.removeView(view);
                view.destroy();
                open = false;
                sheetHeight = 0;
                buildPanel();
                place(0);
                return true;
            }
        });
        root.addView(panel, full());
        panel.loadUrl("file:///android_asset/panel/index.html");
    }

    private void applyInsets(WindowInsets insets) {
        Insets cut = insets.getInsets(WindowInsets.Type.displayCutout());
        Insets keyboard = insets.getInsets(WindowInsets.Type.ime());
        boolean behind = settings.optBoolean("cutout", true);
        root.setPadding(behind ? 0 : cut.left, behind ? 0 : cut.top, behind ? 0 : cut.right,
                Math.max(behind ? 0 : cut.bottom, keyboard.bottom));
        safeTop = behind ? cut.top : 0;
        FrameLayout.LayoutParams place = (FrameLayout.LayoutParams) hint.getLayoutParams();
        place.topMargin = (int) safeTop + dp(4);
        hint.setLayoutParams(place);
        sendSafeTop();
    }

    private void sendSafeTop() {
        float css = safeTop / getResources().getDisplayMetrics().density;
        panel.evaluateJavascript("window.setSafe&&setSafe(" + css + ")", null);
    }

    private void applyState(String text) {
        JSONObject state;
        try {
            state = text.isEmpty() ? new JSONObject() : new JSONObject(text);
        } catch (Exception error) {
            App.log("Bad settings: " + error);
            state = new JSONObject();
        }
        settings = state.optJSONObject("settings");
        if (settings == null) settings = new JSONObject();
        JSONArray list = state.optJSONArray("sites");
        if (list == null) list = new JSONArray();

        Map<String, String> urls = new HashMap<>();
        String first = "";
        for (int i = 0; i < list.length(); i++) {
            JSONObject site = list.optJSONObject(i);
            if (site == null) continue;
            String id = site.optString("id");
            String url = site.optString("url");
            if (id.isEmpty() || !url.matches("(?i)https?://.+")) continue;
            urls.put(id, url);
            if (first.isEmpty()) first = id;
        }
        hasSites = !urls.isEmpty();

        Set<String> gone = new HashSet<>(pages.keySet());
        gone.removeAll(urls.keySet());
        for (String id : gone) pages.remove(id).destroy();
        for (Map.Entry<String, Page> entry : pages.entrySet()) {
            entry.getValue().go(urls.get(entry.getKey()));
            entry.getValue().textZoom(textSize());
        }

        String wanted = state.optString("active");
        if (!urls.containsKey(wanted)) wanted = first;
        if (!wanted.isEmpty() && !pages.containsKey(wanted)) {
            Page page = new Page(this, urls.get(wanted));
            pages.put(wanted, page);
            stage.addView(page, full());
        }
        for (Map.Entry<String, Page> entry : pages.entrySet()) {
            entry.getValue().setVisibility(entry.getKey().equals(wanted) ? View.VISIBLE : View.INVISIBLE);
        }
        if (!wanted.equals(active)) {
            active = wanted;
            showHint();
        }

        int awake = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        if (settings.optBoolean("awake", true)) getWindow().addFlags(awake);
        else getWindow().clearFlags(awake);

        String rotation = settings.optString("rotation", "auto");
        setRequestedOrientation("portrait".equals(rotation) ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                : "landscape".equals(rotation) ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);

        String zone = settings.optString("zone", "medium");
        root.setZone("small".equals(zone) ? 32 : "large".equals(zone) ? 96 : 56);
        root.requestApplyInsets();
    }

    private void showHint() {
        if (active.isEmpty() || !settings.optBoolean("hint", true)) return;
        hint.animate().cancel();
        hint.setAlpha(1);
        hint.animate().alpha(0).setStartDelay(4000).setDuration(600).start();
        if (!prefs.getBoolean("taught", false)) {
            prefs.edit().putBoolean("taught", true).apply();
            Toast.makeText(this, say("Swipe down from the top to open the menu", "Glisse depuis le haut pour ouvrir le menu"), Toast.LENGTH_LONG).show();
        }
    }

    private float sheet() {
        return sheetHeight > 0 ? sheetHeight : root.getHeight() * 0.5f;
    }

    private void place(float distance) {
        shown = distance;
        panel.setTranslationY(distance <= 0 ? HIDDEN : distance - sheet());
        shade.setVisibility(distance <= 0 ? View.GONE : View.VISIBLE);
        shade.setAlpha(hasSites ? 0.55f * Math.min(1, distance / Math.max(1, sheet())) : 0);
    }

    private void cancelSlide() {
        if (slide == null) return;
        slide.removeAllUpdateListeners();
        slide.cancel();
        slide = null;
    }

    private void slideTo(boolean show) {
        cancelSlide();
        float from = shown;
        slide = ValueAnimator.ofFloat(0, 1);
        slide.setDuration(220);
        slide.setInterpolator(new DecelerateInterpolator(1.6f));
        slide.addUpdateListener(animation -> {
            float step = (float) animation.getAnimatedValue();
            place(from + ((show ? sheet() : 0) - from) * step);
            if (step >= 1) slide = null;
        });
        slide.start();
    }

    private void openPanel() {
        hideKeyboard();
        if (!open) {
            open = true;
            panel.evaluateJavascript("window.home&&home()", null);
        }
        slideTo(true);
    }

    private void closePanel() {
        if (!hasSites) return;
        open = false;
        hideKeyboard();
        slideTo(false);
        Page page = pages.get(active);
        if (page != null) page.focusWeb();
        hideBars();
    }

    private void goBack() {
        if (video != null) {
            hideVideo();
            return;
        }
        if (open) {
            panel.evaluateJavascript("window.back?back():false", result -> {
                if ("true".equals(result)) return;
                if (hasSites) closePanel();
                else moveTaskToBack(true);
            });
            return;
        }
        Page page = pages.get(active);
        if (page == null || !page.back()) openPanel();
    }

    @Override
    @SuppressLint({"MissingSuperCall", "GestureBackNavigation"})
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        goBack();
    }

    private void hideBars() {
        WindowInsetsController bars = getWindow().getInsetsController();
        if (bars == null) return;
        bars.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        bars.hide(WindowInsets.Type.systemBars());
    }

    private void hideKeyboard() {
        WindowInsetsController bars = getWindow().getInsetsController();
        if (bars != null) bars.hide(WindowInsets.Type.ime());
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) hideBars();
    }

    @Override
    protected void onPause() {
        super.onPause();
        CookieManager.getInstance().flush();
    }

    @Override
    protected void onDestroy() {
        cancelSlide();
        for (Page page : pages.values()) page.destroy();
        pages.clear();
        root.removeView(panel);
        panel.destroy();
        super.onDestroy();
    }

    int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    int textSize() {
        return Math.max(70, Math.min(150, settings.optInt("text", 100)));
    }

    boolean externalLinks() {
        return settings.optBoolean("external", true);
    }

    String say(String english, String french) {
        return "fr".equals(settings.optString("lang", "en")) ? french : english;
    }

    void toast(String english, String french) {
        runOnUiThread(() -> Toast.makeText(this, say(english, french), Toast.LENGTH_SHORT).show());
    }

    void openOutside(Uri uri) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception error) {
            toast("No app can open this link", "Aucune app ne peut ouvrir ce lien");
        }
    }

    boolean trusts(String key) {
        return prefs.getStringSet("certificates", new TreeSet<>()).contains(key);
    }

    void trust(String key) {
        Set<String> keys = new TreeSet<>(prefs.getStringSet("certificates", new TreeSet<>()));
        keys.add(key);
        prefs.edit().putStringSet("certificates", keys).apply();
    }

    boolean pickFiles(ValueCallback<Uri[]> callback, WebChromeClient.FileChooserParams params) {
        if (fileCallback != null) fileCallback.onReceiveValue(null);
        fileCallback = callback;
        boolean images = params.getAcceptTypes().length > 0;
        for (String type : params.getAcceptTypes()) images &= type.startsWith("image/");
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType(images ? "image/*" : "*/*")
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, params.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE);
        try {
            startActivityForResult(intent, PICK_FILES);
            return true;
        } catch (Exception error) {
            fileCallback = null;
            return false;
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_FILES || fileCallback == null) return;
        List<Uri> files = new ArrayList<>();
        if (result == RESULT_OK && data != null) {
            ClipData clip = data.getClipData();
            if (clip != null) {
                for (int i = 0; i < clip.getItemCount(); i++) addFile(files, clip.getItemAt(i).getUri());
            } else {
                addFile(files, data.getData());
            }
        }
        fileCallback.onReceiveValue(files.isEmpty() ? null : files.toArray(new Uri[0]));
        fileCallback = null;
    }

    private static void addFile(List<Uri> files, Uri uri) {
        if (uri != null && "content".equals(uri.getScheme())) files.add(uri);
    }

    void askMicrophone(PermissionRequest request) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            request.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
            return;
        }
        if (microphone != null) microphone.deny();
        microphone = request;
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, ASK_MICROPHONE);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        super.onRequestPermissionsResult(code, names, results);
        if (code != ASK_MICROPHONE || microphone == null) return;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            microphone.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
        } else {
            microphone.deny();
        }
        microphone = null;
    }

    void showVideo(View view, WebChromeClient.CustomViewCallback callback) {
        if (video != null) {
            callback.onCustomViewHidden();
            return;
        }
        video = view;
        videoCallback = callback;
        view.setBackgroundColor(Color.BLACK);
        root.addView(view, full());
    }

    void hideVideo() {
        if (video == null) return;
        root.removeView(video);
        video = null;
        videoCallback.onCustomViewHidden();
        videoCallback = null;
        hideBars();
    }

    private static FrameLayout.LayoutParams full() {
        return new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
    }

    private final class Bridge {
        @JavascriptInterface
        public String load() {
            return stateText;
        }

        @JavascriptInterface
        public String version() {
            return App.version(MainActivity.this);
        }

        @JavascriptInterface
        public void save(String text) {
            stateText = text;
            prefs.edit().putString("state", text).apply();
            runOnUiThread(() -> applyState(text));
        }

        @JavascriptInterface
        public void close() {
            runOnUiThread(MainActivity.this::closePanel);
        }

        @JavascriptInterface
        public void reload() {
            runOnUiThread(() -> {
                Page page = pages.get(active);
                if (page != null) page.reload();
                closePanel();
            });
        }

        @JavascriptInterface
        public void height(float css) {
            runOnUiThread(() -> {
                sheetHeight = css * getResources().getDisplayMetrics().density;
                if (open && slide == null) place(sheet());
            });
        }

        @JavascriptInterface
        public void clearData() {
            runOnUiThread(() -> {
                CookieManager.getInstance().removeAllCookies(null);
                WebStorage.getInstance().deleteAllData();
                WebViewDatabase.getInstance(MainActivity.this).clearHttpAuthUsernamePassword();
                prefs.edit().remove("certificates").apply();
                for (Page page : pages.values()) {
                    page.clearCache();
                    page.reload();
                }
                toast("Site data cleared", "Données des sites effacées");
            });
        }

        @JavascriptInterface
        public void copyLogs() {
            String text = App.readLogs();
            runOnUiThread(() -> {
                getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Edgeview", text));
                toast("Logs copied", "Journaux copiés");
            });
        }
    }
}

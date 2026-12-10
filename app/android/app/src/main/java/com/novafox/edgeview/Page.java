package com.novafox.edgeview;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.net.http.SslError;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.HttpAuthHandler;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.SslErrorHandler;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebViewDatabase;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.security.MessageDigest;

@SuppressLint("ViewConstructor")
final class Page extends FrameLayout {
    private static final int RETRY_MS = 5000;

    private final MainActivity activity;
    private WebView web;
    private LinearLayout errorBox;
    private TextView errorText;
    private Button errorButton;
    private String address;
    private String failedUrl;
    private long failedAt;
    private final Runnable retry = this::autoRetry;

    Page(MainActivity activity, String address) {
        super(activity);
        this.activity = activity;
        this.address = address;
        setBackgroundColor(activity.getColor(R.color.charcoal));
        buildWeb();
        buildError();
        web.loadUrl(address);
    }

    void go(String url) {
        if (url.equals(address)) return;
        address = url;
        clearError();
        web.loadUrl(url);
    }

    void reload() {
        if (failedUrl != null) retryNow();
        else if (web.getUrl() == null) web.loadUrl(address);
        else web.reload();
    }

    boolean back() {
        if (failedUrl != null || !web.canGoBack()) return false;
        web.goBack();
        return true;
    }

    void textZoom(int percent) {
        web.getSettings().setTextZoom(percent);
    }

    void clearCache() {
        web.clearCache(true);
    }

    void focusWeb() {
        web.requestFocus();
    }

    void destroy() {
        removeCallbacks(retry);
        if (getParent() != null) ((ViewGroup) getParent()).removeView(this);
        removeAllViews();
        web.destroy();
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    private void buildWeb() {
        web = new WebView(activity);
        web.setBackgroundColor(activity.getColor(R.color.charcoal));
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setTextZoom(activity.textSize());
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        Saver saver = new Saver(activity, web);
        web.addJavascriptInterface(saver, "EdgeviewFiles");
        web.setDownloadListener((url, agent, disposition, type, length) -> saver.start(url, agent, disposition, type));
        web.setWebViewClient(new Client());
        web.setWebChromeClient(new Chrome());
        addView(web, 0, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    private void buildError() {
        int pad = activity.dp(24);
        errorBox = new LinearLayout(activity);
        errorBox.setOrientation(LinearLayout.VERTICAL);
        errorBox.setGravity(Gravity.CENTER);
        errorBox.setPadding(pad, pad, pad, pad);
        errorBox.setBackgroundColor(activity.getColor(R.color.charcoal));
        errorBox.setClickable(true);
        errorBox.setVisibility(GONE);
        errorText = new TextView(activity);
        errorText.setTextColor(Color.rgb(245, 243, 239));
        errorText.setTextSize(16);
        errorText.setGravity(Gravity.CENTER);
        errorText.setLineSpacing(0, 1.3f);
        errorBox.addView(errorText);
        errorButton = new Button(activity);
        errorButton.setAllCaps(false);
        errorButton.setTextColor(Color.rgb(32, 37, 43));
        errorButton.setTextSize(14);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(Color.rgb(242, 140, 40));
        shape.setCornerRadius(activity.dp(14));
        errorButton.setBackground(shape);
        errorButton.setPadding(pad, 0, pad, 0);
        errorButton.setOnClickListener(view -> retryNow());
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, activity.dp(48));
        place.topMargin = pad;
        errorBox.addView(errorButton, place);
        addView(errorBox, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    private void showError(String url) {
        failedUrl = url;
        failedAt = System.currentTimeMillis();
        String host = Uri.parse(url).getAuthority();
        errorText.setText(activity.say("Couldn't reach " + host + "\nRetrying every 5 seconds",
                "Impossible de joindre " + host + "\nNouvel essai toutes les 5 secondes"));
        errorButton.setText(activity.say("Retry now", "Réessayer"));
        errorBox.setVisibility(VISIBLE);
        removeCallbacks(retry);
        postDelayed(retry, RETRY_MS);
    }

    private void clearError() {
        failedUrl = null;
        removeCallbacks(retry);
        errorBox.setVisibility(GONE);
    }

    private void retryNow() {
        removeCallbacks(retry);
        failedAt = 0;
        web.loadUrl(failedUrl == null ? address : failedUrl);
    }

    private void autoRetry() {
        if (failedUrl == null) return;
        if (isShown() && getWindowVisibility() == VISIBLE) retryNow();
        else postDelayed(retry, RETRY_MS);
    }

    private final class Client extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            Uri uri = request.getUrl();
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
            switch (scheme) {
                case "http":
                case "https":
                    boolean outside = activity.externalLinks() && request.isForMainFrame() && request.hasGesture()
                            && !sameSite(uri.getHost(), Uri.parse(address).getHost());
                    if (outside) activity.openOutside(uri);
                    return outside;
                case "about":
                case "blob":
                case "data":
                case "javascript":
                    return false;
                case "mailto":
                case "tel":
                case "sms":
                case "geo":
                case "market":
                    if (request.hasGesture()) activity.openOutside(uri);
                    return true;
                default:
                    return true;
            }
        }

        @Override
        public void onPageStarted(WebView view, String url, Bitmap icon) {
            view.evaluateJavascript(Saver.HOOK, null);
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            view.evaluateJavascript(Saver.HOOK, null);
            if (failedUrl != null && System.currentTimeMillis() - failedAt > 800) clearError();
        }

        @Override
        public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
            if (!request.isForMainFrame()) return;
            if (failedUrl == null) App.log("Load failed " + error.getErrorCode() + " " + error.getDescription());
            showError(request.getUrl().toString());
        }

        @Override
        public void onReceivedHttpAuthRequest(WebView view, HttpAuthHandler handler, String host, String realm) {
            WebViewDatabase saved = WebViewDatabase.getInstance(activity);
            if (handler.useHttpAuthUsernamePassword()) {
                String[] login = saved.getHttpAuthUsernamePassword(host, realm);
                if (login != null && login.length == 2) {
                    handler.proceed(login[0], login[1]);
                    return;
                }
            }
            if (activity.isFinishing()) {
                handler.cancel();
                return;
            }
            int pad = activity.dp(20);
            LinearLayout form = new LinearLayout(activity);
            form.setOrientation(LinearLayout.VERTICAL);
            form.setPadding(pad, activity.dp(8), pad, 0);
            EditText user = new EditText(activity);
            user.setHint(activity.say("Username", "Identifiant"));
            user.setSingleLine(true);
            EditText pass = new EditText(activity);
            pass.setHint(activity.say("Password", "Mot de passe"));
            pass.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            form.addView(user);
            form.addView(pass);
            new AlertDialog.Builder(activity)
                    .setTitle(activity.say("Sign in to ", "Connexion à ") + host)
                    .setView(form)
                    .setPositiveButton(activity.say("Sign in", "Se connecter"), (dialog, which) -> {
                        String name = user.getText().toString();
                        String word = pass.getText().toString();
                        saved.setHttpAuthUsernamePassword(host, realm, name, word);
                        handler.proceed(name, word);
                    })
                    .setNegativeButton(activity.say("Cancel", "Annuler"), (dialog, which) -> handler.cancel())
                    .setOnCancelListener(dialog -> handler.cancel())
                    .show();
        }

        @Override
        @SuppressLint("WebViewClientOnReceivedSslError")
        public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
            String key = certificateKey(error);
            if (key != null && activity.trusts(key)) {
                handler.proceed();
                return;
            }
            String host = Uri.parse(error.getUrl()).getHost();
            boolean own = host != null && host.equalsIgnoreCase(Uri.parse(address).getHost());
            if (!own || key == null || activity.isFinishing()) {
                handler.cancel();
                return;
            }
            new AlertDialog.Builder(activity)
                    .setTitle(activity.say("Certificate not trusted", "Certificat non reconnu"))
                    .setMessage(activity.say("Only continue if " + host + " is your own server.",
                            "Continue seulement si " + host + " est ton propre serveur."))
                    .setPositiveButton(activity.say("Trust it", "Faire confiance"), (dialog, which) -> {
                        activity.trust(key);
                        handler.proceed();
                    })
                    .setNegativeButton(activity.say("Cancel", "Annuler"), (dialog, which) -> handler.cancel())
                    .setOnCancelListener(dialog -> handler.cancel())
                    .show();
        }

        @Override
        public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            App.log("Page process stopped, crash " + detail.didCrash());
            removeView(view);
            view.destroy();
            clearError();
            buildWeb();
            web.loadUrl(address);
            return true;
        }
    }

    private final class Chrome extends WebChromeClient {
        @Override
        public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
            return activity.pickFiles(callback, params);
        }

        @Override
        public void onPermissionRequest(PermissionRequest request) {
            boolean own = sameSite(request.getOrigin().getHost(), Uri.parse(address).getHost());
            for (String resource : request.getResources()) {
                if (own && PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)) {
                    activity.askMicrophone(request);
                    return;
                }
            }
            request.deny();
        }

        @Override
        public void onShowCustomView(View view, CustomViewCallback callback) {
            activity.showVideo(view, callback);
        }

        @Override
        public void onHideCustomView() {
            activity.hideVideo();
        }
    }

    private static String certificateKey(SslError error) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(error.getCertificate().getX509Certificate().getEncoded());
            StringBuilder text = new StringBuilder(String.valueOf(Uri.parse(error.getUrl()).getHost())).append(' ');
            for (byte b : hash) text.append(Character.forDigit(b >> 4 & 15, 16)).append(Character.forDigit(b & 15, 16));
            return text.toString();
        } catch (Exception failure) {
            return null;
        }
    }

    private static boolean sameSite(String a, String b) {
        if (a == null || b == null) return false;
        if (a.equalsIgnoreCase(b)) return true;
        if (a.matches("[0-9.]+") || b.matches("[0-9.]+")) return false;
        String tail = tail(a);
        return tail.contains(".") && tail.equals(tail(b));
    }

    private static String tail(String host) {
        String[] parts = host.toLowerCase().split("\\.");
        return parts.length < 2 ? host : parts[parts.length - 2] + "." + parts[parts.length - 1];
    }
}

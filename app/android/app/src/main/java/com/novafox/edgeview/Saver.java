package com.novafox.edgeview;

import android.app.DownloadManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.URLUtil;
import android.webkit.WebView;

import org.json.JSONObject;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

final class Saver {
    static final String HOOK = "(function(){if(window.__evBlobs)return;"
            + "var blobs=window.__evBlobs=new Map(),names=window.__evNames={};"
            + "var make=URL.createObjectURL;"
            + "URL.createObjectURL=function(o){var u=make.call(URL,o);"
            + "if(o instanceof Blob){blobs.set(u,o);setTimeout(function(){blobs.delete(u);delete names[u]},30000)}return u};"
            + "function note(a){if(a&&a.download&&a.href.indexOf('blob:')===0)names[a.href]=a.download}"
            + "var click=HTMLAnchorElement.prototype.click;"
            + "HTMLAnchorElement.prototype.click=function(){note(this);return click.call(this)};"
            + "var send=EventTarget.prototype.dispatchEvent;"
            + "EventTarget.prototype.dispatchEvent=function(e){if(this instanceof HTMLAnchorElement)note(this);return send.call(this,e)};"
            + "document.addEventListener('click',function(e){if(e.target&&e.target.closest)note(e.target.closest('a[download]'))},true);"
            + "})()";

    private final MainActivity activity;
    private final WebView web;
    private final Set<String> tokens = ConcurrentHashMap.newKeySet();

    Saver(MainActivity activity, WebView web) {
        this.activity = activity;
        this.web = web;
    }

    void start(String url, String agent, String disposition, String type) {
        try {
            if (url.startsWith("blob:")) {
                String token = UUID.randomUUID().toString();
                tokens.add(token);
                web.evaluateJavascript("(function(u,t){var b=(window.__evBlobs&&window.__evBlobs.get(u)),n=(window.__evNames||{})[u]||'';"
                        + "Promise.resolve(b||fetch(u).then(function(r){return r.blob()})).then(function(b){var r=new FileReader();"
                        + "r.onload=function(){EdgeviewFiles.save(t,n,b.type,String(r.result).split(',')[1]||'')};"
                        + "r.onerror=function(){EdgeviewFiles.fail(t)};r.readAsDataURL(b)}).catch(function(){EdgeviewFiles.fail(t)})})("
                        + JSONObject.quote(url) + "," + JSONObject.quote(token) + ")", null);
            } else if (url.startsWith("data:")) {
                int comma = url.indexOf(',');
                String head = url.substring(5, comma);
                String body = url.substring(comma + 1);
                byte[] bytes = head.contains("base64")
                        ? Base64.decode(Uri.decode(body), Base64.DEFAULT)
                        : Uri.decode(body).getBytes(StandardCharsets.UTF_8);
                String mime = head.split(";")[0];
                write(URLUtil.guessFileName("http://x/download", disposition, mime), mime, bytes);
            } else {
                String name = clean(URLUtil.guessFileName(url, disposition, type));
                DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
                String cookies = CookieManager.getInstance().getCookie(url);
                if (cookies != null) request.addRequestHeader("Cookie", cookies);
                request.addRequestHeader("User-Agent", agent);
                if (type != null && !type.isEmpty()) request.setMimeType(type);
                request.setTitle(name);
                request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
                activity.getSystemService(DownloadManager.class).enqueue(request);
                activity.toast("Downloading " + name, "Téléchargement de " + name);
            }
        } catch (Exception error) {
            failed(error);
        }
    }

    @JavascriptInterface
    public void save(String token, String name, String type, String data) {
        if (!tokens.remove(token)) return;
        try {
            String mime = type == null || type.isEmpty() ? "application/octet-stream" : type.split(";")[0];
            String file = name == null || name.isEmpty() ? URLUtil.guessFileName("http://x/download", null, mime) : name;
            write(file, mime, Base64.decode(data, Base64.DEFAULT));
        } catch (Exception error) {
            failed(error);
        }
    }

    @JavascriptInterface
    public void fail(String token) {
        if (tokens.remove(token)) failed(new Exception("blob read"));
    }

    private void write(String name, String mime, byte[] bytes) throws Exception {
        ContentResolver resolver = activity.getContentResolver();
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, clean(name));
        values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
        Uri target = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (target == null) throw new Exception("no target");
        try (OutputStream out = resolver.openOutputStream(target)) {
            out.write(bytes);
        } catch (Exception error) {
            resolver.delete(target, null, null);
            throw error;
        }
        activity.toast("Saved in Downloads", "Enregistré dans Téléchargements");
    }

    private void failed(Exception error) {
        App.log("Download failed: " + error);
        activity.toast("Couldn't save the file", "Impossible d'enregistrer le fichier");
    }

    private static String clean(String name) {
        String safe = name.replaceAll("[\\\\/:*?\"<>|\\x00-\\x1f]", "_").replaceAll("^\\.+", "");
        return safe.isEmpty() ? "download" : safe;
    }
}

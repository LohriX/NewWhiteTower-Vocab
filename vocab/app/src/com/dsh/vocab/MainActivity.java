package com.dsh.vocab;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 白塔单词 · WebView 壳
 * 页面本身（assets/index.html）与电脑网页版完全同一份。
 */
public class MainActivity extends Activity {

    private static final int REQ_SAVE = 2001;
    private static final int REQ_OPEN = 2002;

    private static final String KEY = "vocab_v1";
    private static final String SCHED_PKG = "com.dsh.schedule";
    private static final String SCHED_ACTION = "com.dsh.schedule.reward.ADD_COIN";
    private static final String SCHED_PERM = "com.dsh.schedule.permission.REWARD";
    public static final String ACTION_REMIND = "com.dsh.vocab.REMIND";
    private static final String REM_PREFS = "vocab_reminder";
    private static final int REQ_NOTIFY = 3001;

    private WebView webView;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private String pendingJson = null;
    private boolean pendingReminder = false;

    /** 同步键值存储，数据落在 SharedPreferences，避免 file:// 下 localStorage 不稳定。 */
    public static class Store {
        private final SharedPreferences sp;
        public Store(SharedPreferences sp) {
            this.sp = sp;
        }

        @JavascriptInterface
        public String get(String key) {
            return sp.getString(key, null);
        }

        @JavascriptInterface
        public void set(String key, String value) {
            sp.edit().putString(key, value).apply();
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (Build.VERSION.SDK_INT >= 21) {
            getWindow().setStatusBarColor(0xFFFDFCF9);
            getWindow().setNavigationBarColor(0xFFF7F4EE);
        }
        if (Build.VERSION.SDK_INT >= 23) {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }

        tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int status) {
                if (status == TextToSpeech.SUCCESS) {
                    try {
                        tts.setLanguage(Locale.US);
                        ttsReady = true;
                    } catch (Exception ignored) {
                    }
                }
            }
        });

        webView = new WebView(this);
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setAllowFileAccess(true);
        ws.setAllowContentAccess(true);
        webView.setWebViewClient(new WebViewClient());
        webView.addJavascriptInterface(
                new Store(getSharedPreferences("vocab_store", MODE_PRIVATE)),
                "AndroidStore");
        webView.addJavascriptInterface(this, "AndroidBackup");
        webView.addJavascriptInterface(this, "AndroidTts");
        webView.addJavascriptInterface(this, "AndroidReward");

        webView.loadUrl("file:///android_asset/index.html");
        setContentView(webView);
    }

    /* ---------------- 发音 ---------------- */

    @JavascriptInterface
    public void speak(String text, float rate) {
        if (text == null) {
            return;
        }
        final String s = text;
        final float r = Math.max(0.5f, Math.min(1.5f, rate));
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (tts == null || !ttsReady) {
                    return;
                }
                try {
                    tts.setSpeechRate(r);
                    tts.speak(s, TextToSpeech.QUEUE_FLUSH, null, "vocab");
                } catch (Exception ignored) {
                }
            }
        });
    }

    /* ---------------- 计划表联动 ---------------- */

    /**
     * 给计划表加星币。返回 ok / no_app / denied / bad_amount / error。
     */
    @JavascriptInterface
    public String sendReward(int amount) {
        if (amount < 1 || amount > 100) {
            return "bad_amount";
        }
        try {
            Intent i = new Intent(SCHED_ACTION);
            i.setPackage(SCHED_PKG);
            i.putExtra("amount", amount);

            List<?> targets = getPackageManager().queryBroadcastReceivers(i, 0);
            if (targets == null || targets.isEmpty()) {
                return "no_app";
            }
            sendBroadcast(i, SCHED_PERM);
            return "ok";
        } catch (SecurityException e) {
            return "denied";
        } catch (Exception e) {
            return "error";
        }
    }

    /* ---------------- 导入导出 ---------------- */

    /** 导出备份：弹出系统保存文件对话框。 */
    @JavascriptInterface
    public void save(final String json) {
        pendingJson = json;
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                try {
                    Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("application/json");
                    i.putExtra(Intent.EXTRA_TITLE,
                            "背单词备份-" + new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date()) + ".json");
                    startActivityForResult(i, REQ_SAVE);
                } catch (Exception e) {
                    toast("无法打开保存对话框");
                }
            }
        });
    }

    /**
     * 内置词书：整本 40~80 万字符，经 JS 桥「返回」给页面在安卓上不可靠
     * （返回值会被丢掉）。改成由 Java 主动分块 push 给页面：
     *   window.__builtinChunk(cid, s)  每块 8000 字符
     *   window.__builtinDone(cid, ok, info)
     * 页面先登记 cid，再调用 loadBuiltin，不依赖任何返回值。
     */
    @JavascriptInterface
    public void loadBuiltin(final String path, final String cid) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                InputStream is = null;
                try {
                    is = openAsset(path);
                    BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
                    char[] buf = new char[4096];
                    StringBuilder chunk = new StringBuilder();
                    int n, total = 0;
                    while ((n = br.read(buf)) > 0) {
                        chunk.append(buf, 0, n);
                        total += n;
                        if (chunk.length() >= 8000) {
                            pushChunk(cid, chunk.toString());
                            chunk.setLength(0);
                        }
                    }
                    if (chunk.length() > 0) {
                        pushChunk(cid, chunk.toString());
                    }
                    callJs("window.__builtinDone(" + JSONObject.quote(cid) + ",true,"
                            + JSONObject.quote(String.valueOf(total)) + ")");
                } catch (Exception e) {
                    callJs("window.__builtinDiag(" + JSONObject.quote(cid) + ","
                            + JSONObject.quote(assetDiag()) + ")");
                    callJs("window.__builtinDone(" + JSONObject.quote(cid) + ",false,"
                            + JSONObject.quote(e.getClass().getSimpleName() + ": " + e.getMessage()) + ")");
                } finally {
                    try { if (is != null) is.close(); } catch (Exception ignored) { }
                }
            }
        }).start();
    }

    /** 出错时给页面看的诊断信息。 */
    private String assetDiag() {
        StringBuilder sb = new StringBuilder();
        try {
            String[] root = getAssets().list("");
            sb.append("assets 根=").append(java.util.Arrays.toString(root));
        } catch (Exception e) {
            sb.append("assets 根=?:").append(e.getClass().getSimpleName());
        }
        try {
            java.util.zip.ZipFile zf = new java.util.zip.ZipFile(getApplicationInfo().sourceDir);
            java.util.Enumeration<? extends java.util.zip.ZipEntry> en = zf.entries();
            StringBuilder t = new StringBuilder();
            int n = 0;
            while (en.hasMoreElements() && n < 24) {
                String nm = en.nextElement().getName();
                if (nm.startsWith("assets/")) {
                    t.append(nm).append('\n');
                    n++;
                }
            }
            zf.close();
            sb.append(" | APK 里的 assets：").append(t.toString());
        } catch (Exception e) {
            sb.append(" | APK 读取失败：").append(e.getClass().getSimpleName());
        }
        sb.append(" | APK=").append(getApplicationInfo().sourceDir);
        return sb.toString();
    }

    /**
     * 打开内置文件。优先 AssetManager；读不到就用 ZipFile 直接读 APK。
     * 真机上踩过：aapt2 在 Windows 上会把 assets 子目录的分隔符写成反斜杠
     * （assets/wordbooks\\cet4.csv），AssetManager 因此找不到，但文件确实在包里。
     * 所以这里同时试正斜杠/反斜杠，并兼容旧的 wordbooks/ 前缀。
     */
    private InputStream openAsset(String path) throws Exception {
        String[] paths = new String[] { path, "wordbooks/" + path };
        for (String p : paths) {
            try {
                return getAssets().open(p);
            } catch (Exception ignored) {
            }
        }
        java.util.zip.ZipFile zf = new java.util.zip.ZipFile(getApplicationInfo().sourceDir);
        for (String p : paths) {
            String[] names = new String[] { "assets/" + p, "assets/" + p.replace('/', '\\') };
            for (String name : names) {
                java.util.zip.ZipEntry e = zf.getEntry(name);
                if (e != null) {
                    final java.util.zip.ZipFile f = zf;
                    InputStream inner = zf.getInputStream(e);
                    return new java.io.FilterInputStream(inner) {
                        @Override
                        public void close() throws java.io.IOException {
                            try {
                                super.close();
                            } finally {
                                f.close();
                            }
                        }
                    };
                }
            }
        }
        zf.close();
        throw new java.io.FileNotFoundException(path);
    }

    private void pushChunk(final String cid, final String s) {
        callJs("window.__builtinChunk(" + JSONObject.quote(cid) + "," + JSONObject.quote(s) + ")");
    }

    private void callJs(final String js) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (webView != null) {
                    webView.evaluateJavascript(js, null);
                }
            }
        });
    }

    /** 给页面显示用。 */
    @JavascriptInterface
    public String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    /* ---------------- 每日提醒 ---------------- */

    /** on=是否开启，hour/minute=每天几点。返回实际状态：on / off / no_perm。 */
    @JavascriptInterface
    public String setReminder(boolean on, int hour, int minute) {
        SharedPreferences sp = getSharedPreferences(REM_PREFS, MODE_PRIVATE);
        sp.edit().putBoolean("on", on).putInt("hour", hour).putInt("minute", minute).apply();
        if (!on) {
            cancelReminder();
            return "off";
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            pendingReminder = true;
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIFY);
                }
            });
            scheduleReminder(hour, minute);
            return "no_perm";
        }
        scheduleReminder(hour, minute);
        return "on";
    }

    private void scheduleReminder(int hour, int minute) {
        android.app.AlarmManager am = (android.app.AlarmManager) getSystemService(ALARM_SERVICE);
        if (am == null) {
            return;
        }
        Intent i = new Intent(ACTION_REMIND).setClass(this, ReminderReceiver.class);
        android.app.PendingIntent pi = android.app.PendingIntent.getBroadcast(
                this, 0, i,
                Build.VERSION.SDK_INT >= 23 ? android.app.PendingIntent.FLAG_IMMUTABLE : 0);
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.set(java.util.Calendar.HOUR_OF_DAY, hour);
        c.set(java.util.Calendar.MINUTE, minute);
        c.set(java.util.Calendar.SECOND, 0);
        if (c.getTimeInMillis() <= System.currentTimeMillis()) {
            c.add(java.util.Calendar.DAY_OF_YEAR, 1);
        }
        am.setInexactRepeating(android.app.AlarmManager.RTC_WAKEUP, c.getTimeInMillis(),
                android.app.AlarmManager.INTERVAL_DAY, pi);
    }

    private void cancelReminder() {
        android.app.AlarmManager am = (android.app.AlarmManager) getSystemService(ALARM_SERVICE);
        if (am == null) {
            return;
        }
        Intent i = new Intent(ACTION_REMIND).setClass(this, ReminderReceiver.class);
        android.app.PendingIntent pi = android.app.PendingIntent.getBroadcast(
                this, 0, i,
                Build.VERSION.SDK_INT >= 23 ? android.app.PendingIntent.FLAG_IMMUTABLE : 0);
        am.cancel(pi);
    }

    /** 页面读取当前提醒设置，格式 on,hour,minute。 */
    @JavascriptInterface
    public String reminderState() {
        SharedPreferences sp = getSharedPreferences(REM_PREFS, MODE_PRIVATE);
        return (sp.getBoolean("on", false) ? "1" : "0") + "," + sp.getInt("hour", 20) + "," + sp.getInt("minute", 0);
    }

    /** 在线查词：有道 suggest（无 key），返回原始 JSON，页面自己解析。 */
    @JavascriptInterface
    public String lookup(String q) {
        String word = q == null ? "" : q.trim();
        if (word.length() == 0 || word.length() > 40) {
            return "";
        }
        java.net.HttpURLConnection c = null;
        try {
            String url = "https://dict.youdao.com/suggest?num=4&ver=3.0&doctype=json&cache=false&le=en&q="
                    + java.net.URLEncoder.encode(word, "UTF-8");
            c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android)");
            BufferedReader br = new BufferedReader(
                    new InputStreamReader(c.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
            br.close();
            return sb.toString();
        } catch (Exception e) {
            return "";
        } finally {
            try {
                if (c != null) {
                    c.disconnect();
                }
            } catch (Exception ignored) {
            }
        }
    }

    /** 保存分享图（dataURL）到相册。 */
    @JavascriptInterface
    public void saveImage(final String dataUrl) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                try {
                    String b64 = dataUrl.substring(dataUrl.indexOf(',') + 1);
                    byte[] bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT);
                    String name = "白塔单词-" + new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date()) + ".png";
                    if (Build.VERSION.SDK_INT >= 29) {
                        android.content.ContentValues v = new android.content.ContentValues();
                        v.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name);
                        v.put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png");
                        v.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/白塔单词");
                        android.net.Uri uri = getContentResolver().insert(
                                android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                        OutputStream os = getContentResolver().openOutputStream(uri);
                        os.write(bytes);
                        os.close();
                        toast("已保存到相册 Pictures/白塔单词");
                    } else {
                        java.io.File dir = new java.io.File(
                                android.os.Environment.getExternalStoragePublicDirectory(
                                        android.os.Environment.DIRECTORY_PICTURES), "白塔单词");
                        dir.mkdirs();
                        java.io.File f = new java.io.File(dir, name);
                        java.io.FileOutputStream fo = new java.io.FileOutputStream(f);
                        fo.write(bytes);
                        fo.close();
                        android.media.MediaScannerConnection.scanFile(MainActivity.this,
                                new String[]{f.getAbsolutePath()}, null, null);
                        toast("已保存到相册：" + name);
                    }
                } catch (Exception e) {
                    toast("保存失败：" + e.getClass().getSimpleName());
                }
            }
        });
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            try {
                tts.stop();
                tts.shutdown();
            } catch (Exception ignored) {
            }
            tts = null;
        }
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}

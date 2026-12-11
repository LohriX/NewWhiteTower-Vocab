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

    private WebView webView;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private String pendingJson = null;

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

    private String assetPath = null;
    private String assetText = null;

    /** 把 assets 里的文件整个读进内存（同一路径只读一次）。 */
    private synchronized String loadAsset(String path) {
        if (assetText != null && path.equals(assetPath)) {
            return assetText;
        }
        try {
            InputStream is = getAssets().open(path);
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = is.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            is.close();
            String s = new String(bos.toByteArray(), "UTF-8");
            assetPath = path;
            assetText = s;
            return s;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 读 assets 里的内置词书。
     * 词书有 50 万字节上下，整串经 JS 桥一次传回去不可靠，所以页面走
     * assetLength + assetPart 分段取；这个方法留给小文件/兼容用。
     */
    @JavascriptInterface
    public String readAsset(String path) {
        return loadAsset(path);
    }

    /** 内置文件的字符数；-1 表示读不到。 */
    @JavascriptInterface
    public int assetLength(String path) {
        String s = loadAsset(path);
        return s == null ? -1 : s.length();
    }

    /** 分段取：从 start 起取 count 个字符。 */
    @JavascriptInterface
    public String assetPart(String path, int start, int count) {
        String s = loadAsset(path);
        if (s == null || count <= 0 || start < 0 || start >= s.length()) {
            return "";
        }
        int end = Math.min(s.length(), start + count);
        return s.substring(start, end);
    }

    /** 选文件：CSV 词书或 JSON 备份，交给页面自己判断。 */
    @JavascriptInterface
    public void openFile() {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                try {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("*/*");
                    startActivityForResult(i, REQ_OPEN);
                } catch (Exception e) {
                    toast("无法打开文件选择器");
                }
            }
        });
    }

    private String displayName(Uri uri) {
        String name = null;
        try {
            ContentResolver cr = getContentResolver();
            Cursor c = cr.query(uri, null, null, null, null);
            if (c != null) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0 && c.moveToFirst()) {
                    name = c.getString(idx);
                }
                c.close();
            }
        } catch (Exception ignored) {
        }
        if (name == null) {
            name = uri.getLastPathSegment();
        }
        return name == null ? "未命名" : name;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        if (requestCode == REQ_SAVE) {
            try {
                OutputStream os = getContentResolver().openOutputStream(uri);
                os.write((pendingJson == null ? "" : pendingJson).getBytes("UTF-8"));
                os.close();
                toast("备份已保存");
            } catch (Exception e) {
                toast("保存失败");
            }
        } else if (requestCode == REQ_OPEN) {
            try {
                String name = displayName(uri);
                InputStream is = getContentResolver().openInputStream(uri);
                BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line).append('\n');
                }
                br.close();
                final String content = sb.toString();
                final String fname = name;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        webView.evaluateJavascript(
                                "window.__onFileText&&window.__onFileText("
                                        + JSONObject.quote(fname) + "," + JSONObject.quote(content) + ")",
                                null);
                    }
                });
            } catch (Exception e) {
                toast("读取失败");
            }
        }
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

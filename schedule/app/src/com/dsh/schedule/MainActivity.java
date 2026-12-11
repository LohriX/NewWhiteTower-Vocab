package com.dsh.schedule;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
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
import java.util.Locale;

public class MainActivity extends Activity {

    private static final int REQ_SAVE = 1001;
    private static final int REQ_OPEN = 1002;

    private WebView webView;
    private String pendingJson = null;
    private String pendingTab = null;

    /** 同步键值存储，数据落在 SharedPreferences，避免 file:// 下 localStorage 不稳定。 */
    public static class Store {
        private final SharedPreferences sp;
        private final Context ctx;
        public Store(SharedPreferences sp, Context ctx) {
            this.sp = sp;
            this.ctx = ctx;
        }

        @JavascriptInterface
        public String get(String key) {
            return sp.getString(key, null);
        }

        @JavascriptInterface
        public void set(String key, String value) {
            sp.edit().putString(key, value).apply();
            ScheduleMemoWidget.refresh(ctx);
            ScheduleDailyWidget.refresh(ctx);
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

        webView = new WebView(this);
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setAllowFileAccess(true);
        ws.setAllowContentAccess(true);
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                if (pendingTab != null) {
                    view.evaluateJavascript("window.__setTab&&window.__setTab('" + pendingTab + "')", null);
                    pendingTab = null;
                }
            }
        });
        webView.addJavascriptInterface(
                new Store(getSharedPreferences("schedule_store", MODE_PRIVATE), getApplicationContext()),
                "AndroidStore");
        webView.addJavascriptInterface(this, "AndroidBackup");

        String tab = getIntent() == null ? null : getIntent().getStringExtra("tab");
        if ("reward".equals(tab) || "memo".equals(tab) || "daily".equals(tab)) {
            pendingTab = tab;
        }
        String url = "file:///android_asset/index.html";
        if (pendingTab != null) {
            url += "#tab=" + pendingTab;
        }
        webView.loadUrl(url);
        setContentView(webView);
        ScheduleMemoWidget.refresh(this);
        ScheduleDailyWidget.refresh(this);
    }

    private boolean resumeOnce = false;

    /** 回到前台时重读存储：白塔单词可能刚通过广播加过星币。 */
    @Override
    protected void onResume() {
        super.onResume();
        if (!resumeOnce) {
            resumeOnce = true;
            return;
        }
        if (webView != null) {
            webView.evaluateJavascript("window.__reloadStore&&window.__reloadStore()", null);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String tab = intent == null ? null : intent.getStringExtra("tab");
        if ("reward".equals(tab) || "memo".equals(tab) || "daily".equals(tab)) {
            final String t = tab;
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    webView.evaluateJavascript("window.__setTab&&window.__setTab('" + t + "')", null);
                }
            });
        }
    }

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
                            "计划表备份-" + new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date()) + ".json");
                    startActivityForResult(i, REQ_SAVE);
                } catch (Exception e) {
                    toast("无法打开保存对话框");
                }
            }
        });
    }

    /** 导入备份：弹出系统打开文件对话框。 */
    @JavascriptInterface
    public void openBackup() {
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
                InputStream is = getContentResolver().openInputStream(uri);
                BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line);
                }
                br.close();
                final String content = sb.toString();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        webView.evaluateJavascript(
                                "window.__importBackup&&window.__importBackup(" + JSONObject.quote(content) + ")", null);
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
    public void onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}

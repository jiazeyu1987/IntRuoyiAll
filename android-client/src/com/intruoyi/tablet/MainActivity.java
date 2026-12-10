package com.intruoyi.tablet;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

public final class MainActivity extends Activity {
    private static final String SERVER_HOME = "http://172.30.30.57:8081/";
    private static final String LOCAL_HOME = "http://192.168.137.1:8081/";
    private static final int PICK_FILE = 1;
    private WebView webView;
    private FrameLayout root;
    private View fullscreenView;
    private WebChromeClient.CustomViewCallback fullscreenCallback;
    private LinearLayout errorPanel;
    private TextView errorText;
    private ValueCallback<Uri[]> fileCallback;
    private String homeUrl;
    private String failedUrl;
    private String apkVersionScript;

    @SuppressLint("SetJavaScriptEnabled")
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        homeUrl = getPreferences(MODE_PRIVATE).getString("home_url", SERVER_HOME);
        failedUrl = homeUrl;
        apkVersionScript = readApkVersionScript();
        root = new FrameLayout(this);
        webView = new WebView(this);
        root.addView(webView, new FrameLayout.LayoutParams(-1, -1));
        errorPanel = new LinearLayout(this);
        errorPanel.setOrientation(LinearLayout.VERTICAL);
        errorPanel.setGravity(Gravity.CENTER);
        errorPanel.setPadding(32, 32, 32, 32);
        errorPanel.setBackgroundColor(0xFFFFFFFF);
        errorText = new TextView(this);
        errorText.setGravity(Gravity.CENTER);
        errorText.setTextSize(18);
        errorPanel.addView(errorText);
        Button retry = new Button(this);
        retry.setText("重新加载");
        retry.setOnClickListener(view -> webView.loadUrl(failedUrl));
        errorPanel.addView(retry);
        Button settingsButton = new Button(this);
        settingsButton.setText("服务器设置");
        settingsButton.setOnClickListener(view -> showServerSettings());
        errorPanel.addView(settingsButton);
        root.addView(errorPanel, new FrameLayout.LayoutParams(-1, -1));
        errorPanel.setVisibility(View.GONE);
        setContentView(root);
        enterFullscreen();

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        webView.setDownloadListener((url, userAgent, disposition, mimeType, contentLength) -> {
            try {
                Uri uri = Uri.parse(url);
                if (!"http".equals(uri.getScheme()) && !"https".equals(uri.getScheme())) {
                    throw new IllegalArgumentException("下载地址必须使用 HTTP 或 HTTPS");
                }
                Intent download = new Intent(Intent.ACTION_VIEW, uri);
                download.addCategory(Intent.CATEGORY_BROWSABLE);
                startActivity(download);
                Toast.makeText(this, "已打开系统浏览器，请在浏览器中下载并安装", Toast.LENGTH_LONG).show();
            } catch (ActivityNotFoundException error) {
                Log.e("IntRuoyiDownload", "No browser can open the download URL", error);
                Toast.makeText(this, "下载失败：设备未安装可打开下载链接的浏览器", Toast.LENGTH_LONG).show();
            } catch (IllegalArgumentException | SecurityException error) {
                Log.e("IntRuoyiDownload", "Cannot open download URL", error);
                Toast.makeText(this, "无法打开下载链接：" + error.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
        webView.setWebViewClient(new WebViewClient() {
            @Override public void onPageStarted(WebView view, String url, android.graphics.Bitmap icon) {
                errorPanel.setVisibility(View.GONE);
            }

            @Override public void onPageFinished(WebView view, String url) {
                Uri expected = Uri.parse(homeUrl);
                Uri actual = Uri.parse(url);
                if (expected.getScheme().equals(actual.getScheme())
                        && expected.getHost().equals(actual.getHost())
                        && expected.getPort() == actual.getPort()) {
                    view.evaluateJavascript(apkVersionScript, null);
                }
            }

            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String scheme = request.getUrl().getScheme();
                if ("http".equals(scheme) || "https".equals(scheme)) return false;
                Toast.makeText(MainActivity.this, "不支持打开此链接：" + scheme, Toast.LENGTH_LONG).show();
                return true;
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) showError(request.getUrl().toString(), error.getDescription().toString());
            }

            @Override public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse response) {
                if (request.isForMainFrame()) showError(request.getUrl().toString(), "HTTP " + response.getStatusCode());
            }
        });
        webView.setWebChromeClient(new WebChromeClient() {
            @Override public void onShowCustomView(View view, CustomViewCallback callback) {
                if (fullscreenView != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                fullscreenView = view;
                fullscreenCallback = callback;
                root.addView(view, new FrameLayout.LayoutParams(-1, -1));
                webView.setVisibility(View.GONE);
                enterFullscreen();
            }

            @Override public void onHideCustomView() {
                exitWebFullscreen();
            }

            @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                try {
                    startActivityForResult(params.createIntent(), PICK_FILE);
                } catch (ActivityNotFoundException error) {
                    fileCallback.onReceiveValue(null);
                    fileCallback = null;
                    Toast.makeText(MainActivity.this, "设备没有可用的文件选择器", Toast.LENGTH_LONG).show();
                }
                return true;
            }
        });
        if (state == null || webView.restoreState(state) == null) webView.loadUrl(homeUrl);
    }

    private void showServerSettings() {
        EditText address = new EditText(this);
        address.setSingleLine(true);
        address.setText(homeUrl);
        address.setHint("http://192.168.137.1:8081/");
        new AlertDialog.Builder(this)
                .setTitle("服务器地址")
                .setView(address)
                .setPositiveButton("保存并连接", (dialog, which) -> {
                    String value = address.getText().toString().trim();
                    Uri uri = Uri.parse(value);
                    if (!("http".equals(uri.getScheme()) || "https".equals(uri.getScheme())) || uri.getHost() == null) {
                        Toast.makeText(this, "请输入有效的 HTTP 或 HTTPS 地址", Toast.LENGTH_LONG).show();
                        showServerSettings();
                        return;
                    }
                    homeUrl = value.endsWith("/") ? value : value + "/";
                    saveAndConnectHome();
                })
                .setNeutralButton("本地热点", (dialog, which) -> {
                    homeUrl = LOCAL_HOME;
                    saveAndConnectHome();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void saveAndConnectHome() {
        failedUrl = homeUrl;
        getPreferences(MODE_PRIVATE).edit().putString("home_url", homeUrl).apply();
        webView.loadUrl(homeUrl);
    }

    private String readApkVersionScript() {
        final String version;
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException error) {
            throw new IllegalStateException("Installed APK package metadata is missing", error);
        }
        if (version == null || version.trim().isEmpty()) {
            throw new IllegalStateException("Installed APK versionName is missing");
        }
        int resource = getResources().getIdentifier("apk_version_badge", "raw", getPackageName());
        try (InputStream input = getResources().openRawResource(resource);
                ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int length;
            while ((length = input.read(buffer)) != -1) output.write(buffer, 0, length);
            return new String(output.toByteArray(), StandardCharsets.UTF_8)
                    .replace("__APK_VERSION__", JSONObject.quote(version));
        } catch (IOException error) {
            throw new IllegalStateException("Cannot read APK version badge script", error);
        }
    }

    private void exitWebFullscreen() {
        if (fullscreenView == null) return;
        root.removeView(fullscreenView);
        fullscreenView = null;
        WebChromeClient.CustomViewCallback callback = fullscreenCallback;
        fullscreenCallback = null;
        webView.setVisibility(View.VISIBLE);
        callback.onCustomViewHidden();
        enterFullscreen();
    }

    private void showError(String url, String detail) {
        failedUrl = url;
        errorText.setText("网页加载失败\n请确认设备已连接可访问服务器的内网。\n" + url + "\n" + detail);
        errorPanel.setVisibility(View.VISIBLE);
    }

    private void enterFullscreen() {
        WindowInsetsController controller = getWindow().getInsetsController();
        controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        controller.hide(WindowInsets.Type.systemBars());
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) enterFullscreen();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == PICK_FILE && fileCallback != null) {
            fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data));
            fileCallback = null;
        }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        webView.saveState(state);
    }

    @Override public void onBackPressed() {
        if (fullscreenView != null) exitWebFullscreen();
        else if (webView.canGoBack()) webView.goBack();
        else showServerSettings();
    }

    @Override protected void onPause() {
        webView.onPause();
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        webView.onResume();
    }

    @Override protected void onDestroy() {
        exitWebFullscreen();
        if (fileCallback != null) fileCallback.onReceiveValue(null);
        ((FrameLayout) webView.getParent()).removeView(webView);
        webView.destroy();
        super.onDestroy();
    }
}

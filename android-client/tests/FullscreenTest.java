package com.intruoyi.tablet.tests;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.webkit.WebView;
import android.widget.FrameLayout;
import org.json.JSONObject;
import java.lang.reflect.Field;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Native WebView integration test, isolated from production accounts and business data. */
public final class FullscreenTest extends Instrumentation {
    private Activity activity;
    private WebView web;

    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        start();
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            Intent intent = new Intent().setClassName("com.intruoyi.tablet", "com.intruoyi.tablet.MainActivity");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            activity = startActivitySync(intent);
            Field field = activity.getClass().getDeclaredField("webView");
            field.setAccessible(true);
            web = (WebView) field.get(activity);
            runOnMainSync(() -> web.loadDataWithBaseURL("http://172.30.30.57:8081/",
                "<html><head><meta name='viewport' content='width=device-width,initial-scale=1'></head>"
                + "<body><section id='panel' style='background:white'>"
                + "<button style='position:fixed;left:0;top:0;width:200px;height:120px' "
                + "onclick=\"document.getElementById('panel').requestFullscreen().catch(e=>document.title=e.message)\">Maximize</button>"
                + "</section></body></html>", "text/html", "UTF-8", null));
            await("document.readyState === 'complete'");
            check("true".equals(js("document.fullscreenEnabled")),
                "WebView fullscreenEnabled is false: native fullscreen callbacks missing");
            for (int round = 0; round < 3; round++) {
                tap(160, 100);
                await("document.fullscreenElement === document.getElementById('panel')");
                runOnMainSync(() -> {
                    check(web.getVisibility() == View.GONE, "Normal WebView should be hidden during fullscreen");
                    FrameLayout root = (FrameLayout) web.getParent();
                    check(root.getChildCount() == 3, "Native fullscreen view missing");
                });
                if (round == 1) runOnMainSync(() -> activity.onBackPressed());
                else js("document.exitFullscreen(); true");
                await("document.fullscreenElement === null");
                runOnMainSync(() -> {
                    check(web.getVisibility() == View.VISIBLE, "WebView did not restore on exit");
                    check(((FrameLayout) web.getParent()).getChildCount() == 2, "Native fullscreen view leaked");
                });
            }
            String version = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0).versionName;
            String expected = JSONObject.quote("APK " + version);
            js("const dock = document.createElement('div'); dock.setAttribute('data-testid', 'release-info-dock');"
                + "dock.innerHTML = '<button>WEB BUILD</button>'; document.body.appendChild(dock); true");
            await("document.querySelector('[data-intruoyi-apk-version]')?.textContent === " + expected);
            check("\"WEB BUILD\"".equals(js("document.querySelector('[data-testid=release-info-dock] button').textContent")),
                "Existing website version was modified");
            js("document.querySelector('[data-testid=release-info-dock]').innerHTML = '<button>WEB BUILD UPDATED</button>'; true");
            await("document.querySelector('[data-intruoyi-apk-version]')?.textContent === " + expected);
            runOnMainSync(() -> web.getWebViewClient().onPageFinished(web, "http://172.30.30.57:8081/"));
            check("1".equals(js("document.querySelectorAll('[data-intruoyi-apk-version]').length")), "Duplicate APK badges");

            // A browser WebView without the APK's WebViewClient must show only the website version.
            WebView appWeb = web;
            runOnMainSync(() -> {
                web = new WebView(activity);
                web.getSettings().setJavaScriptEnabled(true);
                web.loadDataWithBaseURL("http://172.30.30.57:8081/", "<html><body><div data-testid='release-info-dock'>WEB BUILD</div></body></html>", "text/html", "UTF-8", null);
            });
            await("document.readyState === 'complete' && document.querySelector('[data-testid=release-info-dock]') !== null");
            check("0".equals(js("document.querySelectorAll('[data-intruoyi-apk-version]').length")), "Browser received APK badge");
            runOnMainSync(() -> { web.destroy(); web = appWeb; });
            verifyDownload();
            result.putString("result", "PASS: native fullscreen enter/exit/back; APK badge matches installed version; late menu mount/remount; no duplicate; website version preserved; browser has no APK badge; real APK link opens external browser with exact HTTP URL");
            runOnMainSync(() -> activity.finish());
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("result", "FAIL: " + android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private void verifyDownload() throws Exception {
        String url = "http://172.30.30.57:9000/yudao/downloads/android/IntRuoyi-2026-12-07-12-53-48-debug.apk";
        AtomicReference<Intent> opened = new AtomicReference<>();
        CountDownLatch dispatched = new CountDownLatch(1);
        ActivityMonitor monitor = new ActivityMonitor() {
            @Override public ActivityResult onStartActivity(Intent intent) {
                if (Intent.ACTION_VIEW.equals(intent.getAction())) {
                    opened.set(new Intent(intent));
                    dispatched.countDown();
                }
                return null; // Observe the real browser launch without blocking or replacing it.
            }
        };
        addMonitor(monitor);
        try {
            runOnMainSync(() -> web.loadDataWithBaseURL("http://172.30.30.57:8081/",
                "<html><head><meta name='viewport' content='width=device-width,initial-scale=1'></head><body>"
                + "<a download href='" + url + "' style='position:fixed;left:0;top:0;width:200px;height:120px'>Download APK</a>"
                + "</body></html>", "text/html", "UTF-8", null));
            await("document.readyState === 'complete' && document.querySelector('a[download]') !== null");
            tap(160, 100);
            check(dispatched.await(10, TimeUnit.SECONDS), "Download tap did not launch a browser intent");
            check(url.equals(opened.get().getDataString()), "Browser received the wrong download URL");
            check(opened.get().hasCategory(Intent.CATEGORY_BROWSABLE), "Browser intent missing browsable category");
            long deadline = SystemClock.uptimeMillis() + 10000;
            while (activity.hasWindowFocus() && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(100);
            check(!activity.hasWindowFocus(), "External browser did not come to the foreground");
        } finally {
            removeMonitor(monitor);
        }
    }

    private String js(String code) throws Exception {
        AtomicReference<String> value = new AtomicReference<>();
        CountDownLatch ready = new CountDownLatch(1);
        runOnMainSync(() -> web.evaluateJavascript(code, response -> { value.set(response); ready.countDown(); }));
        check(ready.await(10, TimeUnit.SECONDS), "JavaScript response timed out");
        return value.get();
    }

    private void await(String condition) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10000;
        do {
            if ("true".equals(js(condition))) return;
            SystemClock.sleep(100);
        } while (SystemClock.uptimeMillis() < deadline);
        throw new AssertionError("Timed out: " + condition + "; document.title=" + js("document.title"));
    }

    private void tap(float x, float y) {
        long time = SystemClock.uptimeMillis();
        MotionEvent down = MotionEvent.obtain(time, time, MotionEvent.ACTION_DOWN, x, y, 0);
        MotionEvent up = MotionEvent.obtain(time, time + 80, MotionEvent.ACTION_UP, x, y, 0);
        sendPointerSync(down);
        sendPointerSync(up);
        down.recycle();
        up.recycle();
    }

    private static void check(boolean passed, String message) {
        if (!passed) throw new AssertionError(message);
    }
}

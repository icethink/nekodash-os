package jp.dashboard.kiosk;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/**
 * 全画面でダッシュボード(HTML)だけを表示するホームアプリ。
 * 画面の左上すみを 2 秒以内に 5 回タップすると Android の設定画面を開ける（脱出口）。
 *
 * 天気は WebView から直接 HTTPS を叩くと Android 4.1 の古い WebView/TLS では失敗するため、
 * ここ(Java)が平文 HTTP(wttr.in) で取得して WebView の window.__onWeather(...) に渡す。
 */
public class MainActivity extends Activity {
    private static final String URL_PAGE = "file:///android_asset/index.html";
    private WebView web;
    private final long[] taps = new long[5];
    private int tapIndex = 0;
    private final Runnable hideRunnable = new Runnable() {
        public void run() { hideSystemUi(); }
    };

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_FULLSCREEN);

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowUniversalAccessFromFileURLs(true);
        // setMixedContentMode は API 21 以降のみ。4.1(API 16) で呼ぶとクラッシュするので新端末だけ。
        if (Build.VERSION.SDK_INT >= 21) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        }
        // JS から天気取得を頼むための橋渡し。
        web.addJavascriptInterface(new WeatherBridge(), "AndroidNative");
        web.setWebViewClient(new WebViewClient());
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        setContentView(web);
        web.loadUrl(URL_PAGE);
    }

    // ---- JS <-> Java 橋渡し ----
    private class WeatherBridge {
        @JavascriptInterface
        public void loadWeather(String lat, String lon) {
            fetchWeather(lat, lon);
        }
    }

    private void fetchWeather(final String lat, final String lon) {
        new Thread(new Runnable() {
            public void run() {
                int code = -1;
                String body = null, err = null;
                HttpURLConnection c = null;
                try {
                    // 平文 HTTP。wttr.in は lat,lon 指定可。?format=j1 で JSON を返す。
                    String u = "http://wttr.in/" + lat + "," + lon + "?format=j1";
                    c = (HttpURLConnection) new URL(u).openConnection();
                    c.setInstanceFollowRedirects(true);
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(20000);
                    c.setRequestProperty("User-Agent", "curl/7.64.0");
                    c.setRequestProperty("Accept", "application/json");
                    code = c.getResponseCode();
                    InputStream in = (code >= 200 && code < 300) ? c.getInputStream() : c.getErrorStream();
                    if (in != null) {
                        BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
                        StringBuilder sb = new StringBuilder();
                        String line;
                        while ((line = br.readLine()) != null) sb.append(line);
                        br.close();
                        body = sb.toString();
                    }
                } catch (Throwable t) {
                    code = -1;
                    err = t.getClass().getSimpleName();
                } finally {
                    if (c != null) c.disconnect();
                }
                deliver(code, body, err);
            }
        }).start();
    }

    private void deliver(final int code, final String body, final String err) {
        runOnUiThread(new Runnable() {
            public void run() {
                if (web == null) return;
                if (code >= 200 && code < 300 && body != null && body.length() > 0) {
                    String enc;
                    try { enc = URLEncoder.encode(body, "UTF-8").replace("+", "%20"); }
                    catch (Exception e) { enc = ""; }
                    web.loadUrl("javascript:window.__onWeather&&window.__onWeather('" + enc + "')");
                } else {
                    String reason = (err != null) ? err : ("HTTP " + code);
                    web.loadUrl("javascript:window.__onWeatherError&&window.__onWeatherError(" + code + ",'" + reason + "')");
                }
            }
        });
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (ev.getAction() == MotionEvent.ACTION_DOWN && ev.getX() < 120 && ev.getY() < 120) {
            long now = SystemClock.uptimeMillis();
            taps[tapIndex % 5] = now;
            tapIndex++;
            if (tapIndex >= 5 && now - taps[tapIndex % 5] < 2000) {
                tapIndex = 0;
                startActivity(new Intent(Settings.ACTION_SETTINGS));
                return true;
            }
        }
        // タッチでシステムバーが出たら、少し後にまた隠す
        if (ev.getAction() == MotionEvent.ACTION_DOWN) {
            web.removeCallbacks(hideRunnable);
            web.postDelayed(hideRunnable, 3000);
        }
        return super.dispatchTouchEvent(ev);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    private void hideSystemUi() {
        // 4.1(API16) では完全常時非表示(immersive sticky)は無いが、
        // HIDE_NAVIGATION + FULLSCREEN + LOW_PROFILE で可能な限り画面を広げる。
        int flags = View.SYSTEM_UI_FLAG_LOW_PROFILE
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
        if (Build.VERSION.SDK_INT >= 19) {
            flags |= View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY; // 新端末だけ常時非表示
        }
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    @Override
    public void onBackPressed() {
        // 戻るボタンでは閉じない（専用機なので）
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        hideSystemUi();
    }

    @Override
    protected void onPause() {
        web.onPause();
        super.onPause();
    }
}

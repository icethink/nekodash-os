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
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.Socket;
import java.net.URL;
import java.net.URLEncoder;
import java.security.cert.X509Certificate;

import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * 全画面でダッシュボード(HTML)だけを表示するホームアプリ。
 * 画面の左上すみを 2 秒以内に 5 回タップすると Android の設定画面を開ける（脱出口）。
 *
 * 天気は WebView から直接 HTTPS を叩くと Android 4.1 の古い WebView では失敗する
 * （既定が TLS1.0 / 新しい認証局が無い / SNI 未送信）ため、ここ(Java)で取得して
 * WebView の window.__onWeather(...) に渡す。
 */
public class MainActivity extends Activity {
    private static final String URL = "file:///android_asset/index.html";
    private WebView web;
    private final long[] taps = new long[5];
    private int tapIndex = 0;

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
        web.loadUrl(URL);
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
                String body = null;
                HttpURLConnection c = null;
                try {
                    String u = "https://api.open-meteo.com/v1/forecast?latitude=" + lat +
                            "&longitude=" + lon +
                            "&current_weather=true&daily=weathercode,temperature_2m_max,temperature_2m_min" +
                            "&timezone=auto&forecast_days=5";
                    c = (HttpURLConnection) new URL(u).openConnection();
                    if (c instanceof HttpsURLConnection) {
                        // 古い端末向け: TLS1.2 を有効化 + SNI を送る。
                        // 認証局の検証は端末のルート証明書が古く失敗するため、天気(非機密)のみ緩める。
                        SSLContext ctx = SSLContext.getInstance("TLS");
                        ctx.init(null, new TrustManager[]{TRUST_ALL}, new java.security.SecureRandom());
                        HttpsURLConnection h = (HttpsURLConnection) c;
                        h.setSSLSocketFactory(new Tls12SocketFactory(ctx.getSocketFactory()));
                        h.setHostnameVerifier(ALLOW_ALL_HOSTS);
                    }
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(15000);
                    c.setRequestProperty("User-Agent", "nekodash-dashboard");
                    code = c.getResponseCode();
                    InputStream in = (code == 200) ? c.getInputStream() : c.getErrorStream();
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
                } finally {
                    if (c != null) c.disconnect();
                }
                deliver(code, body);
            }
        }).start();
    }

    private void deliver(final int code, final String body) {
        runOnUiThread(new Runnable() {
            public void run() {
                if (web == null) return;
                if (code == 200 && body != null) {
                    String enc;
                    try { enc = URLEncoder.encode(body, "UTF-8").replace("+", "%20"); }
                    catch (Exception e) { enc = ""; }
                    web.loadUrl("javascript:window.__onWeather&&window.__onWeather('" + enc + "')");
                } else {
                    web.loadUrl("javascript:window.__onWeatherError&&window.__onWeatherError(" + code + ")");
                }
            }
        });
    }

    // 天気(非機密)取得のみに使う緩い TrustManager / HostnameVerifier。
    private static final X509TrustManager TRUST_ALL = new X509TrustManager() {
        public void checkClientTrusted(X509Certificate[] chain, String authType) {}
        public void checkServerTrusted(X509Certificate[] chain, String authType) {}
        public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
    };
    private static final HostnameVerifier ALLOW_ALL_HOSTS = new HostnameVerifier() {
        public boolean verify(String hostname, SSLSession session) { return true; }
    };

    /** 古い Android では SSLSocket の TLS1.1/1.2 が既定で無効なので有効化し、SNI も送る。 */
    private static class Tls12SocketFactory extends SSLSocketFactory {
        private final SSLSocketFactory inner;
        Tls12SocketFactory(SSLSocketFactory inner) { this.inner = inner; }

        private Socket patch(Socket sock, String host) {
            if (sock instanceof SSLSocket) {
                SSLSocket ss = (SSLSocket) sock;
                try { ss.setEnabledProtocols(new String[]{"TLSv1", "TLSv1.1", "TLSv1.2"}); } catch (Exception e) {}
                if (host != null) {
                    try { // SNI（Cloudflare 等では必須）
                        Method m = ss.getClass().getMethod("setHostname", String.class);
                        m.invoke(ss, host);
                    } catch (Exception e) {}
                }
            }
            return sock;
        }

        public String[] getDefaultCipherSuites() { return inner.getDefaultCipherSuites(); }
        public String[] getSupportedCipherSuites() { return inner.getSupportedCipherSuites(); }
        public Socket createSocket(Socket s, String host, int port, boolean autoClose) throws java.io.IOException {
            return patch(inner.createSocket(s, host, port, autoClose), host);
        }
        public Socket createSocket(String host, int port) throws java.io.IOException {
            return patch(inner.createSocket(host, port), host);
        }
        public Socket createSocket(String host, int port, InetAddress lh, int lp) throws java.io.IOException {
            return patch(inner.createSocket(host, port, lh, lp), host);
        }
        public Socket createSocket(InetAddress host, int port) throws java.io.IOException {
            return patch(inner.createSocket(host, port), null);
        }
        public Socket createSocket(InetAddress a, int port, InetAddress lh, int lp) throws java.io.IOException {
            return patch(inner.createSocket(a, port, lh, lp), null);
        }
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
        return super.dispatchTouchEvent(ev);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }

    @Override
    public void onBackPressed() {
        // 戻るボタンでは閉じない（専用機なので）
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
    }

    @Override
    protected void onPause() {
        web.onPause();
        super.onPause();
    }
}

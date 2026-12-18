package jp.dashboard.kiosk;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.InputType;
import android.util.Base64;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.LinearLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.Socket;
import java.net.URL;
import java.net.URLEncoder;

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
 * Now Playing: Last.fm の user.getRecentTracks を取得し、別端末で再生中の曲を表示する。
 *   曲情報は平文 HTTP(ws.audioscrobbler.com)で取得（4.1 の古い TLS を回避）。
 *   アルバムアートは https なので、ここで TLS1.2+SNI を使って取得し base64 で WebView に渡す。
 */
public class MainActivity extends Activity {
    private static final String URL_PAGE = "file:///android_asset/index.html";
    private static final String PREFS = "nekodash";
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
        if (Build.VERSION.SDK_INT >= 21) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        }
        web.addJavascriptInterface(new Bridge(), "AndroidNative");
        web.setWebViewClient(new WebViewClient());
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        setContentView(web);
        web.loadUrl(URL_PAGE);
    }

    // ---- JS <-> Java 橋渡し ----
    private class Bridge {
        @JavascriptInterface
        public void loadNowPlaying(String user, String apiKey) {
            fetchNowPlaying(user, apiKey);
        }
        // 端末に保存した Last.fm 設定を JS に渡す（リポジトリには入れない）
        @JavascriptInterface
        public String getUser() {
            return getSharedPreferences(PREFS, MODE_PRIVATE).getString("lastfm_user", "");
        }
        @JavascriptInterface
        public String getApiKey() {
            return getSharedPreferences(PREFS, MODE_PRIVATE).getString("lastfm_key", "");
        }
    }

    /** 画面左上 5 回タップで開く設定ダイアログ。Last.fm のユーザー名/APIキーを端末に保存。 */
    private void showConfigDialog() {
        final SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        float d = getResources().getDisplayMetrics().density;
        int pad = (int) (16 * d);
        final EditText eu = new EditText(this);
        eu.setHint("Last.fm ユーザー名");
        eu.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        eu.setText(sp.getString("lastfm_user", ""));
        final EditText ek = new EditText(this);
        ek.setHint("Last.fm API キー");
        ek.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        ek.setText(sp.getString("lastfm_key", ""));
        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setPadding(pad, pad, pad, pad);
        ll.addView(eu);
        ll.addView(ek);
        new AlertDialog.Builder(this)
                .setTitle("ダッシュボード設定")
                .setView(ll)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dlg, int which) {
                        sp.edit()
                                .putString("lastfm_user", eu.getText().toString().trim())
                                .putString("lastfm_key", ek.getText().toString().trim())
                                .apply();
                        if (web != null) web.reload();
                    }
                })
                .setNeutralButton("Android設定", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dlg, int which) {
                        startActivity(new Intent(Settings.ACTION_SETTINGS));
                    }
                })
                .setNegativeButton("閉じる", null)
                .show();
    }

    private void fetchNowPlaying(final String user, final String apiKey) {
        new Thread(new Runnable() {
            public void run() {
                String err = null;
                JSONObject out = null;
                try {
                    String api = "http://ws.audioscrobbler.com/2.0/?method=user.getrecenttracks&user="
                            + enc(user) + "&api_key=" + enc(apiKey) + "&format=json&limit=1";
                    String body = httpGetText(api);
                    JSONObject root = new JSONObject(body);
                    if (root.has("error")) {
                        err = "Last.fm: " + root.optString("message", "error");
                    } else {
                        JSONObject rt = root.getJSONObject("recenttracks");
                        JSONArray arr = rt.optJSONArray("track");
                        JSONObject t0 = (arr != null && arr.length() > 0) ? arr.getJSONObject(0) : rt.optJSONObject("track");
                        out = new JSONObject();
                        if (t0 != null) {
                            String title = t0.optString("name", "");
                            String artist = t0.optJSONObject("artist") != null ? t0.getJSONObject("artist").optString("#text", "") : "";
                            String album = t0.optJSONObject("album") != null ? t0.getJSONObject("album").optString("#text", "") : "";
                            boolean playing = t0.optJSONObject("@attr") != null
                                    && "true".equals(t0.getJSONObject("@attr").optString("nowplaying", ""));
                            String imgUrl = "";
                            JSONArray imgs = t0.optJSONArray("image");
                            if (imgs != null) {
                                for (int i = imgs.length() - 1; i >= 0; i--) {
                                    String u = imgs.getJSONObject(i).optString("#text", "");
                                    if (u.length() > 0) { imgUrl = u; break; }
                                }
                            }
                            String art = "";
                            if (imgUrl.length() > 0) {
                                String b64 = fetchImageBase64(imgUrl);
                                if (b64 != null) art = "data:image/jpeg;base64," + b64;
                            }
                            out.put("playing", playing);
                            out.put("title", title);
                            out.put("artist", artist);
                            out.put("album", album);
                            out.put("art", art);
                        }
                    }
                } catch (Throwable t) {
                    err = t.getClass().getSimpleName();
                }
                deliverNP(out, err);
            }
        }).start();
    }

    private void deliverNP(final JSONObject out, final String err) {
        runOnUiThread(new Runnable() {
            public void run() {
                if (web == null) return;
                if (err == null && out != null) {
                    String enc2;
                    try { enc2 = URLEncoder.encode(out.toString(), "UTF-8").replace("+", "%20"); }
                    catch (Exception e) { enc2 = ""; }
                    web.loadUrl("javascript:window.__onNowPlaying&&window.__onNowPlaying('" + enc2 + "')");
                } else {
                    String reason = (err != null) ? err.replace("'", " ") : "error";
                    web.loadUrl("javascript:window.__onNowPlayingError&&window.__onNowPlayingError('" + reason + "')");
                }
            }
        });
    }

    // ---- HTTP ヘルパ ----
    private static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; }
    }

    private static String httpGetText(String u) throws Exception {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(u).openConnection();
            c.setInstanceFollowRedirects(true);
            c.setConnectTimeout(15000);
            c.setReadTimeout(20000);
            c.setRequestProperty("User-Agent", "nekodash-dashboard");
            c.setRequestProperty("Accept", "application/json");
            InputStream in = c.getInputStream();
            BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();
            return sb.toString();
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** アルバムアート(https)を取得して base64 で返す。失敗したら null（アート無しで続行）。 */
    private static String fetchImageBase64(String u) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(u).openConnection();
            if (c instanceof HttpsURLConnection) {
                SSLContext ctx = SSLContext.getInstance("TLS");
                ctx.init(null, new TrustManager[]{TRUST_ALL}, new java.security.SecureRandom());
                HttpsURLConnection h = (HttpsURLConnection) c;
                h.setSSLSocketFactory(new Tls12SocketFactory(ctx.getSocketFactory()));
                h.setHostnameVerifier(ALLOW_ALL_HOSTS);
            }
            c.setInstanceFollowRedirects(true);
            c.setConnectTimeout(15000);
            c.setReadTimeout(20000);
            c.setRequestProperty("User-Agent", "nekodash-dashboard");
            InputStream in = c.getInputStream();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n, total = 0;
            while ((n = in.read(buf)) != -1) {
                total += n;
                if (total > 600000) return null; // 大きすぎる画像はスキップ
                bos.write(buf, 0, n);
            }
            in.close();
            return Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP);
        } catch (Throwable t) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    // 画像(非機密)取得のみに使う緩い TrustManager / HostnameVerifier。
    private static final X509TrustManager TRUST_ALL = new X509TrustManager() {
        public void checkClientTrusted(java.security.cert.X509Certificate[] chain, String authType) {}
        public void checkServerTrusted(java.security.cert.X509Certificate[] chain, String authType) {}
        public java.security.cert.X509Certificate[] getAcceptedIssuers() { return new java.security.cert.X509Certificate[0]; }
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
                    try {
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
                showConfigDialog();
                return true;
            }
        }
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
        int flags = View.SYSTEM_UI_FLAG_LOW_PROFILE
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
        if (Build.VERSION.SDK_INT >= 19) {
            flags |= View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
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

package jp.dashboard.kiosk;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/**
 * 全画面でダッシュボード(HTML)だけを表示するホームアプリ。
 * 画面の左上すみを 2 秒以内に 5 回タップすると Android の設定画面を開ける（脱出口）。
 */
public class MainActivity extends Activity {
    private static final String URL = "file:///android_asset/index.html";
    private WebView web;
    private final long[] taps = new long[5];
    private int tapIndex = 0;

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
        s.setAllowUniversalAccessFromFileURLs(true); // file:// から天気APIを呼ぶため
        // setMixedContentMode は API 21 (Android 5.0) 以降にしか無い。
        // SO-03E (Android 4.1.2 / API 16) で呼ぶと NoSuchMethodError で即クラッシュするので、
        // 新しい端末でだけ呼ぶ。古い WebView はもともと mixed content を許可している。
        if (Build.VERSION.SDK_INT >= 21) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        }
        web.setWebViewClient(new WebViewClient());
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        setContentView(web);
        web.loadUrl(URL);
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

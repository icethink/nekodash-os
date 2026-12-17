package jp.dashboard.kiosk;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 起動完了時にダッシュボードを開く（ホームアプリ未設定のときの保険）。 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Intent i = new Intent(context, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(i);
    }
}

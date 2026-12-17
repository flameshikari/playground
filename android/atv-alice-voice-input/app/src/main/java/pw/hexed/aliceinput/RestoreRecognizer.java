package pw.hexed.aliceinput;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.provider.Settings;

public final class RestoreRecognizer extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) return;
        if (context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
                != PackageManager.PERMISSION_GRANTED) return;

        String key = "voice_recognition_service";
        ComponentName bridge = new ComponentName(context, StationRecognitionService.class);
        String current = Settings.Secure.getString(context.getContentResolver(), key);
        if (current == null || !bridge.equals(ComponentName.unflattenFromString(current))) {
            Settings.Secure.putString(context.getContentResolver(), key, bridge.flattenToShortString());
        }
    }
}

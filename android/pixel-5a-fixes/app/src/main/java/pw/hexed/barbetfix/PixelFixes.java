package pw.hexed.barbetfix;

import android.os.Build;
import android.util.Log;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;

public final class PixelFixes implements IXposedHookLoadPackage {
    static final String TAG = "Pixel5aFixes";

    @Override public void handleLoadPackage(LoadPackageParam app) {
        if (!"barbet".equals(Build.DEVICE) || Build.VERSION.SDK_INT != 34
                || !"AP2A.240805.005.S4".equals(Build.ID)
                || !"com.google.android.apps.nexuslauncher".equals(app.packageName) || !app.packageName.equals(app.processName)) return;
        try {
            Recents.install(app.classLoader);
            Log.i(TAG, "Hooks loaded in " + app.packageName);
        } catch (Throwable error) {
            Log.e(TAG, "Could not install hooks in " + app.packageName, error);
        }
    }
}

package pw.hexed.lsposed;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Toast;

import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;

public class MainActivity extends Activity {

    private static final String COMMAND =
            "am start-activity -n com.android.shell/.BugreportWarningActivity" +
                    " -c org.lsposed.manager.LAUNCH_MANAGER";

    private static final String[] SU_PATHS = {
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/su/bin/su",
            "/debug_ramdisk/su",
            "/magisk/.core/bin/su"
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String su = findSu();
        if (su == null) {
            Toast.makeText(getApplicationContext(), R.string.no_root, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        try {
            Process process = Runtime.getRuntime().exec(su);
            try (DataOutputStream out = new DataOutputStream(process.getOutputStream())) {
                out.writeBytes(COMMAND + "\n");
                out.writeBytes("exit\n");
                out.flush();
            }
        } catch (IOException ignored) {
        }
        finish();
    }

    private static String findSu() {
        for (String path : SU_PATHS) {
            if (new File(path).exists()) return path;
        }
        String env = System.getenv("PATH");
        if (env != null) {
            for (String dir : env.split(":")) {
                File candidate = new File(dir, "su");
                if (candidate.exists()) return candidate.getAbsolutePath();
            }
        }
        return null;
    }
}

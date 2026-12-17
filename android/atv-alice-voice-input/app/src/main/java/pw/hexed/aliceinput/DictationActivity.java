package pw.hexed.aliceinput;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;

public final class DictationActivity extends Activity {
    private final StationRequest request = new StationRequest();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setResult(RESULT_CANCELED);
        if (state != null || !RecognizerIntent.ACTION_RECOGNIZE_SPEECH.equals(getIntent().getAction())) {
            finish();
            return;
        }
        TextView message = new TextView(this);
        message.setPadding(32, 24, 32, 24);
        message.setText("Ответьте после вопроса Станции. Кнопка «Назад» отменяет ввод.");
        setContentView(message);
        request.start(this, (text, error, detail) -> {
            if (isFinishing() || isDestroyed()) return;
            Intent result = new Intent();
            Bundle extras = getIntent().getBundleExtra(RecognizerIntent.EXTRA_RESULTS_PENDINGINTENT_BUNDLE);
            if (extras != null) result.putExtras(extras);
            if (text != null) {
                result.putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS,
                        new ArrayList<>(Collections.singletonList(text)));
            } else if (error != 0) {
                Toast.makeText(this, detail, Toast.LENGTH_LONG).show();
            }
            int resultCode = text != null ? RESULT_OK : RESULT_CANCELED;
            PendingIntent pending = getIntent().getParcelableExtra(RecognizerIntent.EXTRA_RESULTS_PENDINGINTENT);
            if (pending != null) {
                try {
                    pending.send(this, resultCode, result);
                } catch (PendingIntent.CanceledException ignored) {
                    // The client has closed the search.
                }
            }
            setResult(resultCode, result);
            finish();
        });
    }

    @Override protected void onDestroy() {
        request.cancel();
        super.onDestroy();
    }
}

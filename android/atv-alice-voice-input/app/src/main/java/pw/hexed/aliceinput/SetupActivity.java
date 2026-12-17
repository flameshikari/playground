package pw.hexed.aliceinput;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputType;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public final class SetupActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        SharedPreferences prefs = getSharedPreferences("bridge", MODE_PRIVATE);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(24 * getResources().getDisplayMetrics().density);
        form.setPadding(pad, pad, pad, pad);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        setContentView(scroll);
        TextView instruction = new TextView(this);
        instruction.setText("Голосовой ввод через Алису и Home Assistant");
        form.addView(instruction);
        EditText url = new EditText(this);
        url.setSingleLine();
        url.setHint("https://адрес-home-assistant");
        url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        url.setText(prefs.getString("url", ""));
        form.addView(url);
        EditText token = new EditText(this);
        token.setSingleLine();
        token.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        token.setHint("Ключ диктовки");
        token.setText(prefs.getString("token", ""));
        form.addView(token);
        Button save = new Button(this);
        save.setText("Сохранить");
        form.addView(save);
        save.setOnClickListener(v -> {
            String address = url.getText().toString().trim();
            String credential = token.getText().toString().trim();
            try {
                StationRequest.endpoint(address, true, false);
            } catch (Exception e) {
                url.setError("Введите HTTPS-адрес Home Assistant");
                return;
            }
            if (credential.isEmpty()) {
                token.setError("Введите ключ диктовки");
                return;
            }
            prefs.edit().putString("url", address).putString("token", credential).apply();
            Toast.makeText(this, "Подключение сохранено", Toast.LENGTH_SHORT).show();
            finish();
        });
    }
}

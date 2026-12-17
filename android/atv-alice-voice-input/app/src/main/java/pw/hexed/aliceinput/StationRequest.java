package pw.hexed.aliceinput;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.speech.SpeechRecognizer;
import org.json.JSONObject;
import org.json.JSONException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URL;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.net.HttpURLConnection;
import java.util.UUID;

final class StationRequest {
    interface Listener {
        void finish(String text, int error, String message);
    }
    private final Handler main = new Handler(Looper.getMainLooper());
    private final String requestId = UUID.randomUUID().toString();
    private volatile boolean cancelled;
    private boolean completed;
    private String url;
    private String token;
    private volatile HttpURLConnection connection;

    private static final String DOMAIN = "atv_alice_voice_input";

    private boolean usesDeviceKey() {
        return token.startsWith("atv_") || token.startsWith("ugoos_");  // Existing device keys
    }

    static URL endpoint(String address, boolean deviceKey, boolean stop) throws Exception {
        URI base = new URI(address);
        boolean https = "https".equalsIgnoreCase(base.getScheme());
        boolean loopback = "http".equalsIgnoreCase(base.getScheme()) && "127.0.0.1".equals(base.getHost());
        if ((!https && !loopback) || base.getHost() == null
                || base.getUserInfo() != null || base.getQuery() != null || base.getFragment() != null) {
            throw new IllegalArgumentException();
        }
        String path = "/api/" + DOMAIN;
        if (!deviceKey) {
            path = stop ? "/api/services/" + DOMAIN + "/cancel"
                        : "/api/services/script/" + DOMAIN + "?return_response";
        }
        return new URI(address.replaceAll("/+$", "") + path).toURL();
    }

    void start(Context context, Listener listener) {
        SharedPreferences prefs = context.getSharedPreferences("bridge", Context.MODE_PRIVATE);
        url = prefs.getString("url", "");
        token = prefs.getString("token", "");
        new Thread(() -> {
            if (url.isEmpty() || token.isEmpty()) {
                deliver(listener, null, SpeechRecognizer.ERROR_CLIENT, "Откройте настройки приложения и укажите адрес и токен Home Assistant.");
                return;
            }
            try {
                HttpURLConnection request = open(false);
                connection = request;
                if (cancelled) return;
                send(request, false);
                int status = request.getResponseCode();
                if (status != 200) {
                    deliver(listener, null, SpeechRecognizer.ERROR_SERVER, "Home Assistant вернул HTTP " + status);
                    return;
                }
                try (InputStream input = request.getInputStream()) {
                    ByteArrayOutputStream body = new ByteArrayOutputStream();
                    byte[] buf = new byte[4096];
                    for (int n; (n = input.read(buf)) != -1;) {
                        if (body.size() + n > 2 * 1024 * 1024) throw new IOException("Response too large");
                        body.write(buf, 0, n);
                    }
                    JSONObject result = new JSONObject(body.toString("UTF-8")).getJSONObject("service_response");
                    Object text = result.get("text");
                    if (!(text instanceof String)) throw new JSONException("Expected text");
                    if (((String) text).trim().isEmpty()) {
                        deliver(listener, null, 0, "");
                    } else {
                        deliver(listener, (String) text, 0, "");
                    }
                }
            } catch (SocketTimeoutException e) {
                deliver(listener, null, 0, "");
            } catch (JSONException e) {
                deliver(listener, null, SpeechRecognizer.ERROR_SERVER, "Проверьте ответ сценария script.atv_alice_voice_input.");
            } catch (Exception e) {
                deliver(listener, null, SpeechRecognizer.ERROR_NETWORK, "Проверьте адрес, соединение и сертификат Home Assistant.");
            } finally {
                if (connection != null) connection.disconnect();
            }
        }, "station-dictation").start();
    }

    private void deliver(Listener listener, String text, int error, String message) {
        main.post(() -> {
            if (!cancelled) {
                completed = true;
                listener.finish(text, error, message);
            }
        });
    }

    private HttpURLConnection open(boolean stop) throws Exception {
        boolean deviceKey = usesDeviceKey();
        URL target = endpoint(url, deviceKey, stop);
        HttpURLConnection request = (HttpURLConnection) target.openConnection();
        request.setInstanceFollowRedirects(false);
        request.setRequestMethod("POST");
        request.setConnectTimeout(5000);
        request.setReadTimeout(stop ? 5000 : 45000);
        if (deviceKey) {
            request.setRequestProperty("X-Dictation-Key", token);
        } else {
            request.setRequestProperty("Authorization", "Bearer " + token);
        }
        request.setRequestProperty("Content-Type", "application/json");
        request.setDoOutput(true);
        return request;
    }

    private void send(HttpURLConnection request, boolean stop) throws Exception {
        JSONObject data = new JSONObject().put("request_id", requestId);
        if (stop && usesDeviceKey()) data.put("cancel", true);
        byte[] body = data.toString().getBytes(StandardCharsets.UTF_8);
        request.setFixedLengthStreamingMode(body.length);
        try (OutputStream out = request.getOutputStream()) {
            out.write(body);
        }
    }

    void cancel() {
        if (cancelled || completed) return;
        cancelled = true;
        HttpURLConnection request = connection;
        if (request == null) return;
        new Thread(() -> {
            HttpURLConnection stop = null;
            try {
                stop = open(true);
                send(stop, true);
                stop.getResponseCode();
            } catch (Exception ignored) {
                // Home Assistant also expires the search if the box goes offline.
            } finally {
                if (stop != null) stop.disconnect();
                request.disconnect();
            }
        }, "station-cancel").start();
    }
}

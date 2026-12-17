package pw.hexed.aliceinput;

import android.content.Intent;
import android.os.Bundle;
import android.os.RemoteException;
import android.speech.RecognitionService;
import android.speech.SpeechRecognizer;
import java.util.ArrayList;
import java.util.Collections;

public final class StationRecognitionService extends RecognitionService {
    private StationRequest active;

    @Override protected void onStartListening(Intent intent, Callback listener) {
        active = new StationRequest();
        try {
            listener.readyForSpeech(new Bundle());
        } catch (RemoteException e) {
            active = null;
            return;
        }
        active.start(this, (text, error, detail) -> {
            active = null;
            try {
                if (error != 0) {
                    listener.error(error);
                    return;
                }
                listener.endOfSpeech();
                Bundle result = new Bundle();
                if (text != null) {
                    result.putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION,
                            new ArrayList<>(Collections.singletonList(text)));
                }
                listener.results(result);
            } catch (RemoteException ignored) {
                // The client has closed the search.
            }
        });
    }

    @Override protected void onStopListening(Callback listener) {
        if (active == null) return;
        cancelRequest();
        try {
            listener.endOfSpeech();
            listener.results(new Bundle());
        } catch (RemoteException ignored) {
            // The caller already closed its voice UI.
        }
    }

    @Override protected void onCancel(Callback listener) {
        cancelRequest();
    }

    private void cancelRequest() {
        if (active != null) {
            active.cancel();
            active = null;
        }
    }

    @Override public void onDestroy() {
        cancelRequest();
        super.onDestroy();
    }
}

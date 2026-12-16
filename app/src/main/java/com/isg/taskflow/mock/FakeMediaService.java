package com.isg.taskflow.mock;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.contract.MediaService;
import java.util.UUID;

// Create one per screen. The mock URIs represent no real file.
public final class FakeMediaService implements MediaService {
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean recording;
    private boolean playing;
    private volatile boolean released;

    private void run(Callback<?> cb, Runnable operation) {
        main.post(() -> {
            if (released) {
                cb.onError("CANCELLED", "Simulation : écran fermé.");
                return;
            }
            operation.run();
        });
    }

    @Override
    public void takePhoto(Callback<String> cb) {
        run(cb, () -> {
            Log.i("TaskFlowMock", "Simulation : photo fictive.");
            cb.onSuccess("mock://photo/" + UUID.randomUUID());
        });
    }

    @Override
    public void startRecording(Callback<Void> cb) {
        run(cb, () -> {
            if (recording || playing) {
                cb.onError("CONFLICT", "Simulation : le service audio est occupé.");
                return;
            }
            recording = true;
            Log.i("TaskFlowMock", "Simulation : enregistrement sans microphone.");
            cb.onSuccess(null);
        });
    }

    @Override
    public void stopRecording(Callback<String> cb) {
        run(cb, () -> {
            if (!recording) {
                cb.onError("CONFLICT", "Simulation : aucun enregistrement en cours.");
                return;
            }
            recording = false;
            Log.i("TaskFlowMock", "Simulation : note vocale fictive.");
            cb.onSuccess("mock://audio/" + UUID.randomUUID());
        });
    }

    @Override
    public void playAudio(String uri, Callback<Void> cb) {
        run(cb, () -> {
            if (uri == null || !uri.startsWith("mock://audio/") || uri.length() <= 13) {
                cb.onError("INVALID_INPUT", "Simulation : référence audio invalide.");
                return;
            }
            if (recording || playing) {
                cb.onError("CONFLICT", "Simulation : le service audio est occupé.");
                return;
            }
            playing = true;
            Log.i("TaskFlowMock", "Simulation : lecture sans son.");
            cb.onSuccess(null);
        });
    }

    @Override
    public void stopPlayback() {
        main.post(() -> playing = false);
    }

    @Override
    public void release() {
        released = true;
        main.post(() -> {
            recording = false;
            playing = false;
        });
    }
}

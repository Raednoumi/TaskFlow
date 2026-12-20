package com.isg.taskflow.ui.tasks;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Toast;
import com.isg.taskflow.R;
import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.contract.MediaService;
import com.isg.taskflow.core.model.Task;
import com.isg.taskflow.databinding.S1CrudEditorBinding;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Screen-scoped controller. Keep changes in a draft until the user saves the task. */
final class TaskAttachments {
    private enum State { IDLE, CAMERA, STARTING, RECORDING, STOPPING, PLAYING }
    private final MediaService service;
    private final ExecutorService photos = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private S1CrudEditorBinding ui;
    private State state = State.IDLE;
    private String photo, audio, warning;
    private int version, imageVersion, playVersion;
    private boolean locked, released;

    TaskAttachments(MediaService service) { this.service = service; }

    void attach(S1CrudEditorBinding form, Task task) {
        detach();
        ui = form;
        locked = false;
        photo = clean(task.photoUri);
        audio = clean(task.audioUri);
        ui.s1Camera.setOnClickListener(v -> capture());
        ui.s1DropPhoto.setOnClickListener(v -> {
            photo = null;
            preview();
            change(State.IDLE);
        });
        ui.s1Record.setOnClickListener(v -> {
            if (state == State.RECORDING) finishNote();
            else if (state == State.IDLE) beginNote();
        });
        ui.s1Play.setOnClickListener(v -> {
            if (state == State.PLAYING) stopPlayback();
            else if (state == State.IDLE && audio != null) play();
        });
        ui.s1DropAudio.setOnClickListener(v -> {
            audio = null;
            change(State.IDLE);
        });
        change(State.IDLE);
        preview();
    }

    private String clean(String uri) {
        return uri == null || uri.trim().isEmpty() ? null : uri;
    }

    private String text(int id) { return ui.getRoot().getContext().getString(id); }
    private boolean valid(int token) { return !released && ui != null && token == version; }
    private void change(State next) {
        state = next;
        warning = null;
        render();
    }

    private void render() {
        if (ui == null) return;
        boolean idle = state == State.IDLE && !locked;
        boolean recording = state == State.RECORDING;
        boolean playing = state == State.PLAYING;
        ui.s1Camera.setEnabled(idle);
        ui.s1Camera.setText(photo == null ? R.string.s1_media_capture : R.string.s1_media_replace);
        ui.s1DropPhoto.setVisibility(photo == null ? View.GONE : View.VISIBLE);
        ui.s1DropPhoto.setEnabled(idle);
        ui.s1Record.setEnabled(idle || recording);
        ui.s1Record.setText(recording ? R.string.s1_media_stop
                : audio == null ? R.string.s1_media_record : R.string.s1_media_rerecord);
        ui.s1Play.setVisibility(audio == null ? View.GONE : View.VISIBLE);
        ui.s1Play.setEnabled(idle || playing);
        ui.s1Play.setText(playing ? R.string.s1_media_stop_play : R.string.s1_media_play);
        ui.s1DropAudio.setVisibility(audio == null ? View.GONE : View.VISIBLE);
        ui.s1DropAudio.setEnabled(idle);
        ui.s1Locate.setEnabled(idle);
        ui.s1PreviewMap.setEnabled(idle);
        String summary = photo == null ? "" : text(R.string.s1_media_photo);
        if (audio != null) summary += (summary.isEmpty() ? "" : " • ") + text(R.string.s1_media_audio);
        ui.s1Attachments.setText(summary.isEmpty() ? text(R.string.s1_media_empty) : summary);
        String detail = warning;
        if (recording) detail = text(R.string.s1_media_recording);
        else if (playing) detail = text(R.string.s1_media_playing);
        else if (!idle) detail = text(R.string.s1_media_busy);
        ui.s1MediaStatus.setVisibility(detail == null ? View.GONE : View.VISIBLE);
        ui.s1MediaStatus.setText(detail);
    }

    private abstract class Result<T> implements Callback<T> {
        final int token = version;
        @Override public void onError(String code, String message) {
            if (!valid(token)) return;
            state = State.IDLE;
            warning = message == null ? code : message;
            render();
        }
    }

    private void capture() {
        change(State.CAMERA);
        service.takePhoto(new Result<String>() {
            @Override public void onSuccess(String uri) {
                if (!valid(token)) return;
                if (clean(uri) == null) { onError("", text(R.string.s1_media_missing)); return; }
                photo = uri;
                change(State.IDLE);
                preview();
            }
        });
    }

    private void beginNote() {
        change(State.STARTING);
        service.startRecording(new Result<Void>() {
            @Override public void onSuccess(Void unused) {
                if (released) return;
                if (!valid(token) || state != State.STARTING) {
                    service.stopRecording(DISCARD);
                    return;
                }
                change(State.RECORDING);
            }
        });
    }

    private void finishNote() {
        change(State.STOPPING);
        service.stopRecording(new Result<String>() {
            @Override public void onSuccess(String uri) {
                if (!valid(token)) return;
                if (clean(uri) == null) { onError("", text(R.string.s1_media_missing)); return; }
                audio = uri;
                change(State.IDLE);
            }
        });
    }

    private void play() {
        int request = ++playVersion;
        change(State.PLAYING);
        service.playAudio(audio, new Result<Void>() {
            // The contract acknowledges playback, with no event for natural completion.
            @Override public void onSuccess(Void unused) {}
            @Override public void onError(String code, String message) {
                if (request == playVersion) super.onError(code, message);
            }
        });
    }

    private void stopPlayback() {
        playVersion++;
        service.stopPlayback();
        change(State.IDLE);
    }

    void stopAudio() {
        if (state == State.PLAYING) stopPlayback();
        else if (state == State.RECORDING) finishNote();
        else if (state == State.STARTING) {
            version++;
            change(State.IDLE);
        }
    }

    boolean apply(Task task) {
        if (state == State.PLAYING) stopPlayback();
        if (state != State.IDLE || locked) {
            Toast.makeText(ui.getRoot().getContext(), R.string.s1_media_wait, Toast.LENGTH_SHORT).show();
            return false;
        }
        task.photoUri = photo;
        task.audioUri = audio;
        return true;
    }

    void lock(boolean busy) { locked = busy; render(); }

    // Real images stay local. Never open mock://, file:// or remote URLs.
    private void preview() {
        int request = ++imageVersion;
        ui.s1Preview.setImageDrawable(null);
        ui.s1Preview.setVisibility(View.GONE);
        if (photo == null || photo.startsWith("mock://")) return;
        Uri uri = Uri.parse(photo);
        if (!"content".equals(uri.getScheme())) {
            warning = text(R.string.s1_media_unavailable);
            render();
            return;
        }
        ContentResolver resolver = ui.getRoot().getContext().getApplicationContext().getContentResolver();
        photos.execute(() -> {
            Bitmap image = thumbnail(resolver, uri);
            main.post(() -> {
                if (ui == null || request != imageVersion) return;
                if (image == null) {
                    warning = text(R.string.s1_media_unavailable);
                    render();
                    return;
                }
                ui.s1Preview.setImageBitmap(image);
                ui.s1Preview.setVisibility(View.VISIBLE);
            });
        });
    }

    private static Bitmap thumbnail(ContentResolver resolver, Uri uri) {
        try {
            BitmapFactory.Options opt = new BitmapFactory.Options();
            opt.inJustDecodeBounds = true;
            try (InputStream input = resolver.openInputStream(uri)) {
                BitmapFactory.decodeStream(input, null, opt);
            }
            if (opt.outWidth < 1 || opt.outHeight < 1) return null;
            opt.inSampleSize = 1;
            while (Math.max(opt.outWidth, opt.outHeight) / opt.inSampleSize > 768) opt.inSampleSize *= 2;
            opt.inJustDecodeBounds = false;
            try (InputStream input = resolver.openInputStream(uri)) {
                return BitmapFactory.decodeStream(input, null, opt);
            }
        } catch (IOException | RuntimeException ignored) { return null; }
    }

    private static final Callback<String> DISCARD = new Callback<String>() {
        @Override public void onSuccess(String ignored) {}
        @Override public void onError(String code, String message) {}
    };

    void detach() {
        version++;
        imageVersion++;
        playVersion++;
        if (state == State.RECORDING) service.stopRecording(DISCARD);
        if (state == State.PLAYING) service.stopPlayback();
        ui = null;
        state = State.IDLE;
        photo = audio = warning = null;
    }

    void release() {
        if (released) return;
        detach();
        released = true;
        photos.shutdownNow();
        service.release();
    }
}

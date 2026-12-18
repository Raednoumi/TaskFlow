package com.isg.taskflow.debug.student2;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.contract.MediaService;
import com.isg.taskflow.databinding.S2ActivityTestMediaBinding;
import com.isg.taskflow.service.media.AndroidMediaService;

import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TestMediaActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "s2_media_debug_prefs";
    private static final String KEY_PHOTO_URI = "saved_photo_uri";
    private static final String KEY_AUDIO_URI = "saved_audio_uri";
    private static final int MAX_PREVIEW_DIM = 1024;

    private S2ActivityTestMediaBinding binding;
    private MediaService mediaService;
    private SharedPreferences prefs;
    private final ExecutorService imageExecutor = Executors.newSingleThreadExecutor();

    private String savedPhotoUri;
    private String savedAudioUri;
    private boolean isRecording = false;
    private boolean isPlaying = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = S2ActivityTestMediaBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.s2TestmediaRoot, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        // À créer obligatoirement avant l'état STARTED pour enregistrer les launchers
        mediaService = new AndroidMediaService(this);
        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        savedPhotoUri = prefs.getString(KEY_PHOTO_URI, null);
        savedAudioUri = prefs.getString(KEY_AUDIO_URI, null);

        binding.s2TestmediaBtnTakePhoto.setOnClickListener(v -> capturePhoto());
        binding.s2TestmediaBtnClearPhoto.setOnClickListener(v -> clearPhotoLink());
        binding.s2TestmediaBtnStartRecord.setOnClickListener(v -> startAudioRecording());
        binding.s2TestmediaBtnStopRecord.setOnClickListener(v -> stopAudioRecording());
        binding.s2TestmediaBtnPlayAudio.setOnClickListener(v -> playSavedAudio());
        binding.s2TestmediaBtnStopPlay.setOnClickListener(v -> stopAudioPlayback());
        binding.s2TestmediaBtnClearAudio.setOnClickListener(v -> clearAudioLink());
        binding.s2TestmediaBtnAppSettings.setOnClickListener(v -> openAppSettings());

        renderPhotoState();
        renderAudioState();
        updateActionButtons();
        refreshStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    @Override
    protected void onDestroy() {
        if (mediaService != null) {
            mediaService.release();
        }
        imageExecutor.shutdownNow();
        super.onDestroy();
    }

    private void capturePhoto() {
        mediaService.takePhoto(new Callback<String>() {
            @Override
            public void onSuccess(String uriString) {
                if (!isUiActive()) return;
                savedPhotoUri = uriString;
                prefs.edit().putString(KEY_PHOTO_URI, uriString).apply();
                renderPhotoState();
                updateActionButtons();
                refreshStatus();
                log("[OK] Photo capturée et enregistrée localement.\nURI : " + uriString);
            }

            @Override
            public void onError(String code, String message) {
                if (!isUiActive()) return;
                refreshStatus();
                log("[ERREUR] takePhoto\nCode : " + code + "\nMessage : " + message);
            }
        });
    }

    private void clearPhotoLink() {
        savedPhotoUri = null;
        prefs.edit().remove(KEY_PHOTO_URI).apply();
        renderPhotoState();
        updateActionButtons();
        refreshStatus();
        log("[OK] Lien photo retiré de l'écran de test.");
    }

    private void startAudioRecording() {
        mediaService.startRecording(new Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                if (!isUiActive()) return;
                isRecording = true;
                isPlaying = false;
                updateActionButtons();
                refreshStatus();
                log("[OK] Enregistrement en cours... Parlez 2 à 3 secondes puis appuyez sur Arrêter.");
            }

            @Override
            public void onError(String code, String message) {
                if (!isUiActive()) return;
                isRecording = false;
                updateActionButtons();
                refreshStatus();
                log("[ERREUR] startRecording\nCode : " + code + "\nMessage : " + message);
            }
        });
    }

    private void stopAudioRecording() {
        mediaService.stopRecording(new Callback<String>() {
            @Override
            public void onSuccess(String uriString) {
                if (!isUiActive()) return;
                isRecording = false;
                savedAudioUri = uriString;
                prefs.edit().putString(KEY_AUDIO_URI, uriString).apply();
                renderAudioState();
                updateActionButtons();
                refreshStatus();
                log("[OK] Note vocale enregistrée localement.\nURI : " + uriString);
            }

            @Override
            public void onError(String code, String message) {
                if (!isUiActive()) return;
                isRecording = false;
                updateActionButtons();
                refreshStatus();
                log("[ERREUR] stopRecording\nCode : " + code + "\nMessage : " + message);
            }
        });
    }

    private void playSavedAudio() {
        if (savedAudioUri == null) {
            log("[INFO] Enregistrez d'abord une note vocale.");
            return;
        }
        isPlaying = true;
        updateActionButtons();
        log("[INFO] Lecture de la note vocale en cours...");

        mediaService.playAudio(savedAudioUri, new Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                if (!isUiActive()) return;
                isPlaying = false;
                updateActionButtons();
                log("[OK] Lecture terminée.");
            }

            @Override
            public void onError(String code, String message) {
                if (!isUiActive()) return;
                isPlaying = false;
                updateActionButtons();
                log("[ERREUR] playAudio\nCode : " + code + "\nMessage : " + message);
            }
        });
    }

    private void stopAudioPlayback() {
        mediaService.stopPlayback();
        isPlaying = false;
        updateActionButtons();
        log("[OK] Lecture arrêtée.");
    }

    private void clearAudioLink() {
        if (isPlaying) {
            mediaService.stopPlayback();
            isPlaying = false;
        }
        savedAudioUri = null;
        prefs.edit().remove(KEY_AUDIO_URI).apply();
        renderAudioState();
        updateActionButtons();
        refreshStatus();
        log("[OK] Lien audio retiré de l'écran de test.");
    }

    private void renderPhotoState() {
        if (savedPhotoUri == null || savedPhotoUri.trim().isEmpty()) {
            binding.s2TestmediaIvPreview.setImageDrawable(null);
            binding.s2TestmediaIvPreview.setVisibility(View.GONE);
            binding.s2TestmediaTvPhotoUri.setText("Aucune photo enregistrée.");
            return;
        }

        final String targetUri = savedPhotoUri;
        binding.s2TestmediaTvPhotoUri.setText("Photo URI : " + targetUri);
        binding.s2TestmediaIvPreview.setVisibility(View.GONE);

        imageExecutor.execute(() -> {
            Bitmap bitmap = decodeThumbnailSafely(targetUri);
            runOnUiThread(() -> {
                if (!isUiActive() || !targetUri.equals(savedPhotoUri)) {
                    return;
                }
                if (bitmap != null) {
                    binding.s2TestmediaIvPreview.setImageBitmap(bitmap);
                    binding.s2TestmediaIvPreview.setVisibility(View.VISIBLE);
                } else {
                    binding.s2TestmediaIvPreview.setImageDrawable(null);
                    binding.s2TestmediaIvPreview.setVisibility(View.GONE);
                    binding.s2TestmediaTvPhotoUri.setText("Photo introuvable ou illisible :\n" + targetUri);
                }
            });
        });
    }

    private Bitmap decodeThumbnailSafely(String uriString) {
        try {
            Uri uri = Uri.parse(uriString);
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream boundsStream = getContentResolver().openInputStream(uri)) {
                if (boundsStream == null) {
                    return null;
                }
                BitmapFactory.decodeStream(boundsStream, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return null;
            }
            int sampleSize = 1;
            while (bounds.outWidth / sampleSize > MAX_PREVIEW_DIM
                    || bounds.outHeight / sampleSize > MAX_PREVIEW_DIM) {
                sampleSize *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sampleSize;
            try (InputStream decodeStream = getContentResolver().openInputStream(uri)) {
                if (decodeStream == null) {
                    return null;
                }
                return BitmapFactory.decodeStream(decodeStream, null, opts);
            }
        } catch (Exception e) {
            return null;
        }
    }

    private void renderAudioState() {
        if (savedAudioUri == null || savedAudioUri.trim().isEmpty()) {
            binding.s2TestmediaTvAudioUri.setText("Aucune note vocale enregistrée.");
        } else {
            binding.s2TestmediaTvAudioUri.setText("Audio URI : " + savedAudioUri);
        }
    }

    private void updateActionButtons() {
        binding.s2TestmediaBtnTakePhoto.setEnabled(!isRecording);
        binding.s2TestmediaBtnStartRecord.setEnabled(!isRecording);
        binding.s2TestmediaBtnStopRecord.setEnabled(isRecording);
        binding.s2TestmediaBtnPlayAudio.setEnabled(!isRecording && savedAudioUri != null);
        binding.s2TestmediaBtnStopPlay.setEnabled(isPlaying);
        binding.s2TestmediaBtnClearPhoto.setEnabled(savedPhotoUri != null);
        binding.s2TestmediaBtnClearAudio.setEnabled(!isRecording && savedAudioUri != null);
    }

    private void refreshStatus() {
        boolean cameraOk = hasPermission(Manifest.permission.CAMERA);
        boolean audioOk = hasPermission(Manifest.permission.RECORD_AUDIO);

        String status = "Permission CAMERA : " + (cameraOk ? "OK" : "À DEMANDER / REFUSÉE") + "\n"
                + "Permission RECORD_AUDIO : " + (audioOk ? "OK" : "À DEMANDER / REFUSÉE") + "\n"
                + "Enregistrement : " + (isRecording ? "EN COURS" : "ARRÊTÉ") + "\n"
                + "Photo locale : " + (savedPhotoUri != null ? "PRÉSENTE" : "ABSENTE") + "\n"
                + "Note vocale locale : " + (savedAudioUri != null ? "PRÉSENTE" : "ABSENTE");
        binding.s2TestmediaTvStatus.setText(status);
    }

    private void openAppSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Impossible d'ouvrir les paramètres.", Toast.LENGTH_SHORT).show();
        }
    }

    private boolean hasPermission(String permission) {
        return ContextCompat.checkSelfPermission(this, permission)
                == PackageManager.PERMISSION_GRANTED;
    }

    private boolean isUiActive() {
        return !isFinishing() && !isDestroyed();
    }

    private void log(String message) {
        if (isUiActive()) {
            binding.s2TestmediaTvLog.setText("Journal :\n" + message);
        }
    }
}
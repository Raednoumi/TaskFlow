package com.isg.taskflow.service.media;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;

import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.contract.MediaService;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;

/**
 * Implémentation réelle de MediaService (caméra, enregistrement et lecture audio).
 * À instancier avant l'état STARTED du Fragment ou de l'Activity (ex. dans onCreate / onViewCreated),
 * puis libérer avec release() en quittant l'écran.
 */
public class AndroidMediaService implements MediaService {

    private static final String TAG = "TaskFlowMedia";
    private static final String PHOTOS_DIR = "taskflow_media/photos";
    private static final String AUDIO_DIR = "taskflow_media/audio";
    private static final int AUDIO_BIT_RATE = 96_000;
    private static final int AUDIO_SAMPLE_RATE = 44_100;

    @Nullable
    private final Fragment fragmentHost;
    @Nullable
    private final ComponentActivity activityHost;
    private final Handler mainHandler;

    private final ActivityResultLauncher<String> cameraPermissionLauncher;
    private final ActivityResultLauncher<String> audioPermissionLauncher;
    private final ActivityResultLauncher<Uri> takePictureLauncher;

    @Nullable
    private Callback<String> pendingPhotoCallback;
    @Nullable
    private File pendingPhotoFile;
    @Nullable
    private Uri pendingPhotoUri;

    @Nullable
    private Callback<Void> pendingRecordCallback;
    @Nullable
    private MediaRecorder mediaRecorder;
    @Nullable
    private File currentAudioFile;
    private boolean isRecording = false;

    @Nullable
    private MediaPlayer mediaPlayer;
    @Nullable
    private Callback<Void> activePlaybackCallback;

    /**
     * Constructeur principal prévu pour AppContainer.media(fragment).
     */
    public AndroidMediaService(@NonNull Fragment fragment) {
        this.fragmentHost = fragment;
        this.activityHost = null;
        this.mainHandler = new Handler(Looper.getMainLooper());
        this.cameraPermissionLauncher = fragment.registerForActivityResult(
                new ActivityResultContracts.RequestPermission(), this::handleCameraPermissionResult);
        this.audioPermissionLauncher = fragment.registerForActivityResult(
                new ActivityResultContracts.RequestPermission(), this::handleAudioPermissionResult);
        this.takePictureLauncher = fragment.registerForActivityResult(
                new ActivityResultContracts.TakePicture(), this::handleTakePictureResult);
    }

    /**
     * Constructeur pratique pour les écrans Activity (ex. TestMediaActivity en debug).
     */
    public AndroidMediaService(@NonNull ComponentActivity activity) {
        this.fragmentHost = null;
        this.activityHost = activity;
        this.mainHandler = new Handler(Looper.getMainLooper());
        this.cameraPermissionLauncher = activity.registerForActivityResult(
                new ActivityResultContracts.RequestPermission(), this::handleCameraPermissionResult);
        this.audioPermissionLauncher = activity.registerForActivityResult(
                new ActivityResultContracts.RequestPermission(), this::handleAudioPermissionResult);
        this.takePictureLauncher = activity.registerForActivityResult(
                new ActivityResultContracts.TakePicture(), this::handleTakePictureResult);
    }

    @Override
    public void takePhoto(Callback<String> cb) {
        Context context = resolveAppContext();
        if (context == null) {
            notifyError(cb, "CANCELLED", "L'écran n'est plus actif pour ouvrir la caméra.");
            return;
        }

        if (pendingPhotoCallback != null) {
            notifyError(cb, "CONFLICT", "Une prise de photo est déjà en cours.");
            return;
        }

        if (hasPermission(context, Manifest.permission.CAMERA)) {
            launchCameraCapture(context, cb);
        } else {
            pendingPhotoCallback = cb;
            try {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
            } catch (Exception e) {
                Callback<String> failed = consumePendingPhotoCallback();
                Log.e(TAG, "Erreur lors de la demande de permission caméra", e);
                notifyError(failed, "IO_ERROR", "Impossible de demander la permission caméra.");
            }
        }
    }

    @Override
    public void startRecording(Callback<Void> cb) {
        Context context = resolveAppContext();
        if (context == null) {
            notifyError(cb, "CANCELLED", "L'écran n'est plus actif pour enregistrer.");
            return;
        }

        if (isRecording) {
            notifyError(cb, "CONFLICT", "Un enregistrement audio est déjà en cours.");
            return;
        }

        if (pendingRecordCallback != null) {
            notifyError(cb, "CONFLICT", "Une demande de permission micro est déjà en cours.");
            return;
        }

        if (hasPermission(context, Manifest.permission.RECORD_AUDIO)) {
            beginAudioRecording(context, cb);
        } else {
            pendingRecordCallback = cb;
            try {
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO);
            } catch (Exception e) {
                Callback<Void> failed = consumePendingRecordCallback();
                Log.e(TAG, "Erreur lors de la demande de permission microphone", e);
                notifyError(failed, "IO_ERROR", "Impossible de demander la permission du microphone.");
            }
        }
    }

    @Override
    public void stopRecording(Callback<String> cb) {
        if (!isRecording || mediaRecorder == null) {
            notifyError(cb, "INVALID_INPUT", "Aucun enregistrement audio en cours.");
            return;
        }

        Context context = resolveAppContext();
        File recordedFile = currentAudioFile;
        MediaRecorder recorder = mediaRecorder;
        mediaRecorder = null;
        currentAudioFile = null;
        isRecording = false;

        try {
            recorder.stop();
        } catch (RuntimeException e) {
            Log.w(TAG, "Arrêt de l'enregistrement trop court ou échoué", e);
            releaseRecorderSafely(recorder);
            deleteFileQuietly(recordedFile);
            notifyError(cb, "INVALID_INPUT",
                    "Enregistrement trop court. Enregistrez au moins une seconde.");
            return;
        } finally {
            releaseRecorderSafely(recorder);
        }

        if (context == null || recordedFile == null || !recordedFile.exists() || recordedFile.length() == 0L) {
            deleteFileQuietly(recordedFile);
            notifyError(cb, "IO_ERROR", "Le fichier audio enregistré est vide ou introuvable.");
            return;
        }

        try {
            Uri contentUri = toContentUri(context, recordedFile);
            notifySuccess(cb, contentUri.toString());
        } catch (Exception e) {
            Log.e(TAG, "Erreur de génération de l'URI audio", e);
            notifyError(cb, "IO_ERROR", "Impossible de générer le lien de la note vocale.");
        }
    }

    @Override
    public void playAudio(String uri, Callback<Void> cb) {
        Context context = resolveAppContext();
        if (context == null) {
            notifyError(cb, "CANCELLED", "L'écran n'est plus actif pour lire l'audio.");
            return;
        }

        String cleanUri = trimToNull(uri);
        if (cleanUri == null) {
            notifyError(cb, "INVALID_INPUT", "Aucun lien audio valide à lire.");
            return;
        }

        if (isRecording) {
            notifyError(cb, "CONFLICT", "Arrêtez l'enregistrement avant de lancer une lecture.");
            return;
        }

        stopPlayback();

        MediaPlayer player = new MediaPlayer();
        mediaPlayer = player;
        activePlaybackCallback = cb;

        try {
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build());
            player.setDataSource(context, Uri.parse(cleanUri));

            player.setOnPreparedListener(mp -> {
                if (mediaPlayer == mp) {
                    mp.start();
                }
            });

            player.setOnCompletionListener(mp -> {
                Callback<Void> finishedCb = activePlaybackCallback;
                stopPlayback();
                notifySuccess(finishedCb, null);
            });

            player.setOnErrorListener((mp, what, extra) -> {
                Log.w(TAG, "Erreur MediaPlayer what=" + what + " extra=" + extra);
                Callback<Void> errorCb = activePlaybackCallback;
                stopPlayback();
                notifyError(errorCb, "IO_ERROR", "Impossible de lire cette note vocale.");
                return true;
            });

            player.prepareAsync();
        } catch (IOException | IllegalArgumentException | SecurityException | IllegalStateException e) {
            Log.w(TAG, "Échec d'ouverture du fichier audio : " + cleanUri, e);
            Callback<Void> errorCb = activePlaybackCallback;
            stopPlayback();
            notifyError(errorCb, "IO_ERROR", "Fichier audio introuvable ou illisible.");
        }
    }

    @Override
    public void stopPlayback() {
        activePlaybackCallback = null;
        if (mediaPlayer != null) {
            MediaPlayer player = mediaPlayer;
            mediaPlayer = null;
            try {
                if (player.isPlaying()) {
                    player.stop();
                }
            } catch (IllegalStateException ignored) {
                // Déjà arrêté
            }
            try {
                player.reset();
            } catch (IllegalStateException ignored) {
                // Ignorer si déjà libéré
            }
            player.release();
        }
    }

    @Override
    public void release() {
        stopPlayback();

        if (mediaRecorder != null) {
            MediaRecorder recorder = mediaRecorder;
            File incompleteFile = currentAudioFile;
            mediaRecorder = null;
            currentAudioFile = null;
            isRecording = false;
            try {
                recorder.stop();
            } catch (RuntimeException ignored) {
                // Arrêt forcé lors de la libération de l'écran
            }
            releaseRecorderSafely(recorder);
            deleteFileQuietly(incompleteFile);
        }

        deleteFileQuietly(pendingPhotoFile);
        pendingPhotoFile = null;
        pendingPhotoUri = null;
        pendingPhotoCallback = null;
        pendingRecordCallback = null;
    }

    private void handleCameraPermissionResult(Boolean isGranted) {
        Callback<String> cb = consumePendingPhotoCallback();
        if (!Boolean.TRUE.equals(isGranted)) {
            notifyError(cb, "PERMISSION_DENIED",
                    "Permission caméra refusée. Les autres fonctions restent disponibles.");
            return;
        }
        Context context = resolveAppContext();
        if (context == null) {
            notifyError(cb, "CANCELLED", "L'écran n'est plus actif pour ouvrir la caméra.");
            return;
        }
        launchCameraCapture(context, cb);
    }

    private void launchCameraCapture(@NonNull Context context, @Nullable Callback<String> cb) {
        File photoFile;
        Uri photoUri;
        try {
            photoFile = createMediaFile(context, PHOTOS_DIR, "photo_", ".jpg");
            photoUri = toContentUri(context, photoFile);
        } catch (Exception e) {
            Log.e(TAG, "Impossible de préparer le fichier photo", e);
            notifyError(cb, "IO_ERROR", "Impossible de créer le fichier image local.");
            return;
        }

        pendingPhotoCallback = cb;
        pendingPhotoFile = photoFile;
        pendingPhotoUri = photoUri;

        try {
            takePictureLauncher.launch(photoUri);
        } catch (Exception e) {
            Log.e(TAG, "Impossible d'ouvrir l'application caméra", e);
            Callback<String> failed = consumePendingPhotoCallback();
            deleteFileQuietly(photoFile);
            pendingPhotoFile = null;
            pendingPhotoUri = null;
            notifyError(failed, "IO_ERROR", "Aucune application caméra disponible sur cet appareil.");
        }
    }

    private void handleTakePictureResult(Boolean success) {
        Callback<String> cb = consumePendingPhotoCallback();
        File photoFile = pendingPhotoFile;
        Uri photoUri = pendingPhotoUri;
        pendingPhotoFile = null;
        pendingPhotoUri = null;

        if (!Boolean.TRUE.equals(success)) {
            deleteFileQuietly(photoFile);
            notifyError(cb, "CANCELLED", "Prise de photo annulée.");
            return;
        }

        if (photoFile == null || !photoFile.exists() || photoFile.length() == 0L || photoUri == null) {
            deleteFileQuietly(photoFile);
            notifyError(cb, "IO_ERROR", "La photo capturée est vide ou introuvable.");
            return;
        }

        notifySuccess(cb, photoUri.toString());
    }

    private void handleAudioPermissionResult(Boolean isGranted) {
        Callback<Void> cb = consumePendingRecordCallback();
        if (!Boolean.TRUE.equals(isGranted)) {
            notifyError(cb, "PERMISSION_DENIED",
                    "Permission microphone refusée. Les autres fonctions restent disponibles.");
            return;
        }
        Context context = resolveAppContext();
        if (context == null) {
            notifyError(cb, "CANCELLED", "L'écran n'est plus actif pour enregistrer.");
            return;
        }
        beginAudioRecording(context, cb);
    }

    private void beginAudioRecording(@NonNull Context context, @Nullable Callback<Void> cb) {
        stopPlayback();

        File audioFile;
        try {
            audioFile = createMediaFile(context, AUDIO_DIR, "note_", ".m4a");
        } catch (Exception e) {
            Log.e(TAG, "Impossible de créer le fichier audio", e);
            notifyError(cb, "IO_ERROR", "Impossible de créer le fichier audio local.");
            return;
        }

        MediaRecorder recorder = createMediaRecorder(context);
        try {
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioEncodingBitRate(AUDIO_BIT_RATE);
            recorder.setAudioSamplingRate(AUDIO_SAMPLE_RATE);
            recorder.setOutputFile(audioFile.getAbsolutePath());
            recorder.prepare();
            recorder.start();

            mediaRecorder = recorder;
            currentAudioFile = audioFile;
            isRecording = true;
            notifySuccess(cb, null);
        } catch (IOException | RuntimeException e) {
            Log.e(TAG, "Échec du démarrage de MediaRecorder", e);
            releaseRecorderSafely(recorder);
            deleteFileQuietly(audioFile);
            notifyError(cb, "IO_ERROR", "Impossible de démarrer l'enregistrement audio.");
        }
    }

    @NonNull
    @SuppressWarnings("deprecation")
    private MediaRecorder createMediaRecorder(@NonNull Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return new MediaRecorder(context);
        }
        return new MediaRecorder();
    }

    private void releaseRecorderSafely(@NonNull MediaRecorder recorder) {
        try {
            recorder.reset();
        } catch (RuntimeException ignored) {
            // Ignorer si déjà libéré
        }
        recorder.release();
    }

    @NonNull
    private File createMediaFile(@NonNull Context context,
                                 @NonNull String subDir,
                                 @NonNull String prefix,
                                 @NonNull String extension) throws IOException {
        File dir = new File(context.getFilesDir(), subDir);
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("Impossible de créer le dossier : " + dir.getAbsolutePath());
        }
        String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        String shortId = UUID.randomUUID().toString().substring(0, 8);
        File file = new File(dir, prefix + timestamp + "_" + shortId + extension);
        if (!file.exists() && !file.createNewFile()) {
            throw new IOException("Impossible de créer le fichier : " + file.getAbsolutePath());
        }
        return file;
    }

    @NonNull
    private Uri toContentUri(@NonNull Context context, @NonNull File file) {
        return FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", file);
    }

    private boolean hasPermission(@NonNull Context context, @NonNull String permission) {
        return ContextCompat.checkSelfPermission(context, permission)
                == PackageManager.PERMISSION_GRANTED;
    }

    @Nullable
    private Context resolveAppContext() {
        if (activityHost != null) {
            return activityHost.getApplicationContext();
        }
        if (fragmentHost != null) {
            Context ctx = fragmentHost.getContext();
            if (ctx != null) {
                return ctx.getApplicationContext();
            }
        }
        return null;
    }

    @Nullable
    private Callback<String> consumePendingPhotoCallback() {
        Callback<String> cb = pendingPhotoCallback;
        pendingPhotoCallback = null;
        return cb;
    }

    @Nullable
    private Callback<Void> consumePendingRecordCallback() {
        Callback<Void> cb = pendingRecordCallback;
        pendingRecordCallback = null;
        return cb;
    }

    private void deleteFileQuietly(@Nullable File file) {
        if (file != null && file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    @Nullable
    private String trimToNull(@Nullable String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private <T> void notifySuccess(@Nullable Callback<T> cb, @Nullable T result) {
        if (cb == null) return;
        mainHandler.post(() -> cb.onSuccess(result));
    }

    private <T> void notifyError(@Nullable Callback<T> cb,
                                 @NonNull String code,
                                 @NonNull String message) {
        if (cb == null) return;
        mainHandler.post(() -> cb.onError(code, message));
    }
}
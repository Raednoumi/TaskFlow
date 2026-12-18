package com.isg.taskflow.service.sync;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Data;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

/**
 * Tâche exécutée en arrière-plan par WorkManager pour synchroniser Room <-> Firestore.
 */
public class SyncWorker extends Worker {

    private static final String TAG = "TaskFlowSyncWorker";
    private static final int MAX_RETRY_ATTEMPTS = 5;

    public static final String KEY_SUMMARY = "summary";
    public static final String KEY_PUSHED = "pushed";
    public static final String KEY_PULLED = "pulled";
    public static final String KEY_FAILED = "failed";
    public static final String KEY_REMAINING = "remaining";

    public SyncWorker(@NonNull Context context, @NonNull WorkerParameters workerParams) {
        super(context, workerParams);
    }

    @NonNull
    @Override
    public Result doWork() {
        Log.i(TAG, "Démarrage de la synchronisation (tentative " + (getRunAttemptCount() + 1) + ")");

        SyncEngine engine = new SyncEngine(getApplicationContext());
        try {
            SyncEngine.SyncResult result = engine.syncBlocking();

            Data output = new Data.Builder()
                    .putString(KEY_SUMMARY, result.message != null ? result.message : "")
                    .putInt(KEY_PUSHED, result.pushedCount)
                    .putInt(KEY_PULLED, result.pulledCount)
                    .putInt(KEY_FAILED, result.failedCount)
                    .putInt(KEY_REMAINING, result.remainingPendingCount)
                    .build();

            if (result.failedCount > 0 || result.remainingPendingCount > 0) {
                Log.w(TAG, "Synchronisation partielle : " + result.message);
                if (getRunAttemptCount() + 1 < MAX_RETRY_ATTEMPTS) {
                    return Result.retry();
                }
                return Result.failure(output);
            }

            Log.i(TAG, "Synchronisation terminée : " + result.message);
            return Result.success(output);

        } catch (SyncEngine.SyncException e) {
            if ("AUTH_REQUIRED".equals(e.code)) {
                Log.i(TAG, "Aucun utilisateur connecté : synchronisation ignorée.");
                Data output = new Data.Builder()
                        .putString(KEY_SUMMARY, "Aucun utilisateur connecté.")
                        .build();
                return Result.success(output);
            }

            Log.w(TAG, "Échec synchronisation (" + e.code + ") : " + e.getMessage());
            if (getRunAttemptCount() + 1 < MAX_RETRY_ATTEMPTS) {
                return Result.retry();
            }
            Data output = new Data.Builder()
                    .putString(KEY_SUMMARY, e.getMessage() != null ? e.getMessage() : "Erreur de synchronisation.")
                    .build();
            return Result.failure(output);

        } catch (RuntimeException e) {
            Log.e(TAG, "Erreur inattendue dans SyncWorker", e);
            if (getRunAttemptCount() + 1 < MAX_RETRY_ATTEMPTS) {
                return Result.retry();
            }
            Data output = new Data.Builder()
                    .putString(KEY_SUMMARY, "Erreur inattendue : " + e.getMessage())
                    .build();
            return Result.failure(output);
        }
    }
}
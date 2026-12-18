package com.isg.taskflow.service.sync;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.BackoffPolicy;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import java.util.concurrent.TimeUnit;

/**
 * Planifie l'exécution de SyncWorker via WorkManager.
 */
public final class SyncScheduler {

    public static final String UNIQUE_ONE_TIME_WORK = "taskflow_sync_now";
    public static final String UNIQUE_PERIODIC_WORK = "taskflow_sync_periodic";
    public static final String TAG_SYNC = "taskflow_sync";

    private static final long PERIODIC_INTERVAL_MINUTES = 15L;
    private static final long BACKOFF_DELAY_SECONDS = 15L;

    private SyncScheduler() {
    }

    private static Constraints networkConstraints() {
        return new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();
    }

    /**
     * Planifie une synchronisation dès que le réseau est disponible.
     * Utilise KEEP pour éviter d'empiler plusieurs jobs lors d'éditions successives hors ligne.
     */
    public static void enqueuePendingSync(@NonNull Context context) {
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(SyncWorker.class)
                .setConstraints(networkConstraints())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_DELAY_SECONDS, TimeUnit.SECONDS)
                .addTag(TAG_SYNC)
                .build();

        WorkManager.getInstance(context.getApplicationContext())
                .enqueueUniqueWork(UNIQUE_ONE_TIME_WORK, ExistingWorkPolicy.KEEP, request);
    }

    /**
     * Lance ou replanifie immédiatement une synchronisation (remplace une attente en backoff).
     */
    public static void enqueueImmediateSync(@NonNull Context context) {
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(SyncWorker.class)
                .setConstraints(networkConstraints())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_DELAY_SECONDS, TimeUnit.SECONDS)
                .addTag(TAG_SYNC)
                .build();

        WorkManager.getInstance(context.getApplicationContext())
                .enqueueUniqueWork(UNIQUE_ONE_TIME_WORK, ExistingWorkPolicy.REPLACE, request);
    }

    /**
     * Planifie une synchronisation périodique (intervalle minimal Android : 15 minutes).
     */
    public static void schedulePeriodicSync(@NonNull Context context) {
        PeriodicWorkRequest periodicRequest =
                new PeriodicWorkRequest.Builder(SyncWorker.class, PERIODIC_INTERVAL_MINUTES, TimeUnit.MINUTES)
                        .setConstraints(networkConstraints())
                        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_DELAY_SECONDS, TimeUnit.SECONDS)
                        .addTag(TAG_SYNC)
                        .build();

        WorkManager.getInstance(context.getApplicationContext())
                .enqueueUniquePeriodicWork(
                        UNIQUE_PERIODIC_WORK,
                        ExistingPeriodicWorkPolicy.KEEP,
                        periodicRequest
                );
    }

    /**
     * Annule les travaux de synchronisation en attente (utile lors de la déconnexion).
     */
    public static void cancelAllSyncWork(@NonNull Context context) {
        WorkManager wm = WorkManager.getInstance(context.getApplicationContext());
        wm.cancelUniqueWork(UNIQUE_ONE_TIME_WORK);
        wm.cancelUniqueWork(UNIQUE_PERIODIC_WORK);
    }
}
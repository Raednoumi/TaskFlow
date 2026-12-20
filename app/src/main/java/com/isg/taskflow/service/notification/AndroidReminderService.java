package com.isg.taskflow.service.notification;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.contract.ReminderService;
import com.isg.taskflow.core.model.Task;
import com.isg.taskflow.data.local.AppDatabase;
import com.isg.taskflow.data.local.DatabaseProvider;
import com.isg.taskflow.data.local.entity.TaskEntity;
import com.isg.taskflow.data.local.entity.UserEntity;

import java.util.HashSet;
import java.util.Set;

/**
 * Implémentation réelle de ReminderService basée sur AlarmManager et NotificationCompat.
 */
public class AndroidReminderService implements ReminderService {

    private static final String TAG = "TaskFlowReminder";
    private static final String PREFS_NAME = "s2_reminders_prefs";
    private static final String KEY_PREFIX_TASKS = "scheduled_tasks_";
    private static final String ANONYMOUS_UID = "anonymous";

    private final Context appContext;
    private final AppDatabase db;
    private final AlarmManager alarmManager;
    private final Handler mainHandler;

    public AndroidReminderService(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
        this.db = DatabaseProvider.getDatabase(this.appContext);
        this.alarmManager = (AlarmManager) this.appContext.getSystemService(Context.ALARM_SERVICE);
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    @Override
    public void schedule(Task task, Callback<Void> cb) {
        if (task == null) {
            notifyError(cb, "INVALID_INPUT", "Les données de la tâche sont obligatoires.");
            return;
        }

        final String cleanTaskId = trimToNull(task.id);
        if (cleanTaskId == null) {
            notifyError(cb, "INVALID_INPUT", "Identifiant de tâche invalide.");
            return;
        }

        if (task.deleted || "COMPLETED".equals(task.status)) {
            cancelAlarmInternal(cleanTaskId, resolveUserId(task.userId));
            notifyError(cb, "INVALID_INPUT",
                    "Impossible de programmer un rappel pour une tâche supprimée ou terminée.");
            return;
        }

        if (task.reminderAt == null || task.reminderAt <= System.currentTimeMillis()) {
            notifyError(cb, "INVALID_INPUT", "La date du rappel doit être dans le futur.");
            return;
        }

        if (!NotificationHelper.hasRuntimePermission(appContext)) {
            notifyError(cb, "PERMISSION_DENIED",
                    "Autorisation de notification refusée (POST_NOTIFICATIONS).");
            return;
        }

        if (!NotificationHelper.areSystemNotificationsEnabled(appContext)) {
            notifyError(cb, "PERMISSION_DENIED",
                    "Les notifications sont désactivées pour TaskFlow dans les paramètres Android.");
            return;
        }

        if (alarmManager == null) {
            notifyError(cb, "IO_ERROR", "Le service d'alarme Android est indisponible.");
            return;
        }

        final String effectiveUid = resolveUserId(task.userId);
        final long triggerAt = task.reminderAt;
        final String title = trimToNull(task.title) != null ? task.title.trim() : "Tâche à réaliser";
        final String description = task.description != null ? task.description.trim() : "";

        DatabaseProvider.getExecutor().execute(() -> {
            if (!ANONYMOUS_UID.equals(effectiveUid)) {
                UserEntity user = db.userDao().getUserById(effectiveUid);
                if (user != null && !user.notificationsEnabled) {
                    cancelAlarmInternal(cleanTaskId, effectiveUid);
                    notifyError(cb, "CANCELLED",
                            "Les notifications sont désactivées dans votre profil.");
                    return;
                }
            }

            try {
                NotificationHelper.ensureChannels(appContext);

                Intent intent = buildReminderIntent(appContext, cleanTaskId);
                intent.putExtra(ReminderReceiver.EXTRA_TASK_ID, cleanTaskId);
                intent.putExtra(ReminderReceiver.EXTRA_USER_ID, effectiveUid);
                intent.putExtra(ReminderReceiver.EXTRA_TASK_TITLE, title);
                intent.putExtra(ReminderReceiver.EXTRA_TASK_DESCRIPTION, description);

                PendingIntent pendingIntent = PendingIntent.getBroadcast(
                        appContext,
                        0,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                );

                // Remplace explicitement tout rappel précédent pour cette tâche
                alarmManager.cancel(pendingIntent);

                boolean scheduledExact = scheduleAlarmSafely(triggerAt, pendingIntent);
                trackScheduledTask(appContext, effectiveUid, cleanTaskId);

                if (!scheduledExact) {
                    Log.w(TAG, "Alarme programmée en mode approximatif (exact alarm non autorisée).");
                }
                notifySuccess(cb, null);
            } catch (SecurityException e) {
                Log.w(TAG, "SecurityException lors de la programmation du rappel", e);
                notifyError(cb, "PERMISSION_DENIED",
                        "Permission refusée pour programmer le rappel.");
            } catch (Exception e) {
                Log.e(TAG, "Erreur lors de la programmation du rappel", e);
                notifyError(cb, "IO_ERROR",
                        "Erreur lors de la programmation du rappel.");
            }
        });
    }

    @Override
    public void cancel(String taskId, Callback<Void> cb) {
        final String cleanTaskId = trimToNull(taskId);
        if (cleanTaskId == null) {
            notifyError(cb, "INVALID_INPUT", "Identifiant de tâche invalide.");
            return;
        }

        if (alarmManager == null) {
            notifyError(cb, "IO_ERROR", "Le service d'alarme Android est indisponible.");
            return;
        }

        DatabaseProvider.getExecutor().execute(() -> {
            String currentUid = getCurrentFirebaseUid();
            cancelAlarmInternal(cleanTaskId, currentUid != null ? currentUid : ANONYMOUS_UID);
            if (currentUid != null) {
                untrackScheduledTask(appContext, ANONYMOUS_UID, cleanTaskId);
            }
            notifySuccess(cb, null);
        });
    }

    @Override
    public void notifyFocusEnd(String taskId, Callback<Void> cb) {
        if (!NotificationHelper.hasRuntimePermission(appContext)) {
            notifyError(cb, "PERMISSION_DENIED",
                    "Autorisation de notification refusée (POST_NOTIFICATIONS).");
            return;
        }

        if (!NotificationHelper.areSystemNotificationsEnabled(appContext)) {
            notifyError(cb, "PERMISSION_DENIED",
                    "Les notifications sont désactivées pour TaskFlow dans les paramètres Android.");
            return;
        }

        final String cleanTaskId = trimToNull(taskId);
        final String currentUid = getCurrentFirebaseUid();

        DatabaseProvider.getExecutor().execute(() -> {
            String taskTitle = null;
            if (currentUid != null) {
                UserEntity user = db.userDao().getUserById(currentUid);
                if (user != null && !user.notificationsEnabled) {
                    notifyError(cb, "CANCELLED",
                            "Les notifications sont désactivées dans votre profil.");
                    return;
                }
                if (cleanTaskId != null) {
                    TaskEntity task = db.taskDao().getTaskByIdForUserRaw(cleanTaskId, currentUid);
                    if (task != null) {
                        taskTitle = task.title;
                    }
                }
            }

            NotificationHelper.showFocusEnd(appContext, cleanTaskId, taskTitle);
            notifySuccess(cb, null);
        });
    }

    /**
     * Annule tous les rappels enregistrés pour un compte donné (utile lors de la déconnexion).
     */
    public void cancelAllForUser(@NonNull String userId) {
        if (alarmManager == null) {
            return;
        }
        SharedPreferences prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String key = KEY_PREFIX_TASKS + userId;
        Set<String> saved = prefs.getStringSet(key, null);
        if (saved != null) {
            for (String taskId : new HashSet<>(saved)) {
                cancelPendingIntentOnly(taskId);
            }
            prefs.edit().remove(key).apply();
        }
    }

    private boolean scheduleAlarmSafely(long triggerAt, @NonNull PendingIntent pendingIntent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent);
                return true;
            }
            alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent);
            return false;
        }
        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent);
        return true;
    }

    private void cancelAlarmInternal(@NonNull String taskId, @Nullable String userId) {
        cancelPendingIntentOnly(taskId);
        untrackScheduledTask(appContext, userId, taskId);
    }

    private void cancelPendingIntentOnly(@NonNull String taskId) {
        if (alarmManager == null) {
            return;
        }
        Intent intent = buildReminderIntent(appContext, taskId);
        PendingIntent existing = PendingIntent.getBroadcast(
                appContext,
                0,
                intent,
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE
        );
        if (existing != null) {
            alarmManager.cancel(existing);
            existing.cancel();
        }
    }

    private static Intent buildReminderIntent(@NonNull Context context, @NonNull String taskId) {
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ReminderReceiver.ACTION_TASK_REMINDER);
        intent.setData(Uri.parse("taskflow://reminder/" + Uri.encode(taskId)));
        return intent;
    }

    private static void trackScheduledTask(@NonNull Context context,
                                           @NonNull String userId,
                                           @NonNull String taskId) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String key = KEY_PREFIX_TASKS + userId;
        Set<String> updated = new HashSet<>(prefs.getStringSet(key, new HashSet<>()));
        updated.add(taskId);
        prefs.edit().putStringSet(key, updated).apply();
    }

    static void untrackScheduledTask(@NonNull Context context,
                                     @Nullable String userId,
                                     @NonNull String taskId) {
        if (userId == null || userId.trim().isEmpty()) {
            return;
        }
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String key = KEY_PREFIX_TASKS + userId;
        Set<String> current = prefs.getStringSet(key, null);
        if (current == null || !current.contains(taskId)) {
            return;
        }
        Set<String> updated = new HashSet<>(current);
        updated.remove(taskId);
        prefs.edit().putStringSet(key, updated).apply();
    }

    @NonNull
    private String resolveUserId(@Nullable String taskUserId) {
        String clean = trimToNull(taskUserId);
        if (clean != null) {
            return clean;
        }
        String fbUid = getCurrentFirebaseUid();
        return fbUid != null ? fbUid : ANONYMOUS_UID;
    }

    @Nullable
    private String getCurrentFirebaseUid() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user != null ? user.getUid() : null;
    }

    @Nullable
    private String trimToNull(@Nullable String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void notifySuccess(@Nullable Callback<Void> cb, @Nullable Void value) {
        if (cb == null) return;
        mainHandler.post(() -> cb.onSuccess(value));
    }

    private void notifyError(@Nullable Callback<Void> cb,
                             @NonNull String code,
                             @NonNull String message) {
        if (cb == null) return;
        mainHandler.post(() -> cb.onError(code, message));
    }
}
package com.isg.taskflow.service.notification;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

/**
 * Gère les canaux Android et l'affichage des notifications locales TaskFlow.
 */
public final class NotificationHelper {

    private static final String TAG = "TaskFlowNotif";
    public static final String CHANNEL_REMINDERS = "taskflow_reminders";
    public static final String CHANNEL_FOCUS = "taskflow_focus";

    private NotificationHelper() {
    }

    public static void ensureChannels(@NonNull Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager == null) {
                return;
            }

            NotificationChannel remindersChannel = new NotificationChannel(
                    CHANNEL_REMINDERS,
                    "Rappels de tâches",
                    NotificationManager.IMPORTANCE_HIGH
            );
            remindersChannel.setDescription("Alertes programmées pour vos tâches à venir.");
            remindersChannel.enableVibration(true);

            NotificationChannel focusChannel = new NotificationChannel(
                    CHANNEL_FOCUS,
                    "Sessions Focus",
                    NotificationManager.IMPORTANCE_HIGH
            );
            focusChannel.setDescription("Alertes à la fin d'une session Pomodoro.");
            focusChannel.enableVibration(true);

            manager.createNotificationChannel(remindersChannel);
            manager.createNotificationChannel(focusChannel);
        }
    }

    public static boolean hasRuntimePermission(@NonNull Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    public static boolean areSystemNotificationsEnabled(@NonNull Context context) {
        return NotificationManagerCompat.from(context).areNotificationsEnabled();
    }

    public static void showTaskReminder(@NonNull Context context,
                                        @NonNull String taskId,
                                        @NonNull String title,
                                        @Nullable String description) {
        if (!hasRuntimePermission(context) || !areSystemNotificationsEnabled(context)) {
            Log.w(TAG, "Notification ignorée : autorisation refusée ou désactivée.");
            return;
        }

        ensureChannels(context);
        int notificationId = reminderNotificationId(taskId);

        String body = (description != null && !description.trim().isEmpty())
                ? description.trim()
                : "Il est temps de travailler sur cette tâche.";

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_REMINDERS)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("Rappel : " + title)
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true);

        PendingIntent launchIntent = buildLaunchPendingIntent(context, notificationId);
        if (launchIntent != null) {
            builder.setContentIntent(launchIntent);
        }

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build());
        } catch (SecurityException e) {
            Log.w(TAG, "SecurityException lors de l'affichage du rappel", e);
        }
    }

    public static void showFocusEnd(@NonNull Context context,
                                    @Nullable String taskId,
                                    @Nullable String taskTitle) {
        if (!hasRuntimePermission(context) || !areSystemNotificationsEnabled(context)) {
            Log.w(TAG, "Notification Focus ignorée : autorisation refusée ou désactivée.");
            return;
        }

        ensureChannels(context);
        int notificationId = focusNotificationId(taskId);

        String body = (taskTitle != null && !taskTitle.trim().isEmpty())
                ? "Bravo ! Vous avez terminé une session Focus sur « " + taskTitle.trim() + " »."
                : "Bravo ! Votre session de concentration est terminée. Prenez une pause.";

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_FOCUS)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("Session Pomodoro terminée")
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setAutoCancel(true);

        PendingIntent launchIntent = buildLaunchPendingIntent(context, notificationId);
        if (launchIntent != null) {
            builder.setContentIntent(launchIntent);
        }

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build());
        } catch (SecurityException e) {
            Log.w(TAG, "SecurityException lors de l'affichage de la notification Focus", e);
        }
    }

    @Nullable
    private static PendingIntent buildLaunchPendingIntent(@NonNull Context context, int requestCode) {
        Intent launch = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
        if (launch == null) {
            return null;
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(
                context,
                requestCode,
                launch,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    private static int reminderNotificationId(@NonNull String taskId) {
        return (taskId.hashCode() & 0x1FFFFFFF) + 1000;
    }

    private static int focusNotificationId(@Nullable String taskId) {
        String key = (taskId != null && !taskId.trim().isEmpty()) ? taskId : "focus";
        return (key.hashCode() & 0x1FFFFFFF) + 1_000_000_000;
    }
}
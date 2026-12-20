package com.isg.taskflow.service.notification;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.isg.taskflow.data.local.AppDatabase;
import com.isg.taskflow.data.local.DatabaseProvider;
import com.isg.taskflow.data.local.entity.TaskEntity;
import com.isg.taskflow.data.local.entity.UserEntity;

/**
 * Récepteur déclenché par AlarmManager à l'heure exacte (ou approchée) du rappel.
 */
public class ReminderReceiver extends BroadcastReceiver {

    public static final String ACTION_TASK_REMINDER = "com.isg.taskflow.ACTION_TASK_REMINDER";
    public static final String EXTRA_TASK_ID = "extra_task_id";
    public static final String EXTRA_USER_ID = "extra_user_id";
    public static final String EXTRA_TASK_TITLE = "extra_task_title";
    public static final String EXTRA_TASK_DESCRIPTION = "extra_task_description";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) {
            return;
        }

        final String taskId = intent.getStringExtra(EXTRA_TASK_ID);
        if (taskId == null || taskId.trim().isEmpty()) {
            return;
        }

        final String userId = intent.getStringExtra(EXTRA_USER_ID);
        final String fallbackTitle = intent.getStringExtra(EXTRA_TASK_TITLE);
        final String fallbackDesc = intent.getStringExtra(EXTRA_TASK_DESCRIPTION);

        final Context appContext = context.getApplicationContext();
        final PendingResult pendingResult = goAsync();

        DatabaseProvider.getExecutor().execute(() -> {
            try {
                AndroidReminderService.untrackScheduledTask(appContext, userId, taskId);

                AppDatabase db = DatabaseProvider.getDatabase(appContext);
                String titleToShow = (fallbackTitle != null && !fallbackTitle.trim().isEmpty())
                        ? fallbackTitle.trim()
                        : "Tâche à réaliser";
                String descToShow = fallbackDesc;

                if (userId != null && !userId.trim().isEmpty() && !"anonymous".equals(userId)) {
                    UserEntity user = db.userDao().getUserById(userId);
                    if (user != null && !user.notificationsEnabled) {
                        return;
                    }

                    TaskEntity task = db.taskDao().getTaskByIdForUserRaw(taskId, userId);
                    if (task != null) {
                        // Ne pas notifier une tâche supprimée ou déjà terminée
                        if (task.deleted || "COMPLETED".equals(task.status)) {
                            return;
                        }
                        if (task.title != null && !task.title.trim().isEmpty()) {
                            titleToShow = task.title.trim();
                        }
                        descToShow = task.description;
                    }
                }

                NotificationHelper.showTaskReminder(appContext, taskId, titleToShow, descToShow);
            } finally {
                pendingResult.finish();
            }
        });
    }
}
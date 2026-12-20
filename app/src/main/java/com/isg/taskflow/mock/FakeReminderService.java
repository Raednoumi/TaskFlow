package com.isg.taskflow.mock;

import android.util.Log;
import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.contract.ReminderService;
import com.isg.taskflow.core.model.Task;

public final class FakeReminderService implements ReminderService {
    private final FakeTaskRepository tasks;

    public FakeReminderService(FakeTaskRepository tasks) {
        this.tasks = tasks;
    }

    @Override
    public void schedule(Task task, Callback<Void> cb) {
        String id = task == null ? null : task.id;
        Long time = task == null ? null : task.reminderAt;
        tasks.users.run(cb, () -> {
            if (id == null || id.trim().isEmpty()) {
                cb.onError("INVALID_INPUT", "Simulation : identifiant manquant.");
                return;
            }
            Task stored = tasks.findTaskById(id);
            if (stored == null) {
                cb.onError("NOT_FOUND", "Simulation : tâche introuvable.");
                return;
            }
            if ("COMPLETED".equals(stored.status) || time == null
                    || time <= System.currentTimeMillis()) {
                tasks.users.reminders.remove(id);
                cb.onError("INVALID_INPUT", "Simulation : choisissez un rappel futur pour une tâche active.");
                return;
            }
            if (!tasks.users.notificationsEnabled()) {
                cb.onError("PERMISSION_DENIED", "Simulation : notifications désactivées.");
                return;
            }
            tasks.users.reminders.put(id, time);
            Log.i("TaskFlowMock", "Simulation : rappel enregistré en mémoire.");
            cb.onSuccess(null);
        });
    }

    @Override
    public void cancel(String taskId, Callback<Void> cb) {
        tasks.users.run(cb, () -> {
            if (taskId == null || taskId.trim().isEmpty()) {
                cb.onError("INVALID_INPUT", "Simulation : identifiant manquant.");
                return;
            }
            tasks.users.reminders.remove(taskId);
            Log.i("TaskFlowMock", "Simulation : rappel annulé.");
            cb.onSuccess(null);
        });
    }

    @Override
    public void notifyFocusEnd(String taskId, Callback<Void> cb) {
        tasks.users.run(cb, () -> {
            if (tasks.findTaskById(taskId) == null) {
                cb.onError("NOT_FOUND", "Simulation : tâche introuvable.");
            } else if (!tasks.users.notificationsEnabled()) {
                cb.onError("PERMISSION_DENIED", "Simulation : notifications désactivées.");
            } else {
                Log.i("TaskFlowMock", "Simulation : séance terminée, aucune notification réelle.");
                cb.onSuccess(null);
            }
        });
    }
}

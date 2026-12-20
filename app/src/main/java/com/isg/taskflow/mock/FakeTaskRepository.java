package com.isg.taskflow.mock;

import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.contract.TaskRepository;
import com.isg.taskflow.core.model.Task;
import java.util.ArrayList;
import java.util.List;

public final class FakeTaskRepository implements TaskRepository {
    private final ArrayList<Task> tasks = new ArrayList<>();
    final FakeUserRepository users;

    public FakeTaskRepository() {
        this(new FakeUserRepository());
    }

    public FakeTaskRepository(FakeUserRepository users) {
        this.users = users;
    }

    @Override
    public void getAllTasks(Callback<List<Task>> cb) {
        users.run(cb, () -> {
            List<Task> result = new ArrayList<>();
            for (Task task : tasks) {
                if (!task.deleted && users.userId().equals(task.userId)) {
                    result.add(copyTask(task));
                }
            }
            cb.onSuccess(result);
        });
    }

    @Override
    public void getTaskById(String taskId, Callback<Task> cb) {
        users.run(cb, () -> {
            Task task = findTaskById(taskId);
            if (task == null) cb.onError("NOT_FOUND", "Tâche introuvable.");
            else cb.onSuccess(copyTask(task));
        });
    }

    @Override
    public void addTask(Task task, Callback<Task> cb) {
        Task next = task == null ? null : copyTask(task);
        users.run(cb, () -> {
            if (!isValidTask(next)) {
                cb.onError("INVALID_INPUT", "Les informations de la tâche sont invalides.");
                return;
            }
            for (Task existing : tasks) {
                if (existing.id.equals(next.id)) {
                    cb.onError("CONFLICT", "Cet identifiant est déjà utilisé.");
                    return;
                }
            }
            normalizeTask(next);
            next.userId = users.userId();
            next.createdAt = System.currentTimeMillis();
            next.updatedAt = next.createdAt;
            next.focusedMinutes = 0;
            next.deleted = false;
            tasks.add(next);
            cb.onSuccess(copyTask(next));
        });
    }

    @Override
    public void updateTask(Task task, Callback<Task> cb) {
        Task next = task == null ? null : copyTask(task);
        users.run(cb, () -> {
            if (next == null) {
                cb.onError("INVALID_INPUT", "Tâche invalide.");
                return;
            }
            Task existing = findTaskById(next.id);
            if (existing == null) {
                cb.onError("NOT_FOUND", "Tâche introuvable.");
                return;
            }
            if (!isValidTask(next)) {
                cb.onError("INVALID_INPUT", "Les informations de la tâche sont invalides.");
                return;
            }
            normalizeTask(next);
            next.userId = existing.userId;
            next.createdAt = existing.createdAt;
            next.focusedMinutes = existing.focusedMinutes;
            next.updatedAt = System.currentTimeMillis();
            next.deleted = false;
            tasks.set(tasks.indexOf(existing), next);
            if ("COMPLETED".equals(next.status) || next.reminderAt == null
                    || next.reminderAt <= System.currentTimeMillis()) {
                users.reminders.remove(next.id);
            }
            cb.onSuccess(copyTask(next));
        });
    }

    @Override
    public void deleteTask(String taskId, Callback<Void> cb) {
        users.run(cb, () -> {
            Task task = findTaskById(taskId);
            if (task == null) {
                cb.onError("NOT_FOUND", "Tâche introuvable.");
                return;
            }
            task.deleted = true;
            task.updatedAt = System.currentTimeMillis();
            users.reminders.remove(taskId);
            cb.onSuccess(null);
        });
    }

    // Internal access only, inside users.run(). Screens always receive copies.
    Task findTaskById(String taskId) {
        for (Task task : tasks) {
            if (task.id.equals(taskId) && users.userId().equals(task.userId)
                    && !task.deleted) return task;
        }
        return null;
    }

    private boolean blank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private boolean isValidTask(Task task) {
        if (task == null || blank(task.id) || blank(task.title) || task.dueAt <= 0
                || task.estimatedMinutes < 0 || task.focusedMinutes < 0) return false;
        if ((task.latitude == null) != (task.longitude == null)) return false;
        if (!blank(task.priority) && !"HIGH".equals(task.priority)
                && !"MEDIUM".equals(task.priority) && !"LOW".equals(task.priority)) return false;
        return blank(task.status) || "TODO".equals(task.status)
                || "IN_PROGRESS".equals(task.status) || "COMPLETED".equals(task.status);
    }

    private void normalizeTask(Task task) {
        task.title = task.title.trim();
        if (task.description == null) task.description = "";
        if (blank(task.category)) task.category = "Général";
        if (blank(task.priority)) task.priority = "MEDIUM";
        if (blank(task.status)) task.status = "TODO";
    }

    private Task copyTask(Task original) {
        Task copy = new Task();
        copy.id = original.id;
        copy.userId = original.userId;
        copy.title = original.title;
        copy.description = original.description;
        copy.category = original.category;
        copy.priority = original.priority;
        copy.status = original.status;
        copy.createdAt = original.createdAt;
        copy.updatedAt = original.updatedAt;
        copy.dueAt = original.dueAt;
        copy.estimatedMinutes = original.estimatedMinutes;
        copy.focusedMinutes = original.focusedMinutes;
        copy.latitude = original.latitude;
        copy.longitude = original.longitude;
        copy.locationName = original.locationName;
        copy.photoUri = original.photoUri;
        copy.audioUri = original.audioUri;
        copy.reminderAt = original.reminderAt;
        copy.deleted = original.deleted;
        return copy;
    }
}

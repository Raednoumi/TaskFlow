package com.isg.taskflow.data.repository;

import android.content.Context;
import android.database.sqlite.SQLiteConstraintException;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.contract.TaskRepository;
import com.isg.taskflow.core.model.Task;
import com.isg.taskflow.data.local.AppDatabase;
import com.isg.taskflow.data.local.DatabaseProvider;
import com.isg.taskflow.data.local.EntityMapper;
import com.isg.taskflow.data.local.entity.TaskEntity;
import com.isg.taskflow.service.sync.SyncScheduler;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class RealTaskRepository implements TaskRepository {

    private static final String SYNC_PENDING = "PENDING";
    private static final String ENTITY_TASK = "TASK";

    private final Context appContext;
    private final AppDatabase db;
    private final Handler mainHandler;

    public RealTaskRepository(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
        this.db = DatabaseProvider.getDatabase(this.appContext);
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    @Override
    public void getAllTasks(Callback<List<Task>> cb) {
        String activeUid = getCurrentUid();
        if (activeUid == null) {
            notifyError(cb, "AUTH_REQUIRED", "Vous devez être connecté pour consulter vos tâches.");
            return;
        }

        DatabaseProvider.getExecutor().execute(() -> {
            try {
                List<TaskEntity> entities = db.taskDao().getActiveTasksByUser(activeUid);
                List<Task> copies = new ArrayList<>(entities.size());
                for (TaskEntity entity : entities) {
                    copies.add(EntityMapper.toDomain(entity));
                }
                notifySuccess(cb, copies);
            } catch (Exception e) {
                notifyError(cb, "IO_ERROR", "Erreur lors de la lecture locale des tâches.");
            }
        });
    }

    @Override
    public void getTaskById(String taskId, Callback<Task> cb) {
        String activeUid = getCurrentUid();
        if (activeUid == null) {
            notifyError(cb, "AUTH_REQUIRED", "Vous devez être connecté pour consulter cette tâche.");
            return;
        }

        String cleanId = trimToNull(taskId);
        if (cleanId == null) {
            notifyError(cb, "INVALID_INPUT", "Identifiant de tâche invalide.");
            return;
        }

        DatabaseProvider.getExecutor().execute(() -> {
            try {
                TaskEntity entity = db.taskDao().getActiveTaskById(cleanId, activeUid);
                if (entity == null) {
                    notifyError(cb, "NOT_FOUND", "Tâche introuvable ou supprimée.");
                    return;
                }
                notifySuccess(cb, EntityMapper.toDomain(entity));
            } catch (Exception e) {
                notifyError(cb, "IO_ERROR", "Erreur lors de la recherche locale de la tâche.");
            }
        });
    }

    @Override
    public void addTask(Task task, Callback<Task> cb) {
        String activeUid = getCurrentUid();
        if (activeUid == null) {
            notifyError(cb, "AUTH_REQUIRED", "Vous devez être connecté pour ajouter une tâche.");
            return;
        }

        String[] validationError = new String[2];
        TaskEntity prepared = validateAndBuildNewTask(task, activeUid, validationError);
        if (prepared == null) {
            notifyError(cb, validationError[0], validationError[1]);
            return;
        }

        DatabaseProvider.getExecutor().execute(() -> {
            boolean[] conflict = new boolean[1];
            try {
                db.runInTransaction(() -> {
                    if (db.taskDao().getTaskByIdRaw(prepared.id) != null) {
                        conflict[0] = true;
                        return;
                    }
                    db.taskDao().insertTask(prepared);
                    DatabaseProvider.enqueuePendingSync(db, ENTITY_TASK, prepared.id, activeUid, "UPSERT");
                });

                if (conflict[0]) {
                    notifyError(cb, "CONFLICT", "Une tâche avec cet identifiant existe déjà.");
                    return;
                }
                SyncScheduler.enqueuePendingSync(appContext);
                notifySuccess(cb, EntityMapper.toDomain(prepared));
            } catch (SQLiteConstraintException e) {
                notifyError(cb, "CONFLICT", "Une tâche avec cet identifiant existe déjà.");
            } catch (Exception e) {
                notifyError(cb, "IO_ERROR", "Erreur lors de l'enregistrement local de la tâche.");
            }
        });
    }

    @Override
    public void updateTask(Task task, Callback<Task> cb) {
        String activeUid = getCurrentUid();
        if (activeUid == null) {
            notifyError(cb, "AUTH_REQUIRED", "Vous devez être connecté pour modifier une tâche.");
            return;
        }

        if (task == null) {
            notifyError(cb, "INVALID_INPUT", "Les données de la tâche sont obligatoires.");
            return;
        }

        String cleanId = trimToNull(task.id);
        if (cleanId == null) {
            notifyError(cb, "INVALID_INPUT", "Identifiant de tâche invalide.");
            return;
        }

        String[] validationError = new String[2];
        NormalizedFields fields = validateCommonFields(task, validationError);
        if (fields == null) {
            notifyError(cb, validationError[0], validationError[1]);
            return;
        }

        DatabaseProvider.getExecutor().execute(() -> {
            boolean[] notFound = new boolean[1];
            TaskEntity[] updatedHolder = new TaskEntity[1];

            try {
                db.runInTransaction(() -> {
                    TaskEntity existing = db.taskDao().getTaskByIdForUserRaw(cleanId, activeUid);
                    if (existing == null || existing.deleted) {
                        notFound[0] = true;
                        return;
                    }

                    // Conserve id, userId, createdAt, focusedMinutes et deleted = false
                    existing.title = fields.title;
                    existing.description = fields.description;
                    existing.category = fields.category;
                    existing.priority = fields.priority;
                    existing.status = fields.status;
                    existing.dueAt = fields.dueAt;
                    existing.estimatedMinutes = fields.estimatedMinutes;
                    existing.latitude = fields.latitude;
                    existing.longitude = fields.longitude;
                    existing.locationName = fields.locationName;
                    existing.photoUri = fields.photoUri;
                    existing.audioUri = fields.audioUri;
                    existing.reminderAt = fields.reminderAt;
                    existing.updatedAt = System.currentTimeMillis();
                    existing.syncStatus = SYNC_PENDING;

                    db.taskDao().updateTask(existing);
                    DatabaseProvider.enqueuePendingSync(db, ENTITY_TASK, cleanId, activeUid, "UPSERT");
                    updatedHolder[0] = existing;
                });

                if (notFound[0]) {
                    notifyError(cb, "NOT_FOUND", "Tâche introuvable ou supprimée.");
                    return;
                }
                SyncScheduler.enqueuePendingSync(appContext);
                notifySuccess(cb, EntityMapper.toDomain(updatedHolder[0]));
            } catch (Exception e) {
                notifyError(cb, "IO_ERROR", "Erreur lors de la mise à jour locale de la tâche.");
            }
        });
    }

    @Override
    public void deleteTask(String taskId, Callback<Void> cb) {
        String activeUid = getCurrentUid();
        if (activeUid == null) {
            notifyError(cb, "AUTH_REQUIRED", "Vous devez être connecté pour supprimer une tâche.");
            return;
        }

        String cleanId = trimToNull(taskId);
        if (cleanId == null) {
            notifyError(cb, "INVALID_INPUT", "Identifiant de tâche invalide.");
            return;
        }

        DatabaseProvider.getExecutor().execute(() -> {
            boolean[] notFound = new boolean[1];
            try {
                db.runInTransaction(() -> {
                    TaskEntity existing = db.taskDao().getActiveTaskById(cleanId, activeUid);
                    if (existing == null) {
                        notFound[0] = true;
                        return;
                    }
                    long now = System.currentTimeMillis();
                    db.taskDao().softDeleteTask(cleanId, activeUid, now, SYNC_PENDING);
                    DatabaseProvider.enqueuePendingSync(db, ENTITY_TASK, cleanId, activeUid, "DELETE");
                });

                if (notFound[0]) {
                    notifyError(cb, "NOT_FOUND", "Tâche introuvable ou déjà supprimée.");
                    return;
                }
                SyncScheduler.enqueuePendingSync(appContext);
                notifySuccess(cb, null);
            } catch (Exception e) {
                notifyError(cb, "IO_ERROR", "Erreur lors de la suppression locale de la tâche.");
            }
        });
    }

    private TaskEntity validateAndBuildNewTask(Task task, String activeUid, String[] errorOut) {
        if (task == null) {
            errorOut[0] = "INVALID_INPUT";
            errorOut[1] = "Les données de la tâche sont obligatoires.";
            return null;
        }

        NormalizedFields fields = validateCommonFields(task, errorOut);
        if (fields == null) {
            return null;
        }

        String taskId = trimToNull(task.id);
        if (taskId == null) {
            taskId = UUID.randomUUID().toString();
        }

        long now = System.currentTimeMillis();
        TaskEntity entity = new TaskEntity();
        entity.id = taskId;
        entity.userId = activeUid;
        entity.title = fields.title;
        entity.description = fields.description;
        entity.category = fields.category;
        entity.priority = fields.priority;
        entity.status = fields.status;
        entity.createdAt = now;
        entity.updatedAt = now;
        entity.dueAt = fields.dueAt;
        entity.estimatedMinutes = fields.estimatedMinutes;
        entity.focusedMinutes = 0;
        entity.latitude = fields.latitude;
        entity.longitude = fields.longitude;
        entity.locationName = fields.locationName;
        entity.photoUri = fields.photoUri;
        entity.audioUri = fields.audioUri;
        entity.reminderAt = fields.reminderAt;
        entity.deleted = false;
        entity.syncStatus = SYNC_PENDING;
        return entity;
    }

    private NormalizedFields validateCommonFields(Task task, String[] errorOut) {
        String title = trimToNull(task.title);
        if (title == null) {
            errorOut[0] = "INVALID_INPUT";
            errorOut[1] = "Le titre de la tâche est obligatoire.";
            return null;
        }

        if (task.dueAt <= 0L) {
            errorOut[0] = "INVALID_INPUT";
            errorOut[1] = "La date d'échéance est obligatoire.";
            return null;
        }

        if (task.estimatedMinutes < 0) {
            errorOut[0] = "INVALID_INPUT";
            errorOut[1] = "La durée estimée doit être positive ou nulle.";
            return null;
        }

        String priority = trimToNull(task.priority);
        if (priority == null) {
            priority = "MEDIUM";
        } else if (!"HIGH".equals(priority) && !"MEDIUM".equals(priority) && !"LOW".equals(priority)) {
            errorOut[0] = "INVALID_INPUT";
            errorOut[1] = "Priorité invalide (valeurs autorisées : HIGH, MEDIUM, LOW).";
            return null;
        }

        String status = trimToNull(task.status);
        if (status == null) {
            status = "TODO";
        } else if (!"TODO".equals(status) && !"IN_PROGRESS".equals(status) && !"COMPLETED".equals(status)) {
            errorOut[0] = "INVALID_INPUT";
            errorOut[1] = "Statut invalide (valeurs autorisées : TODO, IN_PROGRESS, COMPLETED).";
            return null;
        }

        boolean hasLat = task.latitude != null;
        boolean hasLng = task.longitude != null;
        if (hasLat != hasLng) {
            errorOut[0] = "INVALID_INPUT";
            errorOut[1] = "Les coordonnées GPS doivent être renseignées ensemble ou toutes deux absentes.";
            return null;
        }

        String category = trimToNull(task.category);
        if (category == null) {
            category = "Général";
        }

        NormalizedFields f = new NormalizedFields();
        f.title = title;
        f.description = task.description != null ? task.description.trim() : "";
        f.category = category;
        f.priority = priority;
        f.status = status;
        f.dueAt = task.dueAt;
        f.estimatedMinutes = task.estimatedMinutes;
        f.latitude = task.latitude;
        f.longitude = task.longitude;
        f.locationName = trimToNull(task.locationName);
        f.photoUri = trimToNull(task.photoUri);
        f.audioUri = trimToNull(task.audioUri);
        f.reminderAt = (task.reminderAt != null && task.reminderAt > 0L) ? task.reminderAt : null;
        return f;
    }

    private String getCurrentUid() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user != null ? user.getUid() : null;
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private <T> void notifySuccess(Callback<T> cb, T data) {
        if (cb == null) return;
        mainHandler.post(() -> cb.onSuccess(data));
    }

    private <T> void notifyError(Callback<T> cb, String code, String message) {
        if (cb == null) return;
        mainHandler.post(() -> cb.onError(code, message));
    }

    private static class NormalizedFields {
        String title;
        String description;
        String category;
        String priority;
        String status;
        long dueAt;
        int estimatedMinutes;
        Double latitude;
        Double longitude;
        String locationName;
        String photoUri;
        String audioUri;
        Long reminderAt;
    }
}
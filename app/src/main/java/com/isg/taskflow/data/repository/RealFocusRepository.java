package com.isg.taskflow.data.repository;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.contract.FocusRepository;
import com.isg.taskflow.core.model.FocusSession;
import com.isg.taskflow.data.local.AppDatabase;
import com.isg.taskflow.data.local.DatabaseProvider;
import com.isg.taskflow.data.local.EntityMapper;
import com.isg.taskflow.data.local.entity.FocusSessionEntity;
import com.isg.taskflow.data.local.entity.TaskEntity;
import com.isg.taskflow.service.sync.SyncScheduler;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class RealFocusRepository implements FocusRepository {

    private static final String SYNC_PENDING = "PENDING";
    private static final String ENTITY_SESSION = "SESSION";
    private static final String ENTITY_TASK = "TASK";

    private final Context appContext;
    private final AppDatabase db;
    private final Handler mainHandler;

    public RealFocusRepository(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
        this.db = DatabaseProvider.getDatabase(this.appContext);
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    @Override
    public void saveSession(FocusSession session, Callback<FocusSession> cb) {
        String activeUid = getCurrentUid();
        if (activeUid == null) {
            notifyError(cb, "AUTH_REQUIRED", "Vous devez être connecté pour enregistrer une session.");
            return;
        }

        if (session == null) {
            notifyError(cb, "INVALID_INPUT", "Les données de la session sont obligatoires.");
            return;
        }

        String cleanTaskId = trimToNull(session.taskId);
        if (cleanTaskId == null) {
            notifyError(cb, "INVALID_INPUT", "L'identifiant de la tâche associée est obligatoire.");
            return;
        }

        if (session.durationMinutes < 0) {
            notifyError(cb, "INVALID_INPUT", "La durée de concentration doit être positive ou nulle.");
            return;
        }

        if (session.startedAt <= 0L || session.endedAt < session.startedAt) {
            notifyError(cb, "INVALID_INPUT", "Les dates de début et de fin de la session sont invalides.");
            return;
        }

        String cleanSessionId = trimToNull(session.id);
        if (cleanSessionId == null) {
            cleanSessionId = UUID.randomUUID().toString();
        }

        final String finalSessionId = cleanSessionId;

        DatabaseProvider.getExecutor().execute(() -> {
            String[] errorOut = new String[2];
            FocusSession[] savedOut = new FocusSession[1];
            boolean[] shouldScheduleSync = new boolean[1];

            try {
                db.runInTransaction(() -> {
                    FocusSessionEntity existing = db.focusSessionDao().getSessionById(finalSessionId);
                    if (existing != null) {
                        if (!activeUid.equals(existing.userId)) {
                            errorOut[0] = "CONFLICT";
                            errorOut[1] = "Cet identifiant de session est déjà utilisé.";
                            return;
                        }
                        // Rejouer le même ID ne double jamais le temps
                        savedOut[0] = EntityMapper.toDomain(existing);
                        return;
                    }

                    TaskEntity parentTask = db.taskDao().getActiveTaskById(cleanTaskId, activeUid);
                    if (parentTask == null) {
                        errorOut[0] = "NOT_FOUND";
                        errorOut[1] = "La tâche associée est introuvable ou supprimée.";
                        return;
                    }

                    FocusSessionEntity entity = new FocusSessionEntity();
                    entity.id = finalSessionId;
                    entity.taskId = cleanTaskId;
                    entity.userId = activeUid;
                    entity.startedAt = session.startedAt;
                    entity.endedAt = session.endedAt;
                    entity.durationMinutes = session.durationMinutes;
                    entity.syncStatus = SYNC_PENDING;

                    long inserted = db.focusSessionDao().insertSessionIgnore(entity);
                    if (inserted != -1L) {
                        if (entity.durationMinutes > 0) {
                            long now = System.currentTimeMillis();
                            db.taskDao().incrementFocusedMinutes(
                                    cleanTaskId, activeUid, entity.durationMinutes, now, SYNC_PENDING);
                            DatabaseProvider.enqueuePendingSync(db, ENTITY_TASK, cleanTaskId, activeUid, "UPSERT");
                        }
                        DatabaseProvider.enqueuePendingSync(db, ENTITY_SESSION, finalSessionId, activeUid, "UPSERT");
                        shouldScheduleSync[0] = true;
                        savedOut[0] = EntityMapper.toDomain(entity);
                    } else {
                        FocusSessionEntity reread = db.focusSessionDao().getSessionById(finalSessionId);
                        savedOut[0] = EntityMapper.toDomain(reread);
                    }
                });

                if (errorOut[0] != null) {
                    notifyError(cb, errorOut[0], errorOut[1]);
                    return;
                }
                if (shouldScheduleSync[0]) {
                    SyncScheduler.enqueuePendingSync(appContext);
                }
                notifySuccess(cb, savedOut[0]);
            } catch (Exception e) {
                notifyError(cb, "IO_ERROR", "Erreur lors de l'enregistrement local de la session.");
            }
        });
    }

    @Override
    public void getSessions(long fromInclusive, long toExclusive, Callback<List<FocusSession>> cb) {
        String activeUid = getCurrentUid();
        if (activeUid == null) {
            notifyError(cb, "AUTH_REQUIRED", "Vous devez être connecté pour consulter vos sessions.");
            return;
        }

        if (toExclusive < fromInclusive) {
            notifyError(cb, "INVALID_INPUT", "La plage de dates demandée est invalide.");
            return;
        }

        DatabaseProvider.getExecutor().execute(() -> {
            try {
                List<FocusSessionEntity> entities =
                        db.focusSessionDao().getSessionsInRange(activeUid, fromInclusive, toExclusive);
                List<FocusSession> copies = new ArrayList<>(entities.size());
                for (FocusSessionEntity entity : entities) {
                    copies.add(EntityMapper.toDomain(entity));
                }
                notifySuccess(cb, copies);
            } catch (Exception e) {
                notifyError(cb, "IO_ERROR", "Erreur lors de la lecture locale des sessions.");
            }
        });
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
}
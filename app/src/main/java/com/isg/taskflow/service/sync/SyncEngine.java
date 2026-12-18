package com.isg.taskflow.service.sync;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.data.local.AppDatabase;
import com.isg.taskflow.data.local.DatabaseProvider;
import com.isg.taskflow.data.local.entity.FocusSessionEntity;
import com.isg.taskflow.data.local.entity.PendingSyncEntity;
import com.isg.taskflow.data.local.entity.TaskEntity;
import com.isg.taskflow.data.local.entity.UserEntity;
import com.isg.taskflow.data.remote.FirestoreSyncRemoteSource;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;

/**
 * Moteur de synchronisation bidirectionnel Room <-> Firestore.
 * Règles appliquées :
 * 1) Chaque opération reste liée à son UID d'origine.
 * 2) Une suppression (deleted = true) l'emporte toujours sur une modification.
 * 3) Entre deux modifications, le plus grand updatedAt l'emporte (priorité serveur si égalité).
 * 4) Les URI locales (photoUri, audioUri, profilePhotoUri) ne sont jamais écrasées.
 */
public class SyncEngine {

    private static final String TAG = "TaskFlowSync";
    private static final String SYNC_SYNCED = "SYNCED";
    private static final String SYNC_PENDING = "PENDING";
    private static final String ENTITY_USER = "USER";
    private static final String ENTITY_TASK = "TASK";
    private static final String ENTITY_SESSION = "SESSION";

    private final AppDatabase db;
    private final FirestoreSyncRemoteSource remoteSource;
    private final Handler mainHandler;

    public static class SyncResult {
        public int pushedCount;
        public int pulledCount;
        public int failedCount;
        public int remainingPendingCount;
        public String message;
    }

    public static class SyncException extends Exception {
        public final String code;

        public SyncException(String code, String message) {
            super(message);
            this.code = code;
        }
    }

    public SyncEngine(@NonNull Context context) {
        this.db = DatabaseProvider.getDatabase(context.getApplicationContext());
        this.remoteSource = new FirestoreSyncRemoteSource();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    public void syncAsync(Callback<SyncResult> cb) {
        DatabaseProvider.getExecutor().execute(() -> {
            try {
                SyncResult result = syncBlocking();
                if (cb != null) {
                    mainHandler.post(() -> cb.onSuccess(result));
                }
            } catch (SyncException e) {
                if (cb != null) {
                    mainHandler.post(() -> cb.onError(e.code, e.getMessage()));
                }
            } catch (Exception e) {
                Log.e(TAG, "Erreur inattendue de synchronisation", e);
                if (cb != null) {
                    mainHandler.post(() -> cb.onError("SYNC_ERROR",
                            "Erreur lors de la synchronisation : " + e.getMessage()));
                }
            }
        });
    }

    /**
     * Exécute un cycle complet Push puis Pull (à appeler hors du Main Thread).
     */
    public synchronized SyncResult syncBlocking() throws SyncException {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            throw new IllegalStateException(
                    "SyncEngine.syncBlocking ne doit pas être exécuté sur le thread principal.");
        }

        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            throw new SyncException("AUTH_REQUIRED",
                    "Aucun utilisateur connecté pour synchroniser.");
        }

        final String uid = currentUser.getUid();
        final SyncResult result = new SyncResult();

        // 1) Push des modifications locales en attente (strictement liées au UID connecté)
        List<PendingSyncEntity> pendingEntries = db.pendingSyncDao().getAllByUser(uid);
        for (PendingSyncEntity entry : pendingEntries) {
            try {
                if (ENTITY_USER.equals(entry.entityType)) {
                    pushPendingUser(uid, entry, result);
                } else if (ENTITY_TASK.equals(entry.entityType)) {
                    pushPendingTask(uid, entry, result);
                } else if (ENTITY_SESSION.equals(entry.entityType)) {
                    pushPendingSession(uid, entry, result);
                } else {
                    db.pendingSyncDao().deleteById(entry.id);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new SyncException("SYNC_INTERRUPTED", "Synchronisation interrompue.");
            } catch (ExecutionException | TimeoutException | RuntimeException e) {
                Log.w(TAG, "Échec push " + entry.entityType + "/" + entry.entityId, e);
                db.pendingSyncDao().incrementRetryCount(entry.id);
                result.failedCount++;
            }
        }

        // 2) Pull des tâches distantes AVANT les sessions (respect de la ForeignKey taskId)
        try {
            pullRemoteTasks(uid, result);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SyncException("SYNC_INTERRUPTED", "Synchronisation interrompue.");
        } catch (ExecutionException | TimeoutException | RuntimeException e) {
            Log.w(TAG, "Échec pull des tâches", e);
            result.failedCount++;
        }

        // 3) Pull des sessions de concentration distantes
        try {
            pullRemoteSessions(uid, result);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SyncException("SYNC_INTERRUPTED", "Synchronisation interrompue.");
        } catch (ExecutionException | TimeoutException | RuntimeException e) {
            Log.w(TAG, "Échec pull des sessions", e);
            result.failedCount++;
        }

        // 4) Pull du profil utilisateur (uniquement s'il n'y a aucune modification locale en attente)
        try {
            pullRemoteUserIfClean(uid);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SyncException("SYNC_INTERRUPTED", "Synchronisation interrompue.");
        } catch (ExecutionException | TimeoutException | RuntimeException e) {
            Log.w(TAG, "Échec pull du profil", e);
            result.failedCount++;
        }

        result.remainingPendingCount = db.pendingSyncDao().countByUser(uid);
        result.message = "Envoyés : " + result.pushedCount
                + " | Reçus : " + result.pulledCount
                + " | Échecs : " + result.failedCount
                + " | En attente : " + result.remainingPendingCount;
        return result;
    }

    private void pushPendingUser(@NonNull String uid,
                                 @NonNull PendingSyncEntity entry,
                                 @NonNull SyncResult result)
            throws ExecutionException, InterruptedException, TimeoutException {
        if (!uid.equals(entry.entityId)) {
            db.pendingSyncDao().deleteById(entry.id);
            return;
        }
        UserEntity localUser = db.userDao().getUserById(uid);
        if (localUser == null) {
            db.pendingSyncDao().deleteById(entry.id);
            return;
        }

        final long pushedUpdatedAt = localUser.updatedAt;
        remoteSource.updateUserProfile(uid, localUser);

        db.runInTransaction(() -> {
            UserEntity latest = db.userDao().getUserById(uid);
            if (latest != null && latest.updatedAt == pushedUpdatedAt) {
                latest.syncStatus = SYNC_SYNCED;
                db.userDao().upsertUser(latest);
                db.pendingSyncDao().deleteByEntity(ENTITY_USER, uid);
            }
        });
        result.pushedCount++;
    }

    private void pushPendingTask(@NonNull String uid,
                                 @NonNull PendingSyncEntity entry,
                                 @NonNull SyncResult result)
            throws ExecutionException, InterruptedException, TimeoutException {
        TaskEntity localTask = db.taskDao().getTaskByIdForUserRaw(entry.entityId, uid);
        if (localTask == null) {
            db.pendingSyncDao().deleteById(entry.id);
            return;
        }

        TaskEntity remoteTask = remoteSource.fetchTaskById(uid, localTask.id);

        if (remoteTask != null) {
            // Règle 1 : la suppression distante l'emporte sur une modification locale
            if (remoteTask.deleted && !localTask.deleted) {
                applyRemoteTaskAndClearPending(localTask, remoteTask, uid);
                result.pulledCount++;
                return;
            }
            // Règle 2 : entre deux suppressions, si le serveur est >= local, on marque SYNCED
            if (remoteTask.deleted && localTask.deleted && remoteTask.updatedAt >= localTask.updatedAt) {
                db.runInTransaction(() -> {
                    db.taskDao().updateSyncStatus(localTask.id, uid, SYNC_SYNCED);
                    db.pendingSyncDao().deleteByEntity(ENTITY_TASK, localTask.id);
                });
                return;
            }
            // Règle 3 : entre deux modifications, le serveur gagne si son updatedAt >= local
            if (!localTask.deleted && !remoteTask.deleted && remoteTask.updatedAt >= localTask.updatedAt) {
                applyRemoteTaskAndClearPending(localTask, remoteTask, uid);
                result.pulledCount++;
                return;
            }
        }

        // Sinon, l'état local gagne et est envoyé vers Firestore
        final long pushedUpdatedAt = localTask.updatedAt;
        final boolean pushedDeleted = localTask.deleted;
        remoteSource.upsertTask(uid, localTask);

        db.runInTransaction(() -> {
            TaskEntity latest = db.taskDao().getTaskByIdForUserRaw(localTask.id, uid);
            if (latest != null && latest.updatedAt == pushedUpdatedAt && latest.deleted == pushedDeleted) {
                db.taskDao().updateSyncStatus(localTask.id, uid, SYNC_SYNCED);
                db.pendingSyncDao().deleteByEntity(ENTITY_TASK, localTask.id);
            }
        });
        result.pushedCount++;
    }

    private void pushPendingSession(@NonNull String uid,
                                    @NonNull PendingSyncEntity entry,
                                    @NonNull SyncResult result)
            throws ExecutionException, InterruptedException, TimeoutException {
        FocusSessionEntity localSession = db.focusSessionDao().getSessionById(entry.entityId);
        if (localSession == null || !uid.equals(localSession.userId)) {
            db.pendingSyncDao().deleteById(entry.id);
            return;
        }

        remoteSource.upsertSession(uid, localSession);

        db.runInTransaction(() -> {
            db.focusSessionDao().updateSyncStatus(localSession.id, uid, SYNC_SYNCED);
            db.pendingSyncDao().deleteByEntity(ENTITY_SESSION, localSession.id);
        });
        result.pushedCount++;
    }

    private void pullRemoteTasks(@NonNull String uid, @NonNull SyncResult result)
            throws ExecutionException, InterruptedException, TimeoutException {
        List<TaskEntity> remoteTasks = remoteSource.fetchAllTasks(uid);
        for (TaskEntity remote : remoteTasks) {
            boolean[] pulled = new boolean[1];
            db.runInTransaction(() -> {
                TaskEntity anyOwner = db.taskDao().getTaskByIdRaw(remote.id);
                if (anyOwner != null && !uid.equals(anyOwner.userId)) {
                    // Protection contre toute collision entre comptes différents
                    return;
                }

                TaskEntity local = anyOwner;
                PendingSyncEntity pending = db.pendingSyncDao().getByEntity(ENTITY_TASK, remote.id);

                if (local == null) {
                    TaskEntity inserted = mergeRemoteTaskPreservingLocalUris(null, remote);
                    db.taskDao().upsertTask(inserted);
                    pulled[0] = true;
                    return;
                }

                if (remote.deleted && !local.deleted) {
                    // La suppression distante l'emporte toujours
                    TaskEntity merged = mergeRemoteTaskPreservingLocalUris(local, remote);
                    db.taskDao().upsertTask(merged);
                    if (pending != null) {
                        db.pendingSyncDao().deleteById(pending.id);
                    }
                    pulled[0] = true;
                } else if (local.deleted && !remote.deleted) {
                    // La suppression locale l'emporte : s'assurer qu'un DELETE reste en file
                    if (pending == null) {
                        DatabaseProvider.enqueuePendingSync(db, ENTITY_TASK, local.id, uid, "DELETE");
                    }
                } else if (remote.deleted && local.deleted) {
                    if (pending == null && !SYNC_SYNCED.equals(local.syncStatus)) {
                        db.taskDao().updateSyncStatus(local.id, uid, SYNC_SYNCED);
                    }
                } else {
                    // Deux tâches non supprimées : le plus grand updatedAt gagne (serveur si égalité)
                    if (remote.updatedAt > local.updatedAt
                            || (remote.updatedAt == local.updatedAt && pending != null)) {
                        TaskEntity merged = mergeRemoteTaskPreservingLocalUris(local, remote);
                        db.taskDao().upsertTask(merged);
                        if (pending != null) {
                            db.pendingSyncDao().deleteById(pending.id);
                        }
                        pulled[0] = true;
                    } else if (remote.updatedAt == local.updatedAt && pending == null
                            && hasTaskContentDifferences(local, remote)) {
                        TaskEntity merged = mergeRemoteTaskPreservingLocalUris(local, remote);
                        db.taskDao().upsertTask(merged);
                        pulled[0] = true;
                    }
                }
            });

            if (pulled[0]) {
                result.pulledCount++;
            }
        }
    }

    private void pullRemoteSessions(@NonNull String uid, @NonNull SyncResult result)
            throws ExecutionException, InterruptedException, TimeoutException {
        List<FocusSessionEntity> remoteSessions = remoteSource.fetchAllSessions(uid);
        for (FocusSessionEntity remote : remoteSessions) {
            boolean[] pulled = new boolean[1];
            db.runInTransaction(() -> {
                // La tâche parente doit exister en local (ForeignKey)
                TaskEntity parent = db.taskDao().getTaskByIdForUserRaw(remote.taskId, uid);
                if (parent == null) {
                    return;
                }
                remote.syncStatus = SYNC_SYNCED;
                long inserted = db.focusSessionDao().insertSessionIgnore(remote);
                if (inserted != -1L) {
                    pulled[0] = true;
                }
            });

            if (pulled[0]) {
                result.pulledCount++;
            }
        }
    }

    private void pullRemoteUserIfClean(@NonNull String uid)
            throws ExecutionException, InterruptedException, TimeoutException {
        if (db.pendingSyncDao().getByEntity(ENTITY_USER, uid) != null) {
            return;
        }
        UserEntity remote = remoteSource.fetchUser(uid);
        if (remote == null) {
            return;
        }

        db.runInTransaction(() -> {
            if (db.pendingSyncDao().getByEntity(ENTITY_USER, uid) != null) {
                return;
            }
            UserEntity local = db.userDao().getUserById(uid);
            if (local != null && SYNC_PENDING.equals(local.syncStatus)) {
                return;
            }
            if (local != null && local.profilePhotoUri != null) {
                remote.profilePhotoUri = local.profilePhotoUri;
            }
            remote.syncStatus = SYNC_SYNCED;
            db.userDao().upsertUser(remote);
        });
    }

    private void applyRemoteTaskAndClearPending(@NonNull TaskEntity local,
                                                @NonNull TaskEntity remote,
                                                @NonNull String uid) {
        db.runInTransaction(() -> {
            TaskEntity latest = db.taskDao().getTaskByIdForUserRaw(local.id, uid);
            TaskEntity base = latest != null ? latest : local;
            // Protège une modification locale survenue pendant l'appel réseau
            if (!remote.deleted && base.updatedAt > remote.updatedAt) {
                return;
            }
            TaskEntity merged = mergeRemoteTaskPreservingLocalUris(base, remote);
            db.taskDao().upsertTask(merged);
            db.pendingSyncDao().deleteByEntity(ENTITY_TASK, local.id);
        });
    }

    @NonNull
    private TaskEntity mergeRemoteTaskPreservingLocalUris(TaskEntity local, @NonNull TaskEntity remote) {
        TaskEntity merged = new TaskEntity();
        merged.id = remote.id;
        merged.userId = remote.userId;
        merged.title = remote.title;
        merged.description = remote.description;
        merged.category = remote.category;
        merged.priority = remote.priority;
        merged.status = remote.status;
        merged.createdAt = remote.createdAt;
        merged.updatedAt = remote.updatedAt;
        merged.dueAt = remote.dueAt;
        merged.estimatedMinutes = remote.estimatedMinutes;
        merged.focusedMinutes = remote.focusedMinutes;
        merged.latitude = remote.latitude;
        merged.longitude = remote.longitude;
        merged.locationName = remote.locationName;
        merged.photoUri = (local != null && local.photoUri != null) ? local.photoUri : remote.photoUri;
        merged.audioUri = (local != null && local.audioUri != null) ? local.audioUri : remote.audioUri;
        merged.reminderAt = remote.reminderAt;
        merged.deleted = remote.deleted;
        merged.syncStatus = SYNC_SYNCED;
        return merged;
    }

    private boolean hasTaskContentDifferences(@NonNull TaskEntity a, @NonNull TaskEntity b) {
        return !Objects.equals(a.title, b.title)
                || !Objects.equals(a.description, b.description)
                || !Objects.equals(a.category, b.category)
                || !Objects.equals(a.priority, b.priority)
                || !Objects.equals(a.status, b.status)
                || a.dueAt != b.dueAt
                || a.estimatedMinutes != b.estimatedMinutes
                || a.focusedMinutes != b.focusedMinutes
                || !Objects.equals(a.latitude, b.latitude)
                || !Objects.equals(a.longitude, b.longitude)
                || !Objects.equals(a.locationName, b.locationName)
                || !Objects.equals(a.reminderAt, b.reminderAt)
                || a.deleted != b.deleted;
    }
}
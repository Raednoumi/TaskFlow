package com.isg.taskflow.data.local;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Room;

import com.isg.taskflow.data.local.entity.PendingSyncEntity;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class DatabaseProvider {

    private static final String DATABASE_NAME = "taskflow_local.db";
    private static volatile AppDatabase instance;

    // Exécuteur séquentiel unique en arrière-plan (évite de bloquer le Main Thread
    // et empêche les accès concurrents SQLite)
    private static final ExecutorService DB_EXECUTOR = Executors.newSingleThreadExecutor();

    private DatabaseProvider() {
    }

    public static AppDatabase getDatabase(@NonNull Context context) {
        if (instance == null) {
            synchronized (DatabaseProvider.class) {
                if (instance == null) {
                    instance = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    AppDatabase.class,
                                    DATABASE_NAME
                            )
                            .build();
                }
            }
        }
        return instance;
    }

    public static ExecutorService getExecutor() {
        return DB_EXECUTOR;
    }

    // Ajoute ou met à jour une opération dans pending_sync (à appeler dans une transaction Room)
    public static void enqueuePendingSync(@NonNull AppDatabase db,
                                          @NonNull String entityType,
                                          @NonNull String entityId,
                                          @NonNull String userId,
                                          @NonNull String operation) {
        PendingSyncEntity existing = db.pendingSyncDao().getByEntity(entityType, entityId);
        long now = System.currentTimeMillis();
        if (existing == null) {
            PendingSyncEntity entry = new PendingSyncEntity();
            entry.entityType = entityType;
            entry.entityId = entityId;
            entry.userId = userId;
            entry.operation = operation;
            entry.createdAt = now;
            entry.retryCount = 0;
            db.pendingSyncDao().insertIgnore(entry);
        } else {
            db.pendingSyncDao().updateEntry(existing.id, userId, operation, now, 0);
        }
    }
}
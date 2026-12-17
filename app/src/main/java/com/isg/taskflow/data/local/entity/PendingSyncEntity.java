package com.isg.taskflow.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(
        tableName = "pending_sync",
        indices = {
                @Index(value = {"userId"}),
                @Index(value = {"entityType", "entityId"}, unique = true)
        }
)
public class PendingSyncEntity {

    @PrimaryKey(autoGenerate = true)
    public long id;

    @NonNull
    public String entityType = ""; // TASK, SESSION, USER

    @NonNull
    public String entityId = "";

    @NonNull
    public String userId = "";

    @NonNull
    public String operation = ""; // UPSERT, DELETE

    public long createdAt;
    public int retryCount;

    public PendingSyncEntity() {
    }
}
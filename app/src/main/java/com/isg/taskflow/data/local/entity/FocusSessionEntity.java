package com.isg.taskflow.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(
        tableName = "focus_sessions",
        foreignKeys = @ForeignKey(
                entity = TaskEntity.class,
                parentColumns = "id",
                childColumns = "taskId",
                onDelete = ForeignKey.CASCADE
        ),
        indices = {
                @Index(value = {"taskId"}),
                @Index(value = {"userId", "startedAt"})
        }
)
public class FocusSessionEntity {

    @PrimaryKey
    @NonNull
    public String id = "";

    @NonNull
    public String taskId = "";

    @NonNull
    public String userId = "";

    public long startedAt;
    public long endedAt;
    public int durationMinutes;
    public String syncStatus; // SYNCED ou PENDING

    public FocusSessionEntity() {
    }
}
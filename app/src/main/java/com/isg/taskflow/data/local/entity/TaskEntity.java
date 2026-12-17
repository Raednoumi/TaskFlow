package com.isg.taskflow.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(
        tableName = "tasks",
        indices = {
                @Index(value = {"userId"}),
                @Index(value = {"userId", "deleted"})
        }
)
public class TaskEntity {

    @PrimaryKey
    @NonNull
    public String id = "";

    @NonNull
    public String userId = "";

    public String title;
    public String description;
    public String category;
    public String priority; // HIGH, MEDIUM, LOW
    public String status;   // TODO, IN_PROGRESS, COMPLETED
    public long createdAt;
    public long updatedAt;
    public long dueAt;
    public int estimatedMinutes;
    public int focusedMinutes;
    public Double latitude;
    public Double longitude;
    public String locationName;
    public String photoUri;
    public String audioUri;
    public Long reminderAt;
    public boolean deleted;
    public String syncStatus; // SYNCED ou PENDING

    public TaskEntity() {
    }
}
package com.isg.taskflow.core.model;

public class Task {
    public String id, userId, title, description, category, priority, status;
    public long createdAt, updatedAt, dueAt;
    public int estimatedMinutes, focusedMinutes;
    public Double latitude, longitude;
    public String locationName, photoUri, audioUri;
    public Long reminderAt;
    public boolean deleted;

    public Task() {}
}

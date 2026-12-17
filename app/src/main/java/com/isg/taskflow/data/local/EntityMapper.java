package com.isg.taskflow.data.local;

import com.isg.taskflow.core.model.FocusSession;
import com.isg.taskflow.core.model.Task;
import com.isg.taskflow.core.model.User;
import com.isg.taskflow.data.local.entity.FocusSessionEntity;
import com.isg.taskflow.data.local.entity.TaskEntity;
import com.isg.taskflow.data.local.entity.UserEntity;

public final class EntityMapper {

    private EntityMapper() {
    }

    public static Task toDomain(TaskEntity entity) {
        if (entity == null) return null;
        Task task = new Task();
        task.id = entity.id;
        task.userId = entity.userId;
        task.title = entity.title;
        task.description = entity.description;
        task.category = entity.category;
        task.priority = entity.priority;
        task.status = entity.status;
        task.createdAt = entity.createdAt;
        task.updatedAt = entity.updatedAt;
        task.dueAt = entity.dueAt;
        task.estimatedMinutes = entity.estimatedMinutes;
        task.focusedMinutes = entity.focusedMinutes;
        task.latitude = entity.latitude;
        task.longitude = entity.longitude;
        task.locationName = entity.locationName;
        task.photoUri = entity.photoUri;
        task.audioUri = entity.audioUri;
        task.reminderAt = entity.reminderAt;
        task.deleted = entity.deleted;
        return task;
    }

    public static TaskEntity toEntity(Task task, String syncStatus) {
        if (task == null) return null;
        TaskEntity entity = new TaskEntity();
        entity.id = task.id != null ? task.id : "";
        entity.userId = task.userId != null ? task.userId : "";
        entity.title = task.title;
        entity.description = task.description;
        entity.category = task.category;
        entity.priority = task.priority;
        entity.status = task.status;
        entity.createdAt = task.createdAt;
        entity.updatedAt = task.updatedAt;
        entity.dueAt = task.dueAt;
        entity.estimatedMinutes = task.estimatedMinutes;
        entity.focusedMinutes = task.focusedMinutes;
        entity.latitude = task.latitude;
        entity.longitude = task.longitude;
        entity.locationName = task.locationName;
        entity.photoUri = task.photoUri;
        entity.audioUri = task.audioUri;
        entity.reminderAt = task.reminderAt;
        entity.deleted = task.deleted;
        entity.syncStatus = syncStatus;
        return entity;
    }

    public static User toDomain(UserEntity entity) {
        if (entity == null) return null;
        User user = new User();
        user.id = entity.id;
        user.fullName = entity.fullName;
        user.email = entity.email;
        user.role = entity.role;
        user.profilePhotoUri = entity.profilePhotoUri;
        user.notificationsEnabled = entity.notificationsEnabled;
        return user;
    }

    public static UserEntity toEntity(User user, long updatedAt, String syncStatus) {
        if (user == null) return null;
        UserEntity entity = new UserEntity();
        entity.id = user.id != null ? user.id : "";
        entity.fullName = user.fullName;
        entity.email = user.email;
        entity.role = user.role;
        entity.profilePhotoUri = user.profilePhotoUri;
        entity.notificationsEnabled = user.notificationsEnabled;
        entity.updatedAt = updatedAt;
        entity.syncStatus = syncStatus;
        return entity;
    }

    public static FocusSession toDomain(FocusSessionEntity entity) {
        if (entity == null) return null;
        FocusSession session = new FocusSession();
        session.id = entity.id;
        session.taskId = entity.taskId;
        session.userId = entity.userId;
        session.startedAt = entity.startedAt;
        session.endedAt = entity.endedAt;
        session.durationMinutes = entity.durationMinutes;
        return session;
    }

    public static FocusSessionEntity toEntity(FocusSession session, String syncStatus) {
        if (session == null) return null;
        FocusSessionEntity entity = new FocusSessionEntity();
        entity.id = session.id != null ? session.id : "";
        entity.taskId = session.taskId != null ? session.taskId : "";
        entity.userId = session.userId != null ? session.userId : "";
        entity.startedAt = session.startedAt;
        entity.endedAt = session.endedAt;
        entity.durationMinutes = session.durationMinutes;
        entity.syncStatus = syncStatus;
        return entity;
    }
}
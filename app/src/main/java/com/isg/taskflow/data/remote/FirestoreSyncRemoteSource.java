package com.isg.taskflow.data.remote;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;
import com.isg.taskflow.data.local.entity.FocusSessionEntity;
import com.isg.taskflow.data.local.entity.TaskEntity;
import com.isg.taskflow.data.local.entity.UserEntity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Accès Firestore synchrone (à appeler uniquement sur un thread d'arrière-plan).
 * Chemins utilisés : users/{uid}, users/{uid}/tasks/{taskId}, users/{uid}/sessions/{sessionId}.
 */
public class FirestoreSyncRemoteSource {

    private static final long TIMEOUT_SECONDS = 20L;

    private final FirebaseFirestore firestore;

    public FirestoreSyncRemoteSource() {
        this.firestore = FirebaseFirestore.getInstance();
    }

    private DocumentReference userDoc(@NonNull String uid) {
        return firestore.collection("users").document(uid);
    }

    private DocumentReference taskDoc(@NonNull String uid, @NonNull String taskId) {
        return userDoc(uid).collection("tasks").document(taskId);
    }

    private DocumentReference sessionDoc(@NonNull String uid, @NonNull String sessionId) {
        return userDoc(uid).collection("sessions").document(sessionId);
    }

    public void upsertTask(@NonNull String uid, @NonNull TaskEntity task)
            throws ExecutionException, InterruptedException, TimeoutException {
        Map<String, Object> data = taskToMap(uid, task);
        Tasks.await(taskDoc(uid, task.id).set(data), TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    @Nullable
    public TaskEntity fetchTaskById(@NonNull String uid, @NonNull String taskId)
            throws ExecutionException, InterruptedException, TimeoutException {
        DocumentSnapshot doc = Tasks.await(taskDoc(uid, taskId).get(), TIMEOUT_SECONDS, TimeUnit.SECONDS);
        if (!doc.exists()) {
            return null;
        }
        return documentToTask(doc, uid);
    }

    @NonNull
    public List<TaskEntity> fetchAllTasks(@NonNull String uid)
            throws ExecutionException, InterruptedException, TimeoutException {
        QuerySnapshot snapshot = Tasks.await(
                userDoc(uid).collection("tasks").get(), TIMEOUT_SECONDS, TimeUnit.SECONDS);
        List<TaskEntity> tasks = new ArrayList<>();
        for (DocumentSnapshot doc : snapshot.getDocuments()) {
            TaskEntity task = documentToTask(doc, uid);
            if (task != null) {
                tasks.add(task);
            }
        }
        return tasks;
    }

    public void upsertSession(@NonNull String uid, @NonNull FocusSessionEntity session)
            throws ExecutionException, InterruptedException, TimeoutException {
        Map<String, Object> data = sessionToMap(uid, session);
        Tasks.await(sessionDoc(uid, session.id).set(data), TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    @NonNull
    public List<FocusSessionEntity> fetchAllSessions(@NonNull String uid)
            throws ExecutionException, InterruptedException, TimeoutException {
        QuerySnapshot snapshot = Tasks.await(
                userDoc(uid).collection("sessions").get(), TIMEOUT_SECONDS, TimeUnit.SECONDS);
        List<FocusSessionEntity> sessions = new ArrayList<>();
        for (DocumentSnapshot doc : snapshot.getDocuments()) {
            FocusSessionEntity session = documentToSession(doc, uid);
            if (session != null) {
                sessions.add(session);
            }
        }
        return sessions;
    }

    /**
     * Met à jour uniquement les champs modifiables du profil utilisateur.
     * Le rôle (role), l'e-mail (email) et l'URI locale de la photo ne sont jamais modifiés ici.
     */
    public void updateUserProfile(@NonNull String uid, @NonNull UserEntity user)
            throws ExecutionException, InterruptedException, TimeoutException {
        Map<String, Object> updates = new HashMap<>();
        updates.put("fullName", user.fullName != null ? user.fullName : "");
        updates.put("notificationsEnabled", user.notificationsEnabled);
        updates.put("updatedAt", user.updatedAt);
        Tasks.await(userDoc(uid).update(updates), TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    @Nullable
    public UserEntity fetchUser(@NonNull String uid)
            throws ExecutionException, InterruptedException, TimeoutException {
        DocumentSnapshot doc = Tasks.await(userDoc(uid).get(), TIMEOUT_SECONDS, TimeUnit.SECONDS);
        if (!doc.exists()) {
            return null;
        }
        return documentToUser(doc, uid);
    }

    private Map<String, Object> taskToMap(@NonNull String uid, @NonNull TaskEntity task) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", task.id);
        map.put("userId", uid);
        map.put("title", task.title != null ? task.title : "");
        map.put("description", task.description != null ? task.description : "");
        map.put("category", task.category != null ? task.category : "Général");
        map.put("priority", task.priority != null ? task.priority : "MEDIUM");
        map.put("status", task.status != null ? task.status : "TODO");
        map.put("createdAt", task.createdAt);
        map.put("updatedAt", task.updatedAt);
        map.put("dueAt", task.dueAt);
        map.put("estimatedMinutes", task.estimatedMinutes);
        map.put("focusedMinutes", task.focusedMinutes);
        map.put("latitude", task.latitude);
        map.put("longitude", task.longitude);
        map.put("locationName", task.locationName);
        map.put("reminderAt", task.reminderAt);
        map.put("deleted", task.deleted);
        // photoUri et audioUri sont volontairement exclus : les URI locales restent sur l'appareil
        return map;
    }

    @Nullable
    private TaskEntity documentToTask(@NonNull DocumentSnapshot doc, @NonNull String uid) {
        String id = getStringOrNull(doc, "id");
        if (id == null || id.isEmpty()) {
            id = doc.getId();
        }
        if (id.isEmpty()) {
            return null;
        }

        TaskEntity task = new TaskEntity();
        task.id = id;
        task.userId = uid;
        String title = getStringOrNull(doc, "title");
        task.title = title != null ? title : "";
        String description = getStringOrNull(doc, "description");
        task.description = description != null ? description : "";
        String category = getStringOrNull(doc, "category");
        task.category = (category != null && !category.isEmpty()) ? category : "Général";
        String priority = getStringOrNull(doc, "priority");
        task.priority = (priority != null && !priority.isEmpty()) ? priority : "MEDIUM";
        String status = getStringOrNull(doc, "status");
        task.status = (status != null && !status.isEmpty()) ? status : "TODO";
        task.createdAt = getLongTimestampSafe(doc, "createdAt", 0L);
        task.updatedAt = getLongTimestampSafe(doc, "updatedAt", 0L);
        task.dueAt = getLongTimestampSafe(doc, "dueAt", 0L);
        task.estimatedMinutes = getIntSafe(doc, "estimatedMinutes", 0);
        task.focusedMinutes = getIntSafe(doc, "focusedMinutes", 0);
        task.latitude = getDoubleOrNull(doc, "latitude");
        task.longitude = getDoubleOrNull(doc, "longitude");
        task.locationName = getStringOrNull(doc, "locationName");
        task.photoUri = null;
        task.audioUri = null;
        task.reminderAt = getLongTimestampOrNull(doc, "reminderAt");
        task.deleted = getBooleanSafe(doc, "deleted", false);
        task.syncStatus = "SYNCED";
        return task;
    }

    private Map<String, Object> sessionToMap(@NonNull String uid, @NonNull FocusSessionEntity session) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", session.id);
        map.put("taskId", session.taskId);
        map.put("userId", uid);
        map.put("startedAt", session.startedAt);
        map.put("endedAt", session.endedAt);
        map.put("durationMinutes", session.durationMinutes);
        return map;
    }

    @Nullable
    private FocusSessionEntity documentToSession(@NonNull DocumentSnapshot doc, @NonNull String uid) {
        String id = getStringOrNull(doc, "id");
        if (id == null || id.isEmpty()) {
            id = doc.getId();
        }
        String taskId = getStringOrNull(doc, "taskId");
        if (id.isEmpty() || taskId == null || taskId.isEmpty()) {
            return null;
        }

        FocusSessionEntity session = new FocusSessionEntity();
        session.id = id;
        session.taskId = taskId;
        session.userId = uid;
        session.startedAt = getLongTimestampSafe(doc, "startedAt", 0L);
        session.endedAt = getLongTimestampSafe(doc, "endedAt", 0L);
        session.durationMinutes = getIntSafe(doc, "durationMinutes", 0);
        session.syncStatus = "SYNCED";
        return session;
    }

    @NonNull
    private UserEntity documentToUser(@NonNull DocumentSnapshot doc, @NonNull String uid) {
        UserEntity user = new UserEntity();
        user.id = uid;
        String fullName = getStringOrNull(doc, "fullName");
        user.fullName = fullName != null ? fullName : "";
        String email = getStringOrNull(doc, "email");
        user.email = email != null ? email : "";
        String role = getStringOrNull(doc, "role");
        user.role = (role != null && !role.isEmpty()) ? role : "USER";
        user.profilePhotoUri = null;
        user.notificationsEnabled = getBooleanSafe(doc, "notificationsEnabled", true);
        user.updatedAt = getLongTimestampSafe(doc, "updatedAt", 0L);
        user.syncStatus = "SYNCED";
        return user;
    }

    @Nullable
    private String getStringOrNull(@NonNull DocumentSnapshot doc, @NonNull String field) {
        Object raw = doc.get(field);
        return raw instanceof String ? (String) raw : null;
    }

    private long getLongTimestampSafe(@NonNull DocumentSnapshot doc, @NonNull String field, long defaultValue) {
        Long value = getLongTimestampOrNull(doc, field);
        return value != null ? value : defaultValue;
    }

    @Nullable
    private Long getLongTimestampOrNull(@NonNull DocumentSnapshot doc, @NonNull String field) {
        Object raw = doc.get(field);
        if (raw instanceof Number) {
            return ((Number) raw).longValue();
        }
        if (raw instanceof Timestamp) {
            return ((Timestamp) raw).toDate().getTime();
        }
        return null;
    }

    private int getIntSafe(@NonNull DocumentSnapshot doc, @NonNull String field, int defaultValue) {
        Object raw = doc.get(field);
        return raw instanceof Number ? ((Number) raw).intValue() : defaultValue;
    }

    @Nullable
    private Double getDoubleOrNull(@NonNull DocumentSnapshot doc, @NonNull String field) {
        Object raw = doc.get(field);
        return raw instanceof Number ? ((Number) raw).doubleValue() : null;
    }

    private boolean getBooleanSafe(@NonNull DocumentSnapshot doc, @NonNull String field, boolean defaultValue) {
        Object raw = doc.get(field);
        return raw instanceof Boolean ? (Boolean) raw : defaultValue;
    }
}
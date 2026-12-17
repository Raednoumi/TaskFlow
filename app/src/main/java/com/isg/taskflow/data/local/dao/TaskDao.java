package com.isg.taskflow.data.local.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;
import androidx.room.Upsert;

import com.isg.taskflow.data.local.entity.TaskEntity;

import java.util.List;

@Dao
public interface TaskDao {

    // Refuse un ID déjà existant (exigé par le contrat pour addTask)
    @Insert(onConflict = OnConflictStrategy.ABORT)
    void insertTask(TaskEntity task);

    // Utilisé pour la synchronisation : met à jour sans supprimer la ligne
    // (évite de déclencher ON DELETE CASCADE sur focus_sessions)
    @Upsert
    void upsertTask(TaskEntity task);

    @Update
    int updateTask(TaskEntity task);

    // Liste affichée : filtrée par propriétaire et sans les tâches supprimées logiquement
    @Query("SELECT * FROM tasks WHERE userId = :userId AND deleted = 0 "
            + "ORDER BY dueAt ASC, createdAt DESC")
    List<TaskEntity> getActiveTasksByUser(String userId);

    @Query("SELECT * FROM tasks WHERE id = :taskId AND userId = :userId AND deleted = 0 LIMIT 1")
    TaskEntity getActiveTaskById(String taskId, String userId);

    // Lecture brute (inclut deleted = 1) pour vérifier les IDs et la synchronisation
    @Query("SELECT * FROM tasks WHERE id = :taskId LIMIT 1")
    TaskEntity getTaskByIdRaw(String taskId);

    @Query("SELECT * FROM tasks WHERE id = :taskId AND userId = :userId LIMIT 1")
    TaskEntity getTaskByIdForUserRaw(String taskId, String userId);

    @Query("SELECT * FROM tasks WHERE userId = :userId AND syncStatus = 'PENDING' "
            + "ORDER BY updatedAt ASC")
    List<TaskEntity> getPendingSyncTasks(String userId);

    @Query("SELECT * FROM tasks WHERE userId = :userId")
    List<TaskEntity> getAllTasksRawByUser(String userId);

    // DELETE logique : masque la tâche en attendant l'envoi de la suppression vers Firestore
    @Query("UPDATE tasks SET deleted = 1, updatedAt = :updatedAt, syncStatus = :syncStatus "
            + "WHERE id = :taskId AND userId = :userId")
    int softDeleteTask(String taskId, String userId, long updatedAt, String syncStatus);

    // Ajout atomique des minutes de concentration à la tâche
    @Query("UPDATE tasks SET focusedMinutes = focusedMinutes + :addedMinutes, "
            + "updatedAt = :updatedAt, syncStatus = :syncStatus "
            + "WHERE id = :taskId AND userId = :userId")
    int incrementFocusedMinutes(String taskId, String userId, int addedMinutes,
                                long updatedAt, String syncStatus);

    @Query("UPDATE tasks SET syncStatus = :syncStatus WHERE id = :taskId AND userId = :userId")
    int updateSyncStatus(String taskId, String userId, String syncStatus);

    // Suppression physique définitive (uniquement après confirmation serveur ou purge de test)
    @Query("DELETE FROM tasks WHERE id = :taskId AND userId = :userId")
    int hardDeleteTask(String taskId, String userId);

    @Query("SELECT COUNT(*) FROM tasks WHERE userId = :userId AND deleted = 0")
    int countActiveTasks(String userId);
}
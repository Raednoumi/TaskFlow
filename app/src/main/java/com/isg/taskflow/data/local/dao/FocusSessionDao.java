package com.isg.taskflow.data.local.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.isg.taskflow.data.local.entity.FocusSessionEntity;

import java.util.List;

@Dao
public interface FocusSessionDao {

    // IGNORE : renvoie -1L si l'ID existe déjà, afin de ne jamais doubler le temps
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    long insertSessionIgnore(FocusSessionEntity session);

    @Query("SELECT * FROM focus_sessions WHERE id = :sessionId LIMIT 1")
    FocusSessionEntity getSessionById(String sessionId);

    // Filtre contractuel : startedAt >= fromInclusive et startedAt < toExclusive
    @Query("SELECT * FROM focus_sessions WHERE userId = :userId "
            + "AND startedAt >= :fromInclusive AND startedAt < :toExclusive "
            + "ORDER BY startedAt ASC")
    List<FocusSessionEntity> getSessionsInRange(String userId, long fromInclusive, long toExclusive);

    @Query("SELECT * FROM focus_sessions WHERE taskId = :taskId AND userId = :userId "
            + "ORDER BY startedAt DESC")
    List<FocusSessionEntity> getSessionsByTask(String taskId, String userId);

    @Query("SELECT * FROM focus_sessions WHERE userId = :userId AND syncStatus = 'PENDING' "
            + "ORDER BY startedAt ASC")
    List<FocusSessionEntity> getPendingSyncSessions(String userId);

    @Query("UPDATE focus_sessions SET syncStatus = :syncStatus "
            + "WHERE id = :sessionId AND userId = :userId")
    int updateSyncStatus(String sessionId, String userId, String syncStatus);

    @Query("SELECT COALESCE(SUM(durationMinutes), 0) FROM focus_sessions "
            + "WHERE taskId = :taskId AND userId = :userId")
    int getTotalFocusedMinutesForTask(String taskId, String userId);
}
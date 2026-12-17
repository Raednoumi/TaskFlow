package com.isg.taskflow.data.local.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.isg.taskflow.data.local.entity.PendingSyncEntity;

import java.util.List;

@Dao
public interface PendingSyncDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    long insertIgnore(PendingSyncEntity entry);

    @Query("SELECT * FROM pending_sync WHERE entityType = :entityType AND entityId = :entityId LIMIT 1")
    PendingSyncEntity getByEntity(String entityType, String entityId);

    @Query("UPDATE pending_sync SET userId = :userId, operation = :operation, "
            + "createdAt = :createdAt, retryCount = :retryCount WHERE id = :id")
    int updateEntry(long id, String userId, String operation, long createdAt, int retryCount);

    @Query("SELECT * FROM pending_sync WHERE userId = :userId ORDER BY createdAt ASC")
    List<PendingSyncEntity> getAllByUser(String userId);

    @Query("UPDATE pending_sync SET retryCount = retryCount + 1 WHERE id = :id")
    int incrementRetryCount(long id);

    @Query("DELETE FROM pending_sync WHERE id = :id")
    int deleteById(long id);

    @Query("DELETE FROM pending_sync WHERE entityType = :entityType AND entityId = :entityId")
    int deleteByEntity(String entityType, String entityId);

    @Query("SELECT COUNT(*) FROM pending_sync WHERE userId = :userId")
    int countByUser(String userId);
}
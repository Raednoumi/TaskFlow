package com.isg.taskflow.data.local.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.isg.taskflow.data.local.entity.UserEntity;

import java.util.List;

@Dao
public interface UserDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertUser(UserEntity user);

    @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
    UserEntity getUserById(String userId);

    @Query("SELECT * FROM users ORDER BY fullName ASC")
    List<UserEntity> getAllUsers();

    @Query("UPDATE users SET fullName = :fullName, profilePhotoUri = :profilePhotoUri, "
            + "notificationsEnabled = :notificationsEnabled, updatedAt = :updatedAt, "
            + "syncStatus = :syncStatus WHERE id = :userId")
    int updateProfile(String userId, String fullName, String profilePhotoUri,
                      boolean notificationsEnabled, long updatedAt, String syncStatus);

    @Query("DELETE FROM users WHERE id = :userId")
    int deleteUserById(String userId);
}
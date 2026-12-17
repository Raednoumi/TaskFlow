package com.isg.taskflow.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "users")
public class UserEntity {

    @PrimaryKey
    @NonNull
    public String id = "";

    public String fullName;
    public String email;
    public String role;
    public String profilePhotoUri;
    public boolean notificationsEnabled;
    public long updatedAt;
    public String syncStatus; // SYNCED ou PENDING

    public UserEntity() {
    }
}
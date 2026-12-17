package com.isg.taskflow.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "categories")
public class CategoryEntity {

    @PrimaryKey
    @NonNull
    public String id = "";

    public String name;
    public String createdBy;
    public long updatedAt;

    public CategoryEntity() {
    }
}
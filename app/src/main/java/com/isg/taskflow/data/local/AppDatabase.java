package com.isg.taskflow.data.local;

import androidx.room.Database;
import androidx.room.RoomDatabase;

import com.isg.taskflow.data.local.dao.CategoryDao;
import com.isg.taskflow.data.local.dao.FocusSessionDao;
import com.isg.taskflow.data.local.dao.PendingSyncDao;
import com.isg.taskflow.data.local.dao.TaskDao;
import com.isg.taskflow.data.local.dao.UserDao;
import com.isg.taskflow.data.local.entity.CategoryEntity;
import com.isg.taskflow.data.local.entity.FocusSessionEntity;
import com.isg.taskflow.data.local.entity.PendingSyncEntity;
import com.isg.taskflow.data.local.entity.TaskEntity;
import com.isg.taskflow.data.local.entity.UserEntity;

@Database(
        entities = {
                UserEntity.class,
                TaskEntity.class,
                FocusSessionEntity.class,
                CategoryEntity.class,
                PendingSyncEntity.class
        },
        version = 1,
        exportSchema = false
)
public abstract class AppDatabase extends RoomDatabase {

    public abstract UserDao userDao();

    public abstract TaskDao taskDao();

    public abstract FocusSessionDao focusSessionDao();

    public abstract CategoryDao categoryDao();

    public abstract PendingSyncDao pendingSyncDao();
}
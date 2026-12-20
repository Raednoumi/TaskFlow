package com.isg.taskflow.data.local.dao;

import androidx.room.Dao;
import androidx.room.Query;
import androidx.room.Upsert;

import com.isg.taskflow.data.local.entity.CategoryEntity;

import java.util.List;

@Dao
public interface CategoryDao {

    @Upsert
    void upsertCategory(CategoryEntity category);

    @Upsert
    void upsertCategories(List<CategoryEntity> categories);

    @Query("SELECT * FROM categories ORDER BY name ASC")
    List<CategoryEntity> getAllCategories();

    @Query("SELECT * FROM categories WHERE id = :categoryId LIMIT 1")
    CategoryEntity getCategoryById(String categoryId);

    @Query("DELETE FROM categories WHERE id = :categoryId")
    int deleteCategoryById(String categoryId);

    @Query("DELETE FROM categories")
    void clearAllCategories();
}
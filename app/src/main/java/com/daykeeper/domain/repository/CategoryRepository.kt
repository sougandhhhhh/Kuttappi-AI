package com.daykeeper.domain.repository

import com.daykeeper.domain.model.Category
import kotlinx.coroutines.flow.Flow

interface CategoryRepository {
    suspend fun getCategory(id: Long): Category?
    suspend fun getAllCategories(): List<Category>
    fun observeAllCategories(): Flow<List<Category>>
    suspend fun insertCategory(category: Category): Long
    suspend fun updateCategory(category: Category): Int
    suspend fun deleteCategory(id: Long): Int
    suspend fun seedDefaultCategories()
}
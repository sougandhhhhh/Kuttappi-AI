package com.daykeeper.data.repository

import com.daykeeper.data.local.DayKeeperDatabase
import com.daykeeper.data.local.dao.CategoryDao
import com.daykeeper.data.local.entity.CategoryEntity
import com.daykeeper.domain.model.Category
import com.daykeeper.domain.repository.CategoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CategoryRepositoryImpl @Inject constructor(
    private val database: DayKeeperDatabase
) : CategoryRepository {
    private val dao: CategoryDao = database.categoryDao()

    override suspend fun getCategory(id: Long): Category? = dao.getById(id)?.toDomain()

    override suspend fun getAllCategories(): List<Category> = dao.getAll().map { it.toDomain() }

    override fun observeAllCategories(): Flow<List<Category>> = dao.observeAll().map { it.map { it.toDomain() } }

    override suspend fun insertCategory(category: Category): Long {
        val entity = category.toEntity()
        return dao.insert(entity)
    }

    override suspend fun updateCategory(category: Category): Int {
        val entity = category.toEntity()
        return dao.update(entity)
    }

    override suspend fun deleteCategory(id: Long): Int = dao.deleteById(id)

    override suspend fun seedDefaultCategories() {
        val count = dao.count()
        if (count == 0) {
            val defaults = Category.defaultCategories.map { it.toEntity() }
            dao.insertAll(defaults)
        }
    }

    private fun CategoryEntity.toDomain(): Category {
        return Category(
            id = id,
            name = name,
            color = color,
            icon = icon,
            isSystem = isSystem,
            createdAt = createdAt,
            sortOrder = sortOrder
        )
    }

    private fun Category.toEntity(): CategoryEntity {
        return CategoryEntity(
            id = id,
            name = name,
            color = color,
            icon = icon,
            isSystem = isSystem,
            createdAt = createdAt,
            sortOrder = sortOrder
        )
    }
}
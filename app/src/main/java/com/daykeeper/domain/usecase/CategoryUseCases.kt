package com.daykeeper.domain.usecase

import com.daykeeper.domain.model.Category
import com.daykeeper.domain.repository.CategoryRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetCategoriesUseCase @Inject constructor(
    private val categoryRepository: CategoryRepository
) {
    operator fun invoke(): Flow<List<Category>> = categoryRepository.observeAllCategories()
    suspend fun execute(): List<Category> = categoryRepository.getAllCategories()
}

class GetCategoryUseCase @Inject constructor(
    private val categoryRepository: CategoryRepository
) {
    suspend fun execute(id: Long): Category? = categoryRepository.getCategory(id)
}

class CreateCategoryUseCase @Inject constructor(
    private val categoryRepository: CategoryRepository
) {
    suspend fun execute(category: Category): Long = categoryRepository.insertCategory(category)
}

class UpdateCategoryUseCase @Inject constructor(
    private val categoryRepository: CategoryRepository
) {
    suspend fun execute(category: Category): Int = categoryRepository.updateCategory(category)
}

class DeleteCategoryUseCase @Inject constructor(
    private val categoryRepository: CategoryRepository
) {
    suspend fun execute(id: Long): Int = categoryRepository.deleteCategory(id)
}

class SeedCategoriesUseCase @Inject constructor(
    private val categoryRepository: CategoryRepository
) {
    suspend fun execute() = categoryRepository.seedDefaultCategories()
}
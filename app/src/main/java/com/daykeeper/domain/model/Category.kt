package com.daykeeper.domain.model

import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.serialization.Serializable

@Serializable
data class Category(
    val id: Long = 0,
    val name: String,
    val color: Int = 0xFF1E3A5F.toInt(),
    val icon: String = "calendar",
    val isSystem: Boolean = false,
    val createdAt: Instant = Clock.System.now(),
    val sortOrder: Int = 0
) {
    fun withId(id: Long): Category = copy(id = id)

    companion object {
        val defaultCategories = listOf(
            Category(id = 1, name = "Work", color = 0xFF1E3A5F.toInt(), icon = "briefcase", isSystem = true, sortOrder = 0),
            Category(id = 2, name = "Personal", color = 0xFF2E7D32.toInt(), icon = "person", isSystem = true, sortOrder = 1),
            Category(id = 3, name = "Medical", color = 0xFFC62828.toInt(), icon = "medical", isSystem = true, sortOrder = 2),
            Category(id = 4, name = "Family", color = 0xFFE65100.toInt(), icon = "family", isSystem = true, sortOrder = 3),
            Category(id = 5, name = "Other", color = 0xFF546E7A.toInt(), icon = "more", isSystem = true, sortOrder = 4)
        )
    }
}

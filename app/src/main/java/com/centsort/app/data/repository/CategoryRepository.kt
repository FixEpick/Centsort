package com.centsort.app.data.repository

import android.database.sqlite.SQLiteConstraintException
import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.data.repository.mapper.toDomain
import com.centsort.app.data.repository.mapper.toEntity
import com.centsort.app.domain.model.Category
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

class DuplicateCategoryException(message: String) : Exception(message)

@Singleton
class CategoryRepository @Inject constructor(
    private val database: CentsortDatabase
) {
    fun observeActiveByType(type: CategoryType): Flow<List<Category>> =
        database.categoryDao().observeActiveByType(type).map { list ->
            list.map { it.toDomain() }
        }

    fun observeByType(type: CategoryType): Flow<List<Category>> =
        database.categoryDao().observeByType(type).map { list ->
            list.map { it.toDomain() }
        }

    suspend fun getById(id: String): Category? =
        database.categoryDao().getById(id)?.toDomain()

    suspend fun create(
        name: String,
        type: CategoryType,
        icon: String,
        color: Long
    ): Result<Category> {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("empty name"))
        return try {
            val existingId = database.categoryDao().findIdByNameAndType(trimmed, type)
            if (existingId != null) {
                return Result.failure(DuplicateCategoryException("duplicate name"))
            }
            val now = System.currentTimeMillis()
            val sortOrder = database.categoryDao().maxSortOrder(type) + 10
            val category = Category(
                id = UUID.randomUUID().toString(),
                name = trimmed,
                type = type,
                icon = icon,
                color = color,
                sortOrder = sortOrder,
                isArchived = false,
                isSystem = false
            )
            database.categoryDao().insert(category.toEntity(createdAt = now))
            Result.success(category)
        } catch (e: SQLiteConstraintException) {
            Result.failure(DuplicateCategoryException("duplicate name"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun update(category: Category): Result<Unit> {
        val trimmed = category.name.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("empty name"))
        return try {
            val existingId = database.categoryDao()
                .findIdByNameAndType(trimmed, category.type)
            if (existingId != null && existingId != category.id) {
                return Result.failure(DuplicateCategoryException("duplicate name"))
            }
            val entity = database.categoryDao().getById(category.id)
                ?: return Result.failure(NoSuchElementException("category not found"))
            database.categoryDao().update(
                entity.copy(
                    name = trimmed,
                    icon = category.icon,
                    color = category.color,
                    updatedAt = System.currentTimeMillis()
                )
            )
            Result.success(Unit)
        } catch (e: SQLiteConstraintException) {
            Result.failure(DuplicateCategoryException("duplicate name"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun archive(id: String): Result<Unit> = setArchived(id, archived = true)

    suspend fun unarchive(id: String): Result<Unit> = setArchived(id, archived = false)

    private suspend fun setArchived(id: String, archived: Boolean): Result<Unit> {
        return try {
            val entity = database.categoryDao().getById(id)
                ?: return Result.failure(NoSuchElementException("category not found"))
            if (entity.isSystem && archived) {
                return Result.failure(IllegalStateException("system category"))
            }
            database.categoryDao().update(
                entity.copy(
                    isArchived = archived,
                    updatedAt = System.currentTimeMillis()
                )
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun reorder(type: CategoryType, idsInOrder: List<String>) {
        withContext(Dispatchers.IO) {
            database.categoryDao().reorder(idsInOrder, System.currentTimeMillis())
        }
    }
}

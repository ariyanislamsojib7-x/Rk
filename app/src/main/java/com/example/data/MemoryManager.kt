package com.example.data

import kotlinx.coroutines.flow.Flow

class MemoryManager(private val memoryDao: MemoryDao) {
    val memories: Flow<List<MemoryEntity>> = memoryDao.observeMemories()

    suspend fun getApprovedSnapshot(): List<MemoryEntity> = memoryDao.getApprovedMemories()

    suspend fun saveApprovedMemory(category: String, content: String): Long {
        val trimmed = content.trim()
        require(trimmed.isNotEmpty()) { "Memory content cannot be empty." }
        return memoryDao.insert(
            MemoryEntity(
                category = category.ifBlank { "Preference" },
                content = trimmed,
                approvedByUser = true
            )
        )
    }

    suspend fun deleteMemory(id: Long) = memoryDao.deleteById(id)

    suspend fun clearAllMemories() = memoryDao.clearAll()
}

package com.daykeeper.domain.repository

import com.daykeeper.domain.model.Event
import kotlinx.coroutines.flow.Flow

interface EventRepository {
    suspend fun getEvent(id: Long): Event?
    suspend fun getEventsByDateRange(start: Long, end: Long): List<Event>
    suspend fun getTodaysEvents(): List<Event>
    suspend fun getUpcomingEvents(limit: Int = 50): List<Event>
    suspend fun getOverdueEvents(): List<Event>
    suspend fun getAllEvents(): List<Event>
    fun observeTodaysEvents(): Flow<List<Event>>
    fun observeUpcomingEvents(): Flow<List<Event>>
    fun observeOverdueEvents(): Flow<List<Event>>
    fun observeEventsByDate(date: Long): Flow<List<Event>>
    suspend fun insertEvent(event: Event): Long
    suspend fun updateEvent(event: Event): Int
    suspend fun deleteEvent(id: Long): Int
    suspend fun completeEvent(id: Long): Int
    suspend fun cancelEvent(id: Long): Int
    suspend fun searchEvents(query: String): List<Event>
}
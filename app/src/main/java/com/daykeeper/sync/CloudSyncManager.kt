package com.daykeeper.sync

import android.content.Context
import android.util.Log
import com.daykeeper.BuildConfig
import com.daykeeper.domain.model.Alarm
import com.daykeeper.domain.model.AlarmRepeat
import com.daykeeper.domain.model.Event
import com.daykeeper.domain.model.Reminder
import com.daykeeper.domain.model.ReminderType
import com.daykeeper.domain.repository.AlarmRepository
import com.daykeeper.domain.repository.EventRepository
import com.daykeeper.domain.usecase.CreateEventUseCase
import com.daykeeper.domain.usecase.DeleteEventUseCase
import com.daykeeper.domain.usecase.UpdateEventUseCase
import com.daykeeper.reminder.scheduler.KuttappiAlarmController
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class RemoteSyncEvent(
    val sync_id: String,
    val title: String,
    val description: String = "",
    val location: String = "",
    val start_millis: Long,
    val end_millis: Long? = null,
    val category_id: Long = 1L,
    val alarm_enabled: Boolean = false,
    val alarm_minutes_before: Int = 0,
    val notification_enabled: Boolean = false,
    val notification_minutes_before: Int = 0,
    val is_deleted: Boolean = false,
    val updated_at_millis: Long
)

@Singleton
class CloudSyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val eventRepository: EventRepository,
    private val alarmRepository: AlarmRepository,
    private val createEventUseCase: CreateEventUseCase,
    private val updateEventUseCase: UpdateEventUseCase,
    private val deleteEventUseCase: DeleteEventUseCase,
    private val alarmController: KuttappiAlarmController
) {
    private val prefs by lazy {
        context.getSharedPreferences("kuttappi_sync_prefs", Context.MODE_PRIVATE)
    }

    private fun loadSyncedIds(): MutableSet<String> =
        prefs.getStringSet("synced_ids", emptySet())?.toMutableSet() ?: mutableSetOf()

    private fun saveSyncedIds(ids: Set<String>) {
        prefs.edit().putStringSet("synced_ids", ids).apply()
    }
    private val zone = TimeZone.of("Asia/Kolkata")
    private val syncMutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val _syncVersion = MutableStateFlow(0)
    val syncVersion: StateFlow<Int> = _syncVersion

    fun isConfigured(): Boolean =
        BuildConfig.SYNC_API_URL.isNotBlank() && BuildConfig.SYNC_TOKEN.isNotBlank()

    fun syncIdFor(title: String, startMillis: Long): String {
        val norm = title.trim().lowercase().replace(Regex("\\s+"), " ")
        val hash = norm.hashCode().toUInt().toString(16)
        return "evt_${startMillis}_$hash"
    }

    /**
     * Pushes a created/updated event to Neon Postgres so all 4 devices receive it immediately.
     */
    suspend fun pushEvent(
        event: Event,
        alarmEnabled: Boolean = false,
        alarmMinutesBefore: Int = 0,
        notificationEnabled: Boolean = false,
        notificationMinutesBefore: Int = 0,
        previousSyncId: String? = null
    ) = withContext(Dispatchers.IO) {
        if (!isConfigured()) return@withContext
        runCatching {
            val nowMillis = System.currentTimeMillis()
            val startMillis = event.startDateTime.toEpochMilliseconds()
            val newSyncId = syncIdFor(event.title, startMillis)

            if (previousSyncId != null && previousSyncId != newSyncId) {
                postDelete(previousSyncId, nowMillis)
            }

            val payload = RemoteSyncEvent(
                sync_id = newSyncId,
                title = event.title,
                description = event.description,
                location = event.location,
                start_millis = startMillis,
                end_millis = event.endDateTime?.toEpochMilliseconds(),
                category_id = event.categoryId,
                alarm_enabled = alarmEnabled,
                alarm_minutes_before = alarmMinutesBefore,
                notification_enabled = notificationEnabled,
                notification_minutes_before = notificationMinutesBefore,
                is_deleted = false,
                updated_at_millis = nowMillis
            )

            val bodyJson = buildJsonObject {
                put("event", json.parseToJsonElement(json.encodeToString(payload)))
            }.toString()

            val req = Request.Builder()
                .url("${BuildConfig.SYNC_API_URL.trimEnd('/')}/events/upsert")
                .header("X-Sync-Token", BuildConfig.SYNC_TOKEN)
                .header("Content-Type", "application/json")
                .post(bodyJson.toRequestBody("application/json".toMediaType()))
                .build()

            val ok = client.newCall(req).execute().use { it.isSuccessful }
            if (ok) {
                val ids = loadSyncedIds()
                if (previousSyncId != null && previousSyncId != newSyncId) {
                    ids.remove(previousSyncId)
                }
                ids.add(newSyncId)
                saveSyncedIds(ids)
            }
            ok
        }
    }

    /**
     * Hard-deletes an event from Neon Postgres so only upcoming and expired events remain in the DB.
     */
    suspend fun pushDelete(title: String, startMillis: Long) = withContext(Dispatchers.IO) {
        if (!isConfigured()) return@withContext
        runCatching {
            val sid = syncIdFor(title, startMillis)
            postDelete(sid, System.currentTimeMillis())
            val ids = loadSyncedIds()
            if (ids.remove(sid)) {
                saveSyncedIds(ids)
            }
        }
    }

    private fun postDelete(syncId: String, updatedAtMillis: Long) {
        val bodyJson = buildJsonObject {
            put("sync_id", syncId)
            put("updated_at_millis", updatedAtMillis)
        }.toString()

        val req = Request.Builder()
            .url("${BuildConfig.SYNC_API_URL.trimEnd('/')}/events/delete")
            .header("X-Sync-Token", BuildConfig.SYNC_TOKEN)
            .header("Content-Type", "application/json")
            .post(bodyJson.toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(req).execute().use { it.isSuccessful }
    }

    /**
     * Full two-way pull+push sync against Neon Postgres.
     * Safe to call repeatedly (on app launch, resume, and periodic foreground polling).
     */
    suspend fun syncNow() = withContext(Dispatchers.IO) {
        if (!isConfigured()) return@withContext
        if (!syncMutex.tryLock()) return@withContext
        try {
            val req = Request.Builder()
                .url("${BuildConfig.SYNC_API_URL.trimEnd('/')}/events?since=0")
                .header("X-Sync-Token", BuildConfig.SYNC_TOKEN)
                .get()
                .build()

            val remoteEvents: List<RemoteSyncEvent> = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.e("CloudSync", "Pull failed HTTP ${resp.code}")
                    return@withContext
                }
                val raw = resp.body?.string() ?: return@withContext
                val arr = json.parseToJsonElement(raw).jsonObject["events"]?.jsonArray ?: return@withContext
                arr.mapNotNull {
                    runCatching { json.decodeFromString<RemoteSyncEvent>(it.toString()) }
                        .onFailure { err -> Log.e("CloudSync", "Decode failed", err) }
                        .getOrNull()
                }
            }
            Log.d("CloudSync", "Pulled ${remoteEvents.size} remote event(s)")

            val remoteById = remoteEvents.associateBy { it.sync_id }
            val localEvents = runCatching { eventRepository.getAllEvents() }.getOrDefault(emptyList())
            val localBySyncId = localEvents.associateBy {
                syncIdFor(it.title, it.startDateTime.toEpochMilliseconds())
            }

            var changed = false

            // 1. Apply remote changes & deletions locally
            for (remote in remoteEvents) {
                val local = localBySyncId[remote.sync_id]
                if (remote.is_deleted) {
                    if (local != null) {
                        runCatching { deleteEventUseCase.execute(local.id) }
                        // Cancel matching local alarm if present
                        val dt = local.startDateTime.toLocalDateTime(zone)
                        val matchingAlarms = runCatching { alarmRepository.getAllAlarms() }
                            .getOrDefault(emptyList())
                            .filter { it.date == dt.date && it.title.equals(local.title, ignoreCase = true) }
                        matchingAlarms.forEach { a ->
                            alarmController.cancelAlarm(a.id)
                            alarmRepository.deleteAlarm(a.id)
                        }
                        changed = true
                    }
                    continue
                }

                if (local == null) {
                    val startInstant = Instant.fromEpochMilliseconds(remote.start_millis)
                    val endInstant = remote.end_millis?.let { Instant.fromEpochMilliseconds(it) }
                    val newEvent = Event(
                        title = remote.title,
                        description = remote.description,
                        location = remote.location,
                        startDateTime = startInstant,
                        endDateTime = endInstant,
                        categoryId = remote.category_id
                    )

                    val reminders = if (remote.notification_enabled && remote.start_millis > System.currentTimeMillis()) {
                        val trigger = (remote.start_millis - remote.notification_minutes_before * 60_000L)
                            .coerceAtLeast(System.currentTimeMillis() + 5_000L)
                        listOf(
                            Reminder(
                                eventId = 0L,
                                triggerAt = Instant.fromEpochMilliseconds(trigger),
                                type = ReminderType.BeforeEvent,
                                isEnabled = true
                            )
                        )
                    } else {
                        emptyList()
                    }

                    runCatching { createEventUseCase.execute(newEvent, reminders) }
                        .onSuccess { id -> Log.d("CloudSync", "Inserted remote event id=$id title=${newEvent.title}") }
                        .onFailure { err -> Log.e("CloudSync", "Insert failed for ${newEvent.title}", err) }

                    // Schedule matching local alarm on this device if event is in the future
                    if (remote.alarm_enabled) {
                        val alarmMillis = (remote.start_millis - remote.alarm_minutes_before * 60_000L)
                        if (alarmMillis > System.currentTimeMillis()) {
                            val alarmDt = Instant.fromEpochMilliseconds(alarmMillis).toLocalDateTime(zone)
                            val alarm = Alarm(
                                title = remote.title,
                                date = alarmDt.date,
                                time = alarmDt.time,
                                triggerAtMillis = alarmMillis,
                                repeat = AlarmRepeat.NONE,
                                isEnabled = true
                            )
                            val alarmId = runCatching { alarmRepository.insertAlarm(alarm) }.getOrNull()
                            if (alarmId != null) {
                                alarmController.scheduleAlarm(alarm.withId(alarmId))
                            }
                        }
                    }
                    changed = true
                } else if (remote.description != local.description || remote.location != local.location) {
                    val updated = local.copy(
                        description = remote.description,
                        location = remote.location,
                        endDateTime = remote.end_millis?.let { Instant.fromEpochMilliseconds(it) }
                    )
                    runCatching { updateEventUseCase.execute(updated, emptyList()) }
                    changed = true
                }
            }

            // 2. Partition local events not present on Neon:
            //    - Already in previously-synced set -> hard-deleted by another device -> delete locally!
            //    - Never synced before -> created offline on this device -> push to Neon!
            val knownSyncedIds = loadSyncedIds()
            val deletedRemotely = localEvents.filter { ev ->
                val sid = syncIdFor(ev.title, ev.startDateTime.toEpochMilliseconds())
                sid !in remoteById && sid in knownSyncedIds
            }
            val missingOnRemote = localEvents.filter { ev ->
                val sid = syncIdFor(ev.title, ev.startDateTime.toEpochMilliseconds())
                sid !in remoteById && sid !in knownSyncedIds
            }

            if (deletedRemotely.isNotEmpty()) {
                val allAlarms = runCatching { alarmRepository.getAllAlarms() }.getOrDefault(emptyList())
                for (ev in deletedRemotely) {
                    runCatching { deleteEventUseCase.execute(ev.id) }
                    val dt = ev.startDateTime.toLocalDateTime(zone)
                    allAlarms
                        .filter { it.date == dt.date && it.title.equals(ev.title, ignoreCase = true) }
                        .forEach { a ->
                            alarmController.cancelAlarm(a.id)
                            alarmRepository.deleteAlarm(a.id)
                        }
                    changed = true
                }
                Log.d("CloudSync", "Removed ${deletedRemotely.size} event(s) hard-deleted on Neon")
            }

            val updatedSyncedIds = remoteEvents.filter { !it.is_deleted }.map { it.sync_id }.toMutableSet()
            if (missingOnRemote.isNotEmpty()) {
                val nowMillis = System.currentTimeMillis()
                val payloads = missingOnRemote.map { ev ->
                    val desc = ev.description
                    val hasAlarm = desc.contains("Alarm", ignoreCase = true) || desc.contains("അലാറം")
                    val hasNotif = desc.contains("Notification", ignoreCase = true) || desc.contains("നോട്ടിഫിക്കേഷൻ") || ev.reminderIds.isNotEmpty()
                    RemoteSyncEvent(
                        sync_id = syncIdFor(ev.title, ev.startDateTime.toEpochMilliseconds()),
                        title = ev.title,
                        description = ev.description,
                        location = ev.location,
                        start_millis = ev.startDateTime.toEpochMilliseconds(),
                        end_millis = ev.endDateTime?.toEpochMilliseconds(),
                        category_id = ev.categoryId,
                        alarm_enabled = hasAlarm,
                        notification_enabled = hasNotif,
                        is_deleted = false,
                        updated_at_millis = nowMillis
                    )
                }
                val bodyJson = buildJsonObject {
                    put("events", json.parseToJsonElement(json.encodeToString(payloads)))
                }.toString()
                val pushReq = Request.Builder()
                    .url("${BuildConfig.SYNC_API_URL.trimEnd('/')}/events/upsert")
                    .header("X-Sync-Token", BuildConfig.SYNC_TOKEN)
                    .header("Content-Type", "application/json")
                    .post(bodyJson.toRequestBody("application/json".toMediaType()))
                    .build()
                val pushedOk = runCatching { client.newCall(pushReq).execute().use { it.isSuccessful } }.getOrDefault(false)
                if (pushedOk) {
                    payloads.forEach { updatedSyncedIds.add(it.sync_id) }
                }
            }
            saveSyncedIds(updatedSyncedIds)

            if (changed) {
                _syncVersion.value += 1
            }
        } catch (e: Exception) {
            Log.e("CloudSync", "syncNow failed: ${e.message}", e)
        } finally {
            syncMutex.unlock()
        }
    }
}

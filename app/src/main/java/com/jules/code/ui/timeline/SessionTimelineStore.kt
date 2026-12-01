package com.jules.code.ui.timeline

import com.jules.code.data.local.CachedSessionActivitiesEntity
import com.jules.code.data.local.CachedSessionEntity
import com.jules.code.data.local.JulesDao
import com.jules.code.data.model.JulesActivity
import com.jules.code.data.model.MessageEvent
import com.jules.code.data.model.parseActivityTimestamp
import com.jules.code.data.model.sortActivitiesChronologically
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 세션 타임라인의 메모리·디스크 캐시, 단건 활동 상세 LRU, 증분 커서 병합 및 미반영 메시지를
 * 단일 소유하는 SPM 상태 관리 모듈입니다.
 * 삭제와 캐시 쓰기의 순서, Room 행 크기(512KiB), 메모리 상한(4세션/8단건 상세)을 한곳에서 보장합니다.
 */
class SessionTimelineStore(private val dao: JulesDao, private val json: Json) {
    private val cacheMutex = Mutex()
    private val deleted = Collections.synchronizedSet(mutableSetOf<String>())
    private val memory = ConcurrentHashMap<String, List<JulesActivity>>()
    private val optimistic = ConcurrentHashMap<String, CopyOnWriteArrayList<JulesActivity>>()

    /** 여러 활동 항목을 연속으로 펼쳐도 큰 원문 다운로드는 최대 2개만 동시 실행합니다. */
    private val detailLoadSemaphore = Semaphore(2)

    /** 원문은 파일에 두고 최근 8개 단건 활동 상세 메타데이터만 메모리에 유지합니다. */
    private val loadedDetails = Collections.synchronizedMap(
        object : LinkedHashMap<String, JulesActivity>(8, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, JulesActivity>?): Boolean = size > 8
        }
    )

    /** 삭제 표식이 있는 세션의 늦은 조회나 화면 재진입을 차단합니다. */
    fun isDeleted(sessionId: String): Boolean = sessionId in deleted

    /** 재진입 화면에서 즉시 표시할 활동 스냅샷을 반환합니다. */
    fun cached(sessionId: String): List<JulesActivity>? = memory[sessionId]

    /** 서버 인덱스에 아직 반영되지 않은 사용자 메시지의 스냅샷을 반환합니다. */
    fun pending(sessionId: String): List<JulesActivity> = optimistic[sessionId]?.toList().orEmpty()

    /**
     * 단건 활동 상세 조회를 캐시 키 기준으로 조회합니다.
     */
    fun getLoadedDetail(apiKeyId: Long, sessionId: String, activityId: String): JulesActivity? =
        loadedDetails[detailKey(apiKeyId, sessionId, activityId)]

    /**
     * 단건 활동 상세 조회 결과를 LRU 캐시에 보관합니다.
     */
    fun putLoadedDetail(apiKeyId: Long, sessionId: String, activityId: String, activity: JulesActivity) {
        if (isDeleted(sessionId)) return
        loadedDetails[detailKey(apiKeyId, sessionId, activityId)] = activity
    }

    /**
     * 활동 상세 원문 요청을 동시성 상한(최대 2개) 안에서 실행합니다.
     */
    suspend fun <T> withDetailLoadPermit(block: suspend () -> T): T = detailLoadSemaphore.withPermit { block() }

    /**
     * API 키 전환 시 이전 키에 속한 단건 상세 캐시를 정리해 메모리 누수와 교차 노출을 방지합니다.
     */
    fun clearDetailsForKey(apiKeyId: Long) {
        val prefix = "$apiKeyId/"
        synchronized(loadedDetails) {
            loadedDetails.keys.removeAll { it.startsWith(prefix) }
        }
    }

    /**
     * Room 디스크 캐시에 저장된 활동 목록을 복원하고 메모리에 반영합니다.
     * ViewModel이 `dao.getCachedActivities`를 직접 우회하지 않도록 단일 읽기 경로를 제공합니다.
     */
    suspend fun loadActivitiesFromDisk(sessionId: String, selectedSessionId: String?): List<JulesActivity>? {
        if (isDeleted(sessionId)) return null
        val cachedRow = try {
            dao.getCachedActivities(sessionId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        } ?: return null

        val decoded = runCatching {
            withContext(Dispatchers.Default) {
                json.decodeFromString<List<JulesActivity>>(cachedRow.activitiesJson)
            }
        }.getOrNull() ?: return null

        if (decoded.isNotEmpty() && !isDeleted(sessionId)) {
            remember(sessionId, decoded, selectedSessionId)
        }
        return decoded
    }

    /**
     * 증분 조회(`createTime` 쿼리 파라미터)에 사용할 최신 서버 확정 활동의 생성 시각을 반환합니다.
     * 낙관적(미반영) 메시지와 빈 타임스탬프는 커서에서 제외합니다.
     */
    fun latestConfirmedCreateTime(sessionId: String): String? {
        val existing = memory[sessionId].orEmpty()
        return existing
            .filter { !it.id.startsWith("optimistic-") && it.createTime.isNotBlank() }
            .maxByOrNull { parseActivityTimestamp(it.createTime) }
            ?.createTime
    }

    /**
     * 증분 조회로 수신한 신규 활동 요약과 기존 활동 목록을 활동 ID 기준으로 중복 없이 병합합니다.
     * 이미 상세가 로드된 항목(`detailsLoaded = true`)이나 LRU 캐시 항목은 요약으로 덮어쓰지 않고 보존합니다.
     */
    fun mergeIncremental(
        apiKeyId: Long,
        sessionId: String,
        existingActivities: List<JulesActivity>,
        incomingActivities: List<JulesActivity>
    ): List<JulesActivity> {
        val byKey = LinkedHashMap<String, JulesActivity>()
        existingActivities.forEach { act ->
            val key = activityKey(act)
            val resolved = loadedDetails[detailKey(apiKeyId, sessionId, key)] ?: act
            byKey[key] = resolved
        }
        incomingActivities.forEach { incoming ->
            val key = activityKey(incoming)
            val detail = loadedDetails[detailKey(apiKeyId, sessionId, key)]
            val prev = byKey[key]
            byKey[key] = when {
                detail != null -> detail
                prev != null && prev.detailsLoaded -> prev
                else -> incoming
            }
        }
        return sortActivitiesChronologically(byKey.values.toList())
    }

    /** 서버 반영 전까지 사용자 메시지를 화면에 유지합니다. */
    @Synchronized
    fun enqueue(sessionId: String, activity: JulesActivity) {
        if (isDeleted(sessionId)) return
        optimistic.getOrPut(sessionId) { CopyOnWriteArrayList() }.add(activity)
    }

    /** 전송 실패한 메시지만 제거하여 다른 미반영 메시지는 유지합니다. */
    fun reject(sessionId: String, activityId: String) {
        optimistic[sessionId]?.removeAll { it.id == activityId }
    }

    /** 디스크 복원과 데모 활동도 현재 화면을 보존하며 최대 네 세션만 유지합니다. */
    @Synchronized
    fun remember(sessionId: String, items: List<JulesActivity>, selectedSessionId: String?) {
        if (isDeleted(sessionId)) return
        memory[sessionId] = items
        memory.keys.filter { it != sessionId && it != selectedSessionId }
            .take((memory.size - 4).coerceAtLeast(0))
            .forEach { memory.remove(it) }
    }

    /** 서버 원문은 보존하고, 서버에 확인된 미반영 메시지만 제거한 뒤 시간순으로 합칩니다. */
    fun merge(sessionId: String, serverActivities: List<JulesActivity>): List<JulesActivity> {
        val normalized = serverActivities.map { activity ->
            activity.resolvedUserMessage?.let { message ->
                activity.copy(userMessaged = MessageEvent(message = message), userMessage = null)
            } ?: activity
        }
        val pendingList = optimistic[sessionId]
        if (pendingList.isNullOrEmpty()) return sortActivitiesChronologically(normalized)
        val serverTexts = normalized.mapNotNull { it.resolvedUserMessage?.trim() }.toSet()
        pendingList.removeAll { activity ->
            val text = activity.resolvedUserMessage?.trim().orEmpty()
            text.isEmpty() || serverTexts.any { it == text || it.startsWith(text) }
        }
        return sortActivitiesChronologically(normalized + pendingList)
    }

    /** 삭제 이후 도착한 목록을 걸러내고, 프로필 전체 교체도 동일한 쓰기 순서를 따르게 합니다. */
    suspend fun cacheSessions(items: List<CachedSessionEntity>, replaceForKey: Long? = null) = cacheMutex.withLock {
        val remaining = items.filterNot { isDeleted(it.sessionId) }
        if (replaceForKey == null) dao.upsertSessions(remaining)
        else dao.replaceSessionsForApiKey(replaceForKey, remaining)
    }

    /** 선택적 디스크 저장 실패는 허용하되 취소와 512KiB 행 제한, 삭제 직렬화는 보존합니다. */
    suspend fun cacheActivities(sessionId: String, items: List<JulesActivity>, selectedSessionId: String?) = cacheMutex.withLock {
        if (isDeleted(sessionId)) return@withLock
        val encoded = withContext(Dispatchers.Default) { json.encodeToString(items) }
        if (encoded.toByteArray(Charsets.UTF_8).size <= 512 * 1024) {
            try {
                dao.upsertCachedActivities(CachedSessionActivitiesEntity(sessionId, encoded))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // 선택적 캐시 실패가 정상 네트워크 결과와 화면 표시를 중단하지 않게 합니다.
            }
        }
        remember(sessionId, items, selectedSessionId)
    }

    /** 캐시 쓰기와 직렬화된 삭제 표식으로 늦은 응답의 세션 복원을 차단하고 단건 상세 캐시도 함께 정리합니다. */
    suspend fun deleteSession(sessionId: String) = cacheMutex.withLock {
        synchronized(this@SessionTimelineStore) { deleted.add(sessionId) }
        dao.deleteSessionCache(sessionId)
        memory.remove(sessionId)
        optimistic.remove(sessionId)
        val sessionSegment = "/$sessionId/"
        synchronized(loadedDetails) {
            loadedDetails.keys.removeAll { it.contains(sessionSegment) }
        }
        Unit
    }

    /** 삭제 실패 시 기존 동작처럼 표식을 해제하여 사용자가 재시도할 수 있게 합니다. */
    suspend fun rollbackDeletion(sessionId: String) = cacheMutex.withLock {
        deleted.remove(sessionId)
        Unit
    }

    private fun detailKey(apiKeyId: Long, sessionId: String, activityId: String): String =
        "$apiKeyId/$sessionId/$activityId"

    private fun activityKey(activity: JulesActivity): String =
        activity.id.ifBlank { activity.name.substringAfterLast('/') }.ifBlank { "${activity.originator}:${activity.createTime}" }
}

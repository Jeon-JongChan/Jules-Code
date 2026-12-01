package com.jules.code

import com.jules.code.data.local.AppPreferencesStore
import com.jules.code.data.local.CachedSessionEntity
import com.jules.code.data.local.JulesDao
import com.jules.code.data.model.JulesActivity
import com.jules.code.data.model.JulesSession
import com.jules.code.data.model.JulesSource
import com.jules.code.data.model.MessageEvent
import com.jules.code.data.remote.JulesApiClient
import com.jules.code.domain.JulesCatalog
import com.jules.code.domain.SessionDomainPolicy
import com.jules.code.ui.timeline.SessionTimelineStore
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.lang.reflect.Proxy
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Gemini 업그레이드에 따른 Jules 모델·API 변화 및 SPM 소유자 계약을 검증하는 회귀 단위 테스트입니다. */
class JulesDomainAndApiChangesTest {

    /** 공식 Jules 기반 모델 목록과 레거시 GEMINI_3_6_FLASH 하위 호환 매핑을 검증합니다. */
    @Test
    fun catalogMatchesOfficialJulesModelsAndMigratesLegacyFlashId() {
        assertEquals(
            listOf(JulesCatalog.MODEL_GEMINI_3_1_PRO, JulesCatalog.MODEL_GEMINI_3_FLASH),
            JulesCatalog.AVAILABLE_MODELS.map { it.id }
        )
        assertEquals("Gemini 3.1 Pro", JulesCatalog.resolveModel("GEMINI_3_1_PRO").shortName)
        assertEquals("Gemini 3 Flash", JulesCatalog.resolveModel("GEMINI_3_FLASH").shortName)
        assertEquals(JulesCatalog.MODEL_GEMINI_3_FLASH, JulesCatalog.resolveModel("GEMINI_3_6_FLASH").id)
        assertEquals(JulesCatalog.MODEL_GEMINI_3_1_PRO, JulesCatalog.resolveModel("UNKNOWN_MODEL").id)
    }

    /** 요금제 티어 순환 규칙과 공식 읽기 전용·종료 날짜 경계를 검증합니다. */
    @Test
    fun catalogCyclesTiersAndClassifiesServiceLifecycleDates() {
        assertEquals("PRO", JulesCatalog.nextTierCode("FREE"))
        assertEquals("ULTRA", JulesCatalog.nextTierCode("PRO"))
        assertEquals("FREE", JulesCatalog.nextTierCode("ULTRA"))

        assertEquals(JulesCatalog.ServicePhase.ACTIVE, JulesCatalog.servicePhase(LocalDate.of(2026, 11, 10)))
        assertEquals(JulesCatalog.ServicePhase.READ_ONLY, JulesCatalog.servicePhase(LocalDate.of(2026, 11, 11)))
        assertEquals(JulesCatalog.ServicePhase.READ_ONLY, JulesCatalog.servicePhase(LocalDate.of(2026, 12, 31)))
        assertEquals(JulesCatalog.ServicePhase.SUNSET, JulesCatalog.servicePhase(LocalDate.of(2027, 1, 1)))
    }

    /** 터키어 등 비영어 기본 로케일과 WAITING_FOR_* 변형에서도 세션 상태 분류가 일관되는지 검증합니다. */
    @Test
    fun sessionStateClassificationIsLocaleSafeAndSupportsWaitingVariants() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale("tr", "TR"))
            assertEquals(SessionDomainPolicy.SessionState.IN_PROGRESS, SessionDomainPolicy.SessionState.fromRaw("in_progress"))
            assertTrue(SessionDomainPolicy.SessionState.fromRaw("in_progress").isWorking)
            assertTrue(SessionDomainPolicy.SessionState.fromRaw("WAITING_FOR_PLAN_APPROVAL").isAwaitingPlanApproval)
            assertTrue(SessionDomainPolicy.SessionState.fromRaw("WAITING_FOR_USER_FEEDBACK").isAwaitingUser)
            assertTrue(JulesSession(state = "WAITING_FOR_PLAN_APPROVAL").isAlive)
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    /** 24시간 롤링 집계는 +09:00 오프셋 ISO 타임스탬프를 포함하고 24시간 이전 세션은 제외하는지 검증합니다. */
    @Test
    fun rolling24hCountParsesOffsetTimestampsAccurately() {
        val now = Instant.parse("2026-12-02T00:00:00Z").toEpochMilli()
        val sessions = listOf(
            cachedSession(id = "recent-utc", createTime = "2026-12-01T12:00:00Z"),
            cachedSession(id = "recent-kst", createTime = "2026-12-02T08:30:00+09:00"),
            cachedSession(id = "expired", createTime = "2026-11-30T23:59:59Z")
        )
        assertEquals(2, SessionDomainPolicy.countRolling24hSessions(sessions, now))
    }

    /** Repoless 캐시 세션을 모델로 복원할 때 sourceContext가 null로 보존되는지 검증합니다. */
    @Test
    fun repolessCachedSessionPreservesNullSourceContext() {
        val repolessEntity = cachedSession(
            id = "repoless-1",
            repoDisplay = SessionDomainPolicy.REPOLESS_DISPLAY_LABEL
        )
        val restored = SessionDomainPolicy.toSessionModel(repolessEntity)
        assertNull(restored.sourceContext)
        assertTrue(SessionDomainPolicy.isRepoless(restored.repoDisplay))

        val repoEntity = cachedSession(id = "repo-1", repoDisplay = "google/jules-samples")
        val restoredRepo = SessionDomainPolicy.toSessionModel(repoEntity)
        assertEquals("sources/github/google/jules-samples", restoredRepo.sourceContext?.source)
    }

    /** githubRepo 메타데이터가 비어 있어도 toCachedSource가 fallback 저장소명을 보존하는지 검증합니다. */
    @Test
    fun toCachedSourceFallsBackWhenGithubRepoIsMissing() {
        val source = JulesSource(name = "sources/github/org/demo-repo", id = "github/org/demo-repo", githubRepo = null)
        val entity = SessionDomainPolicy.toCachedSource(source)
        assertEquals("org", entity.owner)
        assertEquals("demo-repo", entity.repo)
        assertEquals(listOf("main"), SessionDomainPolicy.branchList(entity))
    }

    /** 목록(캐시)과 상세(타임라인)가 에이전트 지연 상태에서 동일한 스턱 판정을 내리는지 검증합니다. */
    @Test
    fun listAndDetailStalledPolicyAgreeWhenAgentIsSilent() {
        val started = "2026-12-01T10:00:00Z"
        val userSent = "2026-12-01T10:06:00Z"
        val now = Instant.parse("2026-12-01T10:07:00Z").toEpochMilli()

        val cached = cachedSession(
            id = "stalled-1",
            state = "IN_PROGRESS",
            createTime = started,
            lastActivityTime = userSent,
            lastOriginator = "user",
            unansweredUserCount = 1
        )
        val detail = SessionDomainPolicy.diagnoseSessionHealth(
            session = JulesSession(name = "sessions/stalled-1", state = "IN_PROGRESS", createTime = started),
            activities = listOf(
                JulesActivity(id = "a1", originator = "agent", createTime = started),
                JulesActivity(id = "u1", originator = "user", createTime = userSent, userMessaged = MessageEvent(message = "진행 상황 알려줘"))
            ),
            nowMillis = now
        )
        assertTrue(detail.isStalled)
        assertTrue(SessionDomainPolicy.isCachedSessionStalled(cached, now))
    }

    /** AppPreferencesStore가 레거시 모델 ID 정규화·저장소 슬러그·기본 요청 문구를 단일 규칙으로 처리하는지 검증합니다. */
    @Test
    fun preferencesStoreProvidesTypedSettingsAndRepoNotes() {
        val raw = mapOf(
            AppPreferencesStore.Keys.APP_LANGUAGE to "ko",
            AppPreferencesStore.Keys.MODEL_ID to "GEMINI_3_6_FLASH",
            AppPreferencesStore.Keys.DEFAULT_PROMPT_ENABLED to "true",
            AppPreferencesStore.Keys.DEFAULT_PROMPT_TEXT to "테스트를 포함해 주세요.",
            AppPreferencesStore.Keys.envScript("myorg_myrepo") to "./gradlew test"
        )
        val settings = AppPreferencesStore.snapshot(raw)
        assertEquals("ko", settings.appLanguage)
        assertEquals(JulesCatalog.MODEL_GEMINI_3_FLASH, settings.preferredModel.id)
        assertTrue(settings.defaultPromptEnabled)

        val notes = AppPreferencesStore.repoNotes(raw, "MyOrg", "MyRepo")
        assertTrue(notes.isConfigured)
        assertEquals("./gradlew test", notes.setupScript)
        assertEquals("버그 수정\n\n테스트를 포함해 주세요.", AppPreferencesStore.composeOutgoingPrompt("버그 수정", raw))
    }

    /** 2026년 Jules API createTime 필터가 실제 HTTP 요청 쿼리로 인코딩되어 전송되는지 검증합니다. */
    @Test
    fun listAllActivitiesSendsCreateTimeCursorParameter(): Unit = runBlocking {
        val requestLines = CopyOnWriteArrayList<String>()
        val failure = AtomicReference<Throwable?>()
        val server = ServerSocket().apply { bind(InetSocketAddress("127.0.0.1", 0)) }
        val worker = thread(isDaemon = true, name = "jules-createtime-fixture") {
            try {
                server.accept().use { socket ->
                    socket.soTimeout = 5000
                    val input = DataInputStream(socket.getInputStream())
                    val header = StringBuilder()
                    while (!header.endsWith("\r\n\r\n")) {
                        val next = input.read()
                        check(next >= 0)
                        header.append(next.toChar())
                    }
                    requestLines.add(header.toString().lineSequence().first())
                    val body = """{"activities":[]}""".toByteArray(StandardCharsets.UTF_8)
                    socket.getOutputStream().apply {
                        write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray(StandardCharsets.US_ASCII))
                        write(body)
                        flush()
                    }
                }
            } catch (error: Throwable) {
                failure.set(error)
            }
        }
        try {
            val client = JulesApiClient(baseUrl = "http://127.0.0.1:${server.localPort}/v1alpha")
            val cursor = "2026-11-10T01:02:03.456Z"
            client.listAllActivities("fixture-key", "sess-42", createTime = cursor).getOrThrow()
            assertEquals(1, requestLines.size)
            assertTrue(requestLines.single().contains("createTime=2026-11-10T01%3A02%3A03.456Z"))
        } finally {
            server.close()
            worker.join(2000)
        }
        failure.get()?.let { throw it }
    }

    /** 증분 병합 시 이미 상세가 로드된 활동이 요약으로 덮이지 않고 삭제 시 상세 LRU도 정리되는지 검증합니다. */
    @Test
    fun timelineStoreIncrementalMergePreservesLoadedDetailsAndClearsOnDelete(): Unit = runBlocking {
        val store = SessionTimelineStore(noopDao(), Json)
        val loadedDetail = JulesActivity(
            id = "act-1",
            originator = "agent",
            createTime = "2026-12-01T00:00:00Z",
            agentMessaged = MessageEvent(message = "전체 상세 본문"),
            detailsLoaded = true
        )
        store.putLoadedDetail(1L, "sess-1", "act-1", loadedDetail)
        val summaryAct1 = loadedDetail.copy(agentMessaged = MessageEvent(message = ""), detailsLoaded = false)
        val incomingAct2 = JulesActivity(
            id = "act-2",
            originator = "agent",
            createTime = "2026-12-01T00:01:00Z",
            description = "신규 활동"
        )

        val merged = store.mergeIncremental(1L, "sess-1", listOf(summaryAct1), listOf(summaryAct1, incomingAct2))
        assertEquals(2, merged.size)
        assertTrue(merged[0].detailsLoaded)
        assertEquals("전체 상세 본문", merged[0].resolvedAgentMessage)
        assertEquals("act-2", merged[1].id)

        store.remember("sess-1", merged, "sess-1")
        assertEquals("2026-12-01T00:01:00Z", store.latestConfirmedCreateTime("sess-1"))

        store.deleteSession("sess-1")
        assertNull(store.getLoadedDetail(1L, "sess-1", "act-1"))
    }

    /** 닫는 중괄호가 없는 비정상 대용량 응답에서도 compactActivityJson이 인덱스 예외를 내지 않는지 검증합니다. */
    @Test
    fun readActivitiesBoundedHandlesMissingClosingBraceSafely() {
        val client = JulesApiClient()
        val payload = ("\"" + "a".repeat(3000) + "\"").toByteArray(StandardCharsets.UTF_8)
        val result = client.readActivitiesBounded(ByteArrayInputStream(payload), saveContent = true)
        assertFalse(result.isEmpty())
    }

    private fun cachedSession(
        id: String,
        state: String = "COMPLETED",
        repoDisplay: String = "org/repo",
        createTime: String = "2026-12-01T00:00:00Z",
        lastActivityTime: String = createTime,
        lastOriginator: String = "agent",
        unansweredUserCount: Int = 0
    ) = CachedSessionEntity(
        sessionId = id,
        name = "sessions/$id",
        title = id,
        prompt = id,
        state = state,
        repoDisplay = repoDisplay,
        branchDisplay = "main",
        prUrl = "",
        prTitle = "",
        createTime = createTime,
        updateTime = createTime,
        apiKeyId = 1L,
        lastActivityTime = lastActivityTime,
        lastOriginator = lastOriginator,
        unansweredUserCount = unansweredUserCount
    )

    private fun noopDao(): JulesDao = Proxy.newProxyInstance(
        JulesDao::class.java.classLoader,
        arrayOf(JulesDao::class.java)
    ) { _, _, _ -> Unit } as JulesDao
}

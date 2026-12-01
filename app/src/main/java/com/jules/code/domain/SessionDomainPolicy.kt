package com.jules.code.domain

import com.jules.code.data.local.ApiKeyEntity
import com.jules.code.data.local.CachedSessionEntity
import com.jules.code.data.local.CachedSourceEntity
import com.jules.code.data.model.GithubRepoContext
import com.jules.code.data.model.JulesActivity
import com.jules.code.data.model.JulesSession
import com.jules.code.data.model.JulesSource
import com.jules.code.data.model.PullRequestOutput
import com.jules.code.data.model.SessionOutput
import com.jules.code.data.model.SourceContext
import com.jules.code.data.model.parseActivityTimestamp
import com.jules.code.data.model.sortActivitiesChronologically
import java.util.Locale

/**
 * 세션 상태 분류, 목록·상세 통합 지연(Stalled) 진단, API 키별 할당량 집계,
 * 원격↔로컬 엔티티 매핑 및 Repoless 정규화를 단일 소유하는 도메인 정책 모듈입니다.
 */
object SessionDomainPolicy {
    /** 에이전트 마지막 응답 이후 무응답 멈춤(Stalled) 의심 임계값(5분)입니다. */
    const val STALLED_AGENT_THRESHOLD_MS = 5L * 60L * 1000L

    /** 사용자의 후속 메시지 전송 이후 에이전트 무응답 임계값(2분)입니다. */
    const val STALLED_USER_MSG_THRESHOLD_MS = 2L * 60L * 1000L

    /** 저장소 연결이 없는 Repoless 세션의 기본 표시 이름입니다. */
    const val REPOLESS_DISPLAY_LABEL = "Repoless (Cloud VM)"

    /**
     * Google Jules API의 세션 생명주기 상태를 로케일 무관하게 분류하는 정규 열거형입니다.
     */
    enum class SessionState {
        QUEUED,
        PLANNING,
        AWAITING_PLAN_APPROVAL,
        AWAITING_USER_FEEDBACK,
        IN_PROGRESS,
        PAUSED,
        COMPLETED,
        FAILED,
        UNSPECIFIED;

        /** 동시 실행 슬롯을 점유하는 활성 상태인지 여부입니다. */
        val isAlive: Boolean
            get() = this == QUEUED ||
                this == PLANNING ||
                this == IN_PROGRESS ||
                this == AWAITING_PLAN_APPROVAL ||
                this == AWAITING_USER_FEEDBACK

        /** 에이전트가 자율 실행 중이라 무응답 지연 진단 대상이 되는 상태인지 여부입니다. */
        val isWorking: Boolean
            get() = this == QUEUED || this == PLANNING || this == IN_PROGRESS

        /** 계획 승인 또는 추가 피드백 등 사용자 입력을 기다리는 상태인지 여부입니다. */
        val isAwaitingUser: Boolean
            get() = this == AWAITING_PLAN_APPROVAL || this == AWAITING_USER_FEEDBACK

        /** 실행 계획 승인 액션을 노출해야 하는 상태인지 여부입니다. */
        val isAwaitingPlanApproval: Boolean
            get() = this == AWAITING_PLAN_APPROVAL

        /** 실시간 고속 폴링을 종료해도 되는 정지/종료 상태인지 여부입니다. */
        val isTerminalOrPaused: Boolean
            get() = this == COMPLETED || this == FAILED || this == PAUSED

        companion object {
            /**
             * 원격 상태 문자열을 `Locale.ROOT` 기준으로 안전하게 정규화합니다.
             * 공식 enum(`AWAITING_*`)과 일부 문서 변형(`WAITING_FOR_*`)을 함께 호환합니다.
             */
            fun fromRaw(raw: String?): SessionState = when (raw?.trim()?.uppercase(Locale.ROOT)) {
                "QUEUED" -> QUEUED
                "PLANNING" -> PLANNING
                "AWAITING_PLAN_APPROVAL", "WAITING_FOR_PLAN_APPROVAL" -> AWAITING_PLAN_APPROVAL
                "AWAITING_USER_FEEDBACK", "WAITING_FOR_USER_FEEDBACK" -> AWAITING_USER_FEEDBACK
                "IN_PROGRESS" -> IN_PROGRESS
                "PAUSED" -> PAUSED
                "COMPLETED" -> COMPLETED
                "FAILED" -> FAILED
                else -> UNSPECIFIED
            }
        }
    }

    /** 표시 언어와 분리된 세션 지연 진단 원인 코드입니다. */
    enum class SessionHealthReason {
        NONE,
        NORMAL,
        PLAN_STALLED,
        UNANSWERED_MESSAGES,
        AGENT_STALLED
    }

    /** 세션 건강 진단 결과와 화면 번역에 필요한 원시 수치를 담는 모델입니다. */
    data class SessionHealthDiagnostic(
        val isStalled: Boolean,
        val reason: SessionHealthReason,
        val silentDurationMinutes: Long,
        val unansweredUserCount: Int,
        val lastActivityTime: String,
        val lastOriginator: String,
        val currentStepTitle: String,
        val completedStepsCount: Int,
        val totalStepsCount: Int,
        val sessionState: String = ""
    )

    /** API 키 프로필별 최근 24시간 사용량, 동시 실행 슬롯, 세션 상태 요약 모델입니다. */
    data class ApiKeyUsageSummary(
        val apiKeyId: Long,
        val label: String,
        val tier: JulesCatalog.PlanTierLimits,
        val used24h: Int,
        val remainingDaily: Int,
        val concurrentUsed: Int,
        val remainingConcurrent: Int,
        val totalSessions: Int,
        val completedCount: Int,
        val failedCount: Int,
        val stalledCount: Int
    )

    /**
     * 목록(캐시)과 상세(타임라인)가 동일한 기준을 공유하도록 스턱 여부를 판정하는 핵심 규칙입니다.
     */
    fun evaluateStalled(
        stateRaw: String,
        unansweredUserCount: Int,
        lastOriginator: String,
        lastAgentMillis: Long,
        lastEventMillis: Long,
        nowMillis: Long
    ): Boolean {
        if (!SessionState.fromRaw(stateRaw).isWorking) return false
        val hasValidEvent = lastEventMillis in 1L..nowMillis
        val hasValidAgent = lastAgentMillis in 1L..nowMillis
        if (!hasValidEvent && !hasValidAgent) return false

        val agentSilentMs = if (hasValidAgent) (nowMillis - lastAgentMillis).coerceAtLeast(0L) else 0L
        val eventSilentMs = if (hasValidEvent) (nowMillis - lastEventMillis).coerceAtLeast(0L) else agentSilentMs
        val awaitingUserReply = unansweredUserCount > 0 || lastOriginator.equals("user", ignoreCase = true)

        return (awaitingUserReply && eventSilentMs >= STALLED_USER_MSG_THRESHOLD_MS) ||
            (hasValidAgent && agentSilentMs >= STALLED_AGENT_THRESHOLD_MS)
    }

    /**
     * 캐시된 세션 엔티티 기준으로 응답 지연(Stalled) 상태인지 판별합니다.
     * 상세 화면 진단(`diagnoseSessionHealth`)과 동일한 `evaluateStalled` 규칙을 사용합니다.
     */
    fun isCachedSessionStalled(
        session: CachedSessionEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val lastEventMillis = parseActivityTimestamp(session.lastActivityTime.ifBlank { session.createTime })
        // 캐시 행에 별도 에이전트 시각 컬럼이 없으므로, 사용자 미응답이 없을 때는 lastEventMillis가 곧 에이전트 기준 시각입니다.
        val lastAgentMillis = if (session.unansweredUserCount > 0 || session.lastOriginator.equals("user", ignoreCase = true)) {
            val createMillis = parseActivityTimestamp(session.createTime)
            if (createMillis in 1L..lastEventMillis) createMillis else lastEventMillis
        } else {
            lastEventMillis
        }
        return evaluateStalled(
            stateRaw = session.state,
            unansweredUserCount = session.unansweredUserCount,
            lastOriginator = session.lastOriginator,
            lastAgentMillis = lastAgentMillis,
            lastEventMillis = lastEventMillis,
            nowMillis = nowMillis
        )
    }

    /**
     * 세션과 활동 타임라인을 분석하여 멈춤 원인과 진행 단계를 진단합니다.
     * `session.updateTime`은 조회만으로 갱신될 수 있으므로 실제 활동의 `createTime`을 기준으로 삼습니다.
     */
    fun diagnoseSessionHealth(
        session: JulesSession?,
        activities: List<JulesActivity>,
        nowMillis: Long = System.currentTimeMillis()
    ): SessionHealthDiagnostic {
        if (session == null) {
            return SessionHealthDiagnostic(
                isStalled = false,
                reason = SessionHealthReason.NONE,
                silentDurationMinutes = 0L,
                unansweredUserCount = 0,
                lastActivityTime = "",
                lastOriginator = "",
                currentStepTitle = "",
                completedStepsCount = 0,
                totalStepsCount = 0
            )
        }

        val sorted = sortActivitiesChronologically(activities)
        val latestPlan = sorted.mapNotNull { it.planGenerated?.plan }.lastOrNull()
        val steps = latestPlan?.steps.orEmpty()
        val totalSteps = steps.size
        val completedSteps = steps.count { it.state.equals("COMPLETED", ignoreCase = true) }
        val currentStepTitle = steps.firstOrNull { !it.state.equals("COMPLETED", ignoreCase = true) }?.displayTitle.orEmpty()

        val lastAct = sorted.lastOrNull()
        val lastActTime = lastAct?.createTime?.ifBlank { session.createTime } ?: session.createTime
        val lastOriginator = lastAct?.originator.orEmpty()

        val lastAgentIdx = sorted.indexOfLast { it.originator.equals("agent", ignoreCase = true) }
        val trailingUserActs = if (lastAgentIdx >= 0) sorted.subList(lastAgentIdx + 1, sorted.size) else sorted
        val unansweredUserMsgs = trailingUserActs.count {
            it.originator.equals("user", ignoreCase = true) && it.resolvedUserMessage != null
        }
        val hasPlanApprovedOnly = trailingUserActs.any { it.planApproved != null }

        val lastAgentTimeStr = if (lastAgentIdx >= 0) sorted[lastAgentIdx].createTime else session.createTime
        val lastAgentMillis = parseActivityTimestamp(lastAgentTimeStr).takeIf { it in 1L..nowMillis } ?: nowMillis
        val lastEventMillis = parseActivityTimestamp(lastActTime).takeIf { it in 1L..nowMillis } ?: lastAgentMillis
        val silentMinutes = (nowMillis - lastAgentMillis).coerceAtLeast(0L) / 60_000L

        val isStalled = evaluateStalled(
            stateRaw = session.state,
            unansweredUserCount = unansweredUserMsgs,
            lastOriginator = lastOriginator,
            lastAgentMillis = lastAgentMillis,
            lastEventMillis = lastEventMillis,
            nowMillis = nowMillis
        )

        if (!isStalled) {
            return SessionHealthDiagnostic(
                isStalled = false,
                reason = SessionHealthReason.NORMAL,
                silentDurationMinutes = silentMinutes,
                unansweredUserCount = unansweredUserMsgs,
                lastActivityTime = lastActTime,
                lastOriginator = lastOriginator,
                currentStepTitle = currentStepTitle,
                completedStepsCount = completedSteps,
                totalStepsCount = totalSteps,
                sessionState = session.state
            )
        }

        val hasAnyDiffOrBash = sorted.any { it.artifacts.isNotEmpty() || it.progressUpdated != null }
        val reason = when {
            latestPlan != null && !hasAnyDiffOrBash && (hasPlanApprovedOnly || unansweredUserMsgs > 0) -> SessionHealthReason.PLAN_STALLED
            unansweredUserMsgs > 0 -> SessionHealthReason.UNANSWERED_MESSAGES
            else -> SessionHealthReason.AGENT_STALLED
        }

        return SessionHealthDiagnostic(
            isStalled = true,
            reason = reason,
            silentDurationMinutes = silentMinutes,
            unansweredUserCount = unansweredUserMsgs,
            lastActivityTime = lastActTime,
            lastOriginator = lastOriginator,
            currentStepTitle = currentStepTitle,
            completedStepsCount = completedSteps,
            totalStepsCount = totalSteps,
            sessionState = session.state
        )
    }

    /**
     * 특정 API 키에 속한 세션 목록으로 최근 24시간 소모량, 동시 실행 슬롯, 완료/실패/지연 통계를 계산합니다.
     */
    fun computeApiKeyUsage(
        keyEntity: ApiKeyEntity,
        keySessions: List<CachedSessionEntity>,
        tierCodeOverride: String? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): ApiKeyUsageSummary {
        val tier = JulesCatalog.getTierLimits(tierCodeOverride ?: keyEntity.planTier)
        val used24h = countRolling24hSessions(keySessions, nowMillis)
        val remainingDaily = (tier.dailyLimit - used24h).coerceAtLeast(0)
        val concurrentUsed = countConcurrentActiveSessions(keySessions)
        val remainingConcurrent = (tier.concurrentLimit - concurrentUsed).coerceAtLeast(0)
        val completed = keySessions.count { SessionState.fromRaw(it.state) == SessionState.COMPLETED }
        val failed = keySessions.count { SessionState.fromRaw(it.state) == SessionState.FAILED }
        val stalled = keySessions.count { isCachedSessionStalled(it, nowMillis) }

        return ApiKeyUsageSummary(
            apiKeyId = keyEntity.id,
            label = keyEntity.label,
            tier = tier,
            used24h = used24h,
            remainingDaily = remainingDaily,
            concurrentUsed = concurrentUsed,
            remainingConcurrent = remainingConcurrent,
            totalSessions = keySessions.size,
            completedCount = completed,
            failedCount = failed,
            stalledCount = stalled
        )
    }

    /**
     * 최근 24시간(Rolling 24h) 이내에 생성된 세션 수를 계산합니다.
     * `parseActivityTimestamp`를 재사용해 `+09:00` 같은 오프셋 포함 ISO 타임스탬프도 누락 없이 집계합니다.
     */
    fun countRolling24hSessions(
        sessions: List<CachedSessionEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): Int {
        val cutoff = nowMillis - 24L * 60L * 60L * 1000L
        return sessions.count { session ->
            val raw = session.createTime.trim()
            if (raw.isEmpty()) return@count false
            if (raw.contains("방금") || raw.contains("오늘")) return@count true
            val parsed = parseActivityTimestamp(raw)
            // 상대 시간 폴백(Long.MAX_VALUE - 1000L)은 유효한 타임스탬프로 오집계하지 않도록 상한을 제한합니다.
            parsed in cutoff..nowMillis
        }
    }

    /**
     * 현재 동시 실행 슬롯을 점유 중인 활성 세션 수를 반환합니다.
     */
    fun countConcurrentActiveSessions(sessions: List<CachedSessionEntity>): Int =
        sessions.count { SessionState.fromRaw(it.state).isAlive }

    /**
     * 저장소 표시명 또는 소스 경로가 Repoless(저장소 미연결 클라우드 VM)인지 단일 규칙으로 판별합니다.
     */
    fun isRepoless(repoDisplayOrSource: String?): Boolean {
        val trimmed = repoDisplayOrSource?.trim().orEmpty()
        return trimmed.isEmpty() || trimmed.contains("repoless", ignoreCase = true)
    }

    /**
     * 저장소별 설정 키에 사용할 정규화된 슬러그(`owner_repo`)를 생성합니다.
     */
    fun normalizeRepoSlug(owner: String, repo: String): String =
        "${owner.trim()}_${repo.trim()}".lowercase(Locale.ROOT)

    /**
     * 원격 `JulesSource`를 로컬 캐시 엔티티로 변환하는 단일 매퍼입니다.
     * `refreshAll`과 `refreshSource`가 동일한 fallback 규칙을 공유하도록 보장합니다.
     */
    fun toCachedSource(source: JulesSource, fallbackName: String = ""): CachedSourceEntity {
        val resolvedName = source.name.ifBlank {
            fallbackName.ifBlank { "sources/${source.id}" }
        }
        val resolvedId = source.id.ifBlank { resolvedName.removePrefix("sources/") }
        val fallbackDisplay = source.displayName.ifBlank { resolvedId }
        val owner = source.githubRepo?.owner?.takeIf { it.isNotBlank() }
            ?: fallbackDisplay.substringBefore("/", "github")
        val repo = source.githubRepo?.repo?.takeIf { it.isNotBlank() }
            ?: fallbackDisplay.substringAfter("/", fallbackDisplay)
        return CachedSourceEntity(
            name = resolvedName,
            id = resolvedId,
            owner = owner,
            repo = repo,
            isPrivate = source.githubRepo?.isPrivate ?: false,
            defaultBranch = source.defaultBranchName,
            branchesCsv = source.availableBranches.joinToString(",")
        )
    }

    /**
     * 캐시된 저장소 엔티티의 쉼표 구분 브랜치 목록을 정제해 반환합니다.
     */
    fun branchList(source: CachedSourceEntity?): List<String> =
        source?.branchesCsv?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }
            ?.takeIf { it.isNotEmpty() }
            ?: listOf(source?.defaultBranch?.ifBlank { "main" } ?: "main")

    /**
     * 원격 `JulesSession`을 로컬 캐시 엔티티로 변환하며 선택적으로 건강 진단 메타데이터를 결합합니다.
     */
    fun toCachedSession(
        session: JulesSession,
        isPinned: Boolean,
        apiKeyId: Long,
        activities: List<JulesActivity>? = null,
        previousEntity: CachedSessionEntity? = null
    ): CachedSessionEntity {
        val pr = session.outputs.firstOrNull { it.pullRequest != null }?.pullRequest
        val cleanTitle = session.displayTitle.lineSequence().firstOrNull()?.take(80) ?: session.displayTitle
        val diag = activities?.let { diagnoseSessionHealth(session, it) }

        return CachedSessionEntity(
            sessionId = session.sessionId,
            name = session.name.ifBlank { "sessions/${session.sessionId}" },
            title = cleanTitle,
            prompt = session.prompt,
            state = session.state,
            repoDisplay = session.repoDisplay,
            branchDisplay = session.branchDisplay,
            prUrl = pr?.url.orEmpty(),
            prTitle = pr?.title.orEmpty(),
            createTime = session.createTime,
            updateTime = session.updateTime,
            isPinned = isPinned,
            apiKeyId = apiKeyId,
            lastActivityTime = diag?.lastActivityTime ?: previousEntity?.lastActivityTime.orEmpty(),
            lastOriginator = diag?.lastOriginator ?: previousEntity?.lastOriginator.orEmpty(),
            unansweredUserCount = diag?.unansweredUserCount ?: previousEntity?.unansweredUserCount ?: 0,
            currentStepTitle = diag?.currentStepTitle ?: previousEntity?.currentStepTitle.orEmpty(),
            completedStepsCount = diag?.completedStepsCount ?: previousEntity?.completedStepsCount ?: 0,
            totalStepsCount = diag?.totalStepsCount ?: previousEntity?.totalStepsCount ?: 0
        )
    }

    /**
     * 로컬 캐시 엔티티를 화면 표시용 `JulesSession` 모델로 복원합니다.
     * Repoless 세션은 `sourceContext = null`을 보존하여 상세 화면의 Repoless 안내 조건이 유지되게 합니다.
     */
    fun toSessionModel(entity: CachedSessionEntity): JulesSession {
        val outputsList = if (entity.prUrl.isNotBlank()) {
            listOf(SessionOutput(pullRequest = PullRequestOutput(url = entity.prUrl, title = entity.prTitle)))
        } else {
            emptyList()
        }
        val sourceContext = if (isRepoless(entity.repoDisplay)) {
            null
        } else {
            SourceContext(
                source = "sources/github/${entity.repoDisplay}",
                githubRepoContext = GithubRepoContext(startingBranch = entity.branchDisplay.ifBlank { "main" })
            )
        }
        return JulesSession(
            name = entity.name,
            id = entity.sessionId,
            title = entity.title,
            prompt = entity.prompt,
            state = entity.state,
            sourceContext = sourceContext,
            outputs = outputsList,
            createTime = entity.createTime,
            updateTime = entity.updateTime
        )
    }
}

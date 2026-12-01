package com.jules.code.data.remote

import com.jules.code.data.model.CreateSessionRequest
import com.jules.code.data.model.JulesActivity
import com.jules.code.data.model.JulesSession
import com.jules.code.data.model.JulesSource
import kotlinx.serialization.json.Json

/**
 * Jules 원격 API 호출과 오프라인 데모/테스트 대역을 분리하는 게이트웨이 seam입니다.
 * 호출자(`JulesViewModel`)는 네트워크 구현 세부사항 없이 이 인터페이스를 통해서만 원격 자원에 접근합니다.
 */
interface JulesGateway {
    /** JSON 직렬화/역직렬화에 사용할 공용 설정 인스턴스입니다. */
    val json: Json

    /** 연결된 저장소(Source)의 전체 페이지를 조회합니다. */
    suspend fun listAllSources(apiKey: String): Result<List<JulesSource>>

    /** 특정 저장소 단건 메타데이터와 브랜치 목록을 조회합니다. */
    suspend fun getSource(apiKey: String, sourceIdOrName: String): Result<JulesSource>

    /** API 키에 속한 세션 전체 페이지를 조회합니다. */
    suspend fun listAllSessions(apiKey: String): Result<List<JulesSession>>

    /** 특정 세션의 최신 상태와 산출물(PR 등)을 조회합니다. */
    suspend fun getSession(apiKey: String, sessionId: String): Result<JulesSession>

    /** 새 코딩 세션을 생성합니다. */
    suspend fun createSession(apiKey: String, request: CreateSessionRequest): Result<JulesSession>

    /** 원격 세션을 삭제합니다. */
    suspend fun deleteSession(apiKey: String, sessionId: String): Result<Unit>

    /** 승인 대기 중인 실행 계획을 승인합니다. */
    suspend fun approvePlan(apiKey: String, sessionId: String): Result<Unit>

    /** 진행 중인 세션에 후속 메시지를 전송합니다. */
    suspend fun sendMessage(apiKey: String, sessionId: String, prompt: String): Result<Unit>

    /** 세션의 활동 요약 목록을 조회하며, `createTime` 지정 시 해당 시각 이후 활동만 증분 조회합니다. */
    suspend fun listAllActivities(
        apiKey: String,
        sessionId: String,
        createTime: String? = null
    ): Result<List<JulesActivity>>

    /** 선택한 단일 활동의 전체 본문과 첨부를 조회합니다. */
    suspend fun getActivity(apiKey: String, sessionId: String, activityId: String): Result<JulesActivity>
}

/**
 * `JulesApiClient`를 `JulesGateway` seam에 연결하는 운영용 HTTP 어댑터입니다.
 */
class RemoteJulesGateway(
    private val api: JulesApiClient = JulesApiClient()
) : JulesGateway {
    override val json: Json
        get() = api.json

    override suspend fun listAllSources(apiKey: String): Result<List<JulesSource>> =
        api.listAllSources(apiKey)

    override suspend fun getSource(apiKey: String, sourceIdOrName: String): Result<JulesSource> =
        api.getSource(apiKey, sourceIdOrName)

    override suspend fun listAllSessions(apiKey: String): Result<List<JulesSession>> =
        api.listAllSessions(apiKey)

    override suspend fun getSession(apiKey: String, sessionId: String): Result<JulesSession> =
        api.getSession(apiKey, sessionId)

    override suspend fun createSession(apiKey: String, request: CreateSessionRequest): Result<JulesSession> =
        api.createSession(apiKey, request)

    override suspend fun deleteSession(apiKey: String, sessionId: String): Result<Unit> =
        api.deleteSession(apiKey, sessionId)

    override suspend fun approvePlan(apiKey: String, sessionId: String): Result<Unit> =
        api.approvePlan(apiKey, sessionId)

    override suspend fun sendMessage(apiKey: String, sessionId: String, prompt: String): Result<Unit> =
        api.sendMessage(apiKey, sessionId, prompt)

    override suspend fun listAllActivities(
        apiKey: String,
        sessionId: String,
        createTime: String?
    ): Result<List<JulesActivity>> =
        api.listAllActivities(apiKey, sessionId, createTime = createTime)

    override suspend fun getActivity(
        apiKey: String,
        sessionId: String,
        activityId: String
    ): Result<JulesActivity> =
        api.getActivity(apiKey, sessionId, activityId)
}

package com.jules.code.data.local

import com.jules.code.domain.JulesCatalog
import com.jules.code.domain.SessionDomainPolicy

/**
 * `app_preferences` 테이블의 키 이름, 기본값, 저장소 노트 슬러그, 기본 요청 문구 조합 규칙을
 * 단일 지점에서 관리하는 SPM 설정 소유자 모듈입니다.
 */
object AppPreferencesStore {
    /** 앱 전역 설정 키 상수 모음입니다. */
    object Keys {
        const val APP_LANGUAGE = "app_language"
        const val MODEL_ID = "jules_model_id"
        const val LEGACY_PLAN_TIER = "jules_plan_tier"
        const val DEFAULT_PROMPT_ENABLED = "default_prompt_enabled"
        const val DEFAULT_PROMPT_TEXT = "default_prompt_text"
        const val COMMIT_AUTHOR_MODE = "commit_author_mode"
        const val NOTIFY_ON_SESSION_EVENT = "notify_on_session_event"

        /** 저장소별 초기 환경 구축 스크립트 키를 생성합니다. */
        fun envScript(repoSlug: String): String = "env_script_$repoSlug"

        /** 저장소별 환경 변수 노트 키를 생성합니다. */
        fun envVars(repoSlug: String): String = "env_vars_$repoSlug"

        /** 저장소별 메모리/컨벤션 노트 키를 생성합니다. */
        fun repoMemory(repoSlug: String): String = "repo_memory_$repoSlug"

        /** 데모 프로필의 초기 데이터 시드 완료 표식 키를 생성합니다. */
        fun demoSeeded(demoKeyId: Long): String = "demo_seeded_$demoKeyId"
    }

    /** 저장소별 설정 노트(스크립트, 환경 변수, Repository Memory)를 담는 불변 값 객체입니다. */
    data class RepoNotes(
        val setupScript: String = "",
        val envVars: String = "",
        val memory: String = ""
    ) {
        /** 하나 이상의 저장소 노트가 입력되어 있는지 여부를 반환합니다. */
        val isConfigured: Boolean
            get() = setupScript.isNotBlank() || envVars.isNotBlank() || memory.isNotBlank()
    }

    /** 화면이 원시 문자열 맵과 키 이름을 몰라도 읽을 수 있는 타입 안전 앱 설정 스냅샷입니다. */
    data class AppSettings(
        val appLanguage: String = "SYSTEM",
        val preferredModel: JulesCatalog.JulesModelOption = JulesCatalog.resolveModel(null),
        val defaultPromptEnabled: Boolean = false,
        val defaultPromptText: String = "",
        val commitAuthorMode: String = "CO_AUTHORED",
        val notifyOnSessionEvent: Boolean = true
    )

    /**
     * 원시 `app_preferences` 맵을 타입 안전 불변 `AppSettings` 스냅샷으로 변환합니다.
     */
    fun snapshot(raw: Map<String, String>): AppSettings = AppSettings(
        appLanguage = raw[Keys.APP_LANGUAGE] ?: "SYSTEM",
        preferredModel = JulesCatalog.resolveModel(raw[Keys.MODEL_ID]),
        defaultPromptEnabled = raw[Keys.DEFAULT_PROMPT_ENABLED] == "true",
        defaultPromptText = raw[Keys.DEFAULT_PROMPT_TEXT].orEmpty(),
        commitAuthorMode = raw[Keys.COMMIT_AUTHOR_MODE] ?: "CO_AUTHORED",
        notifyOnSessionEvent = (raw[Keys.NOTIFY_ON_SESSION_EVENT] ?: "true") == "true"
    )

    /**
     * 지정한 저장소(`owner`/`repo`)의 저장소 노트를 단일 슬러그 규칙으로 조회합니다.
     */
    fun repoNotes(raw: Map<String, String>, owner: String, repo: String): RepoNotes {
        val slug = SessionDomainPolicy.normalizeRepoSlug(owner, repo)
        return RepoNotes(
            setupScript = raw[Keys.envScript(slug)].orEmpty(),
            envVars = raw[Keys.envVars(slug)].orEmpty(),
            memory = raw[Keys.repoMemory(slug)].orEmpty()
        )
    }

    /**
     * 저장소 노트를 단일 슬러그 규칙으로 Room 설정 테이블에 저장합니다.
     */
    suspend fun saveRepoNotes(dao: JulesDao, owner: String, repo: String, notes: RepoNotes) {
        val slug = SessionDomainPolicy.normalizeRepoSlug(owner, repo)
        dao.setPreference(AppPreferenceEntity(Keys.envScript(slug), notes.setupScript.trim()))
        dao.setPreference(AppPreferenceEntity(Keys.envVars(slug), notes.envVars.trim()))
        dao.setPreference(AppPreferenceEntity(Keys.repoMemory(slug), notes.memory.trim()))
    }

    /**
     * 작성창을 채우지 않고 전송 시점에 활성화된 기본 요청 문구를 사용자 입력 뒤에 붙입니다.
     * 빈 입력을 기본 문구만으로 보내거나 비어 있는 기본 문구로 원문을 변형하지 않습니다.
     */
    fun composeOutgoingPrompt(input: String, rawPreferences: Map<String, String>): String {
        val defaultText = rawPreferences[Keys.DEFAULT_PROMPT_TEXT].orEmpty()
        if (input.isBlank() || rawPreferences[Keys.DEFAULT_PROMPT_ENABLED] != "true" || defaultText.isBlank()) {
            return input
        }
        return "$input\n\n$defaultText"
    }
}

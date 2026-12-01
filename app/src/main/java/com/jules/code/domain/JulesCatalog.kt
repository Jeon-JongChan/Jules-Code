package com.jules.code.domain

import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Google Jules의 공식 기반 Gemini 모델, 요금제 한도, 서비스 라이프사이클 일정을
 * 단일 지점에서 관리하는 SPM 카탈로그 모듈입니다.
 */
object JulesCatalog {
    /** Jules 공식 웹 콘솔 기본 URL입니다. */
    const val WEB_CONSOLE_URL = "https://jules.google.com"

    /** Jules API 키 발급 및 계정 설정 URL입니다. */
    const val WEB_SETTINGS_URL = "https://jules.google.com/settings"

    /** Jules 공식 변경 이력 및 서비스 종료 안내 문서 URL입니다. */
    const val CHANGELOG_URL = "https://jules.google/docs/changelog"

    /** Jules GitHub App 저장소 권한 설치 URL입니다. */
    const val GITHUB_APP_INSTALL_URL = "https://github.com/apps/google-labs-jules/installations/new"

    /** 2026-03-09 Google AI Pro/Ultra 기본 모델로 도입된 Gemini 3.1 Pro 식별자입니다. */
    const val MODEL_GEMINI_3_1_PRO = "GEMINI_3_1_PRO"

    /** 2026-01-30/02-02 전 요금제 기본 모델로 도입된 Gemini 3 Flash 식별자입니다. */
    const val MODEL_GEMINI_3_FLASH = "GEMINI_3_FLASH"

    /** 이전 앱 버전이 저장했을 수 있는 비공식 모델 키(하위 호환 매핑용)입니다. */
    const val LEGACY_MODEL_GEMINI_3_6_FLASH = "GEMINI_3_6_FLASH"

    /** 공식 공지 기준 Jules 활성 세션 종료 및 읽기 전용(Read-Only) 전환일(UTC)입니다. */
    val READ_ONLY_START_DATE: LocalDate = LocalDate.of(2026, 11, 11)

    /** 공식 공지 기준 Jules 서비스 완전 종료일(UTC)입니다. */
    val SUNSET_DATE: LocalDate = LocalDate.of(2026, 12, 31)

    /**
     * Google Jules 공식 서비스 운영 단계를 나타냅니다.
     */
    enum class ServicePhase {
        /** 신규 세션 생성 및 활성 실행이 가능한 단계입니다. */
        ACTIVE,
        /** 2026-11-11 이후 기존 기록 조회·내보내기 중심의 읽기 전용 단계입니다. */
        READ_ONLY,
        /** 2026-12-31 이후 서비스 종료 단계입니다. */
        SUNSET
    }

    /**
     * 작성창 모델 선호 문장 삽입에 사용하는 Jules 기반 Gemini 모델 옵션입니다.
     * 공식 REST API(`v1alpha/sessions`)에는 모델 필드가 없으므로 실제 모델은 서버가 결정합니다.
     */
    data class JulesModelOption(
        val id: String,
        val shortName: String,
        val description: String,
        val badge: String
    )

    /**
     * Google Jules 공식 요금제 티어별 일일 작업 한도(Rolling 24h)와 동시 실행 한도입니다.
     */
    data class PlanTierLimits(
        val code: String,
        val displayName: String,
        val dailyLimit: Int,
        val concurrentLimit: Int
    )

    /**
     * 공식 Jules 변경 이력(2026-03-09 최종 모델 반영 기준)에 맞춰 관리하는 기반 모델 목록입니다.
     */
    val AVAILABLE_MODELS: List<JulesModelOption> = listOf(
        JulesModelOption(
            id = MODEL_GEMINI_3_1_PRO,
            shortName = "Gemini 3.1 Pro",
            description = "깊은 추론 & 대규모 아키텍처 리팩토링 (Pro/Ultra 권장)",
            badge = "DEEP REASONING"
        ),
        JulesModelOption(
            id = MODEL_GEMINI_3_FLASH,
            shortName = "Gemini 3 Flash",
            description = "전 요금제 고속 기본 모델, 빠른 패치 및 단위 테스트 반복 작업",
            badge = "FAST"
        )
    )

    /**
     * 공식 Jules 요금제 티어 목록입니다.
     */
    val PLAN_TIERS: List<PlanTierLimits> = listOf(
        PlanTierLimits("FREE", "Free (기본 15회/일 • 동시 3개)", 15, 3),
        PlanTierLimits("PRO", "Google AI Pro (100회/일 • 동시 15개)", 100, 15),
        PlanTierLimits("ULTRA", "Google AI Ultra (300회/일 • 동시 60개)", 300, 60)
    )

    /**
     * 저장된 모델 ID를 현재 공식 모델 옵션으로 해석합니다.
     * 기존 버전에서 저장된 `GEMINI_3_6_FLASH`는 실제 Jules 기본 모델인 `GEMINI_3_FLASH`로 안전하게 매핑합니다.
     */
    fun resolveModel(rawId: String?): JulesModelOption {
        val normalized = normalizeModelId(rawId)
        return AVAILABLE_MODELS.find { it.id == normalized } ?: AVAILABLE_MODELS.first()
    }

    /**
     * 모델 ID 문자열을 현재 지원하는 정규 식별자로 변환합니다.
     */
    fun normalizeModelId(rawId: String?): String {
        val trimmed = rawId?.trim().orEmpty()
        return when {
            trimmed.equals(LEGACY_MODEL_GEMINI_3_6_FLASH, ignoreCase = true) -> MODEL_GEMINI_3_FLASH
            trimmed.equals(MODEL_GEMINI_3_FLASH, ignoreCase = true) -> MODEL_GEMINI_3_FLASH
            trimmed.equals(MODEL_GEMINI_3_1_PRO, ignoreCase = true) -> MODEL_GEMINI_3_1_PRO
            else -> MODEL_GEMINI_3_1_PRO
        }
    }

    /**
     * 티어 코드에 해당하는 공식 일일/동시 실행 한도를 반환합니다.
     */
    fun getTierLimits(tierCode: String?): PlanTierLimits =
        PLAN_TIERS.find { it.code.equals(tierCode?.trim(), ignoreCase = true) } ?: PLAN_TIERS.first()

    /**
     * 현재 티어 코드의 다음 순환 티어(`FREE -> PRO -> ULTRA -> FREE`)를 반환합니다.
     */
    fun nextTierCode(currentCode: String?): String {
        val currentIndex = PLAN_TIERS.indexOfFirst { it.code.equals(currentCode?.trim(), ignoreCase = true) }
        val nextIndex = if (currentIndex < 0) 0 else (currentIndex + 1) % PLAN_TIERS.size
        return PLAN_TIERS[nextIndex].code
    }

    /**
     * 지정한 UTC 날짜 기준으로 Jules 공식 서비스 운영 단계를 판별합니다.
     */
    fun servicePhase(today: LocalDate = LocalDate.now(ZoneOffset.UTC)): ServicePhase = when {
        today.isAfter(SUNSET_DATE) -> ServicePhase.SUNSET
        !today.isBefore(READ_ONLY_START_DATE) -> ServicePhase.READ_ONLY
        else -> ServicePhase.ACTIVE
    }
}

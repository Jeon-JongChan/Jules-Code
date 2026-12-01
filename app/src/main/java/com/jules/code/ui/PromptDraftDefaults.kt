package com.jules.code.ui

import com.jules.code.data.local.AppPreferencesStore

/** 작성창을 채우지 않고 전송 시 활성화된 기본 문구를 사용자 입력 뒤에 붙입니다. */
fun promptForSubmission(input: String, preferences: Map<String, String>): String =
    AppPreferencesStore.composeOutgoingPrompt(input, preferences)

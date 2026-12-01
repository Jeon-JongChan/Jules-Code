package com.jules.code.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.jules.code.ui.JulesBrowserUtils
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jules.code.R
import com.jules.code.data.local.AppPreferencesStore
import com.jules.code.data.local.CachedSessionEntity
import com.jules.code.data.local.ApiKeyEntity
import com.jules.code.data.local.ScheduledTemplateEntity
import com.jules.code.data.model.parseActivityTimestamp
import com.jules.code.domain.JulesCatalog
import com.jules.code.domain.SessionDomainPolicy
import com.jules.code.ui.ApiKeyUsageSummary
import com.jules.code.ui.JulesViewModel
import com.jules.code.ui.health.sessionStateLabel
import com.jules.code.ui.formatLocalTimestamp
import com.jules.code.ui.theme.*

/**
 * 첫 실행 시(또는 API 키 미등록 시) 표시되는 Google Jules & Codex 스타일의 API 키 온보딩 화면입니다.
 */
@Composable
fun ApiKeyOnboardingScreen(viewModel: JulesViewModel) {
    val context = LocalContext.current
    val defaultAlias = stringResource(R.string.onboarding_default_key_label)
    var label by remember(defaultAlias) { mutableStateOf(defaultAlias) }
    var apiKey by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF141129), JulesBackground, JulesBackground)
                )
            )
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = JulesSurface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, JulesBorderBright)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        color = JulesBrandPurple.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, JulesBrandPurple.copy(alpha = 0.5f)),
                        modifier = Modifier.size(54.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            JulesOctopusLogo(size = 34.dp, tint = JulesPrimary)
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                softWrap = false
                            )
                            Surface(
                                color = JulesBrandPurple.copy(alpha = 0.25f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.ui_agent_label),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = JulesPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.onboarding_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                HorizontalDivider(color = JulesBorder)

                Text(
                    text = stringResource(R.string.onboarding_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = JulesTextPrimary.copy(alpha = 0.9f),
                    lineHeight = 20.sp
                )

                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(stringResource(R.string.onboarding_label_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text(stringResource(R.string.onboarding_key_hint)) },
                    placeholder = { Text("AQ.Ab8RN6... / AIza...", fontFamily = FontFamily.Monospace) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                imageVector = if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = { viewModel.saveApiKey(label, apiKey) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = JulesBrandPurple,
                        contentColor = Color.White
                    ),
                    enabled = apiKey.isNotBlank()
                ) {
                    Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.onboarding_save_start),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = { viewModel.activateDemoMode() },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, JulesBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 46.dp)
                ) {
                    Icon(Icons.Default.PlayCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.onboarding_demo_start),
                        fontSize = 13.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                TextButton(
                    onClick = {
                        JulesBrowserUtils.openUrlInDefaultBrowser(context, JulesCatalog.WEB_SETTINGS_URL)
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.onboarding_get_key_link),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

/**
 * OpenAI Codex 웹 & Google Jules 웹의 통합 프롬프트 컴포저(Composer Dock) 및 태스크 큐 디자인을
 * 모바일에 맞게 다듬은 메인 대시보드 화면입니다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: JulesViewModel,
    onOpenSession: (String) -> Unit
) {
    val sources by viewModel.sources.collectAsState()
    val context = LocalContext.current
    val sessions by viewModel.sessions.collectAsState()
    val templates by viewModel.templates.collectAsState()
    val prefs by viewModel.preferences.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val activeKey by viewModel.activeApiKey.collectAsState()
    val activeUsage by viewModel.activeKeyUsage.collectAsState()
    val apiKeys by viewModel.apiKeys.collectAsState()
    val apiKeyUsages by viewModel.apiKeyUsages.collectAsState()
    val apiKeySyncStatuses by viewModel.apiKeySyncStatuses.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isDemo by viewModel.isDemoMode.collectAsState()
    val servicePhase = remember { JulesCatalog.servicePhase() }

    val currentTier = activeUsage?.tier ?: JulesCatalog.getTierLimits(activeKey?.planTier)
    val used24h = activeUsage?.used24h ?: 0
    val remainingDaily = activeUsage?.remainingDaily ?: currentTier.dailyLimit
    val concurrentUsed = activeUsage?.concurrentUsed ?: 0
    val remainingConcurrent = activeUsage?.remainingConcurrent ?: currentTier.concurrentLimit

    var selectedSourceName by rememberSaveable(sources) {
        mutableStateOf(sources.firstOrNull()?.name ?: "")
    }
    val selectedSource = sources.find { it.name == selectedSourceName }
    val availableBranches = remember(selectedSource) {
        SessionDomainPolicy.branchList(selectedSource)
    }
    var selectedBranch by rememberSaveable(selectedSource) {
        mutableStateOf(selectedSource?.defaultBranch ?: "main")
    }

    // 화면 설정 변경 중 작성하던 요청과 실제 작업 옵션을 보존합니다.
    var prompt by rememberSaveable { mutableStateOf("") }
    // 사용자가 삽입을 선택한 문장도 전송 전에 작성창에서 검토·수정할 수 있습니다.
    val insertPrompt: (String) -> Unit = { addition ->
        prompt = listOf(prompt, addition).filter { it.isNotBlank() }.joinToString("\n\n")
    }
    var taskTitle by rememberSaveable { mutableStateOf("") }
    var showTitleField by rememberSaveable { mutableStateOf(false) }
    var requireApproval by rememberSaveable { mutableStateOf(false) }
    var autoCreatePr by rememberSaveable { mutableStateOf(true) }
    val selectedModel = settings.preferredModel
    var dashboardTab by remember { mutableIntStateOf(0) } // 0: 최근 세션, 1: 예약 작업 & 템플릿

    var repoDropdownExpanded by remember { mutableStateOf(false) }
    var branchDropdownExpanded by remember { mutableStateOf(false) }
    var modelDropdownExpanded by remember { mutableStateOf(false) }
    var showNewTemplateDialog by remember { mutableStateOf(false) }
    var showFilePinDialog by remember { mutableStateOf(false) }

    val activeCount = remember(sessions) {
        sessions.count { SessionDomainPolicy.SessionState.fromRaw(it.state).isWorking }
    }
    val approvalCount = remember(sessions) {
        sessions.count { SessionDomainPolicy.SessionState.fromRaw(it.state).isAwaitingUser }
    }
    val completedCount = remember(sessions) {
        sessions.count { SessionDomainPolicy.SessionState.fromRaw(it.state) == SessionDomainPolicy.SessionState.COMPLETED }
    }

    val quickPrompts = listOf(
        stringResource(R.string.quick_bug_title) to stringResource(R.string.quick_bug_prompt),
        stringResource(R.string.quick_test_title) to stringResource(R.string.quick_test_prompt),
        stringResource(R.string.quick_refactor_title) to stringResource(R.string.quick_refactor_prompt),
        stringResource(R.string.quick_pr_title) to stringResource(R.string.quick_pr_prompt)
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 데모 모드 안내 배너
        if (isDemo) {
            item {
                Surface(
                    color = JulesWarning.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, JulesWarning.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Science, contentDescription = null, tint = JulesWarning, modifier = Modifier.size(18.dp))
                        Text(
                            text = stringResource(R.string.demo_banner_text),
                            style = MaterialTheme.typography.labelMedium,
                            color = JulesTextPrimary
                        )
                    }
                }
            }
        }

        // 공식 Jules 읽기 전용/종료 기간 비차단 안내 배너 (데모 모드 제외)
        if (!isDemo && servicePhase != JulesCatalog.ServicePhase.ACTIVE) {
            item {
                JulesServiceNoticeBanner(
                    phase = servicePhase,
                    onOpenNotice = {
                        JulesBrowserUtils.openUrlInDefaultBrowser(context, JulesCatalog.CHANGELOG_URL)
                    }
                )
            }
        }

        // 상단 API 키별 작업 소모량(Quota) & 동시 실행 슬롯 대시보드 위젯
        item {
            QuotaRemainingBanner(
                keyLabel = activeKey?.label ?: stringResource(R.string.onboarding_default_key_label),
                tierCode = currentTier.code,
                used24h = used24h,
                remainingDaily = remainingDaily,
                dailyLimit = currentTier.dailyLimit,
                concurrentUsed = concurrentUsed,
                remainingConcurrent = remainingConcurrent,
                concurrentLimit = currentTier.concurrentLimit,
                allKeys = apiKeys,
                usages = apiKeyUsages,
                syncStatuses = apiKeySyncStatuses,
                onSwitchKey = { viewModel.switchApiKey(it) },
                onCycleTier = { viewModel.cycleActiveKeyTier() }
            )
        }

        // 상단 워크로드 메트릭 스트립 (Codex & Jules 상태 요약 바)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricPill(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.metric_active_vm),
                    count = activeCount,
                    accent = JulesPrimary
                )
                MetricPill(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.metric_awaiting_plan),
                    count = approvalCount,
                    accent = JulesWarning
                )
                MetricPill(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.metric_completed_pr),
                    count = completedCount,
                    accent = JulesSuccess
                )
            }
        }

        // 1. Jules & Codex 스타일 통합 프롬프트 컴포저 독 (Unified Composer Box)
        item {
            Surface(
                color = JulesSurface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, if (prompt.isNotBlank()) JulesBrandPurple else JulesBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 헤더: 마스코트 + 질문 타이틀 + 로딩 인디케이터
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            JulesOctopusLogo(size = 24.dp, tint = JulesPrimary)
                            Text(
                                text = stringResource(R.string.composer_headline),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = JulesPrimary
                            )
                        }
                    }

                    // 상단 컨텍스트 툴바: [저장소 Pill] + [브랜치 Pill] + [제목 토글]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 저장소 선택 Pill
                        Box {
                            Surface(
                                color = JulesSurfaceElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, JulesBorder),
                                modifier = Modifier.clickable { repoDropdownExpanded = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FolderSpecial,
                                        contentDescription = null,
                                        tint = JulesSecondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = selectedSource?.let { "${it.owner}/${it.repo}" } ?: "Repoless (Cloud VM)",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = JulesTextMuted,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = repoDropdownExpanded,
                                onDismissRequest = { repoDropdownExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.composer_repoless_dropdown), fontFamily = FontFamily.Monospace, fontSize = 13.sp) },
                                    onClick = {
                                        selectedSourceName = ""
                                        repoDropdownExpanded = false
                                    }
                                )
                                sources.forEach { src ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "${src.owner}/${src.repo}",
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 13.sp
                                            )
                                        },
                                        onClick = {
                                            selectedSourceName = src.name
                                            selectedBranch = src.defaultBranch
                                            repoDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        // 브랜치 선택 Pill
                        Box {
                            Surface(
                                color = JulesSurfaceElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, JulesBorder),
                                modifier = Modifier.clickable(enabled = selectedSource != null) {
                                    branchDropdownExpanded = true
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AccountTree,
                                        contentDescription = null,
                                        tint = JulesTertiary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = selectedBranch,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                        color = if (selectedSource != null) JulesTextPrimary else JulesTextMuted
                                    )
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = JulesTextMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = branchDropdownExpanded,
                                onDismissRequest = { branchDropdownExpanded = false }
                            ) {
                                availableBranches.forEach { branch ->
                                    DropdownMenuItem(
                                        text = { Text(branch, fontFamily = FontFamily.Monospace, fontSize = 13.sp) },
                                        onClick = {
                                            selectedBranch = branch
                                            branchDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        // 선택적 작업 제목 입력 토글 Pill
                        Surface(
                            color = if (showTitleField || taskTitle.isNotBlank()) JulesBrandPurple.copy(alpha = 0.2f) else JulesSurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (showTitleField || taskTitle.isNotBlank()) JulesBrandPurple else JulesBorder),
                            modifier = Modifier.clickable { showTitleField = !showTitleField }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Title,
                                    contentDescription = null,
                                    tint = JulesPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (taskTitle.isBlank()) stringResource(R.string.composer_set_title) else taskTitle.take(12),
                                    fontSize = 12.sp
                                )
                            }
                        }

                        // 모델 선택기(Model Selector) Pill (Gemini 3.1 Pro / Gemini 3 Flash / Gemini 2.5 Pro)
                        Box {
                            Surface(
                                color = JulesBrandPurple.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, JulesBrandPurple.copy(alpha = 0.65f)),
                                modifier = Modifier.clickable { modelDropdownExpanded = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = JulesPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.composer_model_preference) + " · " + selectedModel.shortName,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = JulesPrimary,
                                        maxLines = 1
                                    )
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = JulesPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = modelDropdownExpanded,
                                onDismissRequest = { modelDropdownExpanded = false }
                            ) {
                                JulesCatalog.AVAILABLE_MODELS.forEach { m ->
                                    DropdownMenuItem(
                                        text = {
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = m.shortName,
                                                        fontFamily = FontFamily.Monospace,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 13.sp
                                                    )
                                                    Surface(
                                                        color = JulesBrandPurple.copy(alpha = 0.2f),
                                                        shape = RoundedCornerShape(4.dp)
                                                    ) {
                                                        Text(
                                                            text = m.badge,
                                                            fontFamily = FontFamily.Monospace,
                                                            fontSize = 9.sp,
                                                            color = JulesPrimary,
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = if (m.id == JulesCatalog.MODEL_GEMINI_3_1_PRO) {
                                                        stringResource(R.string.model_31_pro_desc)
                                                    } else {
                                                        stringResource(R.string.model_36_flash_desc)
                                                    },
                                                    fontSize = 11.sp,
                                                    color = JulesTextMuted
                                                )
                                            }
                                        },
                                        onClick = {
                                            insertPrompt(context.getString(R.string.prompt_model_text, m.shortName))
                                            viewModel.updatePreference(AppPreferencesStore.Keys.MODEL_ID, m.id)
                                            modelDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        // @파일 컨텍스트 호출 (File Context Pinning) Pill
                        Surface(
                            color = JulesSurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, JulesBorder),
                            modifier = Modifier.clickable { showFilePinDialog = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AttachFile,
                                    contentDescription = null,
                                    tint = JulesSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = stringResource(R.string.composer_pin_file),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    color = JulesSecondary
                                )
                            }
                        }
                    }

                    if (showTitleField) {
                        OutlinedTextField(
                            value = taskTitle,
                            onValueChange = { taskTitle = it },
                            label = { Text(stringResource(R.string.composer_title_label)) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // 메인 프롬프트 입력 에디터
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.composer_prompt_placeholder),
                                color = JulesTextMuted,
                                fontSize = 14.sp
                            )
                        },
                        minLines = 4,
                        maxLines = 8,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = JulesBackground,
                            unfocusedContainerColor = JulesBackground,
                            focusedBorderColor = JulesBrandPurple,
                            unfocusedBorderColor = JulesBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Codex 스타일 원터치 빠른 프롬프트 제안 칩
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickPrompts.forEach { (chipTitle, chipPrompt) ->
                            SuggestionChip(
                                onClick = {
                                    if (taskTitle.isBlank()) taskTitle = chipTitle
                                    prompt = chipPrompt
                                },
                                label = { Text(chipTitle, fontSize = 11.sp) },
                                icon = {
                                    Icon(
                                        imageVector = Icons.Default.AutoFixHigh,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                shape = RoundedCornerShape(8.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = JulesBorder)

                    // 하단 액션 바: [Give me a plan] + [Auto PR] + [Critic Agent] + [CI Auto-Fixer]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = requireApproval,
                            onClick = { requireApproval = !requireApproval },
                            label = { Text(stringResource(R.string.chip_plan_review), fontSize = 12.sp) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (requireApproval) Icons.Default.CheckCircle else Icons.Default.Checklist,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        )
                        FilterChip(
                            selected = autoCreatePr,
                            onClick = { autoCreatePr = !autoCreatePr },
                            label = { Text(stringResource(R.string.chip_auto_pr), fontSize = 12.sp) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.MergeType,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        )
                        AssistChip(
                            onClick = { insertPrompt(context.getString(R.string.prompt_critic_text)) },
                            label = { Text(stringResource(R.string.composer_insert_review), fontSize = 12.sp) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.VerifiedUser,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        )
                        AssistChip(
                            onClick = { insertPrompt(context.getString(R.string.prompt_ci_text)) },
                            label = { Text(stringResource(R.string.composer_insert_ci), fontSize = 12.sp) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.BuildCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        )
                    }

                    AssistChip(
                        onClick = {
                            val repoNotes = selectedSource?.let { AppPreferencesStore.repoNotes(prefs, it.owner, it.repo) }
                            val notes = listOf(
                                R.string.dialog_repo_script_label to repoNotes?.setupScript,
                                R.string.dialog_repo_env_label to repoNotes?.envVars,
                                R.string.dialog_repo_memory_label to repoNotes?.memory
                            ).mapNotNull { (label, value) -> value?.takeIf { it.isNotBlank() }?.let { "${context.getString(label)}:\n$it" } }
                            insertPrompt(notes.joinToString("\n\n"))
                        },
                        enabled = selectedSource != null,
                        label = { Text(stringResource(R.string.composer_insert_repo_notes)) }
                    )
                    Text(
                        stringResource(R.string.composer_prompt_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = JulesTextMuted
                    )

                    Button(
                        onClick = {
                            viewModel.createSession(
                                prompt = prompt,
                                title = taskTitle,
                                sourceName = selectedSourceName.ifBlank { null },
                                branchName = selectedBranch,
                                requirePlanApproval = requireApproval,
                                autoCreatePr = autoCreatePr,
                                onCreated = { newId ->
                                    prompt = ""
                                    taskTitle = ""
                                    showTitleField = false
                                    onOpenSession(newId)
                                }
                            )
                        },
                        enabled = prompt.isNotBlank() && !isLoading,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JulesBrandPurple,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (requireApproval) stringResource(R.string.btn_launch_with_plan) else stringResource(R.string.btn_launch_agent),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 2. 대시보드 하단 세그먼트 탭 (최근 세션 vs 예약 작업 & 템플릿)
        item {
            Surface(
                color = JulesSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, JulesBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SegmentTabButton(
                        modifier = Modifier.weight(1f),
                        selected = dashboardTab == 0,
                        text = stringResource(R.string.tab_recent_sessions, sessions.size),
                        onClick = { dashboardTab = 0 }
                    )
                    SegmentTabButton(
                        modifier = Modifier.weight(1f),
                        selected = dashboardTab == 1,
                        text = stringResource(R.string.tab_scheduled_templates, templates.size),
                        onClick = { dashboardTab = 1 }
                    )
                }
            }
        }

        if (dashboardTab == 0) {
            if (sessions.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = stringResource(R.string.empty_sessions_title),
                        subtitle = stringResource(R.string.empty_sessions_subtitle)
                    )
                }
            } else {
                items(sessions, key = { it.sessionId }) { session ->
                    SessionSummaryCard(
                        session = session,
                        onClick = { onOpenSession(session.sessionId) },
                        onPinToggle = { viewModel.togglePinSession(session.sessionId, session.isPinned) },
                        onDelete = { viewModel.deleteSession(session.sessionId) },
                        onNudge = { viewModel.nudgeStalledSession(session.sessionId) }
                    )
                }
            }
        } else {
            item {
                // 긴 예약 안내가 추가 버튼의 너비를 빼앗지 않도록 세로로 배치합니다.
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.scheduled_header),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilledTonalButton(
                        onClick = { showNewTemplateDialog = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.scheduled_add_btn),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            items(templates, key = { it.id }) { tmpl ->
                ScheduledTemplateCard(
                    template = tmpl,
                    onRunNow = {
                        viewModel.runTemplateNow(tmpl, onCreated = onOpenSession)
                    },
                    onFillPrompt = {
                        taskTitle = tmpl.title
                        prompt = tmpl.prompt
                        requireApproval = tmpl.requirePlanApproval
                        autoCreatePr = tmpl.autoCreatePr
                        dashboardTab = 0
                    },
                    onDelete = { viewModel.deleteTemplate(tmpl.id) }
                )
            }
        }
    }

    if (showNewTemplateDialog) {
        NewTemplateDialog(
            defaultSource = selectedSourceName,
            defaultBranch = selectedBranch,
            onDismiss = { showNewTemplateDialog = false },
            onSave = { tTitle, tPrompt, tCadence, tApproval ->
                viewModel.saveTemplate(
                    title = tTitle,
                    prompt = tPrompt,
                    sourceName = selectedSourceName,
                    branchName = selectedBranch,
                    cadence = tCadence,
                    requirePlanApproval = tApproval,
                    autoCreatePr = true
                )
                showNewTemplateDialog = false
            }
        )
    }

    if (showFilePinDialog) {
        var filePathInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showFilePinDialog = false },
            containerColor = JulesSurface,
            title = { Text(stringResource(R.string.dialog_file_pin_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.dialog_file_pin_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = JulesTextMuted
                    )
                    OutlinedTextField(
                        value = filePathInput,
                        onValueChange = { filePathInput = it },
                        placeholder = { Text(stringResource(R.string.dialog_file_pin_hint), fontFamily = FontFamily.Monospace) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clean = filePathInput.trim().removePrefix("@")
                        if (clean.isNotEmpty()) {
                            prompt = if (prompt.isBlank()) "@$clean " else "$prompt @$clean "
                        }
                        showFilePinDialog = false
                    },
                    enabled = filePathInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = JulesBrandPurple, contentColor = Color.White)
                ) {
                    Text(stringResource(R.string.dialog_file_pin_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showFilePinDialog = false }) { Text(stringResource(R.string.dialog_cancel)) }
            }
        )
    }
}

@Composable
fun QuotaRemainingBanner(
    keyLabel: String = "API Key",
    tierCode: String,
    used24h: Int = 0,
    remainingDaily: Int,
    dailyLimit: Int,
    concurrentUsed: Int = 0,
    remainingConcurrent: Int,
    concurrentLimit: Int,
    allKeys: List<ApiKeyEntity> = emptyList(),
    usages: Map<Long, ApiKeyUsageSummary> = emptyMap(),
    syncStatuses: Map<Long, com.jules.code.ui.ApiKeySyncStatus> = emptyMap(),
    onSwitchKey: (Long) -> Unit = {},
    onCycleTier: () -> Unit
) {
    val dailyFraction = (remainingDaily.toFloat() / dailyLimit.coerceAtLeast(1)).coerceIn(0f, 1f)
    val barColor = when {
        dailyFraction > 0.4f -> JulesSuccess
        dailyFraction > 0.15f -> JulesWarning
        else -> JulesDanger
    }

    Surface(
        color = JulesSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, JulesBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = null,
                        tint = barColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.quota_banner_title),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = JulesTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = keyLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = JulesTextMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // 클릭 시 Free / Pro / Ultra 티어 즉시 전환 가능
                Surface(
                    color = JulesBrandPurple.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, JulesBrandPurple.copy(alpha = 0.6f)),
                    modifier = Modifier.clickable(onClick = onCycleTier)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "$tierCode TIER",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = JulesPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                        Icon(
                            imageVector = Icons.Default.SwapHoriz,
                            contentDescription = null,
                            tint = JulesPrimary,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }

            LinearProgressIndicator(
                progress = { dailyFraction },
                color = barColor,
                trackColor = JulesSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp))
            )

            // PRO(100회/15개), ULTRA(300회/60개) 등 3자리 숫자에서도 절대 두 줄로 꺾이지 않도록 단일 행 고정
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.quota_daily_format, remainingDaily, dailyLimit),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = barColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.quota_concurrent_format, remainingConcurrent, concurrentLimit),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = JulesSecondary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (allKeys.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    allKeys.forEach { key ->
                        val isSelected = key.isActive
                        val usage = usages[key.id]
                        Surface(
                            onClick = { onSwitchKey(key.id) },
                            color = if (isSelected) JulesBrandPurple.copy(alpha = 0.25f) else JulesSurfaceElevated,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) JulesBrandPurple else JulesBorder
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) JulesBrandPurple else JulesTextMuted)
                                )
                                Text(
                                    text = key.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) JulesTextPrimary else JulesTextMuted,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                if (usage != null) {
                                    Text(
                                        text = "${usage.used24h}/${usage.tier.dailyLimit}",
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = if (isSelected) JulesSecondary else JulesTextMuted,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    if (usage.stalledCount > 0) {
                                        Text(
                                            text = "⚠️${usage.stalledCount}",
                                            fontSize = 9.sp,
                                            color = JulesWarning
                                        )
                                    }
                                }
                                ApiKeySyncStatusText(syncStatuses[key.id])
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricPill(
    modifier: Modifier = Modifier,
    label: String,
    count: Int,
    accent: Color
) {
    Surface(
        modifier = modifier,
        color = JulesSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, JulesBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Text(
                    text = label,
                    fontSize = 11.sp,
                    color = JulesTextMuted,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = count.toString(),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = JulesTextPrimary,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun SegmentTabButton(
    modifier: Modifier = Modifier,
    selected: Boolean,
    text: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        color = if (selected) JulesBrandPurple.copy(alpha = 0.25f) else Color.Transparent,
        shape = RoundedCornerShape(10.dp),
        border = if (selected) BorderStroke(1.dp, JulesBrandPurple) else null
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) JulesTextPrimary else JulesTextMuted,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Codex 태스크 리스트 & Jules 세션 카드를 결합한 고밀도 세션 요약 카드입니다.
 */
@Composable
fun SessionSummaryCard(
    session: CachedSessionEntity,
    onClick: () -> Unit,
    onPinToggle: () -> Unit,
    onDelete: () -> Unit,
    onNudge: (() -> Unit)? = null
) {
    val isStalled = remember(session) { JulesViewModel.isCachedSessionStalled(session) }
    val context = LocalContext.current
    var confirmDelete by remember(session.sessionId) { mutableStateOf(false) }
    if (confirmDelete) {
        DeleteSessionDialog(
            title = session.title,
            onDismiss = { confirmDelete = false },
            onConfirm = { confirmDelete = false; onDelete() }
        )
    }
    Surface(
        color = JulesSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (session.isPinned) JulesBrandPurple.copy(alpha = 0.7f) else JulesBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // 지연 진단이 있으면 활성 상태 배지를 대체해 중복 표시를 막습니다.
                    if (isStalled) {
                        Surface(
                            color = JulesWarning.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(4.dp),
                            border = BorderStroke(1.dp, JulesWarning.copy(alpha = 0.6f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WarningAmber,
                                    contentDescription = null,
                                    tint = JulesWarning,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = stringResource(R.string.health_stalled_badge),
                                    color = JulesWarning,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else {
                        StateBadge(state = session.state)
                    }
                    if (session.updateTime.isNotBlank()) {
                        Text(
                            text = formatLocalTimestamp(session.updateTime),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = JulesTextMuted,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPinToggle) {
                        Icon(
                            imageVector = if (session.isPinned) Icons.Default.PushPin else Icons.Default.PinInvoke,
                            contentDescription = "상단 고정",
                            tint = if (session.isPinned) JulesPrimary else JulesTextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = stringResource(R.string.session_delete_action),
                            tint = JulesTextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Text(
                text = session.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (session.prompt.isNotBlank() && session.prompt != session.title) {
                Text(
                    text = session.prompt,
                    style = MaterialTheme.typography.bodySmall,
                    color = JulesTextMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isStalled || session.currentStepTitle.isNotBlank()) {
                Surface(
                    color = if (isStalled) JulesWarning.copy(alpha = 0.08f) else JulesSurfaceElevated,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, if (isStalled) JulesWarning.copy(alpha = 0.35f) else JulesBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            if (isStalled) {
                                Text(
                                    text = stringResource(R.string.health_stalled_detected),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = JulesWarning,
                                    fontSize = 11.sp
                                )
                            }
                            if (session.currentStepTitle.isNotBlank()) {
                                val progressText = if (session.totalStepsCount > 0) {
                                    stringResource(R.string.stalled_step_label, session.currentStepTitle, session.completedStepsCount, session.totalStepsCount)
                                } else {
                                    session.currentStepTitle
                                }
                                Text(
                                    text = progressText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = JulesTextMuted,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (isStalled && onNudge != null) {
                            Spacer(Modifier.width(6.dp))
                            Surface(
                                onClick = onNudge,
                                color = JulesWarning,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.NotificationsActive,
                                        contentDescription = null,
                                        tint = Color.Black,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.btn_nudge_agent),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.Black,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 지연 안내에서는 삭제 동작을 아이콘이나 가로 스크롤 뒤에 숨기지 않습니다.
            if (isStalled) {
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.session_delete_action))
                }
            }

            // 하단 모노스페이스 저장소/브랜치 메타칩 + PR 배지 (좁은 화면에서도 main 등이 세로로 깨지지 않도록 1줄 고정 + 가로 스크롤)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val isGithubRepo = session.repoDisplay.isNotBlank() && !session.repoDisplay.contains("Repoless", ignoreCase = true)
                Surface(
                    onClick = {
                        if (isGithubRepo) {
                            JulesBrowserUtils.openGitHubRepo(context, session.repoDisplay)
                        }
                    },
                    enabled = isGithubRepo,
                    color = JulesSurfaceElevated,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, JulesBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Code,
                            contentDescription = if (isGithubRepo) "GitHub 저장소 열기" else null,
                            modifier = Modifier.size(12.dp),
                            tint = if (isGithubRepo) JulesPrimary else JulesSecondary
                        )
                        Text(
                            text = session.repoDisplay,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = if (isGithubRepo) JulesPrimary else JulesSecondary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Surface(
                    color = JulesSurfaceElevated,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, JulesBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountTree,
                            contentDescription = null,
                            modifier = Modifier.size(11.dp),
                            tint = JulesTertiary
                        )
                        Text(
                            text = session.branchDisplay,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = JulesTertiary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                if (session.prUrl.isNotBlank()) {
                    Surface(
                        onClick = {
                            JulesBrowserUtils.openUrlInDefaultBrowser(context, session.prUrl)
                        },
                        color = JulesSuccess.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, JulesSuccess.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.MergeType,
                                contentDescription = stringResource(R.string.detail_open_pr_btn),
                                tint = JulesSuccess,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = stringResource(R.string.ui_pr_open),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = JulesSuccess,
                                maxLines = 1,
                                softWrap = false
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                tint = JulesSuccess,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 목록과 상세 화면에서 삭제 대상 및 복구 불가 안내를 동일하게 표시합니다. */
@Composable
fun DeleteSessionDialog(title: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    // Dialog는 별도 Android 창을 사용하므로 앱 언어의 문자열을 창 생성 전에 확정합니다.
    val dialogTitle = stringResource(R.string.session_delete_title)
    val warning = stringResource(R.string.session_delete_warning, title)
    val deleteLabel = stringResource(R.string.session_delete_action)
    val cancelLabel = stringResource(R.string.dialog_cancel)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle) },
        text = { Text(warning) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(deleteLabel, color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(cancelLabel) }
        }
    )
}

/**
 * Google Jules의 읽기 전용 전환 또는 종료 일정을 비차단형으로 안내하는 배너입니다.
 * 데모 모드와 기존 세션 기록·패치 내보내기 기능은 그대로 유지합니다.
 */
@Composable
fun JulesServiceNoticeBanner(
    phase: JulesCatalog.ServicePhase,
    onOpenNotice: () -> Unit
) {
    val isSunset = phase == JulesCatalog.ServicePhase.SUNSET
    val accent = if (isSunset) JulesDanger else JulesWarning
    Surface(
        color = accent.copy(alpha = 0.12f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isSunset) Icons.Default.ErrorOutline else Icons.Default.Info,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(
                        if (isSunset) R.string.service_notice_sunset_title else R.string.service_notice_readonly_title
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }
            Text(
                text = stringResource(
                    if (isSunset) R.string.service_notice_sunset_body else R.string.service_notice_readonly_body
                ),
                style = MaterialTheme.typography.bodySmall,
                color = JulesTextPrimary,
                lineHeight = 18.sp
            )
            TextButton(
                onClick = onOpenNotice,
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp), tint = accent)
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.service_notice_changelog_btn),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }
        }
    }
}

/**
 * 상태 인디케이터 도트와 레이블을 함께 표시하는 Codex/Jules 스타일 상태 배지입니다.
 */
@Composable
fun StateBadge(state: String) {
    val parsedState = SessionDomainPolicy.SessionState.fromRaw(state)
    val isAlive = parsedState.isAlive
    val label = sessionStateLabel(state)
    val color = when {
        parsedState == SessionDomainPolicy.SessionState.COMPLETED -> JulesSuccess
        parsedState.isAwaitingUser -> JulesWarning
        parsedState == SessionDomainPolicy.SessionState.FAILED -> JulesDanger
        parsedState.isWorking -> JulesPrimary
        else -> JulesTextMuted
    }
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = if (isAlive) stringResource(R.string.health_active_state, label) else label,
                color = color,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * 예약 작업(Scheduled Task) 및 템플릿 카드 컴포넌트입니다.
 */
@Composable
fun ScheduledTemplateCard(
    template: ScheduledTemplateEntity,
    onRunNow: () -> Unit,
    onFillPrompt: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        color = JulesSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, JulesBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = JulesTertiary.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, JulesTertiary.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = JulesTertiary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = when (template.cadence) {
                                "DAILY" -> stringResource(R.string.cadence_badge_daily)
                                "WEEKLY" -> stringResource(R.string.cadence_badge_weekly)
                                else -> stringResource(R.string.cadence_badge_manual)
                            },
                            color = JulesTertiary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(15.dp), tint = JulesTextMuted)
                }
            }

            Text(
                text = template.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = template.prompt,
                style = MaterialTheme.typography.bodySmall,
                color = JulesTextMuted,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onFillPrompt) {
                    Text(stringResource(R.string.template_fill_composer), fontSize = 12.sp)
                }
                Spacer(Modifier.width(6.dp))
                FilledTonalButton(
                    onClick = onRunNow,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.template_run_now), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * 새 스케줄/프롬프트 템플릿 등록 다이얼로그입니다.
 */
@Composable
fun NewTemplateDialog(
    defaultSource: String,
    defaultBranch: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Boolean) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    var cadence by remember { mutableStateOf("DAILY") }
    var requireApproval by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = JulesSurface,
        title = { Text(stringResource(R.string.dialog_new_template_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.dialog_new_template_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text(stringResource(R.string.dialog_new_template_prompt)) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "DAILY" to stringResource(R.string.cadence_daily),
                        "WEEKLY" to stringResource(R.string.cadence_weekly),
                        "MANUAL" to stringResource(R.string.cadence_manual)
                    ).forEach { (code, label) ->
                        FilterChip(
                            selected = cadence == code,
                            onClick = { cadence = code },
                            label = { Text(label) }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = requireApproval, onCheckedChange = { requireApproval = it })
                    Text(stringResource(R.string.dialog_new_template_require_approval), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, prompt, cadence, requireApproval) },
                enabled = title.isNotBlank() && prompt.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = JulesBrandPurple, contentColor = Color.White)
            ) {
                Text(stringResource(R.string.dialog_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) }
        }
    )
}

/**
 * 데이터가 비어있을 때 표시하는 공통 안내 카드입니다.
 */
@Composable
fun EmptyStateCard(title: String, subtitle: String) {
    Surface(
        color = JulesSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, JulesBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Terminal,
                contentDescription = null,
                tint = JulesTextMuted,
                modifier = Modifier.size(32.dp)
            )
            Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = JulesTextMuted
            )
        }
    }
}

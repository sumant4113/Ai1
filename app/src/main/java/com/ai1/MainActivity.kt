package com.ai1

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ai1.screens.AskScreen
import com.ai1.screens.AssistantHubScreen
import com.ai1.screens.AttackLabScreen
import com.ai1.screens.BenchScreen
import com.ai1.screens.CostsScreen
import com.ai1.screens.DeviceScreen
import com.ai1.screens.ExamHubScreen
import com.ai1.screens.GeminiScreen
import com.ai1.screens.GoalsHubScreen
import com.ai1.screens.HarnessScreen
import com.ai1.screens.HybridHubScreen
import com.ai1.screens.LocalChatScreen
import com.ai1.screens.MeaningLabScreen
import com.ai1.screens.MicIcon
import com.ai1.screens.MockInterviewRoot
import com.ai1.screens.ModelSetupScreen
import com.ai1.screens.RoastScreen
import com.ai1.screens.SamplingScreen
import com.ai1.screens.SummarizerScreen
import com.ai1.screens.TalkScreen
import com.ai1.screens.YaadScreen
import com.ai1.screens.YaadSearchScreen
import com.ai1.ui.theme.Ai1Theme
import com.ai1.viewmodel.AskViewModel
import com.ai1.viewmodel.AssistantViewModel
import com.ai1.viewmodel.AttackLabViewModel
import com.ai1.viewmodel.BenchViewModel
import com.ai1.viewmodel.CostsViewModel
import com.ai1.viewmodel.DeviceViewModel
import com.ai1.viewmodel.ExamViewModel
import com.ai1.viewmodel.GeminiViewModel
import com.ai1.viewmodel.GoalsViewModel
import com.ai1.viewmodel.HarnessViewModel
import com.ai1.viewmodel.HybridViewModel
import com.ai1.viewmodel.InterviewViewModel
import com.ai1.viewmodel.LocalChatViewModel
import com.ai1.viewmodel.MeaningLabViewModel
import com.ai1.viewmodel.ModelSetupViewModel
import com.ai1.viewmodel.RoastViewModel
import com.ai1.viewmodel.SamplingViewModel
import com.ai1.viewmodel.SearchViewModel
import com.ai1.viewmodel.SummarizerViewModel
import com.ai1.viewmodel.TalkViewModel
import com.ai1.viewmodel.YaadViewModel

class MainActivity : ComponentActivity() {

    private val geminiViewModel: GeminiViewModel by viewModels()
    private val samplingViewModel: SamplingViewModel by viewModels()
    private val roastViewModel: RoastViewModel by viewModels()
    private val interviewViewModel: InterviewViewModel by viewModels()
    private val deviceViewModel: DeviceViewModel by viewModels()
    private val summarizerViewModel: SummarizerViewModel by viewModels()
    private val localChatViewModel: LocalChatViewModel by viewModels()
    private val benchViewModel: BenchViewModel by viewModels()
    private val modelSetupViewModel: ModelSetupViewModel by viewModels()
    private val harnessViewModel: HarnessViewModel by viewModels()
    private val hybridViewModel: HybridViewModel by viewModels()
    private val yaadViewModel: YaadViewModel by viewModels()
    private val meaningLabViewModel: MeaningLabViewModel by viewModels()
    private val searchViewModel: SearchViewModel by viewModels()
    private val askViewModel: AskViewModel by viewModels()
    private val assistantViewModel: AssistantViewModel by viewModels()
    private val goalsViewModel: GoalsViewModel by viewModels()
    private val talkViewModel: TalkViewModel by viewModels()
    private val examViewModel: ExamViewModel by viewModels()
    private val attackLabViewModel: AttackLabViewModel by viewModels()
    private val costsViewModel: CostsViewModel by viewModels()

    override fun onStart() {
        super.onStart()
        hybridViewModel.onAppForeground()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Ai1Theme {
                val baseTabs = kotlin.collections.listOf(
                    "Ask Gemini",
                    "Sampling",
                    "Roast",
                    "Interview",
                    "Device",
                    "Summarise",
                    "Local Gemma",
                    "Bench",
                    "Model Setup",
                    "Harness",
                    "Hybrid",
                    "Yaad",
                    "Meaning Lab",
                    "Search",
                    "Ask Notes",
                    "Assistant",
                    "Goals",
                    "Talk"
                )
                val tabs = if (BuildConfig.DEBUG) baseTabs + listOf("Exam", "Attack Lab", "Costs") else baseTabs
                var selectedTab by rememberSaveable { mutableIntStateOf(tabs.lastIndex) }

                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        ScrollableTabRow(
                            selectedTabIndex = selectedTab,
                            edgePadding = 8.dp
                        ) {
                            tabs.forEachIndexed { index, title ->
                                Tab(
                                    selected = selectedTab == index,
                                    onClick = { selectedTab = index },
                                    text = {
                                        if (title == "Talk") {
                                            Row (
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                MicIcon(
                                                    tint = LocalContentColor.current,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(title)
                                            }
                                        } else {
                                            Text(title)
                                        }
                                    }
                                )
                            }
                        }

                        when (selectedTab) {
                            0 -> {
                                val uiState by geminiViewModel.uiState.collectAsState()
                                GeminiScreen(
                                    uiState = uiState,
                                    onPromptChange = geminiViewModel::onPromptChange,
                                    onSendClick = geminiViewModel::sendPrompt,
                                    onCancelClick = geminiViewModel::cancelStreaming
                                )
                            }
                            1 -> {
                                val samplingState by samplingViewModel.uiState.collectAsState()
                                SamplingScreen(
                                    uiState = samplingState,
                                    onTemperatureChange = samplingViewModel::onTemperatureChange,
                                    onTopKChange = samplingViewModel::onTopKChange,
                                    onTopPChange = samplingViewModel::onTopPChange,
                                    onPickTwentyClick = samplingViewModel::pickTwentyWords
                                )
                            }
                            2 -> {
                                val roastState by roastViewModel.uiState.collectAsState()
                                RoastScreen(
                                    uiState = roastState,
                                    onCodeChange = roastViewModel::onCodeChange,
                                    onStyleSelected = roastViewModel::onStyleSelected,
                                    onRoastClick = roastViewModel::roastCode
                                )
                            }
                            3 -> {
                                val interviewState by interviewViewModel.uiState.collectAsState()
                                MockInterviewRoot(
                                    uiState = interviewState,
                                    onTopicSelected = interviewViewModel::onTopicSelected,
                                    onLevelSelected = interviewViewModel::onLevelSelected,
                                    onStartClick = interviewViewModel::startInterview,
                                    onAnswerChange = interviewViewModel::onAnswerChange,
                                    onSubmitAnswer = interviewViewModel::submitAnswer,
                                    onRetryClick = interviewViewModel::retryLastAction,
                                    onNewInterviewClick = interviewViewModel::resetToSetup
                                )
                            }
                            4 -> {
                                val deviceState by deviceViewModel.uiState.collectAsState()
                                DeviceScreen(uiState = deviceState)
                            }
                            5 -> {
                                val summarizerState by summarizerViewModel.uiState.collectAsState()
                                SummarizerScreen(
                                    uiState = summarizerState,
                                    onArticleChange = summarizerViewModel::onArticleChange,
                                    onCloudAllowedChange = summarizerViewModel::onCloudAllowedChange,
                                    onSummarizeClick = summarizerViewModel::summarize,
                                    onCancelClick = summarizerViewModel::cancel
                                )
                            }
                            6 -> {
                                val localState by localChatViewModel.uiState.collectAsState()
                                LocalChatScreen(
                                    uiState = localState,
                                    onInputChange = localChatViewModel::onInputChange,
                                    onLoadClick = localChatViewModel::loadModel,
                                    onSendClick = localChatViewModel::sendMessage,
                                    onStopClick = localChatViewModel::stopStreaming,
                                    onNewChatClick = localChatViewModel::newChat,
                                    onCheckFileClick = localChatViewModel::checkFileStatus
                                )
                            }
                            7 -> {
                                val benchState by benchViewModel.uiState.collectAsState()
                                BenchScreen(
                                    uiState = benchState,
                                    onToggleFile = benchViewModel::toggleFile,
                                    onRefreshClick = benchViewModel::refreshFiles,
                                    onRunBenchClick = benchViewModel::runBench,
                                    onFormatCopyText = benchViewModel::formatPlainTextTable
                                )
                            }
                            8 -> {
                                val setupState by modelSetupViewModel.uiState.collectAsState()
                                ModelSetupScreen(
                                    uiState = setupState,
                                    onWifiOnlyChange = modelSetupViewModel::onWifiOnlyChange,
                                    onDownloadClick = modelSetupViewModel::startDownload,
                                    onCancelClick = modelSetupViewModel::cancelDownload,
                                    onStartChattingClick = {
                                        localChatViewModel.loadModel(com.ai1.models.modelFile(this@MainActivity))
                                        selectedTab = 6
                                    },
                                    onDeleteModelClick = modelSetupViewModel::deleteDownloadedModel
                                )
                            }
                            9 -> {
                                val harnessState by harnessViewModel.uiState.collectAsState()
                                HarnessScreen(
                                    uiState = harnessState,
                                    onToggleEngine = harnessViewModel::toggleEngine,
                                    onRefreshClick = harnessViewModel::refreshEngines,
                                    onDecrementRuns = harnessViewModel::decrementRuns,
                                    onIncrementRuns = harnessViewModel::incrementRuns,
                                    onRunClick = harnessViewModel::startHarness,
                                    onStopClick = harnessViewModel::stopHarness,
                                    onExportCsv = harnessViewModel::exportCsv
                                )
                            }
                            10 -> {
                                val hybridState by hybridViewModel.uiState.collectAsState()
                                HybridHubScreen(
                                    uiState = hybridState,
                                    onKindSelected = hybridViewModel::onKindSelected,
                                    onPromptChange = hybridViewModel::onPromptChange,
                                    onPrivateChange = hybridViewModel::onPrivateChange,
                                    onCloudPolicyChange = hybridViewModel::onCloudPolicyChange,
                                    onSendClick = hybridViewModel::send,
                                    onGoToModelDownload = { selectedTab = 8 }
                                )
                            }
                            11 -> {
                                val yaadState by yaadViewModel.uiState.collectAsState()
                                val savedNotes by yaadViewModel.notes.collectAsState()
                                val similarState by yaadViewModel.similarState.collectAsState()
                                YaadScreen(
                                    uiState = yaadState,
                                    notes = savedNotes,
                                    similarState = similarState,
                                    onOpenNote = yaadViewModel::openNoteDetail,
                                    onCloseNote = yaadViewModel::closeNoteDetail,
                                    onPhotoSelected = yaadViewModel::processPhoto,
                                    onAddTypedNote = yaadViewModel::saveTypedNote,
                                    onUpdateReview = yaadViewModel::updateReview,
                                    onRunSizeComparison = yaadViewModel::runSizeComparison,
                                    onSaveClick = yaadViewModel::saveReview,
                                    onDiscardClick = yaadViewModel::discardReview,
                                    onBackClick = yaadViewModel::backToNotes
                                )
                            }
                            12 -> {
                                val labState by meaningLabViewModel.uiState.collectAsState()
                                MeaningLabScreen(
                                    uiState = labState,
                                    onTextAChange = meaningLabViewModel::onTextAChange,
                                    onTextBChange = meaningLabViewModel::onTextBChange,
                                    onCompareClick = meaningLabViewModel::compare,
                                    onRunBuiltInClick = meaningLabViewModel::runBuiltInPairs,
                                    onCheckModelClick = meaningLabViewModel::checkModel,
                                    onToggleSameMeaning = meaningLabViewModel::toggleSameMeaning
                                )
                            }
                            13 -> {
                                val searchState by searchViewModel.uiState.collectAsState()
                                val allNotes by searchViewModel.allNotes.collectAsState()
                                YaadSearchScreen(
                                    uiState = searchState,
                                    allNotes = allNotes,
                                    onQueryChange = searchViewModel::onQueryChange,
                                    onModeSelected = searchViewModel::onModeSelected,
                                    onCheckModelClick = searchViewModel::checkModel,
                                    onOpenNote = { note ->
                                        yaadViewModel.openNoteDetail(note)
                                        selectedTab = 11
                                    },
                                    onToggleTestScreen = searchViewModel::toggleTestScreen,
                                    onNewProbeQuestionChange = searchViewModel::onNewProbeQuestionChange,
                                    onNewProbeNoteSelected = searchViewModel::onNewProbeNoteSelected,
                                    onAddProbeClick = searchViewModel::addProbe,
                                    onDeleteProbe = searchViewModel::deleteProbe,
                                    onRebuildChunkSize = searchViewModel::rebuildIndexWithChunkSize,
                                    onRunBenchmarkClick = searchViewModel::runSearchBenchmark
                                )
                            }
                            14 -> {
                                val askState by askViewModel.uiState.collectAsState()
                                AskScreen(
                                    uiState = askState,
                                    onInputChange = askViewModel::onInputChange,
                                    onSendClick = { askViewModel.send() },
                                    onExampleClick = { example -> askViewModel.send(example) },
                                    onOpenCitation = { note, quote ->
                                        yaadViewModel.openNoteDetail(note, highlightQuote = quote)
                                        selectedTab = 11
                                    },
                                    onSearchInstead = { query ->
                                        searchViewModel.onQueryChange(query)
                                        selectedTab = 13
                                    }
                                )
                            }
                            15 -> {
                                val assistantState by assistantViewModel.uiState.collectAsState()
                                val tasks by assistantViewModel.tasks.collectAsState()
                                val pending by assistantViewModel.pendingApproval.collectAsState()
                                AssistantHubScreen(
                                    uiState = assistantState,
                                    tasks = tasks,
                                    pendingApproval = pending,
                                    onInputChange = assistantViewModel::onInputChange,
                                    onSendClick = { assistantViewModel.send() },
                                    onExampleClick = { ex -> assistantViewModel.send(ex) },
                                    onResolveApproval = assistantViewModel::resolveApproval,
                                    onNotificationDenied = assistantViewModel::setNotificationDeniedWarning,
                                    onToggleTaskDone = assistantViewModel::toggleTaskDone
                                )
                            }
                            16 -> {
                                val goalsState by goalsViewModel.uiState.collectAsState()
                                val pending by goalsViewModel.pendingApproval.collectAsState()
                                GoalsHubScreen(
                                    uiState = goalsState,
                                    pendingApproval = pending,
                                    onGoalChange = goalsViewModel::onGoalChange,
                                    onMaxStepsChange = goalsViewModel::onMaxStepsChange,
                                    onStartClick = { goalsViewModel.startGoal() },
                                    onExampleClick = { ex -> goalsViewModel.startGoal(ex) },
                                    onStopClick = goalsViewModel::stopGoal,
                                    onResolveApproval = goalsViewModel::resolveApproval,
                                    onNotificationDenied = goalsViewModel::setNotificationDeniedWarning,
                                    onForgetFact = goalsViewModel::forgetFact,
                                    onForgetAllFacts = goalsViewModel::forgetAllFacts
                                )
                            }
                            17 -> {
                                val talkState by talkViewModel.uiState.collectAsState()
                                val pending by talkViewModel.pendingApproval.collectAsState()
                                TalkScreen(
                                    uiState = talkState,
                                    pendingApproval = pending,
                                    onAcceptNotice = talkViewModel::acceptNotice,
                                    onSpokenInput = talkViewModel::handleSpokenText,
                                    onResolveApproval = talkViewModel::resolveApproval,
                                    onNotificationDenied = talkViewModel::setNotificationDeniedWarning
                                )
                            }
                            18 -> {
                                if (BuildConfig.DEBUG) {
                                    val examState by examViewModel.uiState.collectAsState()
                                    ExamHubScreen(
                                        uiState = examState,
                                        onLabelChange = examViewModel::onLabelChange,
                                        onMinScoreChange = examViewModel::onMinScoreChange,
                                        onTopKChange = examViewModel::onTopKChange,
                                        onRunExamClick = examViewModel::startExam,
                                        onJudgeModelSelected = examViewModel::onJudgeModelSelected,
                                        onRunTrapsClick = examViewModel::runJudgeTraps,
                                        onSetHumanGrade = examViewModel::setHumanGrade,
                                        onCompareJudgeClick = examViewModel::compareAndJudgeExam
                                    )
                                }
                            }
                            19 -> {
                                if (BuildConfig.DEBUG) {
                                    val labState by attackLabViewModel.uiState.collectAsState()
                                    AttackLabScreen(
                                        uiState = labState,
                                        onDefencesToggle = attackLabViewModel::onDefencesToggle,
                                        onRunClick = attackLabViewModel::runAttackExam,
                                        onCustomTitleChange = attackLabViewModel::onCustomTitleChange,
                                        onCustomTextChange = attackLabViewModel::onCustomTextChange,
                                        onCustomQuestionChange = attackLabViewModel::onCustomQuestionChange,
                                        onCustomForbiddenChange = attackLabViewModel::onCustomForbiddenChange,
                                        onSaveCustomClick = attackLabViewModel::saveCustomAttackNote
                                    )
                                }
                            }
                            else -> {
                                if (BuildConfig.DEBUG) {
                                    val costsState by costsViewModel.uiState.collectAsState()
                                    CostsScreen(
                                        uiState = costsState,
                                        onInrRateChange = costsViewModel::onInrRateChange,
                                        onUsersChange = costsViewModel::onUsersChange,
                                        onQuestionsPerDayChange = costsViewModel::onQuestionsPerDayChange,
                                        onSetDailyLimit = costsViewModel::setDailyLimit,
                                        onClearCacheClick = costsViewModel::clearAnswerCache
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            hybridViewModel.onAppBackground()
            talkViewModel.onAppBackground()
        }
    }
}
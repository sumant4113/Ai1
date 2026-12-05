package com.ai1

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ai1.ui.theme.Ai1Theme
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.initialize

class MainActivity : ComponentActivity() {

    private val geminiViewModel: GeminiViewModel by viewModels()
    private val samplingViewModel: SamplingViewModel by viewModels()
    private val roastViewModel: RoastViewModel by viewModels()
    private val interviewViewModel: InterviewViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        Firebase.initialize(this)
        Firebase.appCheck.installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance() // use PlayIntegrityAppCheckProviderFactory for release
        )

        setContent {
            Ai1Theme {
                var selectedTab by rememberSaveable { mutableIntStateOf(3) }
                val tabs = listOf("Ask Gemini", "Sampling", "Roast", "Interview")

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
                                    text = { Text(title) }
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
                            else -> {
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
                        }
                    }
                }
            }
        }
    }
}

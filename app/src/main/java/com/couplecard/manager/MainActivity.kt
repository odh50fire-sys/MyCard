package com.couplecard.manager

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.couplecard.manager.ui.MainViewModel
import com.couplecard.manager.ui.screens.*
import com.couplecard.manager.ui.theme.CardWhite
import com.couplecard.manager.ui.theme.CoupleCardTheme
import com.couplecard.manager.ui.theme.PrimaryBlue

enum class AppScreen(val title: String, val navLabel: String, val icon: ImageVector) {
    HOME("부부 카드매니저", "메인", Icons.Default.Home),
    PERFORMANCE("카드 실적 상세 관리", "실적상세", Icons.Default.BarChart),
    BENEFITS("카드 혜택 상세 & 혜택찾기", "혜택·찾기", Icons.Default.CardGiftcard),
    TAX("연말정산 카드 공제 가이드", "연말정산", Icons.Default.AccountBalance),
    RECOMMEND("전월 소비 기반 카드추천", "카드추천", Icons.Default.Lightbulb),
    SETTINGS("카드 · 패턴 · 데이터 연동 설정", "설정", Icons.Default.Settings)
}

class MainActivity : ComponentActivity() {

    private val sharedViewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingShareIntent(intent)
        setContent {
            CoupleCardTheme {
                CoupleCardMainApp(viewModel = sharedViewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty()
            val combined = if (subject.isNotBlank() && !sharedText.contains(subject)) {
                "$subject\n$sharedText"
            } else {
                sharedText
            }
            if (combined.isNotBlank()) {
                sharedViewModel.receiveSharedText(combined)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoupleCardMainApp(viewModel: MainViewModel = viewModel()) {
    val context = LocalContext.current
    var currentScreen by remember { mutableStateOf(AppScreen.HOME) }
    val toastMsg by viewModel.toastMessage.collectAsState()
    val pendingSharedText by viewModel.pendingSharedText.collectAsState()

    LaunchedEffect(toastMsg) {
        toastMsg?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            viewModel.clearToast()
        }
    }

    LaunchedEffect(pendingSharedText) {
        if (!pendingSharedText.isNullOrBlank()) {
            currentScreen = AppScreen.HOME
        }
    }

    var runScanAfterGrant by remember { mutableStateOf(false) }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val readGranted = result[Manifest.permission.READ_SMS] == true
        if (readGranted) {
            if (runScanAfterGrant) {
                runScanAfterGrant = false
                viewModel.scanDeviceSmsInbox(context)
            } else {
                viewModel.showToast("문자(SMS) 권한이 허용되었습니다.")
            }
        } else {
            runScanAfterGrant = false
            viewModel.showToast("문자 권한이 거부되었습니다. [앱 정보 > 우측 상단 ⋮ > 제한된 설정 허용] 후 다시 시도해 주세요.")
        }
    }

    fun triggerSmsScanWithPermission() {
        val hasRead = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED

        if (hasRead) {
            viewModel.scanDeviceSmsInbox(context)
        } else {
            runScanAfterGrant = true
            smsPermissionLauncher.launch(
                arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)
            )
        }
    }

    val bottomTabs = remember {
        listOf(
            AppScreen.HOME,
            AppScreen.PERFORMANCE,
            AppScreen.BENEFITS,
            AppScreen.TAX,
            AppScreen.RECOMMEND
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = currentScreen.title,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp
                    )
                },
                navigationIcon = {
                    if (currentScreen == AppScreen.SETTINGS) {
                        IconButton(onClick = { currentScreen = AppScreen.HOME }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
                        }
                    }
                },
                actions = {
                    if (currentScreen != AppScreen.SETTINGS) {
                        IconButton(onClick = { currentScreen = AppScreen.SETTINGS }) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "설정",
                                tint = PrimaryBlue
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = CardWhite
                )
            )
        },
        bottomBar = {
            NavigationBar(containerColor = CardWhite) {
                bottomTabs.forEach { tab ->
                    NavigationBarItem(
                        selected = currentScreen == tab,
                        onClick = { currentScreen = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.navLabel) },
                        label = { Text(tab.navLabel, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (currentScreen) {
                AppScreen.HOME -> HomeScreen(
                    viewModel = viewModel,
                    onRequestSmsScan = { triggerSmsScanWithPermission() },
                    onNavigateToPerformance = { currentScreen = AppScreen.PERFORMANCE },
                    onNavigateToSettings = { currentScreen = AppScreen.SETTINGS }
                )
                AppScreen.PERFORMANCE -> PerformanceDetailScreen(viewModel = viewModel)
                AppScreen.BENEFITS -> BenefitsHubScreen(viewModel = viewModel)
                AppScreen.TAX -> TaxDeductionScreen(viewModel = viewModel)
                AppScreen.RECOMMEND -> CardRecommendationScreen(viewModel = viewModel)
                AppScreen.SETTINGS -> SettingsScreen(
                    viewModel = viewModel,
                    onRequestSmsPermission = {
                        runScanAfterGrant = false
                        smsPermissionLauncher.launch(
                            arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)
                        )
                    }
                )
            }
        }
    }
}

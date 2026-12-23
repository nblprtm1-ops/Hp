package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.configureAppCheck
import com.example.data.local.CaptureSource
import com.example.research.EXTRA_OPEN_TAB
import com.example.research.EXTRA_START_RESEARCH_FROM_TILE
import com.example.research.ResearchCaptureService
import com.example.research.TAB_KEY_REVIEW
import com.example.ui.BukuHargaViewModel
import com.example.ui.MainTab
import com.example.ui.screens.LedgerHomeScreen
import com.example.ui.screens.ModelDetailScreen
import com.example.ui.screens.QuickCheckScreen
import com.example.ui.screens.ReviewInboxScreen
import com.example.ui.theme.BukuHargaTheme

class MainActivity : ComponentActivity() {
    private val viewModel: BukuHargaViewModel by viewModels()
    private var tileStartTrigger by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // WAJIB: Konfigurasi Firebase App Check dengan launch intent sebelum UI/ViewModel/Firebase apa pun
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            BukuHargaTheme {
                BukuHargaApp(
                    viewModel = viewModel,
                    tileStartTrigger = tileStartTrigger
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return

        if (intent.getStringExtra(EXTRA_OPEN_TAB) == TAB_KEY_REVIEW) {
            viewModel.selectTab(MainTab.REVIEW)
            intent.removeExtra(EXTRA_OPEN_TAB)
        }

        if (intent.getBooleanExtra(EXTRA_START_RESEARCH_FROM_TILE, false)) {
            tileStartTrigger++
            intent.removeExtra(EXTRA_START_RESEARCH_FROM_TILE)
        }

        when (intent.action) {
            Intent.ACTION_SEND -> {
                if (intent.type?.startsWith("image/") == true) {
                    val uri = getParcelableUri(intent, Intent.EXTRA_STREAM)
                    if (uri != null) {
                        viewModel.importImagesForAi(listOf(uri), source = CaptureSource.SHARE_INTENT)
                    }
                    intent.action = Intent.ACTION_MAIN
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                if (intent.type?.startsWith("image/") == true) {
                    val uris = getParcelableUriList(intent, Intent.EXTRA_STREAM)
                    if (uris.isNotEmpty()) {
                        viewModel.importImagesForAi(uris, source = CaptureSource.SHARE_INTENT)
                    }
                    intent.action = Intent.ACTION_MAIN
                }
            }
        }
    }

    private fun getParcelableUri(intent: Intent, key: String): Uri? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(key, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(key)
        }

    private fun getParcelableUriList(intent: Intent, key: String): List<Uri> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(key, Uri::class.java).orEmpty()
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayListExtra<Uri>(key).orEmpty()
        }
}

private data class PendingScanTarget(
    val modelId: Long?,
    val variantId: Long?,
    val conditionId: Long?,
    val label: String?
)

@Composable
private fun BukuHargaApp(
    viewModel: BukuHargaViewModel,
    tileStartTrigger: Int
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val ledgerState by viewModel.ledgerState.collectAsStateWithLifecycle()
    val pendingCaptures by viewModel.pendingCaptures.collectAsStateWithLifecycle()
    val pendingCount by viewModel.pendingCount.collectAsStateWithLifecycle()
    val researchState by viewModel.researchState.collectAsStateWithLifecycle()
    val selectedModelId by viewModel.selectedModelId.collectAsStateWithLifecycle()

    var pendingScanTarget by remember { mutableStateOf<PendingScanTarget?>(null) }
    var pendingVaultTarget by remember { mutableStateOf<Pair<Long, Long>?>(null) }

    val projectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            ResearchCaptureService.start(context, result.resultCode, result.data!!)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        val mgr = context.getSystemService(MediaProjectionManager::class.java)
        projectionLauncher.launch(mgr.createScreenCaptureIntent())
    }

    fun requestStartResearchMode() {
        val needsNotifPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsNotifPermission) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val mgr = context.getSystemService(MediaProjectionManager::class.java)
            projectionLauncher.launch(mgr.createScreenCaptureIntent())
        }
    }

    fun handleToggleResearch(enable: Boolean) {
        if (enable) {
            requestStartResearchMode()
        } else {
            ResearchCaptureService.stop(context)
        }
    }

    LaunchedEffect(tileStartTrigger) {
        if (tileStartTrigger > 0 && !researchState.isResearchModeOn) {
            requestStartResearchMode()
        }
    }

    // Zero-permission Android Photo Picker untuk analisis AI
    val aiPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 6)
    ) { uris ->
        if (uris.isNotEmpty()) {
            val target = pendingScanTarget
            viewModel.importImagesForAi(
                uris = uris,
                source = CaptureSource.PHOTO_PICKER,
                lockedModelId = target?.modelId,
                lockedVariantId = target?.variantId,
                lockedConditionId = target?.conditionId,
                lockedContextLabel = target?.label
            )
        }
        pendingScanTarget = null
    }

    // Zero-permission Android Photo Picker khusus simpan foto ke brankas tanpa AI
    val vaultPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val target = pendingVaultTarget
        if (uri != null && target != null) {
            viewModel.importManualVaultScreenshot(target.first, target.second, uri)
        }
        pendingVaultTarget = null
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val selectedModel = selectedModelId?.let { id ->
        ledgerState.models.firstOrNull { it.model.id == id }
    }

    if (selectedModel != null) {
        ModelDetailScreen(
            modelFull = selectedModel,
            activeContext = researchState.activeContext,
            snackbarHostState = snackbarHostState,
            onBack = { viewModel.closeModelDetail() },
            onDeleteModel = { viewModel.deleteModel(it) },
            onAddVariant = { mId, label, cb -> viewModel.addVariant(mId, label, cb) },
            onAddCondition = { mId, vId, label, cb -> viewModel.addCondition(mId, vId, label, cb) },
            onUpdateConditionSettings = { mId, cond -> viewModel.updateConditionSettings(mId, cond) },
            onAddManualPrice = { mId, cId, type, amt, note -> viewModel.addManualPrice(mId, cId, type, amt, note) },
            onDeletePrice = { mId, eId -> viewModel.deletePrice(mId, eId) },
            onDeleteScreenshot = { mId, sId -> viewModel.deleteScreenshot(mId, sId) },
            onLockResearchContext = { mId, vId, cId, label -> viewModel.lockResearchContext(mId, vId, cId, label) },
            onScanForContext = { mId, vId, cId, label ->
                pendingScanTarget = PendingScanTarget(mId, vId, cId, label)
                aiPhotoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onAddVaultScreenshotOnly = { mId, cId ->
                pendingVaultTarget = mId to cId
                vaultPhotoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        MainTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = { TabIconWithBadge(tab, selected, pendingCount) },
                                label = { Text(tabLabel(tab)) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { padding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        MainTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = { TabIconWithBadge(tab, selected, pendingCount) },
                                label = { Text(tabLabel(tab)) },
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                when (activeTab) {
                    MainTab.LEDGER -> LedgerHomeScreen(
                        ledgerState = ledgerState,
                        researchState = researchState,
                        pendingCount = pendingCount,
                        onToggleResearch = ::handleToggleResearch,
                        onClearResearchContext = { viewModel.clearResearchContext() },
                        onPickScreenshotForAi = {
                            pendingScanTarget = null
                            aiPhotoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onOpenReviewInbox = { viewModel.selectTab(MainTab.REVIEW) },
                        onSearchChange = { viewModel.updateSearch(it) },
                        onBrandSelect = { viewModel.updateBrandFilter(it) },
                        onSortSelect = { viewModel.updateSortOption(it) },
                        onModelClick = { viewModel.openModelDetail(it) },
                        onCreateModel = { b, m, v, c -> viewModel.createModel(b, m, v, c) },
                        modifier = Modifier.weight(1f)
                    )

                    MainTab.REVIEW -> ReviewInboxScreen(
                        pendingCaptures = pendingCaptures,
                        existingModels = ledgerState.models,
                        onPickScreenshots = {
                            pendingScanTarget = null
                            aiPhotoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onRetryCapture = { viewModel.retryCapture(it) },
                        onDiscardCapture = { viewModel.discardCapture(it) },
                        onCommitReview = { p, b, m, v, c, exId, prices, keep ->
                            viewModel.commitReview(p, b, m, v, c, exId, prices, keep)
                        },
                        modifier = Modifier.weight(1f)
                    )

                    MainTab.CHECK -> QuickCheckScreen(
                        models = ledgerState.models,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun tabLabel(tab: MainTab): String = when (tab) {
    MainTab.LEDGER -> stringResource(R.string.tab_ledger)
    MainTab.REVIEW -> stringResource(R.string.tab_review)
    MainTab.CHECK -> stringResource(R.string.tab_check)
}

@Composable
private fun TabIconWithBadge(tab: MainTab, selected: Boolean, pendingCount: Int) {
    val icon = when (tab) {
        MainTab.LEDGER -> if (selected) Icons.Filled.MenuBook else Icons.Outlined.MenuBook
        MainTab.REVIEW -> if (selected) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome
        MainTab.CHECK -> if (selected) Icons.Filled.Calculate else Icons.Outlined.Calculate
    }
    if (tab == MainTab.REVIEW && pendingCount > 0) {
        BadgedBox(badge = { Badge { Text(pendingCount.toString()) } }) {
            Icon(icon, contentDescription = tabLabel(tab))
        }
    } else {
        Icon(icon, contentDescription = tabLabel(tab))
    }
}

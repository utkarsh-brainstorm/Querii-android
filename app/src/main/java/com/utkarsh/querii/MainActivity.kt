package com.utkarsh.querii

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.utkarsh.querii.ui.MainNavDestination
import com.utkarsh.querii.ui.QueriiViewModel
import com.utkarsh.querii.ui.components.AiChatScreen
import com.utkarsh.querii.ui.components.CsvEditorModal
import com.utkarsh.querii.ui.components.DataImportScreen
import com.utkarsh.querii.ui.components.DestructiveSafetyModal
import com.utkarsh.querii.ui.components.FloatingToastOverlay
import com.utkarsh.querii.ui.components.ImportPreviewModal
import com.utkarsh.querii.ui.components.PdfExportDialog
import com.utkarsh.querii.ui.components.QueriiBottomNav
import com.utkarsh.querii.ui.components.QueriiTopBar
import com.utkarsh.querii.ui.components.QueryWorkspaceScreen
import com.utkarsh.querii.ui.components.SchemaReportsScreen
import com.utkarsh.querii.ui.components.SettingsModal
import com.utkarsh.querii.ui.components.UltraDevModeOverlay
import com.utkarsh.querii.ui.components.WorkspaceTabStrip
import com.utkarsh.querii.ui.theme.LocalQueriiColors
import com.utkarsh.querii.ui.theme.QueriiTheme

class MainActivity : ComponentActivity() {

    private val vm: QueriiViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        handleIncomingFileIntent(intent)

        setContent {
            val state by vm.state.collectAsState()
            val activeTab = remember(state.tabs, state.activeTabId) { vm.activeTab() }

            val sheetPicker = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                if (uri != null) {
                    runCatching {
                        contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                    vm.importFromUri(uri)
                }
            }

            val bannerLogoPicker = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                if (uri != null) vm.uploadLogoFromUri(uri, isSquare = false)
            }

            val squareLogoPicker = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                if (uri != null) vm.uploadLogoFromUri(uri, isSquare = true)
            }

            QueriiTheme(themeId = state.themeId, uiScale = state.uiScale) {
                val c = LocalQueriiColors.current

                LaunchedEffect(Unit) {
                    // Ready
                }

                Surface(
                    color = c.bgBase,
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Scaffold(
                            containerColor = c.bgBase,
                            topBar = {
                                Column {
                                    QueriiTopBar(
                                        state = state,
                                        activeTab = activeTab,
                                        onNewCsv = { name -> vm.openNewCsvEditor(name) },
                                        onAdjustScale = { delta -> vm.adjustUiScale(delta) },
                                        onToggleSplit = { vm.toggleSplitView() },
                                        onOpenSettings = { vm.openSettings(0) },
                                        onTapActiveTableBadge = { vm.setMainNav(MainNavDestination.SCHEMA) }
                                    )
                                    AnimatedVisibility(visible = state.mainNav == MainNavDestination.QUERY) {
                                        WorkspaceTabStrip(
                                            tabs = state.tabs,
                                            activeTabId = state.activeTabId,
                                            secondaryTabId = state.secondaryTabId,
                                            splitActive = state.splitActive,
                                            focusedPane = state.focusedPane,
                                            onSelectTab = { id -> vm.switchTab(id) },
                                            onCreateTab = { vm.createNewTab() },
                                            onCloseTab = { id -> vm.closeTab(id) },
                                            onRenameTab = { id, newTitle -> vm.renameTab(id, newTitle) }
                                        )
                                    }
                                }
                            },
                            bottomBar = {
                                QueriiBottomNav(
                                    current = state.mainNav,
                                    tableCount = state.schema.size,
                                    onSelect = { dest -> vm.setMainNav(dest) }
                                )
                            }
                        ) { innerPadding ->
                            Crossfade(
                                targetState = state.mainNav,
                                animationSpec = tween(180),
                                label = "mainNavCrossfade",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                            ) { nav ->
                                when (nav) {
                                    MainNavDestination.QUERY -> {
                                        QueryWorkspaceScreen(
                                            state = state,
                                            vm = vm,
                                            onBrowseSheetFile = { sheetPicker.launch(arrayOf("*/*")) }
                                        )
                                    }

                                    MainNavDestination.DATA -> {
                                        DataImportScreen(
                                            state = state,
                                            vm = vm,
                                            onBrowseSheetFile = { sheetPicker.launch(arrayOf("*/*")) },
                                            onCreateNewCsv = { name -> vm.openNewCsvEditor(name) }
                                        )
                                    }

                                    MainNavDestination.SCHEMA -> {
                                        SchemaReportsScreen(
                                            state = state,
                                            vm = vm,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }

                                    MainNavDestination.AI -> {
                                        AiChatScreen(
                                            tab = activeTab,
                                            state = state,
                                            vm = vm,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                        }

                        // Global Fullscreen / Modal Overlays
                        CsvEditorModal(ed = state.csvEditor, vm = vm)

                        SettingsModal(
                            state = state,
                            vm = vm,
                            onPickBannerLogo = { bannerLogoPicker.launch(arrayOf("image/*")) },
                            onPickSquareLogo = { squareLogoPicker.launch(arrayOf("image/*")) }
                        )

                        if (state.showPdfExportModal) {
                            PdfExportDialog(state = state, vm = vm)
                        }

                        UltraDevModeOverlay(state = state, vm = vm)

                        // Show import preview even if user triggered import from Query tab or Android share intent
                        if (state.mainNav != MainNavDestination.DATA && state.importPreview != null) {
                            state.importPreview?.let { preview ->
                                ImportPreviewModal(
                                    preview = preview,
                                    onDismiss = { vm.dismissImportPreview() },
                                    onRePreview = { hdr1Based, sheetIdx -> vm.rePreviewImport(hdr1Based, sheetIdx) },
                                    onConfirm = { overwrite, customTableName -> vm.confirmImport(overwrite, customTableName) }
                                )
                            }
                        }

                        state.destructiveSafetyInfo?.let { info ->
                            DestructiveSafetyModal(
                                info = info,
                                countdownSeconds = state.safetyCountdownSeconds,
                                onCancel = { vm.dismissDestructiveSafetyModal() },
                                onConfirm = { vm.confirmDestructiveQuery() }
                            )
                        }

                        FloatingToastOverlay(
                            state = state,
                            vm = vm,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 12.dp, vertical = 74.dp)
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingFileIntent(intent)
    }

    override fun onPause() {
        super.onPause()
        vm.saveSessionNow()
    }

    override fun onStop() {
        super.onStop()
        vm.saveSessionNow()
        vm.checkpointDatabase()
    }

    private fun handleIncomingFileIntent(intent: Intent?) {
        if (intent == null) return
        val uri: Uri? = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
            }
            else -> null
        }
        if (uri != null) {
            vm.importFromUri(uri)
        }
    }
}

package com.todokanai.composepracticenew.navigation

import androidx.activity.compose.BackHandler
import androidx.annotation.VisibleForTesting
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import com.todokanai.composepracticenew.compose.PendingRequestEffect
import com.todokanai.composepracticenew.compose.dialog.FileConflictDialog
import com.todokanai.composepracticenew.compose.dialog.UploadCheckingDialog
import com.todokanai.composepracticenew.compose.frag.ArchiveAddPickerFrag
import com.todokanai.composepracticenew.compose.frag.ArchivePasswordHost
import com.todokanai.composepracticenew.compose.frag.ArchiveViewFrag
import com.todokanai.composepracticenew.compose.frag.FileListFrag
import com.todokanai.composepracticenew.compose.frag.RemoteFileListFrag
import com.todokanai.composepracticenew.compose.frag.SettingsFrag
import com.todokanai.composepracticenew.compose.frag.StorageFrag
import com.todokanai.composepracticenew.compose.listview.LocalTransferActions
import com.todokanai.composepracticenew.compose.listview.SelectionInfoActions
import com.todokanai.composepracticenew.compose.presets.dialog.LocalOpenDialogRegistry
import com.todokanai.composepracticenew.compose.presets.dialog.OpenDialogRegistry
import com.todokanai.composepracticenew.ui.model.ConflictResolution
import com.todokanai.composepracticenew.ui.model.localMode
import com.todokanai.composepracticenew.ui.model.remoteMode
import com.todokanai.composepracticenew.viewmodel.ArchiveAddPickerViewModel
import com.todokanai.composepracticenew.viewmodel.ArchiveViewViewModel
import com.todokanai.composepracticenew.viewmodel.ChildCountViewModel
import com.todokanai.composepracticenew.viewmodel.FileInfoViewModel
import com.todokanai.composepracticenew.viewmodel.FileListViewModel
import com.todokanai.composepracticenew.viewmodel.FileSearchViewModel
import com.todokanai.composepracticenew.viewmodel.FileTransferCoordinatorViewModel
import com.todokanai.composepracticenew.viewmodel.OperationQuestionViewModel
import com.todokanai.composepracticenew.viewmodel.AppNoticeViewModel
import com.todokanai.composepracticenew.viewmodel.MainViewModel
import com.todokanai.composepracticenew.viewmodel.ProgressDialogViewModel
import com.todokanai.composepracticenew.viewmodel.RemoteFileListViewModel
import com.todokanai.inputpolicy.compose.isLifecycleResumed
import com.todokanai.inputpolicy.compose.rememberSettledInput

@Composable
fun AppNavHost(
    viewModelStoreOwner: ViewModelStoreOwner,
    onExitApp: () -> Unit
) {
    val navController = rememberNavController()
    val mainViewModel: MainViewModel = hiltViewModel(viewModelStoreOwner = viewModelStoreOwner)
    val progressDialogViewModel: ProgressDialogViewModel = hiltViewModel(viewModelStoreOwner = viewModelStoreOwner)
    val appNoticeViewModel: AppNoticeViewModel = hiltViewModel(viewModelStoreOwner = viewModelStoreOwner)
    val operationQuestionViewModel: OperationQuestionViewModel = hiltViewModel(viewModelStoreOwner = viewModelStoreOwner)

    PendingRequestEffect(mainViewModel.exitRequest, Lifecycle.State.CREATED, { mainViewModel.onExitHandled() }) { onExitApp() }

    PendingRequestEffect(
        progressDialogViewModel.remoteProgressNavigation,
        Lifecycle.State.CREATED,
        { progressDialogViewModel.onRemoteProgressNavigationHandled() }
    ) {
        val route = navController.currentDestination?.route
        if (canNavigateToRemoteFrom(route)) {
            if (route == NavDestinations.STORAGE) {
                navController.enterFileBrowser(NavDestinations.REMOTE_FILE_LIST)
            } else {
                navController.navigate(NavDestinations.REMOTE_FILE_LIST) { restoreState = true }
            }
        }
    }

    val openDialogRegistry = remember { OpenDialogRegistry() }

    CompositionLocalProvider(LocalOpenDialogRegistry provides openDialogRegistry) {
        NavHost(
            navController = navController,
            startDestination = NavDestinations.STORAGE,
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None }
        ) {
            screen(NavScreen.STORAGE) { entry ->
                StorageFrag(
                    modifier = Modifier,
                    exitStorageFrag = { navController.enterFileBrowser(NavDestinations.FILE_LIST) },
                    exitToRemoteFileFrag = { navController.enterFileBrowser(NavDestinations.REMOTE_FILE_LIST) },
                    isCurrentScreen = { navController.currentBackStackEntry == entry },
                    onExit = mainViewModel::exit
                )
            }
            navigation(
                startDestination = NavDestinations.FILE_LIST,
                route = NavDestinations.FILE_BROWSER_GRAPH
            ) {
                screen(NavScreen.FILE_LIST) { entry ->
                    FileListDestination(navController, mainViewModel::exit, entry)
                }
                screen(NavScreen.REMOTE_FILE_LIST) { entry ->
                    RemoteFileListDestination(navController, mainViewModel::exit, entry)
                }
                screen(NavScreen.ARCHIVE_VIEW) { entry ->
                    ArchiveViewDestination(navController, entry)
                }
                screen(NavScreen.SETTINGS) { entry ->
                    SettingsDestination(navController, entry)
                }
            }
        }
        OperationQuestionSection(operationQuestionViewModel)
    }

    AppNoticeHost(appNoticeViewModel::showNotices)

    ProgressSection(
        shownProgress = progressDialogViewModel.shownProgress,
        openDialogRegistry = openDialogRegistry,
        onDismiss = progressDialogViewModel::dismissProgressDialog,
        onCancel = progressDialogViewModel::cancelOperation
    )
}

private fun NavGraphBuilder.screen(screen: NavScreen, content: @Composable (NavBackStackEntry) -> Unit) =
    composable(screen.route) { entry -> content(entry) }

@Composable
private fun rememberGraphCoordinator(navController: NavHostController, entry: NavBackStackEntry): FileTransferCoordinatorViewModel {
    val graphEntry = remember(entry) { navController.getBackStackEntry(NavDestinations.FILE_BROWSER_GRAPH) }
    return hiltViewModel(graphEntry)
}

@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal fun NavHostController.enterFileBrowser(route: String) {
    clearSavedListState(NavDestinations.FILE_LIST)
    clearSavedListState(NavDestinations.REMOTE_FILE_LIST)
    navigate(route)
}

private fun NavHostController.clearSavedListState(route: String) {
    clearBackStack(fileBrowserDestinationId(route))
}

private fun NavHostController.fileBrowserDestinationId(route: String): Int {
    val fileBrowserGraph = checkNotNull(graph.findNode(NavDestinations.FILE_BROWSER_GRAPH) as? NavGraph) {
        "${NavDestinations.FILE_BROWSER_GRAPH} graph is not defined"
    }
    return checkNotNull(fileBrowserGraph.findNode(route)) {
        "$route is not defined in ${NavDestinations.FILE_BROWSER_GRAPH}"
    }.id
}

@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal fun NavHostController.switchListTab(route: String) = navigate(route) {
    popUpTo(NavDestinations.FILE_BROWSER_GRAPH) { saveState = true }
    restoreState = true
}

private fun NavHostController.returnToLocalList() {
    if (previousBackStackEntry?.destination?.route == NavDestinations.FILE_LIST) {
        popBackStack(NavDestinations.REMOTE_FILE_LIST, inclusive = true, saveState = true)
    } else {
        switchListTab(NavDestinations.FILE_LIST)
    }
}

@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal fun canNavigateToRemoteFrom(route: String?): Boolean = when (NavScreen.of(route)) {
    NavScreen.STORAGE, NavScreen.FILE_LIST -> true
    NavScreen.REMOTE_FILE_LIST, NavScreen.ARCHIVE_VIEW, NavScreen.SETTINGS, null -> false
}

@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal fun NavHostController.openSettings(from: NavBackStackEntry) {
    if (from.isLifecycleResumed) navigate(NavDestinations.SETTINGS)
}

@Composable
private fun FileListDestination(
    navController: NavHostController,
    onExit: () -> Unit,
    entry: NavBackStackEntry
) {
    val viewModel: FileListViewModel = hiltViewModel()
    val infoViewModel: FileInfoViewModel = hiltViewModel()
    val childCountViewModel: ChildCountViewModel = hiltViewModel()
    val searchViewModel: FileSearchViewModel = hiltViewModel()
    val coordinator = rememberGraphCoordinator(navController, entry)

    val localSelection = coordinator.localSelection.collectAsStateWithLifecycle()
    val localSelectMode by remember(localSelection) { derivedStateOf { localSelection.value.localMode() } }
    val localSelectionActions = coordinator.localSelectionActions.collectAsStateWithLifecycle()
    val selectionSummary = infoViewModel.summary.collectAsStateWithLifecycle()
    val remoteSwitchVisible by coordinator.remoteSwitchVisible.collectAsStateWithLifecycle()

    val infoActions = remember(infoViewModel, selectionSummary) {
        SelectionInfoActions(
            summary = { selectionSummary.value },
            onShow = infoViewModel::show,
            onDismiss = infoViewModel::dismiss,
        )
    }
    val transferActions = remember(coordinator, navController, entry) {
        LocalTransferActions(
            onConfirmTransfer = coordinator::confirmLocalTransfer,
            onEnterUploadMode = onEnterUploadMode@{
                if (!entry.isLifecycleResumed) return@onEnterUploadMode
                if (!coordinator.enterUploadMode()) return@onEnterUploadMode
                if (!navController.popBackStack(NavDestinations.REMOTE_FILE_LIST, false)) {
                    navController.navigate(NavDestinations.REMOTE_FILE_LIST) { restoreState = true }
                }
            },
        )
    }

    BackHandler {
        viewModel.onBackPressed()
    }

    for (opener in listOf(viewModel.itemOpener, searchViewModel.itemOpener)) {
        PendingRequestEffect(opener.archiveViewRequest, Lifecycle.State.CREATED, opener::onArchiveViewHandled) { path ->
            if (entry.isLifecycleResumed) navController.navigate(NavDestinations.archiveView(path))
        }
    }

    FileListFrag(
        modifier = Modifier,
        selectMode = localSelectMode,
        selectedList = { localSelection.value.selected },
        selectionActions = { localSelectionActions.value },
        info = infoActions,
        transfer = transferActions,
        onStartMultiSelect = coordinator::startLocalMultiSelect,
        onSelectOperation = coordinator::enterLocalOperation,
        onResetSelection = coordinator::resetLocalSelection,
        onSubmitSelection = coordinator::submitLocalSelection,
        onSubmitItem = coordinator::submitLocalItem,
        addToList = coordinator::addToLocalList,
        removeFromList = coordinator::removeFromLocalList,
        onReplaceSelection = coordinator::setLocalSelectedList,
        childCountsFor = childCountViewModel::countsFor,
        remoteSwitchVisible = remoteSwitchVisible,
        onSwitchToRemote = onSwitchToRemote@{
            if (!coordinator.hasRemoteSession()) return@onSwitchToRemote
            if (!entry.isLifecycleResumed) return@onSwitchToRemote
            navController.switchListTab(NavDestinations.REMOTE_FILE_LIST)
        },
        navigateToStorage = { if (entry.isLifecycleResumed) navController.popBackStack(NavDestinations.STORAGE, false) },
        onOpenSettings = { navController.openSettings(entry) },
        onExit = onExit,
        viewModel = viewModel,
        searchViewModel = searchViewModel
    )
}

@Composable
private fun ArchiveViewDestination(navController: NavHostController, entry: NavBackStackEntry) {
    val viewModel: ArchiveViewViewModel = hiltViewModel()
    val pickerViewModel: ArchiveAddPickerViewModel = hiltViewModel()
    val coordinator = rememberGraphCoordinator(navController, entry)
    val isPicking by pickerViewModel.isOpen.collectAsStateWithLifecycle()
    val archiveState = viewModel.uiState.collectAsStateWithLifecycle()
    val canAdd by remember(archiveState) { derivedStateOf { archiveState.value.canAdd } }
    val saveableStateHolder = rememberSaveableStateHolder()

    PendingRequestEffect(viewModel.password.closeRequest, Lifecycle.State.CREATED, { viewModel.password.onCloseHandled() }) {
        navController.popBackStack(NavDestinations.ARCHIVE_VIEW, true)
    }

    BackHandler {
        if (isPicking) {
            pickerViewModel.onBackPressed()
            return@BackHandler
        }
        viewModel.onBackPressed { if (entry.isLifecycleResumed) navController.popBackStack(NavDestinations.ARCHIVE_VIEW, true) }
    }

    if (isPicking) {
        ArchiveAddPickerFrag(
            modifier = Modifier,
            viewModel = pickerViewModel,
            canAdd = canAdd,
            onConfirm = { viewModel.edit.addPicked(pickerViewModel::submit) }
        )
    } else {
        saveableStateHolder.SaveableStateProvider(ARCHIVE_CONTENT_STATE_KEY) {
            ArchiveViewFrag(
                modifier = Modifier,
                viewModel = viewModel,
                onCopy = onCopy@{
                    if (!entry.isLifecycleResumed) return@onCopy
                    val selection = viewModel.submitCopy() ?: return@onCopy
                    coordinator.enterArchiveCopy(selection)
                    navController.popBackStack(NavDestinations.ARCHIVE_VIEW, true)
                },
                onAddFiles = { pickerViewModel.open(viewModel.currentFolder()) }
            )
        }
    }

    ArchivePasswordHost(viewModel.password)
}

private const val ARCHIVE_CONTENT_STATE_KEY = "archiveContent"

@Composable
private fun SettingsDestination(navController: NavHostController, entry: NavBackStackEntry) {
    BackHandler {
        if (entry.isLifecycleResumed) navController.popBackStack(NavDestinations.SETTINGS, true)
    }

    SettingsFrag(modifier = Modifier, notificationViewModel = hiltViewModel(), transferLimitViewModel = hiltViewModel())
}

@Composable
private fun RemoteFileListDestination(
    navController: NavHostController,
    onExit: () -> Unit,
    entry: NavBackStackEntry
) {
    val coordinator = rememberGraphCoordinator(navController, entry)
    val remoteViewModel: RemoteFileListViewModel = hiltViewModel()

    val remoteSelection = coordinator.remoteSelection.collectAsStateWithLifecycle()
    val remoteSelectMode by remember(remoteSelection) { derivedStateOf { remoteSelection.value.remoteMode() } }
    val uploadConflict by coordinator.uploadConflict.collectAsStateWithLifecycle()
    val uploadCheckId by coordinator.uploadCheckId.collectAsStateWithLifecycle()

    BackHandler {
        remoteViewModel.onBackPressed { if (entry.isLifecycleResumed) navController.popBackStack() }
    }

    RemoteFileListFrag(
        modifier = Modifier,
        selectMode = remoteSelectMode,
        selectedList = { remoteSelection.value.selected },
        onStartMultiSelect = coordinator::startRemoteMultiSelect,
        onResetSelection = coordinator::resetRemoteSelection,
        onSubmitSelection = coordinator::submitRemoteSelection,
        onSubmitItem = coordinator::submitRemoteItem,
        addToList = coordinator::addToRemoteList,
        removeFromList = coordinator::removeFromRemoteList,
        onReplaceSelection = coordinator::setRemoteSelectedList,
        onSwitchToLocal = onSwitchToLocal@{
            if (!entry.isLifecycleResumed) return@onSwitchToLocal
            navController.returnToLocalList()
        },
        onEnterDownloadMode = onEnterDownloadMode@{
            if (!entry.isLifecycleResumed) return@onEnterDownloadMode
            if (!coordinator.enterDownloadMode()) return@onEnterDownloadMode
            navController.returnToLocalList()
        },
        onConfirmUpload = coordinator::confirmUpload,
        onNoSession = { navController.popBackStack(NavDestinations.REMOTE_FILE_LIST, true) },
        navigateToStorage = { if (entry.isLifecycleResumed) navController.popBackStack(NavDestinations.STORAGE, false) },
        onOpenSettings = { navController.openSettings(entry) },
        onExit = onExit,
        viewModel = remoteViewModel
    )

    UploadCheckingDialog(checkId = uploadCheckId, onCancel = coordinator::cancelUploadCheck)

    uploadConflict?.let { conflict ->
        val settled = rememberSettledInput(conflict.id)
        val resolve = { resolution: ConflictResolution -> settled.run { coordinator.resolveUploadConflict(conflict.id, resolution) } }
        FileConflictDialog(
            conflictingFiles = conflict.conflicts,
            collisions = conflict.collisions,
            canSkip = conflict.canSkip,
            onOverwrite = { resolve(ConflictResolution.OVERWRITE) },
            onSkip = { resolve(ConflictResolution.SKIP) },
            onCancel = { resolve(ConflictResolution.CANCEL) }
        )
    }
}

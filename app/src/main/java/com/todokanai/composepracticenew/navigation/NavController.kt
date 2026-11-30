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

/**
 * 앱 전체 navigation graph를 정의하고 각 destination을 composable에 연결한다.
 *
 * 저장소 화면(`STORAGE`) 밖에 파일 탐색 그래프(`FILE_BROWSER_GRAPH`: 로컬 목록, 원격 목록)가 있고, 전송·선택 상태(`FileTransferCoordinatorViewModel`)는 이 그래프 항목에 스코프된다 —
 * 그래프를 벗어나면(저장소 복귀) 초기화된다.
 * 그래프 안의 백스택 모양은 들어온 경로마다 다르다(의도된 동작 — 하나의 규칙으로 통일하지 않는다):
 * - 탭 전환·저장소에서 원격 연결로 들어온 원격 화면은 그래프에 혼자 있어, 루트에서 뒤로가면 저장소로 나간다.
 * - 업로드 진입·원격 진행 알림으로 들어온 원격 화면은 로컬 목록 위에 쌓여, 루트에서 뒤로가면 로컬 목록으로 돌아온다(업로드 대기 유지).
 * - 다운로드 진입은 원격 화면을 꺼내고 로컬 목록으로 간다.
 * - 연결된 원격 세션이 없어 원격 화면이 나갈 때도 루트 뒤로가기와 같이 원격 화면만 닫는다(#492) — 저장소까지 거슬러 나가면 쌓여 있던 로컬 상태까지 사라진다.
 * 그래프 안에서 목록 화면을 꺼낼 때는(탭 전환·다운로드 진입) 그 화면의 상태를 저장하고, 목록 화면으로 갈 때는 저장된 상태를 복원한다 —
 * 탭을 오갈 때 화면·ViewModel을 새로 만들지 않도록. 루트 뒤로가기·세션 없음으로 닫는 화면은 저장하지 않고, 저장 상태는 그래프에 들어갈 때 지운다([enterFileBrowser]).
 * 다이얼로그는 복원되지 않는다.
 * 화면 전환 애니메이션은 쓰지 않는다(뒤로가기 포함) — 전환하는 동안은 entry가 RESUMED가 아니라 화면을 떠나는 입력이 버려진다.
 *
 * @param viewModelStoreOwner Activity 스코프 ViewModel을 얻을 owner — 진행률 다이얼로그는 알림 Intent 처리와 동일 인스턴스를 공유한다
 * @param onExitApp 앱 종료 이벤트 수신 시 호스트(Activity)를 종료하는 콜백
 */
@Composable
fun AppNavHost(
    viewModelStoreOwner: ViewModelStoreOwner,
    onExitApp: () -> Unit
) {
    val navController = rememberNavController()
    // activity-scoped: 시작 때 스토리지 목록을 한 번만 불러오고, 어느 화면에서든 같은 종료 이벤트를 받도록
    val mainViewModel: MainViewModel = hiltViewModel(viewModelStoreOwner = viewModelStoreOwner)
    // activity-scoped: MainActivity가 알림 클릭으로 띄우라고 요청한 다이얼로그를 같은 인스턴스에서 보이도록 Activity를 owner로 지정
    val progressDialogViewModel: ProgressDialogViewModel = hiltViewModel(viewModelStoreOwner = viewModelStoreOwner)
    // activity-scoped: 앱 알림은 화면 이동과 무관하게 한곳에서 꺼낸다
    val appNoticeViewModel: AppNoticeViewModel = hiltViewModel(viewModelStoreOwner = viewModelStoreOwner)
    // activity-scoped: 작업 질문(충돌·비밀번호)은 화면 이동과 무관하게 하나만 묻는다
    val operationQuestionViewModel: OperationQuestionViewModel = hiltViewModel(viewModelStoreOwner = viewModelStoreOwner)

    // mainViewModel.exit()이 원격 연결 종료를 요청한 뒤 남긴 종료 요청 — View는 호스트 종료 콜백 호출만 담당
    PendingRequestEffect(mainViewModel.exitRequest, Lifecycle.State.CREATED, { mainViewModel.onExitHandled() }) { onExitApp() }

    // 원격 알림 클릭 시(연결된 원격 세션이 있을 때만 요청) 원격 화면으로 갈 수 있는 화면이면 이동한다. 갈 수 없는 화면이면 요청을 버린다.
    // 알림은 화면 밖 입력이라 RESUMED 대신 지금 route로 판정한다 — 연타해도 첫 이동으로 지금 화면이 원격 화면이 되어 두 번째는 버려진다
    PendingRequestEffect(
        progressDialogViewModel.remoteProgressNavigation,
        Lifecycle.State.CREATED,
        { progressDialogViewModel.onRemoteProgressNavigationHandled() }
    ) {
        val route = navController.currentDestination?.route
        if (canNavigateToRemoteFrom(route)) {
            // 저장소 화면에서는 그래프로 새로 들어가고, 그래프 안(로컬 목록)에서는 저장된 원격 화면이 있으면 복원해 그 위에 쌓는다
            if (route == NavDestinations.STORAGE) {
                navController.enterFileBrowser(NavDestinations.REMOTE_FILE_LIST)
            } else {
                navController.navigate(NavDestinations.REMOTE_FILE_LIST) { restoreState = true }
            }
        }
    }

    // 키 없음 — AppNavHost가 살아 있는 동안 하나만 둔다. 다이얼로그가 등록한 수가 리컴포지션마다 초기화되지 않도록
    val openDialogRegistry = remember { OpenDialogRegistry() }

    CompositionLocalProvider(LocalOpenDialogRegistry provides openDialogRegistry) {
        // 화면 전환 애니메이션 없이 바로 바꾼다(기본 crossfade 700ms 대신). 뒤로가기(pop) 전환은 이 값을 물려받아 뒤로가기 제스처 미리보기도 없다
        NavHost(
            navController = navController,
            startDestination = NavDestinations.STORAGE,
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None }
        ) {
            composable(NavDestinations.STORAGE) { entry ->
                StorageFrag(
                    modifier = Modifier,
                    // RESUMED를 다시 확인하지 않는다 — StorageFrag가 저장소 클릭을 RESUMED일 때만 받고, 이동 요청도 RESUMED가 된 뒤에 처리하며,
                    // 화면을 떠나면 남은 요청을 버린다(#534·#542)
                    exitStorageFrag = { navController.enterFileBrowser(NavDestinations.FILE_LIST) },
                    exitToRemoteFileFrag = { navController.enterFileBrowser(NavDestinations.REMOTE_FILE_LIST) },
                    isCurrentScreen = { navController.currentBackStackEntry == entry },
                    onExit = mainViewModel::exit
                )
            }
            // 백스택 모양·상태 저장 규칙은 AppNavHost KDoc
            navigation(
                startDestination = NavDestinations.FILE_LIST,
                route = NavDestinations.FILE_BROWSER_GRAPH
            ) {
                composable(NavDestinations.FILE_LIST) { entry ->
                    FileListDestination(navController, mainViewModel, entry)
                }
                composable(NavDestinations.REMOTE_FILE_LIST) { entry ->
                    RemoteFileListDestination(navController, mainViewModel, entry)
                }
                // 그래프 안에 둔다 — 내용 보기에서 돌아와도 그래프의 로컬 선택·작업 모드가 남도록
                composable(NavDestinations.ARCHIVE_VIEW) { entry ->
                    ArchiveViewDestination(navController, entry)
                }
            }
        }
        // 화면 이동과 무관하게 하나만 둔다. 다이얼로그 등록부 안에 두어, 묻는 동안 진행률 다이얼로그가 질문을 덮지 않고 비켜난다
        OperationQuestionSection(operationQuestionViewModel)
    }

    // 화면 이동과 무관하게 하나만 둔다 — 앱 알림을 어느 화면에 있든(저장소 화면 포함) 알리도록
    AppNoticeHost(appNoticeViewModel::showNotices)

    // 화면 이동과 무관하게 하나만 둔다 — 닫음 상태는 Activity 스코프 progressDialogViewModel이 소유
    ProgressSection(
        shownProgress = progressDialogViewModel.shownProgress,
        openDialogRegistry = openDialogRegistry,
        onDismiss = progressDialogViewModel::dismissProgressDialog,
        onCancel = progressDialogViewModel::cancelOperation
    )
}

/** FILE_BROWSER_GRAPH에 스코프된 FileTransferCoordinatorViewModel을 반환한다. */
@Composable
private fun rememberGraphCoordinator(navController: NavHostController): FileTransferCoordinatorViewModel {
    // 그래프 backStackEntry는 destination 재구성 간 동일하므로 키 없이 1회 조회 — 매 리컴포지션 back stack 탐색 방지
    val graphEntry = remember { navController.getBackStackEntry(NavDestinations.FILE_BROWSER_GRAPH) }
    // FILE_BROWSER_GRAPH-scoped: 전송 대기·선택 상태는 그래프 범위로 충분하며, STORAGE 복귀 시 리셋이 의도된 동작
    return hiltViewModel(graphEntry)
}

/**
 * 저장소 화면에서 파일 탐색 그래프의 [route] 목록 화면으로 들어간다.
 * 들어가기 전에 두 목록 화면의 저장된 상태를 지운다 — 지난 그래프 방문에서 탭 전환으로 저장된 화면(이전 연결의 원격 화면 등)이 이번 방문에 복원되지 않도록.
 * 그래프를 나가는 경로는 여럿(저장소 버튼, 루트 뒤로가기, 세션 없음)이지만 들어오는 곳은 저장소 화면뿐이라 여기서 지운다.
 * @param route 들어갈 목록 화면의 route
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal fun NavHostController.enterFileBrowser(route: String) {
    clearSavedListState(NavDestinations.FILE_LIST)
    clearSavedListState(NavDestinations.REMOTE_FILE_LIST)
    navigate(route)
}

/**
 * 파일 탐색 그래프의 [route] 목록 화면에 저장된 상태가 있으면 지운다(없으면 아무것도 하지 않는다).
 * route가 아니라 destination id로 지운다 — `clearBackStack(String)`은 저장된 상태가 없으면 route를 지금 화면에서 찾는데,
 * 저장소 화면에서는 중첩 그래프 안의 목록 화면을 찾지 못해 예외를 던진다. id로 지우면 저장된 상태가 없을 때 false만 돌려준다(navigation 2.8.9 `restoreStateInternal`).
 * @param route 저장된 상태를 지울 목록 화면의 route
 */
private fun NavHostController.clearSavedListState(route: String) {
    clearBackStack(fileBrowserDestinationId(route))
}

/**
 * 파일 탐색 그래프 안의 [route] destination id를 찾는다.
 * 루트 그래프의 `findNode`는 중첩 그래프 안을 찾지 않으므로 파일 탐색 그래프에서 찾는다. 찾지 못하면 그래프 정의의 오류이므로 예외를 던진다.
 * @param route 파일 탐색 그래프 안의 destination route
 * @return [route] destination의 id
 */
private fun NavHostController.fileBrowserDestinationId(route: String): Int {
    val fileBrowserGraph = checkNotNull(graph.findNode(NavDestinations.FILE_BROWSER_GRAPH) as? NavGraph) {
        "${NavDestinations.FILE_BROWSER_GRAPH} graph is not defined"
    }
    return checkNotNull(fileBrowserGraph.findNode(route)) {
        "$route is not defined in ${NavDestinations.FILE_BROWSER_GRAPH}"
    }.id
}

/**
 * 하단 탭으로 [route] 목록 화면으로 바꾼다. 지금 목록 화면을 꺼내 상태를 저장하고, [route] 화면의 저장된 상태가 있으면 복원한다(없으면 새로 만든다).
 * 그래프 항목은 남긴다 — 그래프 밖(STORAGE)까지 꺼내면 coordinator가 새로 생겨 업로드/다운로드 모드·대기 목록이 사라진다.
 * @param route 바꿀 목록 화면의 route
 */
@VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
internal fun NavHostController.switchListTab(route: String) = navigate(route) {
    popUpTo(NavDestinations.FILE_BROWSER_GRAPH) { saveState = true }
    restoreState = true
}

/**
 * 원격 화면을 저장하고 꺼내 로컬 목록으로 간다(하단 탭 전환, 다운로드 진입).
 * 로컬 목록이 바로 아래에 있으면(업로드 진입·원격 알림으로 쌓인 원격 화면) 원격 화면만 꺼내 그리로 돌아가고, 없으면(혼자 있던 원격 화면) 탭 전환으로 저장된 로컬 목록을 복원한다.
 * 원격 화면은 inclusive로 꺼낸다 — inclusive가 아닌 저장(`popBackStack(FILE_LIST, false, true)`)은 FILE_LIST와 그 그래프의 복원 키까지 원격 화면 상태에 묶어,
 * 이후 로컬 목록 저장이 무시되고 FILE_LIST의 저장 상태를 지우는 `clearBackStack`(`clearSavedListState`)이 원격 화면을 복원한 채 남긴다(navigation 2.8.9 `popBackStackInternal`).
 * 혼자 있는 원격 화면은 inclusive로 꺼내면 그래프 항목까지 저장 없이 꺼지므로 아래 항목을 먼저 확인한다.
 */
private fun NavHostController.returnToLocalList() {
    // previousBackStackEntry는 그래프 항목을 건너뛴다 — 혼자 있는 원격 화면이면 저장소 화면이 나온다
    if (previousBackStackEntry?.destination?.route == NavDestinations.FILE_LIST) {
        popBackStack(NavDestinations.REMOTE_FILE_LIST, inclusive = true, saveState = true)
    } else {
        switchListTab(NavDestinations.FILE_LIST)
    }
}

/**
 * 원격 진행 알림을 눌렀을 때 [route] 화면에서 원격 화면으로 이동하는지 판정한다.
 * 이미 원격 화면이면 이동하지 않는다. 내용 보기 화면에서도 이동하지 않는다 — 내용 보기 위에 원격 화면을 쌓지 않도록(알림의 진행 다이얼로그는 그대로 뜬다).
 * @param route 지금 화면의 route
 * @return 원격 화면으로 이동하면 true
 */
private fun canNavigateToRemoteFrom(route: String?): Boolean =
    route != NavDestinations.REMOTE_FILE_LIST && route != NavDestinations.ARCHIVE_VIEW

/** FILE_LIST destination의 UI와 상태를 담당한다. */
@Composable
private fun FileListDestination(
    navController: NavHostController,
    mainViewModel: MainViewModel,
    entry: NavBackStackEntry
) {
    val viewModel: FileListViewModel = hiltViewModel()
    /** 정보 다이얼로그의 표시 상태와 선택 항목의 정보 계산을 맡는다. 화면 회전에도 다이얼로그 내용이 유지되도록 이 destination의 백스택 항목에 스코프된다. */
    val infoViewModel: FileInfoViewModel = hiltViewModel()
    /** 폴더 행의 하위 항목 수를 목록 조회 결과마다 세어 둔다. 화면 회전에도 센 결과가 유지되도록 이 destination의 백스택 항목에 스코프된다. */
    val childCountViewModel: ChildCountViewModel = hiltViewModel()
    /** 파일 검색의 열림 여부·검색어·결과를 맡는다. 검색은 destination이 아니라 이 화면 안의 상태이며, 화면 회전에도 이어지도록 이 destination의 백스택 항목에 스코프된다. */
    val searchViewModel: FileSearchViewModel = hiltViewModel()
    val coordinator = rememberGraphCoordinator(navController)

    // State 객체만 보관하고 선택 목록은 하위에서 읽는다 — 선택 변경 시 이 destination 전체가 리컴포지션되지 않도록
    val localSelection = coordinator.localSelection.collectAsStateWithLifecycle()
    // localSelection을 추적하되 모드가 바뀔 때만 이 destination을 리컴포지션 — 선택 목록만 바뀐 경우는 무시
    val localSelectMode by remember(localSelection) { derivedStateOf { localSelection.value.localMode() } }
    // 선택 요약도 State 객체만 보관 — 값은 다이얼로그 호스트에서만 읽어, 계산 결과가 올 때 이 destination 전체가 리컴포지션되지 않도록
    val selectionSummary = infoViewModel.summary.collectAsStateWithLifecycle()
    /** 하단 원격 전환을 보일지. 연결 상태가 바뀔 때만 값이 바뀐다. */
    val remoteSwitchVisible by coordinator.remoteSwitchVisible.collectAsStateWithLifecycle()

    /** 선택 항목 정보 다이얼로그의 표시 값과 콜백 묶음. */
    // infoViewModel·selectionSummary를 키로 — 리컴포지션마다 새 묶음을 만들어 FileListFrag의 건너뛰기가 깨지지 않도록 이 둘이 같은 동안 유지한다
    val infoActions = remember(infoViewModel, selectionSummary) {
        SelectionInfoActions(
            summary = { selectionSummary.value },
            onShow = infoViewModel::show,
            onDismiss = infoViewModel::dismiss,
        )
    }
    /** 로컬 화면의 전송 콜백 묶음. */
    // coordinator·navController·entry를 키로 — 위와 같은 이유로 이 셋이 같은 동안 유지한다
    val transferActions = remember(coordinator, navController, entry) {
        LocalTransferActions(
            onConfirmTransfer = coordinator::confirmLocalTransfer,
            onEnterUploadMode = onEnterUploadMode@{
                // 이미 떠나는 중이면 업로드 모드에 다시 들어가지 않고 버린다(#535)
                if (!entry.isLifecycleResumed) return@onEnterUploadMode
                // 넘길 선택이 없거나 연결된 원격 세션이 없으면(거부를 알림) 업로드 확인 단계가 아니므로 원격 화면으로 가지 않는다
                if (!coordinator.enterUploadMode()) return@onEnterUploadMode
                // 원격 화면이 백스택에 있으면 그리로 돌아가 중복으로 쌓지 않고, 없으면 FILE_LIST 위에 쌓는다(저장된 원격 화면이 있으면 복원) —
                // 원격 화면에서 뒤로가면 로컬 목록으로 돌아온다(그래프 항목이 남아 coordinator의 업로드 대기 상태도 유지)
                if (!navController.popBackStack(NavDestinations.REMOTE_FILE_LIST, false)) {
                    navController.navigate(NavDestinations.REMOTE_FILE_LIST) { restoreState = true }
                }
            },
        )
    }

    BackHandler {
        viewModel.onBackPressed()
    }

    // 목록 행·검색 결과에서 연 압축 파일을 내용 보기 화면으로 띄운다.
    // 이 화면이 RESUMED가 아니면(이미 다른 화면으로 떠나는 중이면) 요청을 처리한 것으로 하고 버린다 — 연타로 내용 보기가 두 번 쌓이거나,
    // 보관했다가 이 화면으로 돌아오자마자 열리지 않도록(#537). 행 클릭은 폴더 이동·선택도 맡아 클릭 시점에 버릴 수 없으므로 처리 시점에 판정한다
    for (opener in listOf(viewModel.itemOpener, searchViewModel.itemOpener)) {
        PendingRequestEffect(opener.archiveViewRequest, Lifecycle.State.CREATED, opener::onArchiveViewHandled) { path ->
            if (entry.isLifecycleResumed) navController.navigate(NavDestinations.archiveView(path))
        }
    }

    FileListFrag(
        modifier = Modifier,
        selectMode = localSelectMode,
        selectedList = { localSelection.value.selected },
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
            // 버튼은 세션이 있을 때만 보이지만, 사라짐이 화면에 반영되기 전에 끊긴 뒤 누른 경우에도 아무것도 하지 않는다(#523) —
            // 세션 없이 원격 화면으로 가면 그 화면이 스스로 닫히며 그래프 밖(STORAGE)까지 나가 로컬 선택·작업 모드가 사라진다
            if (!coordinator.hasRemoteSession()) return@onSwitchToRemote
            // 이미 떠나는 중이면 버린다(#535)
            if (!entry.isLifecycleResumed) return@onSwitchToRemote
            navController.switchListTab(NavDestinations.REMOTE_FILE_LIST)
        },
        navigateToStorage = { if (entry.isLifecycleResumed) navController.popBackStack(NavDestinations.STORAGE, false) },
        onExit = mainViewModel::exit,
        viewModel = viewModel,
        searchViewModel = searchViewModel
    )
}

/**
 * ARCHIVE_VIEW destination의 UI와 상태를 담당한다. 루트에서 뒤로가거나 비밀번호 질문에서 취소하면 이 화면만 닫는다.
 * 고른 항목을 복사하면 그 항목을 그래프의 로컬 선택 상태로 넘기고 이 화면을 닫아, 로컬 목록에서 풀 목적지를 고르게 한다.
 * 압축 파일에 파일 추가는 넣을 로컬 항목을 고르는 화면을 이 destination 안의 상태로 연다 — 백스택에 쌓지 않고, 뒤로가기는 한 겹씩 닫는다
 * (고르는 화면의 다중 선택 → 바깥 폴더 → 고르는 화면 → 내용 보기의 다중 선택 → 바깥 폴더 → 이 화면). 고르는 화면은 전용 탐색을 써, 이 화면을 닫으면 아래의 로컬 목록이 연 때 그대로다.
 * 고른 항목을 추가하면 고르는 화면만 닫고, 추가가 끝나면 내용 보기 목록을 다시 읽는다.
 */
@Composable
private fun ArchiveViewDestination(navController: NavHostController, entry: NavBackStackEntry) {
    val viewModel: ArchiveViewViewModel = hiltViewModel()
    /** 넣을 로컬 항목을 고르는 화면의 상태. 고르는 화면은 이 destination 안의 상태라 같은 백스택 항목에 스코프된다. */
    val pickerViewModel: ArchiveAddPickerViewModel = hiltViewModel()
    val coordinator = rememberGraphCoordinator(navController)
    val isPicking by pickerViewModel.isOpen.collectAsStateWithLifecycle()
    // State 객체만 보관 — 내용 보기 상태가 바뀔 때마다 이 destination 전체가 리컴포지션되지 않도록
    val archiveState = viewModel.uiState.collectAsStateWithLifecycle()
    // archiveState를 추적하되 지금 항목을 넣을 수 있는지가 바뀔 때만 리컴포지션한다
    val canAdd by remember(archiveState) { derivedStateOf { archiveState.value.canAdd } }
    // 키 없음 — destination이 살아 있는 동안 하나만 둔다. 고르는 화면이 보이는 동안 화면에서 빠진 내용 보기의 저장 상태(스크롤 위치)를 남겨 두려고 쓴다
    val saveableStateHolder = rememberSaveableStateHolder()

    // 비밀번호 질문에서 취소하면 화면을 닫는다.
    // RESUMED를 확인하지 않는다 — 취소로 목록 읽기가 이미 끝났으므로, 버리면 읽지 못한 내용 보기가 남는다
    PendingRequestEffect(viewModel.closeRequest, Lifecycle.State.CREATED, { viewModel.onCloseHandled() }) {
        navController.popBackStack(NavDestinations.ARCHIVE_VIEW, true)
    }

    BackHandler {
        // 고르는 화면이 열려 있으면 그 화면이 한 겹씩 닫는다 — 이 화면을 떠나지 않는다
        if (isPicking) {
            pickerViewModel.onBackPressed()
            return@BackHandler
        }
        // 이미 떠나는 중이면 버린다(#535)
        viewModel.onBackPressed { if (entry.isLifecycleResumed) navController.popBackStack(NavDestinations.ARCHIVE_VIEW, true) }
    }

    if (isPicking) {
        ArchiveAddPickerFrag(
            modifier = Modifier,
            viewModel = pickerViewModel,
            canAdd = canAdd,
            // 이 화면을 떠나지 않는 입력이라 RESUMED를 확인하지 않는다. 연타한 두 번째 확인은 꺼낼 선택이 없어 아무것도 하지 않는다
            onConfirm = { viewModel.addPicked(pickerViewModel::submit) }
        )
    } else {
        saveableStateHolder.SaveableStateProvider(ARCHIVE_CONTENT_STATE_KEY) {
            ArchiveViewFrag(
                modifier = Modifier,
                viewModel = viewModel,
                onCopy = onCopy@{
                    // 이미 떠나는 중이면 버린다(#535). 선택을 꺼내기 전에 확인한다 — 버린 입력이 선택만 비우고 화면에 남지 않도록
                    if (!entry.isLifecycleResumed) return@onCopy
                    // 고른 항목이 없으면(모두 해제한 다중 선택) 넘길 것이 없으므로 화면에 남는다
                    val selection = viewModel.submitCopy() ?: return@onCopy
                    coordinator.enterArchiveCopy(selection)
                    // 내용 보기는 로컬 목록 위에만 쌓이므로 닫으면 로컬 목록으로 돌아가 목적지를 고른다
                    navController.popBackStack(NavDestinations.ARCHIVE_VIEW, true)
                },
                // 이 화면을 떠나지 않는 입력이라 RESUMED를 확인하지 않는다. 연타한 두 번째 열기는 이미 열려 있어 아무것도 하지 않는다
                onAddFiles = { pickerViewModel.open(viewModel.currentFolder()) }
            )
        }
    }

    // 두 화면 밖에 둔다 — 고르는 화면이 보이는 동안 목록을 다시 읽어도 비밀번호를 묻도록
    ArchivePasswordHost(viewModel)
}

/** 고르는 화면이 보이는 동안 화면에서 빠지는 내용 보기의 저장 상태 키. */
private const val ARCHIVE_CONTENT_STATE_KEY = "archiveContent"

/** REMOTE_FILE_LIST destination의 UI와 상태를 담당한다. */
@Composable
private fun RemoteFileListDestination(
    navController: NavHostController,
    mainViewModel: MainViewModel,
    entry: NavBackStackEntry
) {
    val coordinator = rememberGraphCoordinator(navController)
    val remoteViewModel: RemoteFileListViewModel = hiltViewModel()

    // State 객체만 보관하고 선택 목록은 하위에서 읽는다 — 선택 변경 시 이 destination 전체가 리컴포지션되지 않도록
    val remoteSelection = coordinator.remoteSelection.collectAsStateWithLifecycle()
    // remoteSelection을 추적하되 모드가 바뀔 때만 이 destination을 리컴포지션 — 선택 목록만 바뀐 경우는 무시
    val remoteSelectMode by remember(remoteSelection) { derivedStateOf { remoteSelection.value.remoteMode() } }
    val uploadConflict by coordinator.uploadConflict.collectAsStateWithLifecycle()
    val uploadCheckId by coordinator.uploadCheckId.collectAsStateWithLifecycle()

    BackHandler {
        // 이미 떠나는 중이면 버린다(#535) — 루트에서 뒤로가기를 연타하면 아래 화면까지 꺼지지 않도록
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
            // 이미 떠나는 중이면 버린다(#535)
            if (!entry.isLifecycleResumed) return@onSwitchToLocal
            navController.returnToLocalList()
        },
        onEnterDownloadMode = onEnterDownloadMode@{
            // 이미 떠나는 중이면 다운로드 모드에 다시 들어가지 않고 버린다(#535)
            if (!entry.isLifecycleResumed) return@onEnterDownloadMode
            // 넘길 선택이 없으면 다운로드 확인 단계가 아니므로 로컬 화면으로 가지 않는다
            if (!coordinator.enterDownloadMode()) return@onEnterDownloadMode
            navController.returnToLocalList()
        },
        onConfirmUpload = coordinator::confirmUpload,
        // 원격 화면만 닫는다(AppNavHost KDoc의 세션 없음)
        // 혼자 있던 원격 화면이면 남은 그래프 항목도 함께 꺼져 저장소로 간다.
        // RESUMED를 확인하지 않는다 — 사용자 입력이 아니라 세션이 없어진 결과이므로, 버리면 세션 없는 원격 화면이 남는다
        onNoSession = { navController.popBackStack(NavDestinations.REMOTE_FILE_LIST, true) },
        navigateToStorage = { if (entry.isLifecycleResumed) navController.popBackStack(NavDestinations.STORAGE, false) },
        onExit = mainViewModel::exit,
        viewModel = remoteViewModel
    )

    UploadCheckingDialog(checkId = uploadCheckId, onCancel = coordinator::cancelUploadCheck)

    uploadConflict?.let { conflict ->
        // 충돌 id를 키로 — 앞 충돌에 답한 연타의 두 번째 탭이 같은 자리에 뜬 다음 충돌에 닿지 않도록, 바뀐 충돌은 더블탭 간격 동안 탭을 버린다(Settle)
        val settled = rememberSettledInput(conflict.id)
        // 선택에는 이 창이 보인 충돌의 id를 넘긴다 — 창이 다음 충돌로 다시 그려지기 전에 들어온 탭이 다음 충돌에 적용되지 않도록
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

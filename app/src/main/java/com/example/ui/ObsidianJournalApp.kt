package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.auth.AuthScreen
import com.example.auth.findActivity
import com.example.auth.onGoogleSignInClicked
import com.example.auth.signOut
import com.example.data.local.LocalJournalEntryEntity
import com.example.data.local.LocalRoomJournalDataSource
import com.example.data.model.JournalMood
import com.example.data.repository.JournalRepository
import com.example.ui.components.ProfileAccountDialog
import com.example.ui.screens.CalendarInsightsScreen
import com.example.ui.screens.EntryDetailScreen
import com.example.ui.screens.JournalEditorScreen
import com.example.ui.screens.JournalFeedScreen
import com.example.ui.screens.PromptsArchiveScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.viewmodel.JournalViewModel
import com.example.util.AppLanguage
import com.example.util.DateUtils
import com.example.util.LocaleHelper
import com.example.util.ObsidianPrefs
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

object JournalRoutes {
    const val FEED = "journal_feed"
    const val CALENDAR = "calendar_insights"
    const val ARCHIVE = "prompts_archive"
    const val SETTINGS = "settings"
    const val DETAIL = "entry_detail/{entryId}"
    const val EDITOR = "entry_editor?entryId={entryId}&prompt={prompt}&mood={mood}&dateKey={dateKey}"

    fun detailRoute(entryId: String): String = "entry_detail/${Uri.encode(entryId)}"

    fun editorRoute(
        entryId: String? = null,
        prompt: String? = null,
        mood: JournalMood? = null,
        dateKey: String = DateUtils.todayKey()
    ): String {
        val params = buildList {
            if (!entryId.isNullOrBlank()) add("entryId=${Uri.encode(entryId)}")
            if (!prompt.isNullOrBlank()) add("prompt=${Uri.encode(prompt)}")
            if (mood != null) add("mood=${Uri.encode(mood.name)}")
            add("dateKey=${Uri.encode(dateKey)}")
        }.joinToString("&")
        return "entry_editor?$params"
    }
}

private enum class TopDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    FEED(
        route = JournalRoutes.FEED,
        labelRes = R.string.nav_journal,
        selectedIcon = Icons.Filled.AutoStories,
        unselectedIcon = Icons.Outlined.AutoStories,
        testTag = "nav_tab_journal"
    ),
    CALENDAR(
        route = JournalRoutes.CALENDAR,
        labelRes = R.string.nav_calendar,
        selectedIcon = Icons.Filled.CalendarMonth,
        unselectedIcon = Icons.Outlined.CalendarMonth,
        testTag = "nav_tab_calendar"
    ),
    ARCHIVE(
        route = JournalRoutes.ARCHIVE,
        labelRes = R.string.nav_sanctuary,
        selectedIcon = Icons.Filled.Bookmarks,
        unselectedIcon = Icons.Outlined.Bookmarks,
        testTag = "nav_tab_archive"
    ),
    SETTINGS(
        route = JournalRoutes.SETTINGS,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_tab_settings"
    )
}

private const val PREFS_NAME = "obsidian_journal_prefs"
private const val KEY_USE_LOCAL_MODE = "use_local_mode"

@Composable
fun ObsidianJournalApp() {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var useLocalMode by remember {
        mutableStateOf(prefs.getBoolean(KEY_USE_LOCAL_MODE, false))
    }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    when {
        user != null -> {
            key(user.uid) {
                JournalWorkspaceHost(
                    user = user,
                    isLocalMode = false,
                    onExitToWelcome = {
                        prefs.edit().putBoolean(KEY_USE_LOCAL_MODE, false).apply()
                        useLocalMode = false
                    }
                )
            }
        }
        useLocalMode -> {
            key(LocalJournalEntryEntity.LOCAL_USER_ID) {
                JournalWorkspaceHost(
                    user = null,
                    isLocalMode = true,
                    onExitToWelcome = {
                        prefs.edit().putBoolean(KEY_USE_LOCAL_MODE, false).apply()
                        useLocalMode = false
                    },
                    onSignedIn = {
                        prefs.edit().putBoolean(KEY_USE_LOCAL_MODE, false).apply()
                        useLocalMode = false
                        currentUser = Firebase.auth.currentUser
                    }
                )
            }
        }
        else -> {
            AuthScreen(
                onAuthSuccess = {
                    prefs.edit().putBoolean(KEY_USE_LOCAL_MODE, false).apply()
                    useLocalMode = false
                    currentUser = Firebase.auth.currentUser
                },
                onContinueWithoutLogin = {
                    prefs.edit().putBoolean(KEY_USE_LOCAL_MODE, true).apply()
                    useLocalMode = true
                }
            )
        }
    }
}

@Composable
private fun JournalWorkspaceHost(
    user: FirebaseUser?,
    isLocalMode: Boolean,
    onExitToWelcome: () -> Unit,
    onSignedIn: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val sessionKey = if (isLocalMode || user == null) {
        LocalJournalEntryEntity.LOCAL_USER_ID
    } else {
        user.uid
    }

    val viewModel: JournalViewModel = viewModel(
        key = sessionKey,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                if (isLocalMode || user == null) {
                    JournalViewModel(
                        dataSource = LocalRoomJournalDataSource(app),
                        currentUserId = LocalJournalEntryEntity.LOCAL_USER_ID,
                        isLocalMode = true,
                        userDisplayName = null,
                        userEmail = null,
                        userPhotoUrl = null
                    )
                } else {
                    val databaseId = app.getString(R.string.firestore_database_id)
                    val db = FirebaseFirestore.getInstance(databaseId)
                    JournalViewModel(
                        dataSource = JournalRepository(db),
                        currentUserId = user.uid,
                        isLocalMode = false,
                        userDisplayName = user.displayName,
                        userEmail = user.email,
                        userPhotoUrl = user.photoUrl?.toString()
                    )
                }
            }
        }
    )

    LaunchedEffect(user?.uid, isLocalMode) {
        if (!isLocalMode && user != null) {
            viewModel.syncUserProfile(user)
        }
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val entriesState by viewModel.entriesState.collectAsStateWithLifecycle()
    val filteredEntriesState by viewModel.filteredEntriesState.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val reminderEnabled by viewModel.reminderEnabledState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedMoodFilter by viewModel.selectedMoodFilter.collectAsStateWithLifecycle()
    val bookmarkedOnlyFilter by viewModel.bookmarkedOnlyFilter.collectAsStateWithLifecycle()
    val selectedDayFilter by viewModel.selectedDayFilter.collectAsStateWithLifecycle()
    val displayedMonth by viewModel.displayedMonth.collectAsStateWithLifecycle()
    val calendarSelectedDateKey by viewModel.calendarSelectedDateKey.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val actionFeedback by viewModel.actionFeedback.collectAsStateWithLifecycle()
    val aiReviewScope by viewModel.aiReviewScope.collectAsStateWithLifecycle()
    val aiReviewState by viewModel.aiReviewState.collectAsStateWithLifecycle()
    val entryReflectionState by viewModel.entryReflectionState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showProfileDialog by remember { mutableStateOf(false) }
    val currentLanguage = remember { LocaleHelper.getSavedLanguage(context) }
    var aiReflectionEnabled by remember {
        mutableStateOf(ObsidianPrefs.isAiReflectionEnabled(context))
    }
    val aiTimeoutMsg = stringResource(R.string.ai_error_timeout)
    val aiEmptyMsg = stringResource(R.string.ai_error_empty)
    val aiHighDemandMsg = stringResource(R.string.ai_error_high_demand)
    val aiGenericMsg = stringResource(R.string.ai_error_generic)
    val resolvedDisplayName = viewModel.userDisplayName?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.obsidian_writer_default)

    val feedback = actionFeedback
    val feedbackBaseText = feedback?.let { stringResource(it.messageRes) }
    LaunchedEffect(feedback, feedbackBaseText) {
        if (feedback != null && feedbackBaseText != null) {
            val message = if (!feedback.detail.isNullOrBlank()) {
                "$feedbackBaseText (${feedback.detail})"
            } else {
                feedbackBaseText
            }
            snackbarHostState.showSnackbar(message)
            viewModel.clearFeedback()
        }
    }

    val isTopLevelRoute = currentRoute in TopDestination.entries.map { it.route }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (isTopLevelRoute && useNavigationRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxHeight()
                        .statusBarsPadding()
                ) {
                    Spacer(modifier = Modifier.height(16.dp))
                    TopDestination.entries.forEach { dest ->
                        val selected = currentRoute == dest.route
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTopLevel(dest.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = stringResource(dest.labelRes)
                                )
                            },
                            label = { Text(stringResource(dest.labelRes)) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.testTag(dest.testTag)
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                containerColor = MaterialTheme.colorScheme.surface,
                contentWindowInsets = if (isTopLevelRoute) WindowInsets.statusBars else WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    SnackbarHost(hostState = snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            shape = RoundedCornerShape(16.dp)
                        )
                    }
                },
                bottomBar = {
                    if (isTopLevelRoute && !useNavigationRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            TopDestination.entries.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }
                },
                floatingActionButton = {
                    if (isTopLevelRoute && currentRoute != JournalRoutes.SETTINGS) {
                        ExtendedFloatingActionButton(
                            onClick = {
                                val targetDate = if (currentRoute == JournalRoutes.CALENDAR) {
                                    calendarSelectedDateKey
                                } else {
                                    DateUtils.todayKey()
                                }
                                navController.navigate(JournalRoutes.editorRoute(dateKey = targetDate))
                            },
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            shape = RoundedCornerShape(16.dp),
                            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                            icon = {
                                Icon(
                                    imageVector = Icons.Outlined.EditNote,
                                    contentDescription = null
                                )
                            },
                            text = { Text(stringResource(R.string.fab_new_entry)) },
                            modifier = Modifier.testTag("new_entry_fab")
                        )
                    }
                }
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = JournalRoutes.FEED,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    composable(JournalRoutes.FEED) {
                        JournalFeedScreen(
                            entriesState = filteredEntriesState,
                            stats = stats,
                            displayName = resolvedDisplayName,
                            photoUrl = viewModel.userPhotoUrl,
                            searchQuery = searchQuery,
                            selectedMood = selectedMoodFilter,
                            bookmarkedOnly = bookmarkedOnlyFilter,
                            selectedDayFilter = selectedDayFilter,
                            aiReflectionEnabled = aiReflectionEnabled,
                            onSearchQueryChange = viewModel::updateSearchQuery,
                            onMoodFilterSelect = viewModel::selectMoodFilter,
                            onBookmarkFilterToggle = viewModel::toggleBookmarkedOnlyFilter,
                            onDayFilterToggle = viewModel::toggleDayFilter,
                            onClearAllFilters = viewModel::clearAllFilters,
                            onEntryClick = { entry ->
                                navController.navigate(JournalRoutes.detailRoute(entry.id))
                            },
                            onBookmarkToggle = viewModel::toggleBookmark,
                            onCreateNewEntry = {
                                navController.navigate(JournalRoutes.editorRoute())
                            },
                            onOpenProfile = { showProfileDialog = true },
                            onOpenAiReview = { navigateTopLevel(JournalRoutes.CALENDAR) }
                        )
                    }

                    composable(JournalRoutes.CALENDAR) {
                        CalendarInsightsScreen(
                            entriesState = entriesState,
                            stats = stats,
                            displayedMonth = displayedMonth,
                            selectedDateKey = calendarSelectedDateKey,
                            aiReflectionEnabled = aiReflectionEnabled,
                            aiReviewScope = aiReviewScope,
                            aiReviewState = aiReviewState,
                            onSelectAiScope = viewModel::selectAiReviewScope,
                            onGenerateAiReview = {
                                viewModel.generatePeriodReview(
                                    timeoutMessage = aiTimeoutMsg,
                                    emptyMessage = aiEmptyMsg,
                                    highDemandMessage = aiHighDemandMsg,
                                    genericMessage = aiGenericMsg
                                )
                            },
                            onShiftMonth = viewModel::shiftMonth,
                            onSelectDate = viewModel::selectCalendarDate,
                            onEntryClick = { entry ->
                                navController.navigate(JournalRoutes.detailRoute(entry.id))
                            },
                            onBookmarkToggle = viewModel::toggleBookmark,
                            onWriteForDate = { dateKey ->
                                navController.navigate(JournalRoutes.editorRoute(dateKey = dateKey))
                            }
                        )
                    }

                    composable(JournalRoutes.ARCHIVE) {
                        PromptsArchiveScreen(
                            entriesState = entriesState,
                            onWriteFromPrompt = { promptText, mood ->
                                navController.navigate(
                                    JournalRoutes.editorRoute(
                                        prompt = promptText,
                                        mood = mood
                                    )
                                )
                            },
                            onEntryClick = { entry ->
                                navController.navigate(JournalRoutes.detailRoute(entry.id))
                            },
                            onBookmarkToggle = viewModel::toggleBookmark
                        )
                    }

                    composable(JournalRoutes.SETTINGS) {
                        SettingsScreen(
                            displayName = resolvedDisplayName,
                            email = viewModel.userEmail,
                            photoUrl = viewModel.userPhotoUrl,
                            isLocalMode = isLocalMode,
                            stats = stats,
                            reminderEnabled = reminderEnabled,
                            aiReflectionEnabled = aiReflectionEnabled,
                            currentLanguage = currentLanguage,
                            onSelectLanguage = { selected: AppLanguage ->
                                if (selected != currentLanguage) {
                                    LocaleHelper.saveLanguage(context, selected)
                                    context.findActivity()?.recreate()
                                }
                            },
                            onReminderToggle = viewModel::toggleReminderPreference,
                            onAiReflectionToggle = { enabled ->
                                aiReflectionEnabled = enabled
                                ObsidianPrefs.setAiReflectionEnabled(context, enabled)
                                if (!enabled) {
                                    viewModel.clearAiStates()
                                }
                            },
                            onSignInWithGoogle = {
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = onSignedIn,
                                    onAuthError = { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    },
                                    scope = scope
                                )
                            },
                            onSignOutOrWelcome = {
                                if (isLocalMode) {
                                    onExitToWelcome()
                                } else {
                                    signOut(credentialManager = credentialManager, scope = scope)
                                }
                            }
                        )
                    }

                    composable(
                        route = JournalRoutes.DETAIL,
                        arguments = listOf(navArgument("entryId") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val entryId = backStackEntry.arguments?.getString("entryId").orEmpty()
                        val entry = viewModel.findEntryById(entryId)
                        LaunchedEffect(entryId) {
                            viewModel.syncEntryReflectionContext(entryId)
                        }
                        EntryDetailScreen(
                            entry = entry,
                            aiReflectionEnabled = aiReflectionEnabled,
                            entryReflectionState = entryReflectionState,
                            onGenerateEntryReflection = { target ->
                                viewModel.generateEntryReflection(
                                    entry = target,
                                    timeoutMessage = aiTimeoutMsg,
                                    emptyMessage = aiEmptyMsg,
                                    highDemandMessage = aiHighDemandMsg,
                                    genericMessage = aiGenericMsg
                                )
                            },
                            onBack = { navController.popBackStack() },
                            onEdit = { target ->
                                navController.navigate(
                                    JournalRoutes.editorRoute(
                                        entryId = target.id,
                                        dateKey = target.entryDateKey
                                    )
                                )
                            },
                            onToggleBookmark = viewModel::toggleBookmark,
                            onDeleteConfirm = { id ->
                                viewModel.deleteEntry(id) {
                                    navController.popBackStack()
                                }
                            }
                        )
                    }

                    composable(
                        route = JournalRoutes.EDITOR,
                        arguments = listOf(
                            navArgument("entryId") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                            navArgument("prompt") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                            navArgument("mood") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                            navArgument("dateKey") {
                                type = NavType.StringType
                                defaultValue = DateUtils.todayKey()
                            }
                        )
                    ) { backStackEntry ->
                        val entryId = backStackEntry.arguments?.getString("entryId")
                        val promptArg = backStackEntry.arguments?.getString("prompt")
                        val moodArg = backStackEntry.arguments?.getString("mood")
                            ?.let { JournalMood.fromRaw(it) }
                        val dateKeyArg = backStackEntry.arguments?.getString("dateKey")
                            ?: DateUtils.todayKey()
                        val existingEntry = entryId?.let { viewModel.findEntryById(it) }

                        JournalEditorScreen(
                            existingEntry = existingEntry,
                            initialPrompt = promptArg,
                            initialMood = moodArg,
                            initialDateKey = dateKeyArg,
                            isSaving = isSaving,
                            onBack = { navController.popBackStack() },
                            onSave = { title, content, mood, tags, bookmarked, promptText, entryDateKey ->
                                viewModel.saveEntry(
                                    entryId = existingEntry?.id,
                                    title = title,
                                    content = content,
                                    mood = mood,
                                    tags = tags,
                                    bookmarked = bookmarked,
                                    promptText = promptText,
                                    entryDateKey = entryDateKey,
                                    onSaved = {
                                        navController.popBackStack()
                                    }
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    if (showProfileDialog) {
        ProfileAccountDialog(
            displayName = resolvedDisplayName,
            email = viewModel.userEmail,
            photoUrl = viewModel.userPhotoUrl,
            isLocalMode = isLocalMode,
            totalEntries = stats.totalEntries,
            longestStreak = stats.longestStreak,
            reminderEnabled = reminderEnabled,
            onReminderToggle = viewModel::toggleReminderPreference,
            onSignInWithGoogle = {
                showProfileDialog = false
                onGoogleSignInClicked(
                    context = context,
                    credentialManager = credentialManager,
                    onAuthSuccess = onSignedIn,
                    onAuthError = { msg ->
                        scope.launch { snackbarHostState.showSnackbar(msg) }
                    },
                    scope = scope
                )
            },
            onSignOut = {
                showProfileDialog = false
                if (isLocalMode) {
                    onExitToWelcome()
                } else {
                    signOut(credentialManager = credentialManager, scope = scope)
                }
            },
            onDismiss = { showProfileDialog = false }
        )
    }
}

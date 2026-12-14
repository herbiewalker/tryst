// SPDX-License-Identifier: GPL-3.0-or-later
// ╭──────────────────────────────────────────────────────────────────╮
// │  ┌●───●───●───●───●───●───●───●───●───●───●───●───●───●───●───┐  │
// │  │                                                            │  │
// │  ●   ██╗  ██╗    ██╗    ██╗                                   ●  │
// │  │   ██║  ██║    ██║    ██║           herbiewalker            │  │
// │  │   ███████║    ██║ █╗ ██║──●──●──●──┐                       │  │
// │  │   ██╔══██║    ██║███╗██║           │                       │  │
// │  ●   ██║  ██║    ╚███╔███╔╝           ●───⏣  code · tools     ●  │
// │  │   ╚═╝  ╚═╝     ╚══╝╚══╝                    homelab         │  │
// │  │                                                            │  │
// │  └●───●───●───●───●───●───●───●───●───●───●───●───●───●───●───┘  │
// ╰──────────────────────────────────────────────────────────────────╯
package app.tryst.ui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.tryst.R
import app.tryst.ui.about.AboutScreen
import app.tryst.ui.achievements.AchievementsScreen
import app.tryst.ui.common.AppVersion
import app.tryst.ui.common.WidthClass
import app.tryst.ui.common.widthClass
import app.tryst.ui.encounter.EncounterEditScreen
import app.tryst.ui.gallery.GalleryScreen
import app.tryst.ui.gallery.GallerySettingsScreen
import app.tryst.ui.history.HistoryScreen
import app.tryst.ui.insights.InsightsScreen
import app.tryst.ui.lock.ChangePinScreen
import app.tryst.ui.partner.PartnersScreen
import app.tryst.ui.profile.ProfileScreen
import app.tryst.ui.search.SearchScreen
import app.tryst.ui.settings.BackupSettingsScreen
import app.tryst.ui.settings.CatalogManageRoute
import app.tryst.ui.settings.CategoriesScreen
import app.tryst.ui.settings.CsvImportScreen
import app.tryst.ui.settings.CycleSettingsScreen
import app.tryst.ui.settings.GeneralSettingsScreen
import app.tryst.ui.settings.GeneralSettingsViewModel
import app.tryst.ui.settings.LayoutSettingsScreen
import app.tryst.ui.settings.ResetDataScreen
import app.tryst.ui.settings.SecuritySettingsScreen
import app.tryst.ui.settings.SettingsScreen
import app.tryst.ui.whatsnew.ReleaseNote
import app.tryst.ui.whatsnew.ReleaseNotes
import app.tryst.ui.whatsnew.WhatsNewDialog
import app.tryst.ui.whatsnew.WhatsNewScreen

private object Routes {
    const val HISTORY = "history"
    const val GALLERY = "gallery"
    const val SEARCH = "search"
    const val INSIGHTS = "insights"
    const val INSIGHTS_CUSTOMIZE = "insights/customize"
    const val ACHIEVEMENTS = "achievements"
    const val PARTNERS = "partners"
    const val CYCLE = "cycle"
    const val CYCLE_PERSON = "cycle/person/{kind}/{id}"
    fun cyclePerson(kind: String, id: String) = "cycle/person/$kind/$id"
    const val CYCLE_PERIOD = "cycle/period/{periodId}"
    fun cyclePeriod(id: String) = "cycle/period/$id"
    const val CYCLE_SYMPTOMS = "cycle/symptoms"
    const val SETTINGS = "settings"
    const val SETTINGS_BACKUP = "settings/backup"
    const val SETTINGS_CYCLE = "settings/cycle"
    const val SETTINGS_CATEGORIES = "settings/categories"
    const val SETTINGS_LAYOUT = "settings/layout"
    const val SETTINGS_GENERAL = "settings/general"
    const val SETTINGS_SECURITY = "settings/security"
    const val ABOUT = "about"
    const val GALLERY_SETTINGS = "settings/gallery"
    const val CSV_IMPORT = "settings/csv-import"
    const val CHANGE_PIN = "change-pin"
    const val RESET = "settings/reset"
    const val MANAGE_CATEGORY = "settings/category/{category}"
    fun manageCategory(category: String) = "settings/category/$category"
    const val WHATS_NEW = "whats-new"
    const val PROFILE = "profile"
    const val ENCOUNTER_NEW = "encounter/new"

    /** A new tryst that starts on a given day (QOL-8): `encounter/new/2026-06-12`. */
    const val ENCOUNTER_NEW_ON = "encounter/new/{date}"
    const val ENCOUNTER_EDIT = "encounter/{encounterId}"
    fun encounterEdit(id: String) = "encounter/$id"

    fun encounterNewOn(date: java.time.LocalDate) = "encounter/new/$date"
    const val PARTNER_EDIT = "partner/{partnerId}"
    fun partnerEdit(id: String?) = "partner/${id ?: "new"}"
}

private data class TopDestination(
    val route: String,
    val icon: ImageVector,
    @param:StringRes val labelRes: Int,
)

private fun topDestinations(cycleEnabled: Boolean) = listOfNotNull(
    TopDestination(Routes.HISTORY, Icons.Filled.Favorite, R.string.nav_trysts),
    TopDestination(Routes.GALLERY, Icons.Filled.PhotoLibrary, R.string.nav_photos),
    TopDestination(Routes.INSIGHTS, Icons.Filled.Insights, R.string.nav_insights),
    TopDestination(Routes.PARTNERS, Icons.Filled.People, R.string.nav_partners),
    // Optional cycle tracking (CYC-1): only when switched on in Settings.
    if (cycleEnabled) TopDestination(Routes.CYCLE, Icons.Filled.WaterDrop, R.string.nav_cycle) else null,
    TopDestination(Routes.SETTINGS, Icons.Filled.Settings, R.string.nav_settings),
)

/**
 * The unlocked app: an adaptive nav shell over Trysts / Insights / Partners / Settings, plus the editor.
 *
 * Pass 5 (adaptive layouts) drives the chrome off the window **width** class:
 * - **Compact** (phone): bottom [NavigationBar]; History → editor is a full-screen destination
 *   with the card/FAB shared-element container transform.
 * - **Medium** (small tablet / unfolded foldable): a side [NavigationRail] replaces the bottom bar.
 * - **Expanded** (large tablet / wide window): rail **plus** a two-pane list/detail on History —
 *   the tryst list and the encounter editor sit side by side instead of navigating.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun TrystApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val cycleSettings: app.tryst.ui.cycle.CycleSettingsViewModel = hiltViewModel()
    val cycleEnabled by cycleSettings.enabled.collectAsState()
    val topDestinations = topDestinations(cycleEnabled)
    // Six tabs don't fit a phone with every label showing; label only the selected one then.
    val showAllLabels = topDestinations.size <= 5
    val isTopDestination = currentRoute in topDestinations.map { it.route }

    val width = widthClass()
    val useRail = width != WidthClass.COMPACT
    val showBottomBar = isTopDestination && !useRail
    val showRail = isTopDestination && useRail

    // First launch after an update: surface the new version's notes once. A fresh install (lastSeen 0)
    // shows nothing — there's no prior version to announce — it just records the current code.
    val context = LocalContext.current
    val generalViewModel: GeneralSettingsViewModel = hiltViewModel()
    // Everyone gets a color of their own on unlock (D-70); the VM does it once, in its init.
    hiltViewModel<app.tryst.ui.common.PersonColorsViewModel>()
    var whatsNewNotes by remember { mutableStateOf<List<ReleaseNote>>(emptyList()) }
    LaunchedEffect(Unit) {
        val lastSeen = generalViewModel.lastSeenVersionCode()
        val current = AppVersion.code(context)
        if (lastSeen != 0L && current > lastSeen) {
            whatsNewNotes = ReleaseNotes.since(lastSeen)
        }
        generalViewModel.markVersionSeen(current)
    }

    Scaffold(
        // The bottom NavigationBar / side NavigationRail consume the system-bar insets on their own
        // edge; each inner screen's Scaffold + TopAppBar consumes the status-bar inset (drawing under
        // it edge-to-edge). So the shell adds no insets of its own — it only forwards the bottom-bar
        // height via consumeWindowInsets below, which keeps the per-screen Scaffolds from double-padding.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    topDestinations.forEach { dest ->
                        val label = stringResource(dest.labelRes)
                        NavigationBarItem(
                            selected = currentRoute == dest.route,
                            onClick = { navController.navigateTop(dest.route) },
                            icon = { Icon(dest.icon, contentDescription = label) },
                            label = { Text(label) },
                            alwaysShowLabel = showAllLabels,
                        )
                    }
                }
            }
        },
    ) { padding ->
        Row(Modifier.padding(padding).consumeWindowInsets(padding)) {
            if (showRail) {
                NavigationRail {
                    topDestinations.forEach { dest ->
                        val label = stringResource(dest.labelRes)
                        NavigationRailItem(
                            selected = currentRoute == dest.route,
                            onClick = { navController.navigateTop(dest.route) },
                            icon = { Icon(dest.icon, contentDescription = label) },
                            label = { Text(label) },
                        )
                    }
                }
            }

            // One SharedTransitionLayout spanning every destination so a card / FAB on the list can
            // morph into the encounter editor (container transform) and back. Destinations cross-fade;
            // the editor's shared container drives the headline motion. The fades are also what the
            // system's predictive-back gesture seeks through as you swipe to dismiss.
            SharedTransitionLayout(Modifier.weight(1f).fillMaxHeight()) {
                NavHost(
                    navController = navController,
                    startDestination = Routes.HISTORY,
                    modifier = Modifier.fillMaxSize(),
                    enterTransition = { fadeIn(tween(220)) },
                    exitTransition = { fadeOut(tween(180)) },
                    popEnterTransition = { fadeIn(tween(220)) },
                    popExitTransition = { fadeOut(tween(180)) },
                ) {
                    composable(Routes.HISTORY) {
                        if (width == WidthClass.EXPANDED) {
                            HistoryTwoPane(
                                onOpenSearch = { navController.navigate(Routes.SEARCH) },
                                onOpenBackup = { navController.navigate(Routes.SETTINGS_BACKUP) },
                                sharedScope = this@SharedTransitionLayout,
                                animatedScope = this,
                            )
                        } else {
                            HistoryScreen(
                                onAddEncounter = { date -> navController.navigate(if (date == null) Routes.ENCOUNTER_NEW else Routes.encounterNewOn(date)) },
                                onOpenEncounter = { id -> navController.navigate(Routes.encounterEdit(id)) },
                                onOpenSearch = { navController.navigate(Routes.SEARCH) },
                                onOpenBackup = { navController.navigate(Routes.SETTINGS_BACKUP) },
                                sharedScope = this@SharedTransitionLayout,
                                animatedScope = this,
                            )
                        }
                    }
                    composable(Routes.GALLERY) {
                        GalleryScreen(
                            onOpenEncounter = { id -> navController.navigate(Routes.encounterEdit(id)) },
                        )
                    }
                    composable(Routes.SEARCH) {
                        SearchScreen(
                            onBack = { navController.popBackStack() },
                            onOpenEncounter = { id -> navController.navigate(Routes.encounterEdit(id)) },
                        )
                    }
                    composable(Routes.INSIGHTS) {
                        InsightsScreen(onOpenAchievements = { navController.navigate(Routes.ACHIEVEMENTS) })
                    }
                    composable(Routes.INSIGHTS_CUSTOMIZE) {
                        InsightsScreen(
                            startInEditMode = true,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(Routes.ACHIEVEMENTS) {
                        AchievementsScreen(onBack = { navController.popBackStack() })
                    }
                    composable(Routes.PARTNERS) {
                        PartnersScreen(
                            onOpenProfile = { navController.navigate(Routes.PROFILE) },
                            onOpenGallery = { navController.navigateTop(Routes.GALLERY) },
                            onOpenPartnerEdit = { id -> navController.navigate(Routes.partnerEdit(id)) },
                        )
                    }
                    composable(Routes.CYCLE) {
                        app.tryst.ui.cycle.CycleScreen(
                            onOpenPerson = { owner -> navController.navigate(Routes.cyclePerson(owner.kind, owner.id)) },
                        )
                    }
                    composable(Routes.CYCLE_PERSON) {
                        app.tryst.ui.cycle.CyclePersonScreen(
                            onBack = { navController.popBackStack() },
                            onOpenPeriod = { id -> navController.navigate(Routes.cyclePeriod(id)) },
                        )
                    }
                    composable(Routes.CYCLE_PERIOD) {
                        app.tryst.ui.cycle.CyclePeriodScreen(
                            onBack = { navController.popBackStack() },
                            onManageSymptoms = { navController.navigate(Routes.CYCLE_SYMPTOMS) },
                        )
                    }
                    composable(Routes.CYCLE_SYMPTOMS) {
                        app.tryst.ui.cycle.CycleSymptomsScreen(onBack = { navController.popBackStack() })
                    }
                    composable(Routes.PARTNER_EDIT) {
                        app.tryst.ui.partner.PartnerEditScreen(onClose = { navController.popBackStack() })
                    }
                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            onOpenBackup = { navController.navigate(Routes.SETTINGS_BACKUP) },
                            onOpenCycle = { navController.navigate(Routes.SETTINGS_CYCLE) },
                            onOpenCategories = { navController.navigate(Routes.SETTINGS_CATEGORIES) },
                            onOpenLayout = { navController.navigate(Routes.SETTINGS_LAYOUT) },
                            onOpenGeneral = { navController.navigate(Routes.SETTINGS_GENERAL) },
                            onOpenAbout = { navController.navigate(Routes.ABOUT) },
                            onOpenSecurity = { navController.navigate(Routes.SETTINGS_SECURITY) },
                            onOpenReset = { navController.navigate(Routes.RESET) },
                            onOpenProfile = { navController.navigate(Routes.PROFILE) },
                        )
                    }
                    composable(Routes.SETTINGS_SECURITY) {
                        SecuritySettingsScreen(
                            onBack = { navController.popBackStack() },
                            onChangePin = { navController.navigate(Routes.CHANGE_PIN) },
                        )
                    }
                    composable(Routes.SETTINGS_GENERAL) {
                        GeneralSettingsScreen(onBack = { navController.popBackStack() })
                    }
                    composable(Routes.SETTINGS_LAYOUT) {
                        LayoutSettingsScreen(
                            onBack = { navController.popBackStack() },
                            onPhotosLayout = { navController.navigate(Routes.GALLERY_SETTINGS) },
                            onInsightsLayout = { navController.navigate(Routes.INSIGHTS_CUSTOMIZE) },
                        )
                    }
                    composable(Routes.SETTINGS_CATEGORIES) {
                        CategoriesScreen(
                            onBack = { navController.popBackStack() },
                            onManageCategory = { category -> navController.navigate(Routes.manageCategory(category)) },
                        )
                    }
                    composable(Routes.SETTINGS_CYCLE) {
                        CycleSettingsScreen(
                            onBack = { navController.popBackStack() },
                            onManageSymptoms = { navController.navigate(Routes.CYCLE_SYMPTOMS) },
                        )
                    }
                    composable(Routes.SETTINGS_BACKUP) {
                        BackupSettingsScreen(
                            onBack = { navController.popBackStack() },
                            onOpenCsvImport = { navController.navigate(Routes.CSV_IMPORT) },
                        )
                    }
                    composable(Routes.GALLERY_SETTINGS) {
                        GallerySettingsScreen(onBack = { navController.popBackStack() })
                    }
                    composable(Routes.CSV_IMPORT) {
                        CsvImportScreen(onBack = { navController.popBackStack() })
                    }
                    composable(Routes.MANAGE_CATEGORY) { entry ->
                        CatalogManageRoute(
                            category = entry.arguments?.getString("category"),
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(Routes.ABOUT) {
                        AboutScreen(
                            onBack = { navController.popBackStack() },
                            onOpenWhatsNew = { navController.navigate(Routes.WHATS_NEW) },
                        )
                    }
                    composable(Routes.RESET) {
                        ResetDataScreen(onBack = { navController.popBackStack() })
                    }
                    composable(Routes.WHATS_NEW) {
                        WhatsNewScreen(onBack = { navController.popBackStack() })
                    }
                    composable(Routes.PROFILE) {
                        ProfileScreen(onBack = { navController.popBackStack() })
                    }
                    composable(Routes.CHANGE_PIN) {
                        ChangePinScreen(onClose = { navController.popBackStack() })
                    }
                    composable(Routes.ENCOUNTER_NEW) {
                        EncounterEditScreen(
                            encounterId = null,
                            onClose = { navController.popBackStack() },
                            sharedScope = this@SharedTransitionLayout,
                            animatedScope = this,
                        )
                    }
                    composable(Routes.ENCOUNTER_NEW_ON) { entry ->
                        EncounterEditScreen(
                            encounterId = null,
                            onClose = { navController.popBackStack() },
                            sharedScope = this@SharedTransitionLayout,
                            animatedScope = this,
                            prefillDate = entry.arguments?.getString("date"),
                        )
                    }
                    composable(Routes.ENCOUNTER_EDIT) { entry ->
                        EncounterEditScreen(
                            encounterId = entry.arguments?.getString("encounterId"),
                            onClose = { navController.popBackStack() },
                            sharedScope = this@SharedTransitionLayout,
                            animatedScope = this,
                        )
                    }
                }
            }
        }
    }

    if (whatsNewNotes.isNotEmpty()) {
        WhatsNewDialog(notes = whatsNewNotes, onDismiss = { whatsNewNotes = emptyList() })
    }
}

/**
 * Expanded-width two-pane for History: the tryst list on the left, the encounter editor on the right.
 * Selecting a card (or +) fills the detail pane instead of navigating, so list and detail stay visible
 * together. The selection is [rememberSaveable] so it survives configuration change / fold-unfold.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun HistoryTwoPane(
    onOpenSearch: () -> Unit,
    onOpenBackup: () -> Unit,
    sharedScope: SharedTransitionScope,
    animatedScope: AnimatedVisibilityScope,
) {
    // detailId == null && !detailNew → nothing selected (placeholder). detailNew → blank "new" form.
    var detailId by rememberSaveable { mutableStateOf<String?>(null) }
    var detailNew by rememberSaveable { mutableStateOf(false) }
    var detailNewDate by rememberSaveable { mutableStateOf<String?>(null) }

    Row(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxHeight()) {
            HistoryScreen(
                onAddEncounter = { date ->
                    detailNew = true
                    detailNewDate = date?.toString()
                    detailId = null
                },
                onOpenEncounter = {
                    detailId = it
                    detailNew = false
                },
                onOpenSearch = onOpenSearch,
                onOpenBackup = onOpenBackup,
                sharedScope = sharedScope,
                animatedScope = animatedScope,
            )
        }
        VerticalDivider()
        Box(Modifier.weight(1f).fillMaxHeight()) {
            if (detailNew || detailId != null) {
                // key() so each selection starts the editor's local UI state (dialogs, scroll) fresh.
                androidx.compose.runtime.key(detailNew, detailId) {
                    EncounterEditScreen(
                        encounterId = detailId,
                        onClose = {
                            detailNew = false
                            detailId = null
                        },
                        sharedScope = null,
                        animatedScope = null,
                        prefillDate = detailNewDate,
                    )
                }
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.history_detail_placeholder),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Tab navigation with the standard single-top / restore-state behaviour. */
private fun NavController.navigateTop(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣

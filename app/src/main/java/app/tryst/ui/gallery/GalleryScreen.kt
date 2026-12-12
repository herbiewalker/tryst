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
package app.tryst.ui.gallery

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items as lazyListItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tryst.R
import app.tryst.data.db.entity.PartnerEntity
import app.tryst.data.filter.DateScope
import app.tryst.data.gallery.GalleryGroup
import app.tryst.data.gallery.GalleryLayout
import app.tryst.data.gallery.GalleryPhoto
import app.tryst.data.gallery.GallerySection
import app.tryst.ui.common.CoachTip
import app.tryst.ui.common.DateRangePickerDialog
import app.tryst.ui.common.DecodedImage
import app.tryst.ui.common.Format
import app.tryst.ui.common.LockAction
import app.tryst.ui.common.TooltipIconButton
import app.tryst.ui.lock.findFragmentActivity
import app.tryst.ui.search.MoreFiltersActions
import app.tryst.ui.search.RatingFilter
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val THUMB_PX = 420
private const val FEED_PX = 900

// Pinch factors that step the grid density one column looser/tighter (GAL-5).
private const val PINCH_IN = 0.72f
private const val PINCH_OUT = 1.4f

/**
 * The Photos gallery (GAL-1): every encounter photo in one browsable surface, plus its edit surface —
 * favourites (GAL-3), multi-select with bulk delete / favourite / reassign (GAL-4), a People (avatars)
 * layout (GAL-1a), a justified mosaic (GAL-1b), and pinch-to-zoom density. The user's chosen layout,
 * density, and sort come from [app.tryst.core.prefs.GalleryPreferences]; a search field plus the same
 * date/rating/partner chips and "More filters" sheet as Search narrow which photos show. Tapping a photo
 * opens the full-screen [PhotoViewer].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongMethod", "CyclomaticComplexMethod") // The gallery's single orchestration surface.
fun GalleryScreen(
    onOpenEncounter: (String) -> Unit,
    viewModel: GalleryViewModel = hiltViewModel(),
) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val showGestureTip by viewModel.showGestureTip.collectAsStateWithLifecycle()
    val pendingDelete by viewModel.pendingDeleteCount.collectAsStateWithLifecycle()
    val noticeContext = LocalContext.current
    LaunchedEffect(Unit) {
        viewModel.notices.collect { android.widget.Toast.makeText(noticeContext, it, android.widget.Toast.LENGTH_SHORT).show() }
    }
    val query by viewModel.query.collectAsStateWithLifecycle()
    val dateScope by viewModel.dateScope.collectAsStateWithLifecycle()
    val rating by viewModel.rating.collectAsStateWithLifecycle()
    val partnerIds by viewModel.partnerIds.collectAsStateWithLifecycle()
    val partners by viewModel.partners.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val availableYears by viewModel.availableYears.collectAsStateWithLifecycle()
    val advanced by viewModel.advanced.collectAsStateWithLifecycle()
    val catalogLabels by viewModel.catalogLabels.collectAsStateWithLifecycle()
    val advancedCount by viewModel.activeAdvancedCount.collectAsStateWithLifecycle()
    val onlyFavorites by viewModel.onlyFavorites.collectAsStateWithLifecycle()
    val blurUntilRevealed by viewModel.blurUntilRevealed.collectAsStateWithLifecycle()
    val requireReauth by viewModel.requireReauthForPhotos.collectAsStateWithLifecycle()
    val selectedIds by viewModel.selectedIds.collectAsStateWithLifecycle()
    val drilledPartner by viewModel.drilledPartner.collectAsStateWithLifecycle()
    val drilledIntoSelf by viewModel.drilledIntoSelf.collectAsStateWithLifecycle()
    val selfName = profile?.displayName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.gallery_people_you)
    val gridSpacing by viewModel.gridSpacing.collectAsStateWithLifecycle()
    val showTileCaptions by viewModel.showTileCaptions.collectAsStateWithLifecycle()
    val slideshowInterval by viewModel.slideshowIntervalSeconds.collectAsStateWithLifecycle()
    val slideshowShuffle by viewModel.slideshowShuffle.collectAsStateWithLifecycle()
    val captionEntryPoint by viewModel.captionEntryPoint.collectAsStateWithLifecycle()

    val selectionActive = selectedIds.isNotEmpty()
    // Include drilledIntoSelf: the self-drill sets _drilledPartnerId to "self" (not a real partner id),
    // so drilledPartner stays null. Without this, the self-drill top bar and the exit-drill back handler
    // would both be hidden — user has no way back to People except closing the tab.
    val drilled = drilledPartner != null || drilledIntoSelf
    val isPeople = ui.layout == GalleryLayout.PEOPLE

    var searching by remember { mutableStateOf(false) }
    var showFilters by remember { mutableStateOf(false) }
    var showRangePicker by remember { mutableStateOf(false) }
    var showReassign by remember { mutableStateOf(false) }
    var viewerIndex by rememberSaveable { mutableStateOf(-1) }
    var revealed by remember { mutableStateOf(viewModel.revealedRecently()) }
    var authed by remember { mutableStateOf(viewModel.authedRecently()) }
    DisposableEffect(Unit) {
        onDispose {
            if (revealed) viewModel.markRevealed()
            if (authed) viewModel.markAuthed()
        }
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    val authTitle = stringResource(R.string.gallery_reauth_prompt_title)
    val authSubtitle = stringResource(R.string.gallery_reauth_prompt_subtitle)

    // Back exits selection mode first, then a People-drill, before leaving the tab.
    BackHandler(enabled = selectionActive) { viewModel.clearSelection() }
    BackHandler(enabled = drilled && !selectionActive) { viewModel.exitDrill() }

    val filtersActive = advancedCount > 0 ||
        rating != RatingFilter.ANY ||
        partnerIds.isNotEmpty() ||
        dateScope != DateScope.AllTime

    // Tap opens the viewer (or toggles selection when selecting); long-press selects.
    val tileBounds = remember { TileBounds() }
    val interaction = remember(selectionActive, selectedIds) {
        TileInteraction(
            selectionActive = selectionActive,
            selectedIds = selectedIds,
            onClick = { id ->
                if (selectionActive) {
                    viewModel.toggleSelected(id)
                } else {
                    viewerIndex = viewModel.uiState.value.photos.indexOfFirst { it.id == id }
                }
            },
            onSetSelected = viewModel::setSelected,
            bounds = tileBounds,
        )
    }

    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(searching) { if (searching) focusRequester.requestFocus() }

    Scaffold(
        snackbarHost = { UndoDeleteBar(count = pendingDelete, onUndo = viewModel::undoDelete) },
        topBar = {
            when {
                selectionActive -> SelectionBar(
                    count = selectedIds.size,
                    onClose = viewModel::clearSelection,
                    onFavorite = { viewModel.favoriteSelected(true) },
                    onUnfavorite = { viewModel.favoriteSelected(false) },
                    onReassign = { showReassign = true },
                    onDelete = viewModel::deleteSelected,
                )
                drilled -> DrillBar(
                    partnerName = when {
                        drilledIntoSelf -> selfName
                        drilledPartner != null -> Format.partnerName(drilledPartner!!)
                        else -> stringResource(R.string.gallery_group_anonymous)
                    },
                    onBack = viewModel::exitDrill,
                )
                else -> TopAppBar(
                    title = {
                        if (searching) {
                            TextField(
                                value = query,
                                onValueChange = viewModel::setQuery,
                                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                                placeholder = { Text(stringResource(R.string.gallery_search_hint)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                ),
                            )
                        } else {
                            Text(stringResource(R.string.nav_photos))
                        }
                    },
                    actions = {
                        when {
                            searching -> TooltipIconButton(label = stringResource(R.string.search_clear_query), onClick = {
                                viewModel.setQuery("")
                                searching = false
                            }) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.search_clear_query))
                            }
                            // People (avatars) don't participate in the photo filters.
                            isPeople -> Unit
                            else -> {
                                TooltipIconButton(label = stringResource(R.string.gallery_only_favorites), onClick = { viewModel.setOnlyFavorites(!onlyFavorites) }) {
                                    Icon(
                                        if (onlyFavorites) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                        contentDescription = stringResource(R.string.gallery_only_favorites),
                                        tint = if (onlyFavorites) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                                    )
                                }
                                TooltipIconButton(label = stringResource(R.string.gallery_search_hint), onClick = { searching = true }) {
                                    Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.gallery_search_hint))
                                }
                                TooltipIconButton(label = stringResource(R.string.search_more_filters), onClick = { showFilters = true }) {
                                    Icon(
                                        Icons.Filled.Tune,
                                        contentDescription = stringResource(R.string.search_more_filters),
                                        tint = if (filtersActive) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                                    )
                                }
                            }
                        }
                        if (!searching) LockAction()
                    },
                )
            }
        },
    ) { padding ->
        val authGated = requireReauth && !authed
        val gated = blurUntilRevealed && !revealed && ui.photos.isNotEmpty()
        Box(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.fillMaxSize().then(if (gated) Modifier.blur(28.dp) else Modifier)) {
                val tipVisible = showGestureTip && !selectionActive
                if (tipVisible && ui.photos.isNotEmpty() && !isPeople) {
                    CoachTip(text = stringResource(R.string.gallery_gesture_tip), onDismiss = viewModel::dismissGestureTip)
                }
                when {
                    isPeople -> GalleryPeople(
                        profile = profile,
                        partners = partners,
                        columns = ui.columns,
                        onLoadAvatar = viewModel::decodePartnerPhoto,
                        // "self" is a synthetic id used only in the People grid; route it to the self drill.
                        onPersonClick = { id -> if (id == "self") viewModel.drillIntoSelf() else viewModel.drillIntoPerson(id) },
                    )
                    ui.photos.isEmpty() -> EmptyState(criteriaActive = ui.criteriaActive)
                    ui.layout == GalleryLayout.FEED -> GalleryFeed(
                        photos = ui.photos,
                        interaction = interaction,
                        onLoad = viewModel::decode,
                    )
                    ui.layout == GalleryLayout.MOSAIC -> GalleryMosaic(
                        sections = ui.sections,
                        spacing = gridSpacing,
                        onLoad = viewModel::decode,
                        aspectOf = viewModel::aspectRatio,
                        interaction = interaction,
                    )
                    else -> GalleryGrid(
                        sections = ui.sections,
                        columns = ui.columns,
                        partners = partners,
                        spacing = gridSpacing,
                        showTileCaptions = showTileCaptions,
                        // Suppress the partner-name half of the caption when the surrounding chrome
                        // already carries it: a drilled-in "Photos of Alex" title, or a by-partner
                        // section header (per-section check happens inside GalleryGrid).
                        hidePartnerInCaptions = drilled,
                        interaction = interaction,
                        onLoad = viewModel::decode,
                        onLoadPartnerPhoto = viewModel::decodePartnerPhoto,
                        onPinch = viewModel::changeColumns,
                    )
                }
            }
            if (gated) {
                BlurGate(onReveal = {
                    viewModel.markRevealed()
                    revealed = true
                })
            }
            if (authGated) {
                AuthGate(onUnlock = {
                    app.tryst.ui.lock.BiometricPromptHelper.confirmPresence(
                        activity = activity,
                        title = authTitle,
                        subtitle = authSubtitle,
                        onSuccess = {
                            viewModel.markAuthed()
                            authed = true
                        },
                        onError = { /* leave gate up; user can retry */ },
                        onCancel = { /* leave gate up; user can retry */ },
                    )
                })
            }
        }
    }

    if (showRangePicker) {
        DateRangePickerDialog(
            initial = (dateScope as? DateScope.Custom)?.range,
            onDismiss = { showRangePicker = false },
            onConfirm = { start, end ->
                viewModel.setCustomRange(start, end)
                showRangePicker = false
            },
        )
    }

    if (showFilters) {
        GalleryFiltersSheet(
            dateScope = dateScope,
            availableYears = availableYears,
            rating = rating,
            partners = partners,
            partnerIds = partnerIds,
            filtersActive = filtersActive,
            advanced = advanced,
            catalogLabels = catalogLabels,
            actions = remember(viewModel) {
                MoreFiltersActions(
                    toggleAct = viewModel::toggleAct,
                    togglePosition = viewModel::togglePosition,
                    toggleKink = viewModel::toggleKink,
                    toggleToy = viewModel::toggleToy,
                    toggleOccasion = viewModel::toggleOccasion,
                    togglePlace = viewModel::togglePlace,
                    toggleProtection = viewModel::toggleProtection,
                    toggleMood = viewModel::toggleMood,
                    toggleInitiator = viewModel::toggleInitiator,
                    toggleWeekday = viewModel::toggleWeekday,
                    toggleTimeOfDay = viewModel::toggleTimeOfDay,
                    setDuration = viewModel::setDurationRange,
                    setHasNote = viewModel::setHasNote,
                    setIncludeSolo = viewModel::setIncludeSolo,
                    reset = viewModel::clearAdvanced,
                )
            },
            resultCount = ui.totalCount,
            onDateScope = viewModel::setDateScope,
            onCustomRange = { showRangePicker = true },
            onRating = viewModel::setRating,
            onTogglePartner = viewModel::togglePartner,
            onClearAll = viewModel::clearAll,
            onDismiss = { showFilters = false },
        )
    }

    if (showReassign) {
        ReassignPicker(
            viewModel = viewModel,
            count = selectedIds.size,
            onDismiss = { showReassign = false },
            onPicked = { targetId ->
                viewModel.reassignSelected(targetId)
                showReassign = false
            },
        )
    }

    if (viewerIndex in ui.photos.indices) {
        PhotoViewer(
            photos = ui.photos,
            initialIndex = viewerIndex,
            onPageChange = { viewerIndex = it },
            onClose = { viewerIndex = -1 },
            onOpenEncounter = { id ->
                viewerIndex = -1
                onOpenEncounter(id)
            },
            onLoad = viewModel::decode,
            onLoadMeta = viewModel::readMeta,
            onToggleFavorite = viewModel::toggleFavorite,
            onSetAvatar = viewModel::setAsPartnerAvatar,
            assignablePeople = viewModel.assignablePeople.collectAsStateWithLifecycle().value,
            onAddToPerson = viewModel::addPhotoToPerson,
            slideshowIntervalSeconds = slideshowInterval,
            slideshowShuffle = slideshowShuffle,
            captionEntryPoint = captionEntryPoint,
            onSetCaption = { photo, text -> viewModel.setCaption(photo, text) },
            bustKey = { blobId -> viewModel.photoBustKey(blobId) },
            onRotate = { photo, degrees -> viewModel.rotate(photo, degrees) },
            onCrop = { photo, rect -> viewModel.crop(photo, rect) },
            onDelete = viewModel::deletePhoto,
            peekThumb = viewModel::cachedThumb,
            pendingDeleteCount = pendingDelete,
            onUndoDelete = viewModel::undoDelete,
            onLeaveApp = viewModel::suppressAutoLock,
        )
    }
}

// --- drill bar (People → their photos) -----------------------------------------------------------

/** Header shown while drilled into a person's photos from the People layout — title + back. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DrillBar(partnerName: String, onBack: () -> Unit) {
    TopAppBar(
        title = { Text(stringResource(R.string.gallery_drill_title, partnerName)) },
        navigationIcon = {
            TooltipIconButton(label = stringResource(R.string.cd_back), onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
            }
        },
    )
}

// --- selection bar + dialogs ---------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionBar(
    count: Int,
    onClose: () -> Unit,
    onFavorite: () -> Unit,
    onUnfavorite: () -> Unit,
    onReassign: () -> Unit,
    onDelete: () -> Unit,
) {
    TopAppBar(
        title = { Text(pluralStringResource(R.plurals.gallery_selected_count, count, count)) },
        navigationIcon = {
            TooltipIconButton(label = stringResource(R.string.action_close), onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close))
            }
        },
        actions = {
            TooltipIconButton(label = stringResource(R.string.gallery_favorite_selected), onClick = onFavorite) {
                Icon(Icons.Filled.Favorite, contentDescription = stringResource(R.string.gallery_favorite_selected))
            }
            TooltipIconButton(label = stringResource(R.string.gallery_unfavorite_selected), onClick = onUnfavorite) {
                Icon(Icons.Filled.FavoriteBorder, contentDescription = stringResource(R.string.gallery_unfavorite_selected))
            }
            TooltipIconButton(label = stringResource(R.string.gallery_reassign), onClick = onReassign) {
                Icon(Icons.Filled.SwapHoriz, contentDescription = stringResource(R.string.gallery_reassign))
            }
            TooltipIconButton(label = stringResource(R.string.gallery_delete_selected), onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.gallery_delete_selected))
            }
        },
    )
}

/**
 * Full-screen tryst picker for bulk reassign (GAL-4). QOL-7 promotes this from a 360dp-capped
 * AlertDialog to a proper full-screen surface — a filterable list is a lot easier to scan and search
 * with more room, and the search field means a big log no longer forces a long scroll to find a date.
 *
 * Uses a `Dialog` with `usePlatformDefaultWidth = false` so it truly fills the screen without needing
 * its own nav-graph route (mirrors the PhotoCropper pattern; the picker's state is transient — a
 * back-stack entry would carry no useful history).
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ReassignPicker(
    viewModel: GalleryViewModel,
    count: Int,
    onDismiss: () -> Unit,
    onPicked: (String) -> Unit,
) {
    val targets by viewModel.reassignTargets.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    val folded = remember(query) { app.tryst.data.search.EncounterSearch.fold(query.trim()) }
    val filtered = remember(targets, folded) {
        if (folded.isEmpty()) {
            targets
        } else {
            targets.filter { t ->
                val text = t.partnerNames.joinToString(" ") + " " + Format.dateTime(t.date)
                app.tryst.data.search.EncounterSearch.fold(text).contains(folded)
            }
        }
    }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        androidx.compose.material3.Scaffold(
            topBar = {
                androidx.compose.material3.TopAppBar(
                    title = { Text(pluralStringResource(R.plurals.gallery_reassign_title, count, count)) },
                    navigationIcon = {
                        TooltipIconButton(label = stringResource(R.string.cd_back), onClick = onDismiss) {
                            Icon(
                                androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                            )
                        }
                    },
                )
            },
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                androidx.compose.material3.OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.gallery_reassign_search_hint)) },
                )
                androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize()) {
                    if (filtered.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.gallery_reassign_none),
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        lazyListItems(filtered, key = { it.id }) { target ->
                            val partnerLabel = target.partnerNames.takeIf { it.isNotEmpty() }?.joinToString(", ")
                                ?: stringResource(R.string.gallery_group_solo)
                            Column(
                                Modifier.fillMaxWidth()
                                    .clickable { onPicked(target.id) }
                                    .padding(horizontal = 20.dp, vertical = 14.dp),
                            ) {
                                Text(Format.dateTime(target.date), style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    partnerLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            androidx.compose.material3.HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}

// --- grid + feed ---------------------------------------------------------------------------------

@Composable
@Suppress("LongParameterList") // Distinct look/behaviour inputs threaded from the VM.
private fun GalleryGrid(
    sections: List<GallerySection>,
    columns: Int,
    partners: List<PartnerEntity>,
    spacing: app.tryst.data.gallery.GridSpacing,
    showTileCaptions: Boolean,
    hidePartnerInCaptions: Boolean,
    interaction: TileInteraction,
    onLoad: suspend (blobId: String, reqPx: Int) -> ImageBitmap?,
    onLoadPartnerPhoto: suspend (photoMediaId: String, reqPx: Int) -> ImageBitmap?,
    onPinch: (delta: Int) -> Unit,
) {
    val gap = spacingGapDp(spacing)
    val edge = spacingEdgeDp(spacing)
    val gridState = rememberLazyGridState()
    // Lazy-item index -> timestamp, so the fast scroller can name the month under the thumb. Mirrors the
    // item order below: each non-ungrouped section contributes a header, then its photos.
    val stamps = remember(sections) {
        buildList<Long?> {
            sections.forEach { s ->
                if (s.group != GalleryGroup.Ungrouped) add(s.photos.firstOrNull()?.takenAt)
                s.photos.forEach { add(it.takenAt) }
            }
        }
    }
    val fast = rememberFastScroll(gridState) { i -> monthYearLabel(stamps.getOrNull(i)) }
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columns),
            modifier = Modifier.fillMaxSize().pinchColumns(onPinch).fastScrollGesture(fast).dragSelect(interaction, gridState),
            contentPadding = PaddingValues(edge),
            verticalArrangement = Arrangement.spacedBy(gap),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            sections.forEach { section ->
                val key = sectionKey(section.group)
                if (section.group != GalleryGroup.Ungrouped) {
                    item(key = "hdr:$key", span = { GridItemSpan(maxLineSpan) }) {
                        SectionHeader(section.group, partners, onLoadPartnerPhoto)
                    }
                }
                // The section itself may already name the partner (a Partner header, avatar-and-all) — in
                // that case echoing the name under every tile is noise. Same for a drill-in "Photos of X".
                val showPartner = !hidePartnerInCaptions && section.group !is GalleryGroup.Partner
                items(section.photos, key = { "$key:${it.id}" }) { photo ->
                    Column {
                        SelectablePhotoTile(
                            photo = photo,
                            reqPx = THUMB_PX,
                            onLoad = onLoad,
                            interaction = interaction,
                            modifier = Modifier.aspectRatio(1f),
                        )
                        if (showTileCaptions) TileCaption(photo, showPartner = showPartner)
                    }
                }
            }
        }
        FastScrollOverlay(fast, Modifier.fillMaxSize())
    }
}

private fun spacingGapDp(spacing: app.tryst.data.gallery.GridSpacing): androidx.compose.ui.unit.Dp = when (spacing) {
    app.tryst.data.gallery.GridSpacing.COMPACT -> 3.dp
    app.tryst.data.gallery.GridSpacing.NORMAL -> 8.dp
}

private fun spacingEdgeDp(spacing: app.tryst.data.gallery.GridSpacing): androidx.compose.ui.unit.Dp = when (spacing) {
    app.tryst.data.gallery.GridSpacing.COMPACT -> 2.dp
    app.tryst.data.gallery.GridSpacing.NORMAL -> 8.dp
}

@Composable
private fun GalleryFeed(
    photos: List<GalleryPhoto>,
    interaction: TileInteraction,
    onLoad: suspend (blobId: String, reqPx: Int) -> ImageBitmap?,
) {
    val feedState = rememberLazyGridState()
    val fast = rememberFastScroll(feedState) { i -> monthYearLabel(photos.getOrNull(i)?.takenAt) }
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            state = feedState,
            columns = GridCells.Fixed(1),
            modifier = Modifier.fillMaxSize().fastScrollGesture(fast).dragSelect(interaction, feedState),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(photos, key = { it.id }) { photo ->
                Column {
                    SelectablePhotoTile(
                        photo = photo,
                        reqPx = FEED_PX,
                        onLoad = onLoad,
                        interaction = interaction,
                        modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f),
                        shape = MaterialTheme.shapes.small,
                    )
                    FeedCaption(photo)
                }
            }
        }
        FastScrollOverlay(fast, Modifier.fillMaxSize())
    }
}

/** A pinch that steps the grid density one column at a time (GAL-5), without swallowing single-finger scroll. */
private fun Modifier.pinchColumns(onChange: (delta: Int) -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var zoom = 1f
        do {
            val event = awaitPointerEvent()
            if (event.changes.size >= 2) {
                zoom *= event.calculateZoom()
                if (zoom < PINCH_IN) {
                    onChange(-1) // pinch in → bigger tiles → fewer columns
                    zoom = 1f
                    event.changes.forEach { it.consume() }
                } else if (zoom > PINCH_OUT) {
                    onChange(+1) // spread → smaller tiles → more columns
                    zoom = 1f
                    event.changes.forEach { it.consume() }
                }
            }
        } while (event.changes.any { it.pressed })
    }
}

@Composable
private fun FeedCaption(photo: GalleryPhoto) {
    val caption = photo.caption?.takeIf { it.isNotBlank() }
    Column(Modifier.fillMaxWidth().padding(top = 6.dp, start = 2.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = Format.date(photo.takenAt),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (photo.partnerNames.isNotEmpty()) {
                Text(
                    text = photo.partnerNames.joinToString(", "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            photo.rating?.let { r ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(" $r", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (caption != null) {
            // Two-line cap keeps a long note from turning the feed into a novel; the viewer shows the full text.
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/** A section header. Partner sections show the partner's avatar + name (from the Partners data). */
@Composable
private fun SectionHeader(
    group: GalleryGroup,
    partners: List<PartnerEntity>,
    onLoadPartnerPhoto: suspend (photoMediaId: String, reqPx: Int) -> ImageBitmap?,
) {
    when (group) {
        GalleryGroup.Ungrouped -> Unit
        GalleryGroup.Solo -> SectionHeaderText(stringResource(R.string.gallery_group_solo))
        is GalleryGroup.Month, is GalleryGroup.Day, is GalleryGroup.Year -> dateGroupLabel(group)?.let { SectionHeaderText(it) }
        is GalleryGroup.Partner -> {
            val partner = partners.firstOrNull { it.id == group.id }
            val name = partner?.let { Format.partnerName(it) }
                ?: group.name?.takeIf { it.isNotBlank() }
                ?: stringResource(R.string.gallery_group_anonymous)
            Row(
                Modifier.fillMaxWidth().padding(start = 6.dp, top = 14.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PartnerAvatar(photoMediaId = partner?.photoMediaId, name = name, onLoadPartnerPhoto = onLoadPartnerPhoto)
                Text(text = name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun SectionHeaderText(label: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth().padding(start = 6.dp, top = 14.dp, bottom = 4.dp),
    )
}

private const val AVATAR_PX = 96

/** The partner's photo as a small circle; falls back to their initial on a tinted circle when there's none. */
@Composable
private fun PartnerAvatar(
    photoMediaId: String?,
    name: String,
    onLoadPartnerPhoto: suspend (photoMediaId: String, reqPx: Int) -> ImageBitmap?,
) {
    val shape = CircleShape
    if (photoMediaId != null) {
        DecodedImage(
            model = photoMediaId,
            contentDescription = null,
            modifier = Modifier.size(28.dp).clip(shape),
            contentScale = ContentScale.Crop,
            load = { onLoadPartnerPhoto(photoMediaId, AVATAR_PX) },
        )
    } else {
        Box(
            Modifier.size(28.dp).clip(shape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name.firstOrNull()?.uppercase() ?: "?",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

/**
 * The re-auth cover shown over the Photos tab when SEC-2 tier 2 is on and no recent auth exists.
 * A Confirm button drives [BiometricPromptHelper.confirmPresence] — biometric first, screen-lock
 * credential fallback for PIN-only devices. Sits above [BlurGate] so if both are on, the user
 * unlocks first, then reveals.
 */
@Composable
private fun AuthGate(onUnlock: () -> Unit) {
    Box(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = {}),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                Icons.Filled.Lock,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.gallery_reauth_title),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Button(onClick = onUnlock) { Text(stringResource(R.string.gallery_reauth_unlock)) }
        }
    }
}

/** The tap-to-reveal cover shown over a blurred gallery when the blur setting is on (SEC-2). */
@Composable
private fun BlurGate(onReveal: () -> Unit) {
    Box(
        Modifier.fillMaxSize().clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = {}),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                Icons.Filled.VisibilityOff,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.gallery_blur_title),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onReveal) { Text(stringResource(R.string.gallery_blur_show)) }
        }
    }
}

@Composable
private fun EmptyState(criteriaActive: Boolean) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(if (criteriaActive) R.string.gallery_empty_filtered else R.string.gallery_empty),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// --- helpers -------------------------------------------------------------------------------------

/** The header text for a date group (day, month or year), localised; null for non-date groups. */
@Composable
internal fun dateGroupLabel(group: GalleryGroup): String? {
    val locale = LocalConfiguration.current.locales[0]
    return when (group) {
        is GalleryGroup.Month -> YearMonth.of(group.year, group.month).format(DateTimeFormatter.ofPattern("LLLL yyyy", locale))
        is GalleryGroup.Day -> LocalDate.of(group.year, group.month, group.day).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
        is GalleryGroup.Year -> group.year.toString()
        else -> null
    }
}

private fun sectionKey(group: GalleryGroup): String = when (group) {
    GalleryGroup.Ungrouped -> "all"
    GalleryGroup.Solo -> "solo"
    is GalleryGroup.Month -> "m${group.year}-${group.month}"
    is GalleryGroup.Day -> "d${group.year}-${group.month}-${group.day}"
    is GalleryGroup.Year -> "y${group.year}"
    is GalleryGroup.Partner -> "p${group.id}"
}

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣

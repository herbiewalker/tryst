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
package app.tryst.ui.encounter

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tryst.R
import app.tryst.core.prefs.GalleryPreferences
import app.tryst.core.prefs.GeneralPreferences
import app.tryst.core.session.SessionLockedException
import app.tryst.core.session.SessionManager
import app.tryst.data.cycle.CycleDayInfo
import app.tryst.data.cycle.CycleDays
import app.tryst.data.db.entity.ActEntity
import app.tryst.data.db.entity.EjaculationLocationEntity
import app.tryst.data.db.entity.EncounterEntity
import app.tryst.data.db.entity.Initiator
import app.tryst.data.db.entity.KinkEntity
import app.tryst.data.db.entity.MediaEntity
import app.tryst.data.db.entity.Mood
import app.tryst.data.db.entity.OccasionEntity
import app.tryst.data.db.entity.OrgasmTypeEntity
import app.tryst.data.db.entity.PartnerEntity
import app.tryst.data.db.entity.Place
import app.tryst.data.db.entity.PositionEntity
import app.tryst.data.db.entity.Protection
import app.tryst.data.db.entity.Sex
import app.tryst.data.db.entity.ToyEntity
import app.tryst.data.repository.ActRepository
import app.tryst.data.repository.CycleRepository
import app.tryst.data.repository.EjaculationLocationRepository
import app.tryst.data.repository.EncounterRepository
import app.tryst.data.repository.KinkRepository
import app.tryst.data.repository.OccasionRepository
import app.tryst.data.repository.OrgasmTypeRepository
import app.tryst.data.repository.PartnerRepository
import app.tryst.data.repository.PositionRepository
import app.tryst.data.repository.ProfileRepository
import app.tryst.data.repository.ToyRepository
import app.tryst.data.stats.OptionUsage
import app.tryst.ui.common.Format
import app.tryst.ui.common.MediaImages
import app.tryst.ui.common.PhotoSource
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A photo picked but not yet attached (attached on Save). [tempFile] is set only for in-app camera
 * captures — a plaintext file in private cache that must be deleted once it's encrypted (or discarded).
 */
data class PendingPhoto(val uri: Uri, val mimeType: String, val tempFile: File? = null)

/**
 * The editor's full form state, held immutably and replaced wholesale on every edit (the VM owns the
 * only [androidx.compose.runtime.MutableState], so the screen never mutates a field directly). Repo-backed
 * option lists (partners / custom positions / acts) live on the VM as their own [StateFlow]s, not here.
 */
data class EncounterEditUiState(
    val startAt: Long = System.currentTimeMillis(),
    val durationText: String = "",
    val rating: Int? = null,
    val mood: Mood? = null,
    val initiator: Initiator? = null,
    val protection: Set<Protection> = emptySet(),
    val orgasmCountSelf: Int = 0,
    /** Per-orgasm ejaculation location(s): orgasm index (0-based) -> finish-location ids (multi-select). */
    val ejaculations: Map<Int, Set<String>> = emptyMap(),
    /** Per-partner orgasm counts: partnerId -> count. */
    val partnerOrgasms: Map<String, Int> = emptyMap(),
    /** Orgasm types per person and orgasm (ORG-1): [EncounterEntity.SELF_KEY] or partner id → index → type refs. */
    val orgasmTypes: Map<String, Map<Int, Set<String>>> = emptyMap(),
    /** Each partner's finish locations per orgasm: partner id → index → finish refs. */
    val partnerFinishes: Map<String, Map<Int, Set<String>>> = emptyMap(),
    val practicesPerformed: Set<String> = emptySet(),
    val practicesReceived: Set<String> = emptySet(),
    val selectedPositionIds: Set<String> = emptySet(),
    val kinks: Set<String> = emptySet(),
    val contexts: Set<Place> = emptySet(),
    val occasions: Set<String> = emptySet(),
    val toys: Set<String> = emptySet(),
    val note: String = "",
    val selectedPartnerIds: Set<String> = emptySet(),
    /** Photos already saved on this encounter (minus any the user removed this session). */
    val existingPhotos: List<MediaEntity> = emptyList(),
    /** Photos picked this session, attached (encrypted) on Save. */
    val pendingPhotos: List<PendingPhoto> = emptyList(),
    val isEditing: Boolean = false,
) {
    /** No partner selected: hide the partner-only fields and drop their values on save. */
    val solo: Boolean get() = selectedPartnerIds.isEmpty()
}

/** One person's cycle day on a tryst (CYC-1, 0.7.5). [name] is null for the user, shown as "You". */
data class PersonCycleDay(val name: String?, val info: CycleDayInfo)

@HiltViewModel
@Suppress("LongParameterList") // Hilt-injected repositories; each is a distinct dependency.
class EncounterEditViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val session: SessionManager,
    private val encounters: EncounterRepository,
    galleryPreferences: GalleryPreferences,
    partners: PartnerRepository,
    private val positions: PositionRepository,
    private val acts: ActRepository,
    private val kinks: KinkRepository,
    private val toys: ToyRepository,
    private val occasions: OccasionRepository,
    private val ejaculationLocations: EjaculationLocationRepository,
    private val orgasmTypeRepository: OrgasmTypeRepository,
    cycleRepository: CycleRepository,
    generalPreferences: GeneralPreferences,
    profileRepository: ProfileRepository,
) : ViewModel() {

    /** Keep the app unlocked across the photo-picker/camera handoff. */
    fun suppressAutoLock() = session.suppressNextAutoLock()

    /** Opt-in "take another after each shot" mode from Settings → Gallery. */
    val cameraKeepCapturing: StateFlow<Boolean> = galleryPreferences.cameraKeepCapturing

    val availablePartners: StateFlow<List<PartnerEntity>> =
        partners.observeActive()
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val customPositions: StateFlow<List<PositionEntity>> =
        positions.observeCustom()
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val customActs: StateFlow<List<ActEntity>> =
        acts.observeCustom()
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val customKinks: StateFlow<List<KinkEntity>> =
        kinks.observeCustom()
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val customToys: StateFlow<List<ToyEntity>> =
        toys.observeCustom()
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val customOccasions: StateFlow<List<OccasionEntity>> =
        occasions.observeCustom()
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The user-built orgasm types (ORG-1). */
    val customOrgasmTypes: StateFlow<List<OrgasmTypeEntity>> =
        orgasmTypeRepository.observeAll()
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Your own sex from the profile, so the editor can leave out Finish rows for a female body (ORG-1). */
    val selfSex: StateFlow<Sex?> =
        profileRepository.observe()
            .map { it?.sex }
            .catch { emit(null) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val customEjaculations: StateFlow<List<EjaculationLocationEntity>> =
        ejaculationLocations.observeCustom()
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * How often each option has been picked across the log, so the editor can surface the user's
     * most-used choices inline (ENC-1). Derived off the main thread; falls back to empty (the curated
     * sets) if the DB is mid-teardown on lock.
     */
    val optionUsage: StateFlow<OptionUsage> =
        encounters.observeAll()
            .map { list -> withContext(Dispatchers.Default) { OptionUsage.from(list.map { it.encounter }) } }
            .catch { emit(OptionUsage.EMPTY) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OptionUsage.EMPTY)

    var uiState by mutableStateOf(EncounterEditUiState())
        private set

    /**
     * Cycle days for everyone in this tryst on its date (CYC-1, 0.7.5, D-74): the user first, then each
     * selected partner with periods logged. Read-side only and follows the form live, so changing the date
     * or the partners updates it. Empty while cycle tracking is off.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val cycleDays: StateFlow<List<PersonCycleDay>> = combine(
        generalPreferences.cycleEnabled.flatMapLatest { enabled ->
            if (enabled) cycleRepository.observeAllPeriods().map(CycleDays::from) else flowOf(CycleDays.NONE)
        },
        snapshotFlow { uiState.startAt to uiState.selectedPartnerIds },
        partners.observeAll(),
    ) { cycle, (startAt, partnerIds), allPartners ->
        val names = allPartners.associate { it.id to Format.partnerName(it) }
        val ordered = allPartners.map { it.id }.filter { it in partnerIds }
        cycle.forTryst(ordered, Format.localDate(startAt).toEpochDay()).map { (owner, info) ->
            PersonCycleDay(name = if (owner.isSelf) null else names[owner.id], info = info)
        }
    }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // The form as it stood when first shown (a blank new entry, or the loaded encounter). Edits are
    // compared against this so an accidental back-press / swipe on an *untouched* form closes silently,
    // while a touched one prompts before discarding. EncounterEditUiState is a value type, so structural
    // equality covers every field including the pending/removed photo lists.
    private var baseline = uiState

    private val removedExisting = mutableListOf<MediaEntity>()
    private var loadedId: String? = null
    private var createdAt: Long = 0L

    /** True once the user has changed anything not yet saved — drives the "Discard changes?" guard. */
    fun hasUnsavedChanges(): Boolean = uiState != baseline

    private var prefilled = false

    /** A new tryst begun from a calendar day starts on that day (QOL-8). No-op when editing or when already applied. */
    fun prefillNewDate(iso: String?) {
        if (prefilled || iso == null || loadedId != null) return
        val day = runCatching { java.time.LocalDate.parse(iso) }.getOrNull() ?: return
        prefilled = true
        uiState = uiState.copy(startAt = app.tryst.ui.history.NewTrystStart.forDay(day, System.currentTimeMillis()))
        baseline = uiState // choosing the day is not an edit, so leaving straight away should not ask to discard
    }

    @Suppress("CyclomaticComplexMethod") // straight-line field mapping from the loaded entity.
    fun load(encounterId: String?) {
        if (encounterId == null || loadedId == encounterId) return
        viewModelScope.launch {
            val details = encounters.get(encounterId) ?: return@launch
            val e = details.encounter
            loadedId = encounterId
            createdAt = e.createdAt
            uiState = EncounterEditUiState(
                startAt = e.startAt,
                durationText = e.durationMin?.toString() ?: "",
                rating = e.satisfactionRating,
                mood = e.mood,
                initiator = e.initiator,
                protection = e.protectionUsed,
                orgasmCountSelf = e.orgasmCountSelf ?: 0,
                ejaculations = e.ejaculationLocations ?: emptyMap(),
                partnerOrgasms = e.partnerOrgasms ?: emptyMap(),
                orgasmTypes = e.orgasmTypes ?: emptyMap(),
                partnerFinishes = e.partnerFinishes ?: emptyMap(),
                practicesPerformed = e.practicesPerformed ?: emptySet(),
                practicesReceived = e.practicesReceived ?: emptySet(),
                selectedPositionIds = e.positions ?: emptySet(),
                kinks = e.kinks ?: emptySet(),
                contexts = e.contexts ?: emptySet(),
                occasions = e.occasions ?: emptySet(),
                toys = e.toys ?: emptySet(),
                note = e.note ?: "",
                selectedPartnerIds = details.partners.map { it.id }.toSet(),
                existingPhotos = details.media,
                isEditing = true,
            )
            baseline = uiState
        }
    }

    fun setStartAt(value: Long) {
        uiState = uiState.copy(startAt = value)
    }
    fun setDuration(text: String) {
        uiState = uiState.copy(durationText = text.filter(Char::isDigit))
    }
    fun setRating(value: Int?) {
        uiState = uiState.copy(rating = value)
    }
    fun setMood(value: Mood?) {
        uiState = uiState.copy(mood = value)
    }
    fun setInitiator(value: Initiator?) {
        uiState = uiState.copy(initiator = value)
    }
    fun setNote(value: String) {
        uiState = uiState.copy(note = value)
    }

    fun addPhoto(uri: Uri) {
        val mime = context.contentResolver.getType(uri) ?: "image/*"
        uiState = uiState.copy(pendingPhotos = uiState.pendingPhotos + PendingPhoto(uri, mime))
    }

    /** Stage a batch of picked URIs at once — the multi-picker's landing path. */
    fun addPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val added = uris.map { uri -> PendingPhoto(uri, context.contentResolver.getType(uri) ?: "image/*") }
        uiState = uiState.copy(pendingPhotos = uiState.pendingPhotos + added)
    }

    /** From the in-app camera: [file] is the plaintext capture in cache, deleted once encrypted. */
    fun addCapturedPhoto(uri: Uri, file: File) {
        uiState = uiState.copy(pendingPhotos = uiState.pendingPhotos + PendingPhoto(uri, "image/jpeg", file))
    }

    fun removePending(photo: PendingPhoto) {
        uiState = uiState.copy(pendingPhotos = uiState.pendingPhotos - photo)
        photo.tempFile?.delete()
    }

    fun removeExisting(media: MediaEntity) {
        uiState = uiState.copy(existingPhotos = uiState.existingPhotos - media)
        removedExisting += media
    }

    suspend fun decodeExisting(media: MediaEntity, reqPx: Int): ImageBitmap? = MediaImages.decodeSampled(reqPx) { runCatching { encounters.openMedia(media) }.getOrNull() }

    suspend fun decodePending(uri: Uri, reqPx: Int): ImageBitmap? = MediaImages.decodeSampled(reqPx) { context.contentResolver.openInputStream(uri) }

    fun togglePartner(id: String) {
        uiState = if (id in uiState.selectedPartnerIds) {
            uiState.copy(
                selectedPartnerIds = uiState.selectedPartnerIds - id,
                partnerOrgasms = uiState.partnerOrgasms - id, // drop orgasm count for a de-selected partner
                orgasmTypes = uiState.orgasmTypes - id,
                partnerFinishes = uiState.partnerFinishes - id,
            )
        } else {
            uiState.copy(selectedPartnerIds = uiState.selectedPartnerIds + id)
        }
    }

    /** Sets how many times the user came; trims ejaculation rows beyond the new count. */
    fun setSelfOrgasms(count: Int) {
        uiState = uiState.copy(
            orgasmCountSelf = count,
            ejaculations = uiState.ejaculations.filterKeys { it < count },
            orgasmTypes = uiState.orgasmTypes.trimmed(EncounterEntity.SELF_KEY, count),
        )
    }

    fun toggleEjaculation(index: Int, id: String) {
        val current = uiState.ejaculations[index] ?: emptySet()
        val updated = if (id in current) current - id else current + id
        uiState = uiState.copy(ejaculations = uiState.ejaculations + (index to updated))
    }

    fun setPartnerOrgasms(id: String, count: Int) {
        uiState = uiState.copy(
            partnerOrgasms = if (count <= 0) uiState.partnerOrgasms - id else uiState.partnerOrgasms + (id to count),
            orgasmTypes = uiState.orgasmTypes.trimmed(id, count),
            partnerFinishes = uiState.partnerFinishes.trimmed(id, count),
        )
    }

    // --- Orgasm details (ORG-1, 0.7.7, D-76) ---
    // Keys are EncounterEntity.SELF_KEY for you, or a partner id.

    /** Toggles an orgasm type on one person's orgasm. */
    fun toggleOrgasmType(person: String, index: Int, id: String) {
        uiState = uiState.copy(orgasmTypes = uiState.orgasmTypes.toggled(person, index, id))
    }

    /** Adds a new orgasm type and selects it on that orgasm. */
    fun addOrgasmType(person: String, index: Int, label: String) = viewModelScope.launch {
        val id = orgasmTypeRepository.add(label) ?: return@launch
        uiState = uiState.copy(orgasmTypes = uiState.orgasmTypes.toggled(person, index, "custom:$id"))
    }

    /** Toggles a finish location on one of a partner's orgasms. */
    fun togglePartnerFinish(partnerId: String, index: Int, id: String) {
        uiState = uiState.copy(partnerFinishes = uiState.partnerFinishes.toggled(partnerId, index, id))
    }

    /** Adds a finish location and selects it on one of a partner's orgasms. */
    fun addPartnerFinish(partnerId: String, index: Int, label: String) = viewModelScope.launch {
        val id = ejaculationLocations.addCustom(label) ?: return@launch
        uiState = uiState.copy(partnerFinishes = uiState.partnerFinishes.toggled(partnerId, index, "custom:$id"))
    }

    private fun Map<String, Map<Int, Set<String>>>.toggled(person: String, index: Int, id: String): Map<String, Map<Int, Set<String>>> {
        val perOrgasm = this[person].orEmpty()
        val current = perOrgasm[index].orEmpty()
        return this + (person to (perOrgasm + (index to if (id in current) current - id else current + id)))
    }

    /** Drops [person]'s details for orgasms at or past [count]. */
    private fun Map<String, Map<Int, Set<String>>>.trimmed(person: String, count: Int): Map<String, Map<Int, Set<String>>> {
        val kept = this[person].orEmpty().filterKeys { it < count }
        return if (kept.isEmpty()) this - person else this + (person to kept)
    }

    fun toggleProtection(value: Protection) {
        uiState = uiState.copy(protection = uiState.protection.toggle(value))
    }

    fun togglePerformed(id: String) {
        uiState = uiState.copy(practicesPerformed = uiState.practicesPerformed.toggle(id))
    }

    fun toggleReceived(id: String) {
        uiState = uiState.copy(practicesReceived = uiState.practicesReceived.toggle(id))
    }

    fun togglePosition(id: String) {
        uiState = uiState.copy(selectedPositionIds = uiState.selectedPositionIds.toggle(id))
    }

    fun toggleKink(id: String) {
        uiState = uiState.copy(kinks = uiState.kinks.toggle(id))
    }

    fun toggleContext(value: Place) {
        uiState = uiState.copy(contexts = uiState.contexts.toggle(value))
    }

    fun toggleOccasion(id: String) {
        uiState = uiState.copy(occasions = uiState.occasions.toggle(id))
    }

    fun toggleToy(value: String) {
        uiState = uiState.copy(toys = uiState.toys.toggle(value))
    }

    // --- Inline "+ New" from the More… sheet (adds to the catalog AND selects for this tryst). ---
    // The repo returns a raw UUID; encounters store `custom:<uuid>`, so we prefix before adding to
    // the selection set. The catalog StateFlow updates a moment later and the newly-selected chip
    // renders normally in the next composition.

    fun addCustomActAsPerformed(label: String) = viewModelScope.launch {
        val id = acts.addCustom(label) ?: return@launch
        uiState = uiState.copy(practicesPerformed = uiState.practicesPerformed + "custom:$id")
    }

    fun addCustomActAsReceived(label: String) = viewModelScope.launch {
        val id = acts.addCustom(label) ?: return@launch
        uiState = uiState.copy(practicesReceived = uiState.practicesReceived + "custom:$id")
    }

    fun addCustomPosition(label: String) = viewModelScope.launch {
        val id = positions.addCustom(label) ?: return@launch
        uiState = uiState.copy(selectedPositionIds = uiState.selectedPositionIds + "custom:$id")
    }

    fun addCustomKink(label: String) = viewModelScope.launch {
        val id = kinks.addCustom(label) ?: return@launch
        uiState = uiState.copy(kinks = uiState.kinks + "custom:$id")
    }

    fun addCustomToy(label: String) = viewModelScope.launch {
        val id = toys.addCustom(label) ?: return@launch
        uiState = uiState.copy(toys = uiState.toys + "custom:$id")
    }

    fun addCustomOccasion(label: String) = viewModelScope.launch {
        val id = occasions.addCustom(label) ?: return@launch
        uiState = uiState.copy(occasions = uiState.occasions + "custom:$id")
    }

    /** Adds a finish location and selects it for the given self-orgasm index. */
    fun addCustomEjaculation(orgasmIndex: Int, label: String) = viewModelScope.launch {
        val id = ejaculationLocations.addCustom(label) ?: return@launch
        val current = uiState.ejaculations[orgasmIndex] ?: emptySet()
        uiState = uiState.copy(ejaculations = uiState.ejaculations + (orgasmIndex to (current + "custom:$id")))
    }

    @Suppress("LongMethod") // one straight-line save: entity, then the gated write and photo attach.
    fun save(onDone: () -> Unit) {
        val s = uiState
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val id = loadedId ?: UUID.randomUUID().toString()
            // Solo (no partner) hides the "who initiated" / "acts received" fields in the editor —
            // drop their values so a solo row never carries stale partner-only data.
            val solo = s.solo
            val entity = EncounterEntity(
                id = id,
                startAt = s.startAt,
                durationMin = s.durationText.toIntOrNull(),
                note = s.note.ifBlank { null },
                satisfactionRating = s.rating,
                orgasm = null,
                mood = s.mood,
                initiator = if (solo) null else s.initiator,
                protectionUsed = s.protection,
                orgasmCountSelf = s.orgasmCountSelf,
                orgasmCountPartner = null,
                ejaculationLocations = s.ejaculations.filterValues { it.isNotEmpty() }.ifEmpty { null },
                practicesPerformed = s.practicesPerformed,
                practicesReceived = if (solo) emptySet() else s.practicesReceived,
                positions = s.selectedPositionIds,
                kinks = s.kinks,
                contexts = s.contexts,
                occasions = s.occasions,
                partnerOrgasms = s.partnerOrgasms.ifEmpty { null },
                orgasmTypes = s.orgasmTypes.cleaned(),
                partnerFinishes = s.partnerFinishes.cleaned(),
                toys = s.toys,
                locationId = null,
                createdAt = if (s.isEditing) createdAt else now,
                updatedAt = now,
            )
            // One unit of work: a lock asked for meanwhile waits for it, so a save is never left half-written (RV-R2).
            var failedPhotos = 0
            val finished = try {
                session.withSession {
                    encounters.save(entity, partnerIds = s.selectedPartnerIds.toList())
                    // Encrypt + attach newly-picked photos and remove any the user dropped (after the
                    // encounter row exists, so the media FK is satisfied).
                    withContext(Dispatchers.IO) {
                        s.pendingPhotos.forEach { photo ->
                            // A photo that cannot be read must not vanish silently: count it and tell the user after saving.
                            val attached = runCatching {
                                PhotoSource.open(context, photo.uri)?.use {
                                    encounters.attachMedia(id, photo.mimeType, it, now, originalName = PhotoSource.displayName(context, photo.uri))
                                }
                            }.getOrNull()
                            if (attached == null) failedPhotos++
                        }
                        removedExisting.forEach { encounters.deleteMedia(it) }
                        s.pendingPhotos.forEach { it.tempFile?.delete() } // remove plaintext camera temps
                    }
                }
                true
            } catch (_: SessionLockedException) {
                false // locked before it started; nothing was written
            }
            if (!finished) return@launch
            if (failedPhotos > 0) {
                android.widget.Toast.makeText(
                    context,
                    context.resources.getQuantityString(R.plurals.encounter_photos_failed, failedPhotos, failedPhotos),
                    android.widget.Toast.LENGTH_LONG,
                ).show()
            }
            onDone()
        }
    }

    override fun onCleared() {
        // Best-effort cleanup of any uncommitted camera temps (e.g. on Cancel / back).
        uiState.pendingPhotos.forEach { it.tempFile?.delete() }
    }

    fun delete(onDone: () -> Unit) {
        val id = loadedId ?: return onDone()
        viewModelScope.launch {
            val done = try {
                session.withSession { encounters.get(id)?.let { encounters.delete(it.encounter) } }
                true
            } catch (_: SessionLockedException) {
                false
            }
            if (done) onDone()
        }
    }
}

/** Add [value] to the set if absent, remove it if present. */
private fun <T> Set<T>.toggle(value: T): Set<T> = if (value in this) this - value else this + value

/** Empty sets and people dropped; null when nothing is left, so an untouched tryst stores NULL. */
private fun Map<String, Map<Int, Set<String>>>.cleaned(): Map<String, Map<Int, Set<String>>>? = mapValues { (_, m) -> m.filterValues { it.isNotEmpty() } }.filterValues { it.isNotEmpty() }.ifEmpty { null }

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣

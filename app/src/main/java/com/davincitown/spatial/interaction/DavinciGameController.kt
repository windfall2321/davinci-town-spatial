package com.davincitown.spatial.interaction

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.davincitown.spatial.audio.ProceduralAudioEngine
import com.davincitown.spatial.domain.ClueCard
import com.davincitown.spatial.domain.DavinciCatalog
import com.davincitown.spatial.domain.GamePhase
import com.davincitown.spatial.domain.GameProgress
import com.davincitown.spatial.domain.GameSettings
import com.davincitown.spatial.domain.OverlayTab
import com.davincitown.spatial.resources.SharedSceneResources
import com.davincitown.spatial.scene.ChapterBuilders
import com.davincitown.spatial.scene.ChapterHost
import com.davincitown.spatial.domain.TeleportNode
import com.davincitown.spatial.domain.explorationGuide
import com.davincitown.spatial.scene.ChapterRuntime
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.yield

data class SubtitleLine(
    val speaker: String,
    val text: String,
    val durationMs: Long,
    val action: (() -> Unit)? = null,
)

data class HotspotButtonItem(
    val id: String,
    val label: String,
)

data class GameUiState(
    val phase: GamePhase = GamePhase.MENU,
    val chapterIndex: Int = 0,
    val progressText: String = "线索 0/3",
    val subtitleSpeaker: String = "",
    val subtitleText: String = "",
    val clueCards: List<ClueCard> = emptyList(),
    val allEvidence: List<ClueCard> = emptyList(),
    val overlayOpen: Boolean = false,
    val overlayTab: OverlayTab = OverlayTab.EVIDENCE,
    val settings: GameSettings = GameSettings(),
    val progress: GameProgress = GameProgress(),
    val toastText: String = "",
    val tutorialHint: String = "",
    val hudExpanded: Boolean = false,
    val currentNodeId: String = "A",
    val availableNodes: List<TeleportNode> = emptyList(),
    val availableHotspots: List<HotspotButtonItem> = emptyList(),
) {
    val guide = explorationGuide(chapterIndex, currentNodeId, clueCards)
}

class DavinciGameController(
    private val context: Context,
) : ChapterHost {
    private val prefs = context.getSharedPreferences("davinci_town_spatial", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val sharedResources by lazy { SharedSceneResources(context) }

    override val audio = ProceduralAudioEngine()
    override val settings: GameSettings get() = uiState.settings

    var uiState by mutableStateOf(
        GameUiState(
            settings = loadSettings(),
            progress = loadProgress(),
        ),
    )
        private set

    var worldRoot: Entity? = null
        private set
    var activeRuntime: ChapterRuntime? = null
        private set

    private var isPreviewBackdrop = false
    private var extraYawDeg = 0f
    private var currentLiftY = 0f
    private var switchJob: Job? = null
    private var generation = 0
    private val subtitleQueue = ArrayDeque<SubtitleLine>()
    private var currentLine: SubtitleLine? = null
    private var subtitleJob: Job? = null
    private val delayedJobs = mutableListOf<Job>()
    private val chapterClueIds = mutableSetOf<String>()
    private var toastJob: Job? = null

    init {
        audio.setMasterVolume(uiState.settings.volume)
        audio.startBgm()
    }

    fun setHudExpanded(expanded: Boolean) {
        uiState = uiState.copy(hudExpanded = expanded)
    }

    // Menu preview and an immediate chapter selection can overlap while GLBs load.
    private val preloadMutex = Mutex()

    private suspend fun preloadSceneAssets() = preloadMutex.withLock {
        sharedResources.preloadPaintingBitmaps()
        sharedResources.preloadGlbModels()
    }

    fun bindWorldRoot(root: Entity) {
        worldRoot = root
        if (activeRuntime == null) {
            scope.launch {
                preloadSceneAssets()
                if (activeRuntime == null && worldRoot != null) {
                    previewPrologueBackdrop()
                }
            }
        }
    }

    private fun previewPrologueBackdrop() {
        val root = worldRoot ?: return
        val runtime = ChapterBuilders.build(sharedResources, 0, this)
        root.addChild(runtime.root)
        activeRuntime = runtime
        isPreviewBackdrop = true
        val firstNode = runtime.nodes.first()
        runtime.updateTeleportVisibility(firstNode.id)
        applyWorldRootForNode(firstNode.posX, firstNode.posZ, firstNode.lookX, firstNode.lookZ, 0f)
    }

    override fun isChapterUnlocked(chapterIndex: Int): Boolean {
        return DavinciCatalog.isChapterUnlocked(chapterIndex, uiState.progress, uiState.settings)
    }

    fun startChapter(chapterIndex: Int) {
        val root = worldRoot ?: return
        val k = chapterIndex.coerceIn(0, 6)
        switchJob?.cancel()
        // Immediately hide menu/overlay so input event returns right away (zero ANR)
        uiState = uiState.copy(phase = GamePhase.PLAYING, overlayOpen = false)
        switchJob = scope.launch {
            yield()
            preloadSceneAssets()
            cancelPendingTasks()
            chapterClueIds.clear()

            val runtime = if (k == 0 && isPreviewBackdrop && activeRuntime != null) {
                isPreviewBackdrop = false
                activeRuntime!!
            } else {
                isPreviewBackdrop = false
                activeRuntime?.destroy()
                activeRuntime = null
                ChapterBuilders.build(sharedResources, k, this@DavinciGameController).also { built ->
                    root.addChild(built.root)
                    activeRuntime = built
                }
            }

            if (k == 0) {
                DavinciCatalog.uncoverIndicesForCompletedChapters(uiState.progress.doneChapters).forEach { idx ->
                    runtime.onUncover(idx, 1f, true)
                }
            }

            val firstNode = runtime.nodes.first()
            extraYawDeg = 0f
            currentLiftY = 0f
            runtime.updateTeleportVisibility(firstNode.id)
            applyWorldRootForNode(firstNode.posX, firstNode.posZ, firstNode.lookX, firstNode.lookZ, 0f)

            uiState = uiState.copy(
                phase = GamePhase.PLAYING,
                chapterIndex = k,
                progressText = if (k == 6) "圆盘 0/6" else "线索 0/3",
                subtitleSpeaker = "",
                subtitleText = "",
                tutorialHint = "",
                hudExpanded = false,
                clueCards = emptyList(),
                allEvidence = uiState.allEvidence.filter { it.chapterIndex != k },
                overlayOpen = false,
                currentNodeId = firstNode.id,
                availableNodes = runtime.nodes,
                availableHotspots = runtime.hotspots.map { HotspotButtonItem(it.id, it.label) },
            )

            runtime.onBegin()
        }
    }

    fun startTutorial() {
        startChapter(0)
    }

    fun continueOrStart() {
        val next = DavinciCatalog.nextUnfinishedChapter(uiState.progress)
        val target = if (uiState.progress.doneChapters.isNotEmpty() && isChapterUnlocked(next)) next else 0
        startChapter(target)
    }

    fun restartFromPrologue() {
        resetProgress(showToast = false)
        startChapter(0)
    }

    fun teleportTo(nodeId: String) {
        val runtime = activeRuntime ?: return
        if (runtime.currentNodeId == nodeId) return
        val node = runtime.nodes.firstOrNull { it.id == nodeId } ?: return
        extraYawDeg = 0f
        currentLiftY = 0f
        runtime.updateTeleportVisibility(node.id)
        applyWorldRootForNode(node.posX, node.posZ, node.lookX, node.lookZ, 0f)
        uiState = uiState.copy(currentNodeId = node.id)
        runtime.onNodeArrived(node.id)
    }

    fun faceDestination() {
        val runtime = activeRuntime ?: return
        val node = runtime.nodes.firstOrNull { it.id == runtime.currentNodeId } ?: return
        val destination = runtime.nodes.firstOrNull { it.id == uiState.guide.target } ?: return
        val initial = DavinciCatalog.computeInverseWorldRootTransform(node.posX, node.posZ, node.lookX, node.lookZ)
        val desired = DavinciCatalog.computeInverseWorldRootTransform(node.posX, node.posZ, destination.posX, destination.posZ)
        extraYawDeg = initial.yawDeg - desired.yawDeg
        applyWorldRootForNode(node.posX, node.posZ, node.lookX, node.lookZ, currentLiftY)
    }

    /** Comfort VR snap-turn: +deltaDeg turns view left, -deltaDeg turns view right. */
    fun snapTurn(deltaDeg: Float) {
        val runtime = activeRuntime ?: return
        val node = runtime.nodes.firstOrNull { it.id == runtime.currentNodeId } ?: return
        extraYawDeg = (extraYawDeg + deltaDeg) % 360f
        applyWorldRootForNode(node.posX, node.posZ, node.lookX, node.lookZ, currentLiftY)
    }

    fun triggerHotspot(hotspotId: String) {
        val runtime = activeRuntime ?: return
        runtime.onHotspot(hotspotId)
    }

    fun handleEntityTap(entity: Entity?) {
        if (uiState.phase != GamePhase.PLAYING || uiState.overlayOpen) return
        val target = entity ?: return
        val runtime = activeRuntime ?: return
        val hotspotId = runtime.lookupHotspotId(target)
        if (hotspotId != null) {
            triggerHotspot(hotspotId)
            return
        }
        val nodeId = runtime.lookupNodeId(target)
        if (nodeId != null) {
            teleportTo(nodeId)
        }
    }

    override fun say(speaker: String, text: String, durationMs: Long, action: (() -> Unit)?) {
        subtitleQueue.addLast(SubtitleLine(speaker, text, durationMs, action))
        if (currentLine == null) advanceSubtitle()
    }

    fun advanceSubtitle() {
        subtitleJob?.cancel()
        val line = if (subtitleQueue.isEmpty()) null else subtitleQueue.removeFirst()
        currentLine = line
        uiState = uiState.copy(subtitleSpeaker = line?.speaker.orEmpty(), subtitleText = line?.text.orEmpty())
        line?.action?.invoke()
        if (currentLine === line) scheduleSubtitle()
    }

    fun cycleSubtitleMode() {
        val speed = when (uiState.settings.subtitleSpeed) {
            0f -> 1f
            1f -> 1.5f
            1.5f -> 2f
            else -> 0f
        }
        updateSettings { it.copy(subtitleSpeed = speed) }
        scheduleSubtitle()
    }

    private fun scheduleSubtitle() {
        subtitleJob?.cancel()
        val line = currentLine ?: return
        val speed = uiState.settings.subtitleSpeed
        if (!uiState.overlayOpen && speed > 0f) subtitleJob = scope.launch {
            delay((line.durationMs / speed).toLong().coerceAtLeast(400L))
            if (currentLine === line) advanceSubtitle()
        }
    }

    override fun collectClue(id: String, title: String, body: String, mirrorText: String?): Boolean {
        val key = "${uiState.chapterIndex}:$id"
        if (!chapterClueIds.add(key)) return false
        val card = ClueCard(uiState.chapterIndex, id, title, body, mirrorText)
        val newCards = uiState.clueCards + card
        val newAll = uiState.allEvidence + card
        val count = chapterClueIds.size
        uiState = uiState.copy(
            clueCards = newCards,
            allEvidence = newAll,
            progressText = "线索 $count/3",
        )
        if (count == 3) {
            val gen = generation
            scheduleDelayed(100L) {
                if (gen == generation) {
                    activeRuntime?.onFinale?.invoke()
                }
            }
        }
        return true
    }

    override fun addMirrorCard(title: String, mirrorText: String) {
        val card = ClueCard(uiState.chapterIndex, "mirror_${uiState.chapterIndex}", title, "", mirrorText)
        uiState = uiState.copy(clueCards = uiState.clueCards + card)
    }

    override fun setProgressText(text: String) {
        uiState = uiState.copy(progressText = text)
    }


    override fun completeChapter(chapterIndex: Int) {
        if (chapterIndex != uiState.chapterIndex) return
        val updatedDone = uiState.progress.doneChapters + chapterIndex
        val newProgress = GameProgress(updatedDone)
        saveProgress(newProgress)
        if (chapterIndex == 6) {
            uiState = uiState.copy(progress = newProgress, phase = GamePhase.END_SCREEN)
        } else {
            val disc = DavinciCatalog.DISCS[chapterIndex]
            val discCard = ClueCard(
                chapterIndex,
                "disc_$chapterIndex",
                "圆盘 ${chapterIndex + 1} · 「${disc.glyph}」",
                "指针指向${disc.directionLabel}（${disc.targetAngleDeg}°）",
            )
            uiState = uiState.copy(
                progress = newProgress,
                clueCards = uiState.clueCards + discCard,
                phase = GamePhase.CHAPTER_COMPLETE,
            )
        }
    }

    fun dismissCompleteDialog() {
        uiState = uiState.copy(phase = GamePhase.PLAYING)
    }

    override fun requestChapterSwitch(chapterIndex: Int) {
        startChapter(chapterIndex)
    }

    override fun setCameraLift(liftY: Float) {
        val runtime = activeRuntime ?: return
        val node = runtime.nodes.firstOrNull { it.id == runtime.currentNodeId } ?: return
        val appliedLift = if (uiState.settings.comfortMode) 0f else liftY
        currentLiftY = appliedLift
        applyWorldRootForNode(node.posX, node.posZ, node.lookX, node.lookZ, appliedLift)
    }

    override fun scheduleDelayed(delayMs: Long, block: () -> Unit) {
        val gen = generation
        val job = scope.launch {
            delay(delayMs)
            if (gen == generation) block()
        }
        delayedJobs.add(job)
    }

    fun openOverlay(tab: OverlayTab) {
        subtitleJob?.cancel()
        uiState = uiState.copy(overlayOpen = true, overlayTab = tab)
    }

    fun closeOverlay() {
        uiState = uiState.copy(overlayOpen = false)
        scheduleSubtitle()
    }

    fun updateSettings(transform: (GameSettings) -> GameSettings) {
        val updated = transform(uiState.settings)
        audio.setMasterVolume(updated.volume)
        saveSettings(updated)
        uiState = uiState.copy(settings = updated)
    }

    fun resetProgress(showToast: Boolean = true) {
        val empty = GameProgress(emptySet())
        saveProgress(empty)
        uiState = uiState.copy(progress = empty)
        if (showToast) showToast("进度已清除")
    }

    fun showToast(message: String) {
        toastJob?.cancel()
        uiState = uiState.copy(toastText = message)
        toastJob = scope.launch {
            delay(2400L)
            uiState = uiState.copy(toastText = "")
        }
    }

    private fun applyWorldRootForNode(posX: Float, posZ: Float, lookX: Float, lookZ: Float, liftY: Float) {
        val root = worldRoot ?: return
        val (clampedX, clampedZ) = when (activeRuntime?.chapterIndex) {
            2 -> posX.coerceIn(-8.0f, 8.0f) to posZ.coerceIn(-9.5f, 13.8f)
            3 -> posX.coerceIn(-8.0f, 8.0f) to posZ.coerceIn(-10.0f, 10.0f)
            4 -> posX.coerceIn(-8.0f, 8.0f) to posZ.coerceIn(-13.8f, 11.8f)
            else -> posX to posZ
        }
        val clampedLiftY = liftY.coerceAtLeast(0f)
        activeRuntime?.helper?.centerSky(Vector3(clampedX, clampedLiftY + 1.6f, clampedZ))
        val inv = DavinciCatalog.computeInverseWorldRootTransform(clampedX, clampedZ, lookX, lookZ, clampedLiftY, extraYawDeg)
        root.components[TransformComponent::class.java]?.apply {
            setPosition(Vector3(inv.posX, inv.posY, inv.posZ))
            setEulerAngles(EulerAngles(0f, inv.yawDeg, 0f))
        }
    }

    private fun cancelPendingTasks() {
        generation++
        subtitleQueue.clear()
        currentLine = null
        subtitleJob?.cancel()
        subtitleJob = null
        delayedJobs.forEach { it.cancel() }
        delayedJobs.clear()
    }

    private fun loadSettings(): GameSettings {
        return GameSettings(
            volume = prefs.getFloat("vol", 0.8f),
            subtitleSpeed = prefs.getFloat("subtitlePlaybackRate", 0f),
            fontSizeSp = prefs.getFloat("fs", 19f),
            comfortMode = prefs.getBoolean("comfort", false),
            tutorialFocus = prefs.getBoolean("tutorialFocus", true),
            showHints = prefs.getBoolean("hint", true),
            unlockAll = prefs.getBoolean("unlock", false),
        )
    }

    private fun saveSettings(s: GameSettings) {
        prefs.edit()
            .putFloat("vol", s.volume)
            .putFloat("subtitlePlaybackRate", s.subtitleSpeed)
            .putFloat("fs", s.fontSizeSp)
            .putBoolean("comfort", s.comfortMode)
            .putBoolean("tutorialFocus", s.tutorialFocus)
            .putBoolean("hint", s.showHints)
            .putBoolean("unlock", s.unlockAll)
            .apply()
    }

    private fun loadProgress(): GameProgress {
        val raw = prefs.getString("done", "") ?: ""
        val done = raw.split(",").mapNotNull { it.toIntOrNull() }.toSet()
        return GameProgress(done)
    }

    private fun saveProgress(p: GameProgress) {
        prefs.edit()
            .putString("done", p.doneChapters.sorted().joinToString(","))
            .apply()
    }

    fun dispose() {
        switchJob?.cancel()
        cancelPendingTasks()
        toastJob?.cancel()
        activeRuntime?.destroy()
        activeRuntime = null
        sharedResources.release()
        audio.release()
        scope.cancel()
    }
}

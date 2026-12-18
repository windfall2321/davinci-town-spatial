package com.davincitown.spatial.scene

import com.davincitown.spatial.resources.marbleStep
import com.davincitown.spatial.resources.ridge
import com.davincitown.spatial.resources.surface
import com.davincitown.spatial.resources.tufts
import android.content.Context
import com.davincitown.spatial.audio.ProceduralAudioEngine
import com.davincitown.spatial.domain.DavinciCatalog
import com.davincitown.spatial.domain.DiscPuzzleState
import com.davincitown.spatial.domain.GameSettings
import com.davincitown.spatial.domain.TeleportNode
import com.davincitown.spatial.resources.HotspotEntry
import com.davincitown.spatial.resources.SceneBuildHelper
import com.davincitown.spatial.resources.SharedSceneResources
import com.davincitown.spatial.resources.TeleportRingEntry
import com.pico.spatial.core.ecs.DirectionalLightComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.PointLightComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

interface ChapterHost {
    val settings: GameSettings
    val audio: ProceduralAudioEngine
    fun isChapterUnlocked(chapterIndex: Int): Boolean
    fun say(speaker: String, text: String, durationMs: Long = 2900L, action: (() -> Unit)? = null)
    fun collectClue(id: String, title: String, body: String, mirrorText: String? = null): Boolean
    fun addMirrorCard(title: String, mirrorText: String)
    fun setProgressText(text: String)
    fun completeChapter(chapterIndex: Int)
    fun requestChapterSwitch(chapterIndex: Int)
    fun setCameraLift(liftY: Float)
    fun scheduleDelayed(delayMs: Long, block: () -> Unit)
}

class ChapterRuntime(
    val chapterIndex: Int,
    val root: Entity,
    val cecco: Entity,
    val helper: SceneBuildHelper,
    val nodes: List<TeleportNode>,
    val onBegin: () -> Unit,
    val onHotspot: (String) -> Unit,
    val onNodeArrived: (String) -> Unit,
    val onFinale: () -> Unit,
    val onTick: (dt: Float, elapsed: Float) -> Unit,
    val onUncover: (index: Int, targetK: Float, instant: Boolean) -> Unit = { _, _, _ -> },
) {
    var currentNodeId: String = nodes.first().id
    val hotspots: List<HotspotEntry> get() = helper.hotspots
    val teleportRings: List<TeleportRingEntry> get() = helper.teleportRings

    fun lookupHotspotId(entity: Entity): String? = helper.entityToHotspotId[entity]
    fun lookupNodeId(entity: Entity): String? = helper.entityToNodeId[entity]

    fun updateTeleportVisibility(activeNodeId: String) {
        currentNodeId = activeNodeId
        teleportRings.forEach { entry ->
            val visible = entry.node.id != activeNodeId
            entry.ringEntity.enabled = visible
            entry.hitEntity.enabled = visible
        }
    }

    fun destroy() {
        helper.closeDynamicTextures()
        runCatching { root.destroy(true) }
    }
}

object ChapterBuilders {
    private const val OAK = "#7A6045"

    fun build(shared: SharedSceneResources, chapterIndex: Int, host: ChapterHost): ChapterRuntime {
        val root = Entity()
        val h = SceneBuildHelper(shared, root)
        addChapterBaseLighting(h, chapterIndex)
        return when (chapterIndex) {
            0 -> buildChapter0(h, host)
            1 -> buildChapter1(h, host)
            2 -> buildChapter2(h, host)
            3 -> buildChapter3(h, host)
            4 -> buildChapter4(h, host)
            5 -> buildChapter5(h, host)
            else -> buildChapter6(h, host)
        }
    }

    private fun SceneBuildHelper.shadow(x: Float, y: Float, z: Float, width: Float, depth: Float) {
        plane(width, depth, environment.material("shadow"), x, y, z, rotDegX = -90f)
    }

    private fun SceneBuildHelper.exhibit(
        name: String, scale: Float, parent: Entity, y: Float = 0f,
        yaw: Float = 0f, x: Float = 0f, z: Float = 0f,
        dimensions: Vector3 = Vector3(scale, scale, scale),
    ) {
        val model = environment.loadModel(name)
        model.components[TransformComponent::class.java]?.apply {
            setScaleVector(dimensions)
            setPosition(Vector3(x, y, z))
            setEulerAngles(EulerAngles(0f, yaw, 0f))
        }
        parent.addChild(model)
    }

    private fun addChapterBaseLighting(h: SceneBuildHelper, chapterIndex: Int) {
        // Bright Tuscan PBR lighting rig (sun + cool sky fill + warm ground bounce)
        val sunIntensity = when (chapterIndex) {
            2 -> 2.1f
            6 -> 1.8f
            3, 4 -> 2.6f
            5 -> 3.1f
            else -> 3.4f
        }
        val sun = Entity().apply {
            components.set(DirectionalLightComponent(Color4(1.0f, 0.95f, 0.84f, 1f), sunIntensity, false))
            components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(-48f, -35f, 0f))
            h.root.addChild(this)
        }
        val skyFill = Entity().apply {
            components.set(DirectionalLightComponent(Color4(0.84f, 0.90f, 0.98f, 1f), sunIntensity * 0.52f, false))
            components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(-32f, 145f, 0f))
            h.root.addChild(this)
        }
        val warmBounce = Entity().apply {
            components.set(DirectionalLightComponent(Color4(0.96f, 0.88f, 0.74f, 1f), sunIntensity * 0.38f, false))
            components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(35f, 45f, 0f))
            h.root.addChild(this)
        }
        // Sky dome matching chapter atmosphere so Stage has a complete Tuscan backdrop
        val skyHex = DavinciCatalog.CHAPTERS.getOrNull(chapterIndex)?.bgHex ?: "#B7C6D2"
        h.skyDome(skyHex, chapterIndex in listOf(0, 1, 5))
        sun.enabled = true
        skyFill.enabled = true
        warmBounce.enabled = true
    }

    // ==================== CHAPTER 0: PROLOGUE ====================
    private fun buildChapter0(h: SceneBuildHelper, host: ChapterHost): ChapterRuntime {
        var swing = 0f
        val seen = mutableSetOf<String>()

        // Ground & river & bridge
        h.box(80f, 0.2f, 80f, "#CDC2A8", 0f, -0.1f, 0f)
        h.surface("stone_floor", 80f, 80f, 0.006f)
        h.surface("grass", 9f, 32f, 0.015f, -10f, -6f)
        h.surface("grass", 6f, 12f, 0.015f, 8f, 10f)
        h.tufts(0.015f, -8f to 3f, -7f to -4f, -9f to 6f, 7f to 7f, 8f to 9f)
        h.plane(5f, 80f, h.pbr("#9DB3C9", 0.4f, doubleSided = true), -18f, 0.03f, 0f, rotDegX = -90f)
        h.box(7f, 0.35f, 2.6f, "#CDC2A8", -18f, 0.7f, 10f)
        h.box(7f, 0.7f, 0.3f, "#CDC2A8", -18f, 1.2f, 8.8f)
        h.box(7f, 0.7f, 0.3f, "#CDC2A8", -18f, 1.2f, 11.2f)

        // Bell tower
        h.box(4f, 12f, 4f, "#D6CCB4", 0f, 6f, -12f)
        h.cone(3.0f, 2.6f, "#A9795E", 0f, 13.3f, -12f, rotDegY = 45f)
        h.box(2.2f, 2.6f, 0.15f, "#2E2620", 0f, 10f, -9.95f)
        val bell = h.group(0f, 10.9f, -9.8f)
        h.cylinder(0.45f, 0.9f, "#8A6A4A", 0f, -0.45f, 0f, bell)
        h.tutorialRope = h.cylinder(0.05f, 7f, OAK, 0f, 7.2f, -9.8f)

        // M10 niche
        h.box(1.8f, 2f, 0.12f, "#2E2620", 0f, 1.8f, -9.93f)
        val m10 = h.group(0f, 1.8f, -9.8f)
        if (h.addGlbProp("M10", 0f, 0f, 0.18f, 1.85f, 1.85f, 1.85f, rotDegY = -90f, parent = m10) == null) {
            listOf(-0.5f to 5f, 0f to -17f, 0.5f to 0f).forEach { (x, deg) ->
                h.box(0.04f, 1.3f, 0.04f, OAK, x, 0f, 0f, m10, rotDegZ = deg)
                listOf(0.55f, -0.55f).forEach { y ->
                    h.cylinder(0.2f, 0.04f, OAK, x, y, 0f, m10, rotDegX = 90f)
                }
            }
            h.cylinder(0.14f, 0.2f, "#8A6A4A", 0f, -0.8f, 0f, m10)
        }

        // Fountain & trees & hills
        val fountain = h.group(-3.5f, 0f, 3f)
        h.shadow(-3.5f, 0.012f, 3f, 4.5f, 4.5f)
        h.marbleStep(1.65f, 0.5f, 0f, fountain)
        h.cylinder(1.4f, 0.04f, "#9DB3C9", 0f, 0.52f, 0f, fountain)
        h.cylinder(0.2f, 1.3f, "#CDC2A8", 0f, 0.9f, 0f, fountain)
        h.cylinder(0.42f, 0.2f, "#CDC2A8", 0f, 1.6f, 0f, fountain)
        listOf(-9f to -4f, 9f to -6f, -8f to 3f, 8f to 8f, -14f to -12f, 14f to -14f).forEach { (x, z) ->
            h.shadow(x, 0.019f, z, 4.5f, 3.8f)
            h.plant("P01_olive", x, 0.01f, z, 1f, x * 23f)
        }
        listOf(-6f to -9f, 6f to -10f).forEach { (x, z) ->
            h.plant("P02_cypress", x, 0.01f, z, 0.72f, z * 17f)
        }
        h.ridge(112f, 8f, "#96ABBC")
        h.ridge(87f, 3f, "#718C85")

        // Painting Gallery (+X)
        h.box(0.4f, 5f, 14f, "#D6CCB4", 23f, 2.5f, 0f)
        h.box(14f, 5f, 0.4f, "#D6CCB4", 16f, 2.5f, -7f)
        h.box(14f, 5f, 0.4f, "#D6CCB4", 16f, 2.5f, 7f)
        h.box(14.4f, 0.4f, 14.4f, "#A9795E", 16f, 5.2f, 0f)
        h.box(0.4f, 5f, 5f, "#D6CCB4", 9f, 2.5f, -4.5f)
        h.box(0.4f, 5f, 5f, "#D6CCB4", 9f, 2.5f, 4.5f)
        h.box(0.4f, 1.4f, 4f, "#D6CCB4", 9f, 4.3f, 0f)
        h.box(14f, 0.1f, 14f, "#8A7258", 16f, 0f, 0f)
        Entity().apply {
            components.set(PointLightComponent(Color4(0.95f, 0.89f, 0.76f, 1f), 0.9f, 22f))
            components[TransformComponent::class.java]?.setPosition(Vector3(16f, 4f, 0f))
            h.root.addChild(this)
        }

        val cloths = mutableListOf<Triple<Entity, Float, Float>>()
        val clothCurK = FloatArray(6) { 0f }
        val clothTargetK = FloatArray(6) { 0f }
        DavinciCatalog.GALLERY_KEYS.forEachIndexed { i, key ->
            val z = -5.5f + i * 2.2f
            val meta = DavinciCatalog.PAINTINGS[key]!!
            val ph = 1.7f
            val pw = ph * meta.aspect
            h.addFramedPainting(key, pw, ph, 22.78f, 2.5f, z, rotDegY = -90f)
            val c = h.plane(pw + 0.36f, ph + 0.36f, h.pbr("#B9B2A4", 1f, doubleSided = true), 22.62f, 2.5f, z, rotDegY = -90f)
            cloths.add(Triple(c, pw + 0.36f, ph + 0.36f))
        }

        // Manuscript desk
        h.box(0.9f, 0.9f, 0.6f, OAK, 18f, 0.45f, 0f)
        val msMeta = DavinciCatalog.PAINTINGS["ms"]!!
        h.plane(0.55f, 0.55f / msMeta.aspect, h.loadPaintingMaterial("ms"), 17.95f, 1.0f, 0f, rotDegX = -52f, rotDegY = -90f)

        val cecco = h.addCecco(2.4f, 5.8f)

        h.addHotspot("rope", "钟绳", 0f, 6.3f, -9.75f, 0.95f, labelOffsetY = -0.75f)
        h.addHotspot("case", "玻璃后的装置", 0f, 1.8f, -9.5f, 0.85f, labelOffsetY = 1.35f)
        h.addHotspot("page", "缺角手稿", 18f, 1.45f, 0f, 0.6f, labelOffsetY = 0.72f)
        DavinciCatalog.GALLERY_NAMES.forEachIndexed { i, name ->
            val chIdx = DavinciCatalog.GALLERY_CHAPTER_MAP[i]
            val label = if (host.isChapterUnlocked(chIdx)) "$name · 前往" else "蒙着灰布的画"
            h.addHotspot("pa$i", label, 22.45f, 2.5f, -5.5f + i * 2.2f, 0.9f, labelOffsetY = 1.45f)
        }

        val nodes = listOf(
            TeleportNode("A", 0f, 9f, 0f, -12f, 2.4f, 5.8f, label = "广场入口"),
            TeleportNode("B", 0f, -2f, 0f, -12f, 2.2f, -5f, label = "钟楼下"),
            TeleportNode("C", -11f, 9f, -18f, 10f, -9.6f, 8f, label = "石桥边"),
            TeleportNode("D", 14f, 0f, 23f, 0f, 16.4f, 2.4f, ringY = 0.05f, label = "挂画回廊"),
        )
        h.addTeleportNodes(nodes)

        fun ringBell() {
            host.audio.playBellChime()
            swing = 1f
        }

        fun applyCloth(i: Int, k: Float) {
            if (i !in cloths.indices) return
            val (c, cw, ch) = cloths[i]
            c.components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(22.64f, 2.5f - k * 1.2f, -5.5f + i * 2.2f))
                setScaleVector(Vector3(cw, ch * (1f - k * 0.7f).coerceAtLeast(0.05f), 1f))
            }
            c.enabled = k < 0.98f
        }

        return ChapterRuntime(
            chapterIndex = 0,
            root = h.root,
            cecco = cecco,
            helper = h,
            nodes = nodes,
            onBegin = {
                host.say("切科", "欢迎来到达芬奇镇新手教程！我是向导切科。", 3200L)
                host.say("切科", "看，前面是钟楼，右边是挂画回廊，左边是老石桥。", 3000L)
                host.say("旁白", "铛——", 1400L) { ringBell() }
                host.say("切科", "咦，钟自己响了！先点「钟楼下」路牌下的蓝色圆点，我们走近看看。", 4000L)
            },
            onHotspot = { id ->
                when (id) {
                    "rope" -> if (host.collectClue("rope", "证据 1 · 钟绳", "钟响时，钟绳纹丝不动。")) {
                        host.say("旁白", "钟绳垂在半空。没有人在拉。")
                        host.say("切科", "哎，别盯着看。它自己的事。", 2500L)
                    } else {
                        host.say("旁白", "绳子一动不动。")
                    }
                    "case" -> if (host.collectClue("case", "证据 2 · 钟楼壁龛", "玻璃后：三列长杆、六枚圆盘、一只小钟。")) {
                        host.say("旁白", "长杆斜着交错。圆盘停在奇怪的角度上。")
                        host.say("切科", "那是老物件，锁了好多年。", 2500L)
                        host.say("切科", "……具体多少年，我也说不清。", 2500L)
                    } else {
                        host.say("旁白", "圆盘一动不动。")
                    }
                    "page" -> if (host.collectClue("page", "证据 3 · 缺角手稿", "缺角处残留镜像字：", "钟")) {
                        host.say("旁白", "纸的一角被撕去。残留的镜像字，只读得出一个字。")
                        host.say("切科", "镜子里才读得顺……别问我怎么知道。", 2800L)
                    } else {
                        host.say("旁白", "只剩一个字：钟。")
                    }
                    else -> if (id.startsWith("pa")) {
                        val idx = id.removePrefix("pa").toIntOrNull()
                        if (idx != null && idx in DavinciCatalog.GALLERY_CHAPTER_MAP.indices) {
                            val targetCh = DavinciCatalog.GALLERY_CHAPTER_MAP[idx]
                            if (host.isChapterUnlocked(targetCh)) {
                                host.say("旁白", "灰布边缘，微微发亮。", 1400L) {
                                    host.requestChapterSwitch(targetCh)
                                }
                            } else {
                                host.say("旁白", "灰布盖得很紧。还不到时候。")
                            }
                        }
                    }
                }
            },
            onNodeArrived = { nodeId ->
                if (seen.add(nodeId)) {
                    when (nodeId) {
                        "B" -> host.say("切科", "很棒，成功传送到钟楼下了！抬头点点钟绳，再看看下面的壁龛。", 3200L)
                        "C" -> {
                            host.say("切科", "这桥比我爷爷还老。")
                            host.say("切科", "水往那边流——从山里来的。", 3000L)
                        }
                        "D" -> {
                            host.say("切科", "这是镇上的挂画回廊。六幅画，全盖着布。")
                            host.say("切科", "先看看中间桌上的缺角手稿吧。", 3000L)
                        }
                    }
                }
            },
            onFinale = {
                host.say("旁白", "新手教程完成！第一幅画的灰布，滑落了一截。", 2800L) {
                    clothTargetK[0] = 0.4f
                    ringBell()
                }
                host.say("切科", "想知道它为什么响？先去水边看看。", 3200L) {
                    host.completeChapter(0)
                }
            },
            onTick = { dt, elapsed ->
                swing *= 0.992f
                bell.components[TransformComponent::class.java]?.setEulerAngles(
                    EulerAngles(0f, 0f, sin(elapsed * 5f) * swing * 20f),
                )
                for (i in cloths.indices) {
                    if (abs(clothCurK[i] - clothTargetK[i]) > 0.005f) {
                        clothCurK[i] += (clothTargetK[i] - clothCurK[i]) * min(1f, dt * 1.8f)
                        applyCloth(i, clothCurK[i])
                    }
                }
            },
            onUncover = { index, targetK, instant ->
                if (index in cloths.indices) {
                    clothTargetK[index] = targetK
                    if (instant) {
                        clothCurK[index] = targetK
                        applyCloth(index, targetK)
                    }
                }
            },
        )
    }

    // ==================== CHAPTER 1: JUNIPER & WATER ====================
    private fun buildChapter1(h: SceneBuildHelper, host: ChapterHost): ChapterRuntime {
        val seen = mutableSetOf<String>()
        var pumpOn = false
        var fl = 0f
        var spinDeg = 0f

        h.box(120f, 0.05f, 120f, "#7A7E56", 0f, -0.02f, 0f)
        h.box(26f, 0.1f, 22f, "#CDC2A8", 0f, 0.03f, -1f)
        h.surface("grass", 120f, 120f, 0.012f)
        h.surface("stone_floor", 26f, 22f, 0.086f, z = -1f)
        for (side in listOf(-1f, 1f)) {
            h.surface("grass", 9f, 7f, 0.095f, side * 7.5f, -4f)
            h.surface("grass", 8f, 7f, 0.095f, side * 8f, 5f)
        }
        h.tufts(0.095f, -6f to 4f, 8f to 3f, -9f to -3f, 6f to -5f, 10f to 7f)
        h.plane(7f, 120f, h.pbr("#9DB3C9", 0.3f, 0.9f, true), 18f, 0.06f, 0f, rotDegX = -90f)
        h.ridge(112f, 8f, "#96ABBC")
        h.ridge(87f, 3f, "#718C85")

        // Gallery & Ginevra
        h.box(26f, 0.4f, 0.5f, "#D6CCB4", 0f, 4.4f, -11f)
        h.box(26f, 3.6f, 0.4f, "#D6CCB4", 0f, 1.8f, -11.4f)
        h.box(27f, 0.3f, 4f, "#A9795E", 0f, 4.8f, -9.2f)
        listOf(-12f, -7f, -2.5f, 2.5f, 7f, 12f).forEach { x ->
            h.cylinder(0.38f, 4.4f, "#CDC2A8", x, 2.2f, -9f)
            h.sphere(0.45f, "#CDC2A8", x, 4.5f, -9f)
        }
        val gi = DavinciCatalog.PAINTINGS["ginevra"]!!
        val gh = 1.6f
        val gw = gh * gi.aspect
        val ginevraFrame = h.addFramedPainting("ginevra", gw, gh, 0f, 2.2f, -11.08f, rotDegY = 0f)

        // Fountain
        h.shadow(-0.1f, 0.092f, 0f, 4.6f, 4.6f)
        h.marbleStep(1.65f, 0.5f, 0.05f, h.root)
        h.cylinder(0.2f, 1.3f, "#CDC2A8", 0f, 0.9f, 0f)
        h.cylinder(0.42f, 0.2f, "#CDC2A8", 0f, 1.6f, 0f)
        val fw = h.cylinder(1.4f, 0.04f, "#9DB3C9", 0f, 0.56f, 0f).apply {
            components[TransformComponent::class.java]?.setScaleVector(Vector3(0.014f, 0.04f, 0.014f))
        }
        val jet = h.cylinder(0.05f, 1f, "#B7C6D2", 0f, 2.1f, 0f).apply {
            components[TransformComponent::class.java]?.setScaleVector(Vector3(0.05f, 0.01f, 0.05f))
        }

        // Stone trough
        val tr = h.group(4.9f, 0.35f, 1.7f).apply {
            components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(0f, -22f, 0f))
        }
        h.box(0.5f, 0.12f, 8.4f, "#A9795E", 0f, 0f, 0f, tr)
        val tw = h.box(0.34f, 0.05f, 8.2f, "#9DB3C9", 0f, 0.06f, 0f, tr).apply {
            components[TransformComponent::class.java]?.setScaleVector(Vector3(0.34f, 0.05f, 0.08f))
        }

        // Screw pump M08
        val pump = h.group(9f, 0f, 4.5f)
        if (h.addGlbProp("M08", 0f, 1.15f, 0f, 3.45f, 3.45f, 3.45f, rotDegY = 0f, parent = pump) == null) {
            h.box(1.4f, 0.3f, 1.4f, OAK, 0f, 0.15f, 0f, pump)
            h.cylinder(0.28f, 3f, OAK, 0f, 1.4f, 0f, pump, rotDegZ = 28f)
            for (k in 0 until 7) {
                h.torus(0.3f, 0.04f, "#A9795E", -0.65f + k * 0.22f, 0.5f + k * 0.4f, 0f, pump, rotDegY = 90f, rotDegZ = 28f)
            }
        }
        val crank = h.group(0.95f, 2.05f, 0f, pump)
        h.box(0.06f, 0.06f, 0.7f, "#2E2620", 0f, 0.3f, 0f, crank)
        h.sphere(0.09f, OAK, 0f, 0.65f, 0.12f, crank)

        // Revolving bridge M13
        val bt = h.group(11f, 0f, -1.5f)
        h.box(1.6f, 0.8f, 0.9f, OAK, 0f, 0.4f, 0f, bt)
        if (h.addGlbProp("M13", 0f, 1.18f, 0f, 1.55f, 1.55f, 1.55f, rotDegY = 90f, parent = bt) == null) {
            h.box(1.3f, 0.05f, 0.3f, "#CDC2A8", 0f, 0.84f, 0f, bt)
            h.box(0.06f, 0.5f, 0.06f, OAK, -0.5f, 1.1f, 0f, bt)
            h.box(0.06f, 0.5f, 0.06f, OAK, 0.5f, 1.1f, 0f, bt)
        }
        h.box(0.28f, 0.04f, 0.1f, "#A9795E", 0f, 1.0f, 0.28f, bt, rotDegZ = -23f)

        // Juniper (5 clusters on shore, 4 in reflection)
        val branches = listOf(0f to 2.2f, 0.7f to 1.8f, -0.7f to 1.7f, 0.35f to 2.7f, -0.4f to 2.6f)
        branches.forEachIndexed { i, (offset, height) ->
            h.plant("P03_juniper", 13.6f + offset, 0.01f, -5f + (i % 2) * 0.6f, height * 0.7f, i * 71f)
        }
        val rf = h.group(15.4f, 0.09f, -5f)
        branches.take(4).forEach { (bx, by) ->
            h.sphere(0.5f, "#4A5538", by * 0.5f + 0.2f, 0f, bx * 0.8f, rf, opacity = 0.55f, scaleY = 0.06f)
        }

        // Olive & cypress trees
        listOf(-9f to -5f, 8f to -8f, -12f to 4f, -6f to 8f).forEach { (x, z) ->
            h.shadow(x, 0.101f, z, 4.5f, 3.8f)
            h.plant("P01_olive", x, 0.085f, z, 0.95f, z * 31f)
        }
        listOf(-14f to -8f, 14f to -9f, -4f to -12f).forEach { (x, z) ->
            h.plant("P02_cypress", x, 0.01f, z, 0.76f, x * 13f)
        }

        val cecco = h.addCecco(2.5f, 6f)
        h.addHotspot("crank", "转动曲柄", 9.95f, 2.5f, 4.62f, 0.75f, labelOffsetY = 0.85f)
        h.addHotspot("reflect", "水里的树", 15.4f, 0.35f, -5f, 1.2f, labelOffsetY = 0.75f)
        h.addHotspot("cloth", "桥上的布条", 11f, 1.0f, -1.2f, 0.6f, labelOffsetY = 0.95f)
        h.addHotspot(
            id = "art",
            label = "墙上的画",
            x = 0f,
            y = -0.20f,
            z = 0.20f,
            radius = 1.2f,
            parent = ginevraFrame,
            labelOffsetY = 1.48f,
            billboardLabel = false,
            entityName = "Clue_Marker_ginevra",
        )

        val nodes = listOf(
            TeleportNode("A", 0f, 9f, 0f, 0f, 2.5f, 6f, ringY = 0.086f, label = "庭院喷泉"),
            TeleportNode("B", 6f, 6f, 9f, 4.5f, 4.2f, 3.8f, ringY = 0.095f, label = "抽水机"),
            TeleportNode("C", 9.5f, -3.5f, 13.6f, -4f, 8.2f, -2.2f, ringY = 0.095f, label = "河岸刺柏"),
            TeleportNode("D", 0f, -5f, 0f, -11f, 2f, -6.5f, ringY = 0.086f, label = "回廊画作"),
        )
        h.addTeleportNodes(nodes)

        return ChapterRuntime(
            chapterIndex = 1,
            root = h.root,
            cecco = cecco,
            helper = h,
            nodes = nodes,
            onBegin = {
                host.say("切科", "这里是河边庭院，镇上最亮堂的地方！", 3200L)
                host.say("切科", "阳光，流水，还有一座喷泉。")
                host.say("切科", "咦？今天它怎么没出水？", 2800L)
                host.say("旁白", "喷泉没有接任何管道。顺着石槽看过去。", 4200L)
            },
            onHotspot = { id ->
                when (id) {
                    "crank" -> if (pumpOn) {
                        host.say("旁白", "水还在流。")
                    } else {
                        pumpOn = true
                        host.audio.playPumpChord()
                        host.collectClue("pump", "证据 1 · 没有管道的喷泉", "水是靠河边的螺旋抽水机，一圈圈提上来的。")
                        host.say("旁白", "曲柄转动。水沿着石槽，爬进了喷泉。")
                        host.say("切科", "你看，还真动了。", 2400L)
                        host.say("切科", "这机器，我爷爷的爷爷就在用。……大概。", 3000L)
                    }
                    "reflect" -> if (host.collectClue("reflect", "证据 2 · 水里的刺柏", "岸上的刺柏有五簇枝，倒影里只数得出四簇。")) {
                        host.say("旁白", "水面里的树，比岸上的少了一簇。")
                        host.say("切科", "水不会骗人。", 2200L)
                        host.say("切科", "那……是谁在骗人？", 2600L)
                    } else {
                        host.say("旁白", "四簇。数几遍都是四簇。")
                    }
                    "cloth" -> if (host.collectClue("cloth", "证据 3 · 旋转桥的布条", "布条上有字：", "先看")) {
                        host.say("旁白", "桥模型的拉绳上，绑着一条旧布。字是反的。")
                        host.say("切科", "镜子里才读得顺。……我说过吧？", 2800L)
                    } else {
                        host.say("旁白", "布条上，反着写的两个字：先看。")
                    }
                    "art" -> {
                        host.say("旁白", "画里的少女身后，是一整丛刺柏。")
                        host.say("切科", "刺柏，在咱们的话里和她的名字很像。", 3200L)
                        host.say("切科", "画家可喜欢这种小玩笑了。", 2600L)
                    }
                }
            },
            onNodeArrived = { nodeId ->
                if (seen.add(nodeId)) {
                    when (nodeId) {
                        "B" -> {
                            host.say("切科", "这台机器叫螺旋抽水机。")
                            host.say("切科", "别客气，转转曲柄。", 2600L)
                        }
                        "C" -> {
                            host.say("切科", "河边的风最舒服。")
                            host.say("切科", "你看那棵刺柏——数数它的枝。", 3000L)
                        }
                        "D" -> {
                            host.say("切科", "回廊里有幅画，画的是个姑娘。")
                            host.say("切科", "她身后那丛刺柏，可比她出名。", 3000L)
                        }
                    }
                }
            },
            onFinale = {
                host.say("旁白", "三件事凑齐了。镜像字拼出第一段：", 2600L) {
                    host.addMirrorCard("镜像字 · 第 1 段", "先看")
                }
                host.say("切科", "水是从山里来的，对吧？", 2800L)
                host.say("切科", "山里有个洞。顺着水流往上游走。", 3200L) {
                    host.completeChapter(1)
                }
            },
            onTick = { dt, _ ->
                if (pumpOn) {
                    spinDeg += dt * 160f
                    crank.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(0f, 0f, spinDeg))
                    fl = (fl + dt * 0.35f).coerceAtMost(1f)
                    tw.components[TransformComponent::class.java]?.setScaleVector(Vector3(0.34f, 0.05f, 8.2f * fl.coerceAtLeast(0.01f)))
                    fw.components[TransformComponent::class.java]?.setScaleVector(Vector3(1.4f * fl.coerceAtLeast(0.01f), 0.04f, 1.4f * fl.coerceAtLeast(0.01f)))
                    val jy = ((fl - 0.5f) * 2.6f).coerceAtLeast(0.01f)
                    jet.components[TransformComponent::class.java]?.apply {
                        setScaleVector(Vector3(0.05f, jy, 0.05f))
                        setPosition(Vector3(0f, 0.55f + jy / 2f, 0f))
                    }
                }
            },
        )
    }

    // ==================== CHAPTER 2: PATH THROUGH THE ROCKS ====================
    private fun buildChapter2(h: SceneBuildHelper, host: ChapterHost): ChapterRuntime {
        val seen = mutableSetOf<String>()
        var pushes = 0
        var cz = 4f
        var tz = 4f
        val rk = "#8A7A66"

        // Fully enclosed cave room: stone floor, underwater basin, continuous side walls, ceiling, back & far exit walls
        h.box(18.6f, 0.3f, 26f, "#8F8570", 0f, -0.15f, 2f)
        h.surface("rocky_terrain_02", 18f, 26f, 0.006f, z = 2f)
        h.box(19.2f, 0.4f, 36f, "#51656E", 0f, -0.35f, -26f)
        h.box(0.8f, 9f, 62f, rk, -9.2f, 3.5f, -13f)
        h.box(0.8f, 9f, 62f, rk, 9.2f, 3.5f, -13f)
        h.box(19.6f, 0.8f, 62f, "#6E6354", 0f, 7.4f, -13f)
        h.box(19.6f, 9f, 0.8f, "#6E6354", 0f, 3.5f, 15.2f)
        // Far rock wall framing the glowing cave exit at Z = -42f (zero void leak)
        h.box(7.2f, 9f, 0.8f, rk, -6.0f, 3.5f, -42f)
        h.box(7.2f, 9f, 0.8f, rk, 6.0f, 3.5f, -42f)
        h.box(5.6f, 3.2f, 0.8f, rk, 0f, 6.2f, -42f)
        h.box(5.6f, 1.4f, 0.8f, rk, 0f, 0.3f, -42f)
        h.plane(18.4f, 34f, h.pbr("#6F8F9A", 0.2f, 0.92f, true), 0f, 0.05f, -25f, rotDegX = -90f)
        h.plane(5f, 4f, h.unlit("#F1E2C2", doubleSided = true), 0f, 3f, -41.4f)
        Entity().apply {
            components.set(PointLightComponent(Color4(0.95f, 0.89f, 0.76f, 1f), 1.2f, 40f))
            components[TransformComponent::class.java]?.setPosition(Vector3(0f, 3f, -30f))
            h.root.addChild(this)
        }

        // Rock pillars & stalactites
        listOf(-6f to 6f, 5.5f to 2f, -7f to -3f, 6.5f to -5f, -3f to -9.5f, 8f to 9f, -8f to 10f).forEachIndexed { i, (x, z) ->
            h.plant("P07_pillar", x, 0f, z, 1.2f + (i % 3) * 0.27f, i * 47f)
        }
        for (i in 0 until 7) {
            h.cone(0.25f, 1.8f - (i % 3) * 0.3f, rk, -8f + i * 2.5f, 6.3f, -4f - i * 3f, rotDegX = 180f)
        }

        // Odometer cart M07
        val cart = h.group(0f, 0f, 4f)
        val wheels = mutableListOf<Entity>()
        if (h.addGlbProp("M07", 0f, 0.94f, 0f, 2.0f, 2.0f, 2.0f, rotDegY = 0f, parent = cart) == null) {
            h.box(1.1f, 0.12f, 1.6f, OAK, 0f, 0.7f, 0f, cart)
            listOf(-0.6f, 0.6f).forEach { wx ->
                wheels.add(h.cylinder(0.4f, 0.08f, OAK, wx, 0.4f, 0f, cart, rotDegZ = 90f))
            }
            h.box(0.08f, 1.2f, 0.08f, OAK, 0f, 1.3f, 0.7f, cart)
            h.box(0.7f, 0.06f, 0.06f, OAK, 0f, 1.9f, 0.7f, cart)
            h.cylinder(0.16f, 0.3f, "#A9795E", 0f, 0.95f, -0.3f, cart)
        }

        // Diving suit M11
        val dv = h.group(-5f, 0f, -9.3f)
        h.box(0.9f, 0.1f, 0.9f, OAK, 0f, 0.05f, 0f, dv)
        if (h.addGlbProp("M11", 0f, 1.18f, 0f, 2.15f, 2.15f, 2.15f, rotDegY = -90f, parent = dv) == null) {
            h.cylinder(0.07f, 1.8f, OAK, 0f, 0.9f, 0f, dv)
            h.cylinder(0.28f, 0.8f, OAK, 0f, 1.5f, 0f, dv)
            h.sphere(0.2f, "#B58A6A", 0f, 2.1f, 0f, dv)
            h.sphere(0.22f, "#665444", 0f, 2.14f, 0f, dv, scaleY = 0.65f)
        }
        for (k in 0 until 8) {
            h.sphere(0.07f, "#8A6A4A", -0.3f - k * 0.4f, 0.5f + sin(k.toFloat()) * 0.08f, -0.6f - k * 0.2f, dv)
        }
        h.sphere(0.18f, "#CDC2A8", -3.6f, 0.1f, -2.1f, dv)

        // Narcissus & cloth bag
        val ng = h.group(4.5f, 0f, -8.2f)
        for (k in 0 until 5) {
            val a = k * 1.22f
            h.plant("P05_narcissus", 4.5f + cos(a) * 0.4f, 0.05f, -8.2f + sin(a) * 0.4f, 1.45f, k * 57f)
        }
        h.box(0.3f, 0.2f, 0.2f, "#A9795E", 0.2f, 0.1f, 0.25f, ng)
        listOf(-6f to 4f, -5f to -6f, 4f to -7f, 6f to -3f).forEach { (x, z) ->
            h.plant("P06_fern", x, 0.01f, z, 1.25f, x * 38f)
        }

        // Virgin of the Rocks painting (S02 arched frame)
        val ri = DavinciCatalog.PAINTINGS["rocks"]!!
        val rh = 2f
        val rw = rh * ri.aspect
        val rocksFrame = h.addFramedPainting("rocks", rw, rh, 8.6f, 2.1f, -2f, rotDegY = -90f, tintHex = "#FFFFFF")

        val cecco = h.addCecco(1.8f, 8f)
        Entity().apply {
            components.set(PointLightComponent(Color4(0.95f, 0.89f, 0.76f, 1f), 0.9f, 9f))
            components[TransformComponent::class.java]?.setPosition(Vector3(0.3f, 1.4f, 0.2f))
            cecco.addChild(this)
        }

        val cartHot = h.addHotspot("cart", "推一推小车", 0f, 1.5f, 3.3f, 0.9f, labelOffsetY = 0.85f)
        h.addHotspot("diver", "潜水装置", -5f, 1.5f, -9.3f, 1.0f, labelOffsetY = 1.15f)
        h.addHotspot("bag", "水仙丛里的布袋", 4.7f, 0.45f, -7.9f, 0.75f, labelOffsetY = 0.70f)
        h.addHotspot(
            id = "art",
            label = "岩壁上的画",
            x = 0f,
            y = -0.20f,
            z = 0.22f,
            radius = 1.3f,
            parent = rocksFrame,
            labelOffsetY = 1.58f,
            billboardLabel = false,
            entityName = "Clue_Marker_rocks",
        )

        val nodes = listOf(
            TeleportNode("A", 0f, 11f, 0f, 0f, 1.8f, 8f, label = "洞口"),
            TeleportNode("B", 2f, 1.2f, 0f, -6f, 3.4f, -0.5f, label = "推车旁"),
            TeleportNode("C", -3f, -6.5f, -5f, -9.3f, -1.8f, -7f, label = "潜水装置"),
            TeleportNode("D", 3f, -6f, 4.5f, -8.2f, 1.8f, -5f, label = "水仙丛"),
        )
        h.addTeleportNodes(nodes)

        var wheelRot = 0f
        return ChapterRuntime(
            chapterIndex = 2,
            root = h.root,
            cecco = cecco,
            helper = h,
            nodes = nodes,
            onBegin = {
                host.say("切科", "小心脚下，洞里滑。", 2800L)
                host.say("切科", "夏天最凉快的地方，镇上人都爱来。")
                host.say("切科", "我习惯数着步子走。你也数？", 3000L)
                host.say("旁白", "前面有辆小车，轮子旁挂着陶罐。", 4200L)
            },
            onHotspot = { id ->
                when (id) {
                    "cart" -> if (pushes >= 4) {
                        host.say("旁白", "陶罐里，四颗石子。")
                    } else {
                        pushes++
                        tz -= 3f
                        host.audio.playTone(520.0, delayMs = 350L, durationSec = 0.45, gain = 0.14)
                        val words = listOf("一……", "二……", "三……", "四！到湖边啦。")
                        host.say("切科", words[pushes - 1], 1600L)
                        if (pushes == 4) {
                            host.collectClue(
                                "cart",
                                "证据 1 · 四颗石子",
                                "轮子每转一周落一颗石子。四颗，每颗约三米，洞口到湖边约十二米。这是你自己量出来的。",
                            )
                        }
                    }
                    "diver" -> if (host.collectClue("diver", "证据 2 · 潜水装置", "人台的皮管一端伸向湖面，浮着软木。有人想在水下待很久。")) {
                        host.say("旁白", "皮管漂在水上，像一条没人收的绳。")
                        host.say("切科", "那个潜水的家伙？别问我，我不会游泳。", 3000L)
                    } else {
                        host.say("旁白", "皮管轻轻晃着。")
                    }
                    "bag" -> if (host.collectClue("bag", "证据 3 · 水仙丛里的布袋", "袋里是半截纸条：", "再量")) {
                        host.say("旁白", "布袋压在水仙下面。纸条上，反着写的两个字。")
                        host.say("切科", "你量过距离，才摸得到它。", 2800L)
                    } else {
                        host.say("旁白", "纸条上：再量。")
                    }
                    "art" -> {
                        host.say("旁白", "岩壁上嵌着一幅画。画里的洞，和这个洞很像。")
                        host.say("切科", "画里的岩石、水仙、蓝湖……", 2600L)
                        host.say("切科", "他一定亲自来数过石头。", 2600L)
                    }
                }
            },
            onNodeArrived = { nodeId ->
                if (seen.add(nodeId)) {
                    when (nodeId) {
                        "B" -> host.say("切科", "小车上有个陶罐。推一下，数着。")
                        "C" -> host.say("切科", "湖边那个木人，别吓着。")
                        "D" -> host.say("切科", "水仙长得真好。……底下好像压着什么。", 3000L)
                    }
                }
            },
            onFinale = {
                host.say("旁白", "镜像字拼出第二段：", 2400L) {
                    host.addMirrorCard("镜像字 · 第 2 段", "再量")
                }
                host.say("切科", "看，湖对岸有一道光。", 2800L)
                host.say("切科", "那边是画室。他们说，门从没锁过。", 3400L) {
                    host.completeChapter(2)
                }
            },
            onTick = { dt, _ ->
                if (abs(cz - tz) > 0.01f) {
                    cz += (tz - cz) * min(1f, dt * 3.6f)
                    cart.components[TransformComponent::class.java]?.setPosition(Vector3(0f, 0f, cz))
                    wheelRot -= dt * 220f
                    wheels.forEach { w ->
                        w.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(wheelRot, 0f, 90f))
                    }
                    cartHot.hitEntity.components[TransformComponent::class.java]?.setPosition(Vector3(0f, 1.5f, cz - 0.7f))
                }
            },
        )
    }

    // ==================== CHAPTER 3: WORDS IN THE MIRROR ====================
    private fun buildChapter3(h: SceneBuildHelper, host: ChapterHost): ChapterRuntime {
        val seen = mutableSetOf<String>()
        var hasMirror = false
        var cartRun = 0
        var cz = 3f
        var liftState = 0
        var liftDeg = 0f

        h.box(18f, 0.2f, 22f, "#A9795E", 0f, -0.1f, 0f)
        h.surface("wood_floor_deck", 18f, 22f, 0.006f)
        h.box(0.4f, 6f, 22f, "#D6CCB4", -9f, 3f, 0f)
        h.box(0.4f, 6f, 22f, "#D6CCB4", 9f, 3f, 0f)
        h.box(18f, 6f, 0.4f, "#D6CCB4", 0f, 3f, -11f)
        h.box(18f, 6f, 0.4f, "#D6CCB4", 0f, 3f, 11f)
        h.box(18f, 0.3f, 22f, "#B9A98A", 0f, 6.1f, 0f)
        for (z in -8..8 step 4) h.box(18f, 0.3f, 0.3f, OAK, 0f, 5.9f, z.toFloat())

        // Window
        h.box(0.1f, 3.6f, 4.6f, "#F6F0E4", 8.75f, 3.3f, -3f)
        h.box(0.14f, 0.12f, 4.8f, OAK, 8.7f, 1.5f, -3f)
        h.box(0.14f, 0.12f, 4.8f, OAK, 8.7f, 5.1f, -3f)
        h.box(0.14f, 3.8f, 0.12f, OAK, 8.7f, 3.3f, -3f)
        h.box(0.14f, 0.12f, 4.8f, OAK, 8.7f, 3.3f, -3f)

        // Easel (S03 GLB) structured hierarchy:
        // Easel -> Easel_Frame (wooden support) & Canvas_Board -> Painting_Texture + Clue_Marker
        val easelRoot = h.group(0f, 0f, -6f).apply { setName("Easel") }
        val easelScale = 2.8f
        val easelFrame = h.addGlbProp(
            "S03",
            x = 0f,
            y = 0.5f * easelScale,
            z = 0f,
            scaleX = easelScale,
            scaleY = easelScale,
            scaleZ = easelScale,
            rotDegY = -90f,
            parent = easelRoot,
        )?.apply { setName("Easel_Frame") }
        if (easelFrame == null) {
            val fallbackFrame = h.group(0f, 0f, 0f, easelRoot).apply { setName("Easel_Frame") }
            listOf(-0.6f, 0.6f).forEach { x -> h.box(0.08f, 2.8f, 0.08f, OAK, x, 1.4f, 0f, fallbackFrame) }
            h.box(1.2f, 0.08f, 0.14f, OAK, 0f, 1.50f, 0.22f, fallbackFrame)
            h.box(0.08f, 2.4f, 0.08f, OAK, 0f, 1.2f, -0.45f, fallbackFrame, rotDegX = 12f)
        }

        // Canvas_Board resting squarely on the S03 shelf ledge (y=1.55m) and leaning parallel to the mast (-8.33 deg)
        val easelTiltDeg = 8.33f
        val boardW = 1.06f
        val boardH = 1.44f
        val boardDepth = 0.036f
        val shelfTopY = 0.5f * easelScale + 0.0535f * easelScale // 1.550m
        val boardCenterY = shelfTopY + (boardH / 2f) * cos(Math.toRadians(easelTiltDeg.toDouble())).toFloat()
        val boardCenterZ = 0.305f
        val canvasBoard = h.group(0f, boardCenterY, boardCenterZ, easelRoot).apply {
            setName("Canvas_Board")
            components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(-easelTiltDeg, 0f, 0f))
        }
        // Wooden-backed linen canvas board (supports the oil painting cleanly from behind)
        h.box(boardW, boardH, boardDepth, "#5E4632", 0f, 0f, 0f, canvasBoard)

        // Painting_Texture: exact mona.jpg aspect ratio (437x640 = 0.6828), Contain-fitted & centered on Canvas_Board
        val paintingAspect = 437f / 640f
        val innerW = boardW - 0.10f
        val innerH = boardH - 0.10f
        val (paintW, paintH) = if (paintingAspect > innerW / innerH) {
            innerW to (innerW / paintingAspect)
        } else {
            (innerH * paintingAspect) to innerH
        }
        val paintZ = boardDepth / 2f + 0.008f // 8mm in front of Canvas_Board: zero Z-fighting, flush mount
        h.plane(
            paintW,
            paintH,
            h.loadPaintingMaterial("mona", "#FFFFFF"),
            0f,
            0f,
            paintZ,
            canvasBoard,
        ).apply { setName("Painting_Texture") }

        // Subtle translucent linen drape over lower edge (preserves full visibility of the painting & lift interaction)
        val pl = h.group(0f, -paintH * 0.25f, paintZ + 0.006f, canvasBoard)
        val coverCloth = h.plane(
            paintW + 0.02f,
            paintH * 0.26f,
            h.pbr("#E2D9C8", roughness = 0.95f, opacity = 0.22f, doubleSided = true),
            0f,
            -paintH * 0.12f,
            0f,
            pl,
        )
        val glazeLayers = listOf("#6F5A3A", "#8C7A55", "#B09A6E", "#C8B48A").mapIndexed { i, hex ->
            h.box(0.28f, 0.022f, 0.012f, hex, paintW * 0.28f, -paintH * 0.36f + i * 0.026f, paintZ + 0.010f, canvasBoard)
                .apply { enabled = false }
        }

        // Writing Desk S06 & mirrored notebook
        val dk = h.group(-5.5f, 0f, -5f)
        if (h.addGlbProp("S06", 0f, 0.53f, 0f, 2.53f, 1.19f, 2.20f, rotDegY = -90f, parent = dk) == null) {
            h.box(2.2f, 0.12f, 1.2f, OAK, 0f, 1f, 0f, dk)
            listOf(-1f, 1f).forEach { x -> h.box(0.1f, 1f, 1f, OAK, x, 0.5f, 0f, dk) }
        }
        val noteMirrorMat = h.createNoteMaterial(forward = false)
        val noteForwardMat = h.createNoteMaterial(forward = true)
        val noteEntity = h.plane(1.2f, 0.89f, noteMirrorMat, 0f, 1.12f, 0f, dk, rotDegX = -68f)
        h.cylinder(0.04f, 0.5f, "#2E2620", 0.8f, 1.22f, 0.3f, dk)

        // Bronze mirror S14
        h.cylinder(0.5f, 0.05f, "#B58A6A", -8.6f, 1.3f, -1f, roughness = 0.3f, rotDegZ = 86f)

        // Self-propelled cart M06
        val cart = h.group(4f, 0f, 3f)
        val cartWheels = mutableListOf<Entity>()
        if (h.addGlbProp("M06", 0f, 0.36f, 0f, 1.65f, 1.65f, 1.65f, rotDegY = 90f, parent = cart) == null) {
            h.box(1f, 0.12f, 1.4f, OAK, 0f, 0.5f, 0f, cart)
            listOf(Triple(-0.5f, 0.3f, 0.4f), Triple(0.5f, 0.3f, 0.4f), Triple(0f, 0.3f, -0.5f)).forEach { (wx, wy, wz) ->
                cartWheels.add(h.cylinder(0.3f, 0.07f, OAK, wx, wy, wz, cart, rotDegZ = 90f))
            }
            h.box(0.4f, 0.25f, 0.4f, "#8A8A82", 0f, 0.7f, 0f, cart)
            h.box(0.05f, 0.5f, 0.05f, OAK, 0f, 0.9f, -0.6f, cart)
        }
        h.torus(0.56f, 0.06f, "#E3B964", 4f, 0.06f, -3f, rotDegX = 90f)

        // Workbench S04 & Mortar/Pigments S05
        if (h.addGlbProp("S04", 5f, 0.53f, -7.2f, 2.13f, 1.54f, 2.40f, rotDegY = -90f) == null) {
            h.box(2.4f, 0.12f, 1.2f, OAK, 5f, 1f, -7.2f)
            listOf(-1f, 1f).forEach { x -> h.box(0.1f, 1f, 1f, OAK, 5f + x, 0.5f, -7.2f) }
        }
        if (h.addGlbProp("S05", 5f, 1.38f, -7.2f, 0.95f, 0.95f, 0.95f, rotDegY = -90f) == null) {
            h.cylinder(0.22f, 0.2f, "#B9A98A", 4.5f, 1.16f, -7.2f)
            listOf("#A9795E" to 5.1f, "#76794F" to 5.5f, "#9DB3C9" to 5.9f).forEach { (hex, x) ->
                h.cylinder(0.11f, 0.22f, hex, x, 1.17f, -7.2f)
            }
        }

        // Gears M09
        val gr = h.group(-3.5f, 1.8f, 2f)
        val gears = mutableListOf<Entity>()
        if (h.addGlbProp("M09", 0f, 0f, 0f, 1.85f, 1.85f, 1.85f, rotDegY = -90f, parent = gr) == null) {
            listOf(Triple(0f, 0f, 0.5f), Triple(0.62f, 0.45f, 0.35f), Triple(-0.5f, 0.5f, 0.3f)).forEach { (gx, gy, r) ->
                gears.add(h.cylinder(r, 0.08f, "#8A8A82", gx, gy, 0f, gr, rotDegX = 90f))
            }
        }

        val cecco = h.addCecco(2.5f, 6f)
        h.addHotspot("mirror", "拿起铜镜", -8.4f, 1.3f, -1f, 0.8f, labelOffsetY = 0.85f)
        h.addHotspot("note", "桌上的笔记", -5.5f, 1.25f, -5f, 0.8f, labelOffsetY = 0.75f)
        val cartHot = h.addHotspot("cart", "自走车", 4f, 1.2f, 3f, 0.9f, labelOffsetY = 0.60f)
        // Clue_Marker as an independent child of Canvas_Board in local coordinates (flush in front of Painting_Texture)
        h.addHotspot(
            id = "easel",
            label = "盖着布的画",
            x = 0f,
            y = -0.18f,
            z = paintZ + 0.14f,
            radius = 0.95f,
            parent = canvasBoard,
            labelOffsetY = 1.14f,
            billboardLabel = false,
            entityName = "Clue_Marker",
        )
        h.addHotspot("gear", "齿轮组", -3.5f, 1.8f, 2f, 0.8f, labelOffsetY = 0.95f)

        val nodes = listOf(
            TeleportNode("A", 0f, 9f, 0f, -6f, 2.5f, 6f, label = "画室入口"),
            TeleportNode("B", -3.5f, 0f, -5.5f, -4f, -1.2f, -1f, label = "书桌铜镜"),
            TeleportNode("C", 2.5f, 7.5f, 4f, 3f, 0.8f, 5.5f, label = "自走车"),
            TeleportNode("D", 0f, -1.5f, 0f, -6f, 2f, -3f, label = "画架前"),
        )
        h.addTeleportNodes(nodes)

        var gearDeg = 0f
        var cartWheelDeg = 0f
        return ChapterRuntime(
            chapterIndex = 3,
            root = h.root,
            cecco = cecco,
            helper = h,
            nodes = nodes,
            onBegin = {
                host.say("切科", "到啦，画室。", 2400L)
                host.say("切科", "钥匙钥匙……我明明放这儿了。", 3000L)
                host.say("切科", "这些笔记我读了十年，还是读不顺。", 3200L)
                host.say("旁白", "桌上摊着一本笔记，字是反的。墙边靠着一面铜镜。", 4600L)
            },
            onHotspot = { id ->
                when (id) {
                    "mirror" -> if (hasMirror) {
                        host.say("旁白", "铜镜在你手里。")
                    } else {
                        hasMirror = true
                        host.say("旁白", "你拿起了铜镜，边缘有些凉。")
                        host.say("切科", "对，就这么用。去试试桌上那本笔记。", 2800L)
                    }
                    "note" -> if (!hasMirror) {
                        host.say("切科", "这字啊，镜子里才读得顺。", 2600L)
                        host.say("切科", "他是左手写的，从右往左。", 2800L)
                    } else {
                        noteEntity.components[ModelComponent::class.java]?.materials?.set(0, noteForwardMat)
                        if (host.collectClue("note", "证据 1 · 镜中的笔记", "镜子里，整页字都读顺了：他写下这些，是为了让别人也读得懂。")) {
                            host.say("旁白", "一个字母，一面镜子，十年的谜。")
                            host.say("切科", "你看，一面镜子，整页字就活了。", 3000L)
                            host.say("旁白", "最后一行写着：去问问，那个抱白鼬的女人。", 4200L)
                        } else {
                            host.say("旁白", "最后一行：去问问，那个抱白鼬的女人。")
                        }
                    }
                    "cart" -> if (cartRun != 0) {
                        host.say("旁白", "小车已经停在标记点上。")
                    } else {
                        cartRun = 1
                        host.audio.playTone(260.0, durationSec = 0.6, gain = 0.14)
                        host.say("切科", "弹簧上劲，松手。", 2200L)
                    }
                    "easel" -> if (liftState != 0) {
                        host.say("旁白", "画布的下半幅只有淡淡的底稿。")
                    } else {
                        liftState = 1
                        host.say("旁白", "你掀开了布。")
                        host.say("切科", "你看，另一半还没画完。", 2600L)
                        host.scheduleDelayed(2000L) {
                            glazeLayers.forEach { it.enabled = true }
                            host.collectClue("easel", "证据 3 · 画了一半的画", "底稿上，一层层薄薄的罩色叠在一起。画家把过程留给了后人。")
                        }
                    }
                    "gear" -> {
                        host.say("旁白", "几只齿轮，缓缓咬合着转动。")
                        host.say("切科", "齿数不同，转得就不一样快。", 2800L)
                    }
                }
            },
            onNodeArrived = { nodeId ->
                if (seen.add(nodeId)) {
                    when (nodeId) {
                        "B" -> host.say("切科", "那面铜镜，是他自己磨的。")
                        "C" -> host.say("切科", "这辆小车不用人推。上劲就走。", 2800L)
                        "D" -> host.say("切科", "这幅画还没画完，别笑话它。", 2800L)
                    }
                }
            },
            onFinale = {
                host.say("旁白", "镜像字拼出第三段：", 2400L) {
                    host.addMirrorCard("镜像字 · 第 3 段", "再记")
                }
                host.say("切科", "先看，再量，再记……", 3000L)
                host.say("切科", "下一站，宫廷厅。他们说，那里的人有两张脸。", 3600L) {
                    host.completeChapter(3)
                }
            },
            onTick = { dt, _ ->
                gearDeg += dt * 65f
                gears.forEachIndexed { i, g ->
                    g.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(90f, if (i % 2 == 1) -gearDeg else gearDeg, 0f))
                }
                if (cartRun == 1) {
                    cz -= dt * 2.1f
                    cart.components[TransformComponent::class.java]?.setPosition(Vector3(4f, 0f, cz))
                    cartWheelDeg -= dt * 260f
                    cartWheels.forEach { w ->
                        w.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(cartWheelDeg, 0f, 90f))
                    }
                    cartHot.hitEntity.components[TransformComponent::class.java]?.setPosition(Vector3(4f, 1.2f, cz))
                    if (cz <= -3f) {
                        cartRun = 2
                        host.collectClue("cart", "证据 2 · 弹簧上劲的小车", "它自己跑到标记点，停住。机械可以替人记住一件事。")
                        host.say("旁白", "小车稳稳停在金色圆环上。")
                    }
                }
                if (liftState == 1) {
                    liftDeg += dt * 90f
                    pl.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(liftDeg, 0f, 0f))
                    if (liftDeg > 110f) {
                        liftState = 2
                        coverCloth.enabled = false
                    }
                }
            },
        )
    }

    // ==================== CHAPTER 4: TWO FACES ====================
    private fun buildChapter4(h: SceneBuildHelper, host: ChapterHost): ChapterRuntime {
        val seen = mutableSetOf<String>()
        var played = 0
        var targetArmR = 0f
        var targetArmL = 0f
        var curArmR = 0f
        var curArmL = 0f

        h.box(18f, 0.2f, 28f, "#8A8478", 0f, -0.1f, -1f)
        h.surface("stone_floor", 18f, 28f, 0.006f, z = -1f)
        h.box(0.4f, 7f, 28f, "#A9A89A", -9f, 3.5f, -1f)
        h.box(0.4f, 7f, 28f, "#A9A89A", 9f, 3.5f, -1f)
        h.box(18f, 7f, 0.4f, "#A9A89A", 0f, 3.5f, -15f)
        h.box(18f, 7f, 0.4f, "#A9A89A", 0f, 3.5f, 13f)
        h.box(18f, 0.3f, 28f, "#6E6354", 0f, 7.1f, -1f)
        for (z in -12..10 step 4) {
            h.box(0.5f, 6.9f, 0.5f, "#B9B8A8", -8.5f, 3.5f, z.toFloat())
            h.box(0.5f, 6.9f, 0.5f, "#B9B8A8", 8.5f, 3.5f, z.toFloat())
        }
        h.box(16f, 0.02f, 5f, "#6B2E2A", 0f, 0.02f, -1f)

        // Lady with an Ermine (S01 frame)
        val ei = DavinciCatalog.PAINTINGS["ermine"]!!
        val eh = 2.6f
        val ew = eh * ei.aspect
        h.addFramedPainting("ermine", ew, eh, 0f, 3.4f, -14.58f, rotDegY = 0f)

        // Silver Lyre M15
        val ly = h.group(-5f, 2f, -4f)
        if (h.addGlbProp("M15", 0f, 0f, 0f, 1.75f, 1.75f, 1.75f, rotDegY = -90f, parent = ly) == null) {
            h.box(0.5f, 0.9f, 0.4f, "#B9B8B0", 0f, 0f, 0f, ly, rotDegZ = 23f)
            h.cone(0.22f, 0.7f, "#B9B8B0", 0.3f, -0.55f, 0f, ly, rotDegZ = -68f)
            h.box(0.06f, 1.6f, 0.06f, OAK, -0.55f, 0.3f, 0f, ly)
            for (k in 0 until 5) h.box(0.015f, 1.3f, 0.015f, "#E8E2D6", -0.4f + k * 0.12f, 0.15f, 0.2f, ly)
        }

        // Wall toys (bug fixed: i % 2 == 0)
        listOf(Triple(-8.6f, 2.4f, -9f), Triple(-8.6f, 3.2f, -6f), Triple(-8.6f, 2.2f, 2f), Triple(-8.6f, 3f, 5f)).forEachIndexed { i, (x, y, z) ->
            if (i % 2 == 1) {
                h.sphere(0.3f, "#B58A6A", x, y, z)
            } else {
                h.cylinder(0.2f, 0.7f, "#A9795E", x, y, z, rotDegZ = 57f)
            }
        }

        // Mechanical Knight M12
        val kn = h.group(0f, 0f, -8f)
        h.box(1.6f, 0.4f, 1.6f, "#8F8F86", 0f, 0.2f, 0f, kn)
        // M12 parts share the original model origin. Counter-offset each shoulder pivot.
        h.exhibit("M12_body", 3.4f, kn, 1.61f, -90f, z = 0.35f)
        fun shoulder(part: String, x: Float): Entity {
            val pivot = h.group(x, 2.2f, 0f, kn)
            h.exhibit(part, 3.4f, pivot, -0.59f, -90f, -x, 0.35f)
            return pivot
        }
        val arR = shoulder("M12_right", 0.34f)
        val arL = shoulder("M12_left", -0.34f)

        // Armored vehicle M04
        h.shadow(5f, 0.014f, 2f, 4f, 4f)
        val av = h.group(5f, 0f, 2f)
        if (h.addGlbProp("M04", 0f, 1.27f, 0f, 3.1f, 3.1f, 3.1f, rotDegY = -90f, parent = av) == null) {
            h.cone(1.5f, 1.3f, "#6A6A62", 0f, 0.95f, 0f, av)
            h.cylinder(1.55f, 0.3f, "#5A5048", 0f, 0.15f, 0f, av)
            for (k in 0 until 8) {
                val a = k / 8f * (2f * PI.toFloat())
                h.cylinder(0.1f, 0.6f, "#3A3632", cos(a) * 1.3f, 0.4f, sin(a) * 1.3f, av, rotDegX = sin(a) * 68f, rotDegZ = -cos(a) * 68f)
            }
        }

        // Giant crossbow M05
        val cb = h.group(6f, 0f, -3f).apply {
            components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(0f, -23f, 0f))
        }
        if (h.addGlbProp("M05", 0f, 0.82f, 0f, 3.6f, 3.6f, 3.6f, rotDegY = 0f, parent = cb) == null) {
            h.box(1f, 0.2f, 3f, OAK, 0f, 0.7f, 0f, cb)
            listOf(-0.6f, 0.6f).forEach { x -> h.cylinder(0.5f, 0.1f, "#5A4A38", x, 0.5f, 0.5f, cb, rotDegZ = 90f) }
            h.box(3.4f, 0.15f, 0.15f, OAK, 0f, 1.2f, -1.2f, cb)
            h.box(0.04f, 0.04f, 3.2f, "#E8E2D6", 0f, 1.2f, -1.1f, cb)
            h.box(0.15f, 0.15f, 2.4f, OAK, 0f, 0.95f, 0.3f, cb)
        } else {
            h.box(1.0f, 0.62f, 1.4f, OAK, 0f, 0.31f, 0f, cb)
        }

        // Weapon rack
        for (k in 0 until 6) h.cylinder(0.04f, 3f, "#5A5048", 8.4f, 1.6f, -10f + k * 0.5f)
        h.box(0.2f, 0.15f, 3.2f, OAK, 8.5f, 0.8f, -8.5f)

        // Ideal City M14
        val ct = h.group(0f, 0f, 5f)
        h.box(3.4f, 0.15f, 3.4f, OAK, 0f, 1f, 0f, ct)
        listOf(-1.4f, 1.4f).forEach { x -> listOf(-1.4f, 1.4f).forEach { z -> h.box(0.15f, 1f, 0.15f, OAK, x, 0.5f, z, ct) } }
        h.box(3.2f, 0.05f, 3.2f, "#CDC2A8", 0f, 1.1f, 0f, ct)
        if (h.addGlbProp("M14", 0f, 2.04f, 0f, 3.1f, 3.1f, 3.1f, rotDegY = 0f, parent = ct) == null) {
            for (i in -1..1) for (j in -1..1) {
                val bh = 0.35f + ((i + j + 4) % 3) * 0.12f
                h.box(0.55f, bh, 0.55f, "#B9A98A", i * 0.9f, 1.12f + bh / 2f, j * 0.9f, ct)
                h.box(0.6f, 0.06f, 0.6f, "#A9795E", i * 0.9f, 1.14f + bh, j * 0.9f, ct)
                h.box(0.02f, 0.1f, 0.12f, "#2E2620", i * 0.9f + 0.28f, 1.2f + bh * 0.5f, j * 0.9f, ct)
            }
        }

        // Letter desk S06
        val lt = h.group(5f, 0f, -9f)
        if (h.addGlbProp("S06", 0f, 0.53f, 0f, 2.53f, 1.19f, 2.00f, rotDegY = -90f, parent = lt) == null) {
            h.box(2f, 0.12f, 1.2f, OAK, 0f, 1f, 0f, lt)
            listOf(-0.9f, 0.9f).forEach { x -> h.box(0.1f, 1f, 1f, OAK, x, 0.5f, 0f, lt) }
        }
        h.plane(1.1f, 0.8f, h.createLetterMaterial(), 0f, 1.12f, 0f, lt, rotDegX = -74f)

        val cecco = h.addCecco(2f, 8f)
        h.addHotspot("lyre", "马头银琴", -5f, 2f, -4f, 0.9f, labelOffsetY = 1.25f)
        h.addHotspot("letter", "桌上的信", 5f, 1.25f, -9f, 0.8f, labelOffsetY = 0.75f)
        h.addHotspot("city", "理想城模型", 0f, 1.9f, 5f, 1.2f, labelOffsetY = 1.45f)
        h.addHotspot("weapon", "弩炮与战车", 5.8f, 1.4f, -1f, 1.5f, labelOffsetY = 1.55f)

        val nodes = listOf(
            TeleportNode("A", 0f, 10f, 0f, 4f, 2f, 8f, label = "理想城前"),
            TeleportNode("B", -3.5f, -0.5f, -5f, -4f, -1.5f, -0.5f, label = "马头银琴"),
            TeleportNode("C", 2f, -1f, 6f, -2f, 1.5f, -3f, ringY = 0.03f, label = "兵器区"),
            TeleportNode("D", 2.5f, -6f, 5f, -9f, 1.2f, -4f, label = "书桌信件"),
        )
        h.addTeleportNodes(nodes)

        return ChapterRuntime(
            chapterIndex = 4,
            root = h.root,
            cecco = cecco,
            helper = h,
            nodes = nodes,
            onBegin = {
                host.say("切科", "宫廷厅。公爵们过去在这里听音乐、看表演。", 3600L)
                host.say("切科", "他能让人笑，也能让人怕。", 3000L)
                host.say("旁白", "厅的一边挂着乐器和小玩具。另一边，摆着很重的东西。", 4600L)
            },
            onHotspot = { id ->
                when (id) {
                    "lyre" -> when (played) {
                        1 -> {}
                        2 -> host.say("旁白", "琴声很轻。")
                        else -> {
                            played = 1
                            val notes = listOf(392.0, 440.0, 349.0, 330.0)
                            host.say("切科", "拨一下，听。", 1800L)
                            notes.forEachIndexed { i, freq ->
                                host.scheduleDelayed(1800L + i * 800L) {
                                    host.audio.playTone(freq, durationSec = 0.85, gain = 0.14)
                                    targetArmR = if (i % 2 == 1) -68f else 68f
                                    targetArmL = if (i % 2 == 1) 68f else -68f
                                }
                            }
                            host.scheduleDelayed(1800L + 4 * 800L + 400L) {
                                targetArmR = 0f
                                targetArmL = 0f
                                played = 2
                                host.collectClue("lyre", "证据 1 · 琴声与骑士", "每一个音落下，机械骑士抬一次手。节拍和动作，一一对应。")
                                host.say("旁白", "琴声很轻。墙那边的东西很重。")
                            }
                        }
                    }
                    "letter" -> if (host.collectClue("letter", "证据 2 · 兵器区的信", "信里列着他能造的东西，战争的器械排在最前面。", "再问")) {
                        host.say("旁白", "字是反的。第一行，写的是战争。")
                        host.say("切科", "同一个人干的，别问我为什么。", 3000L)
                    } else {
                        host.say("旁白", "信里：战争的排在最前面。")
                    }
                    "city" -> if (host.collectClue("city", "证据 3 · 理想城", "模型里每一间房子的窗，都朝着同一个方向。整座城，按一种秩序排好了。")) {
                        host.say("旁白", "窗，都朝一个方向。")
                        host.say("切科", "你说，他会为哪一边骄傲？", 3200L)
                    } else {
                        host.say("旁白", "所有的窗都朝一个方向。")
                    }
                    "weapon" -> {
                        host.say("旁白", "弩炮的弓臂比人高。战车像一只铁壳龟。")
                        host.say("切科", "这边是别的。", 2400L)
                    }
                }
            },
            onNodeArrived = { nodeId ->
                if (seen.add(nodeId)) {
                    when (nodeId) {
                        "B" -> host.say("切科", "这边是音乐。")
                        "C" -> host.say("切科", "那边是……嗯，别的。", 2600L)
                        "D" -> host.say("切科", "这封信，字是反着的。你应该习惯了。", 3000L)
                    }
                }
            },
            onFinale = {
                host.say("旁白", "镜像字拼出第四段：", 2400L) {
                    host.addMirrorCard("镜像字 · 第 4 段", "再问")
                }
                host.say("切科", "……", 2200L)
                host.say("切科", "同一双手，既造乐器，也造兵器。你自己想想，为什么。", 4200L)
                host.say("切科", "想知道他最后想的是什么？去山上。", 3600L) {
                    host.completeChapter(4)
                }
            },
            onTick = { dt, elapsed ->
                ly.components[TransformComponent::class.java]?.setPosition(Vector3(-5f, 2f + sin(elapsed * 1.4f) * 0.08f, -4f))
                curArmR += (targetArmR - curArmR) * min(1f, dt * 7f)
                curArmL += (targetArmL - curArmL) * min(1f, dt * 7f)
                arR.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(0f, 0f, curArmR))
                arL.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(0f, 0f, curArmL))
            },
        )
    }

    // ==================== CHAPTER 5: LOOK UP ====================
    private fun buildChapter5(h: SceneBuildHelper, host: ChapterHost): ChapterRuntime {
        val seen = mutableSetOf<String>()
        var screwSpeed = 35f
        var screwTargetSpeed = 35f
        var screwAngle = 0f
        var platformY = 0f
        var wingYaw = 48f

        fun framedStele(key: String, x: Float, y: Float, z: Float, height: Float) {
            val meta = DavinciCatalog.PAINTINGS[key]!!
            val w = height * meta.aspect
            h.shadow(x - 0.2f, 0.036f, z, 3.7f, 1.65f)
            h.box(2.4f, 3f, 0.4f, "#A9A89A", x, 1.5f, z)
            h.addFramedPainting(key, w, height, x, y, z + 0.24f, rotDegY = 0f)
        }

        h.cylinder(14f, 0.5f, "#A9A89A", 0f, -0.25f, 0f)
        h.surface("grass", 25f, 25f, 0.03f, round = true)
        h.tufts(0.03f, -3f to 7f, 3f to 7f, -5f to 4f, 5f to 4f, -8f to -2f,
            8f to -2f, -3f to -6f, 3f to -6f, -9f to 6f, 0f to -10f)
        h.plane(500f, 500f, h.pbr("#7A7E56", 1f, doubleSided = true), 0f, -38f, -40f, rotDegX = -90f)
        h.ridge(112f, 8f, "#96ABBC")
        h.ridge(87f, 3f, "#718C85")
        for (i in 0 until 30) {
            h.box(2f + (i % 3), 1.6f + (i % 4) * 0.5f, 2f, "#C9BFA6", -16f + (i % 6) * 5f, -37f, -50f - (i / 6) * 5f)
        }
        for (k in 0 until 12) {
            val a = k / 12f * (2f * PI.toFloat())
            h.box(0.3f, 0.5f, 0.3f, "#A9A89A", cos(a) * 13.6f, 0.25f, sin(a) * 13.6f)
        }
        framedStele("john", 7f, 2.1f, 2f, 1.8f)
        framedStele("anne", -7f, 2.1f, 2f, 1.8f)

        h.plant("P04_anne_tree", -10.5f, 0.03f, 5.5f, 1f, -32f)

        // Rising stone platform
        val pf = h.group(0f, 0f, -3f)
        h.shadow(-0.25f, 0.035f, -2.9f, 6.6f, 6.3f)
        h.shadow(-6.6f, 0.036f, -5.6f, 4.2f, 3.7f)
        h.shadow(-10.6f, 0.035f, 6f, 5.5f, 4f)
        h.marbleStep(2.45f, 0.5f, 0f, pf)
        h.marbleStep(1.8f, 0.08f, 0.5f, pf)

        // Aerial Screw M01
        val sc = h.group(-6f, 5f, -6f)
        if (h.addGlbProp("M01", 0f, 0f, 0f, 3.6f, 3.6f, 3.6f, rotDegY = 0f, parent = sc) == null) {
            for (k in 0 until 9) {
                h.torus(1.8f - k * 0.12f, 0.07f, "#C9BFA6", 0f, k * 0.22f - 0.9f, 0f, sc, rotDegX = 90f, rotDegZ = k * 20f)
            }
            h.cylinder(0.08f, 2.4f, OAK, 0f, 0f, 0f, sc)
            h.cylinder(0.9f, 0.2f, OAK, 0f, -1.3f, 0f, sc)
        }
        val sh = h.cylinder(1.8f, 0.02f, "#3A3632", -6f, 0.03f, -6f)

        // Ornithopter M02 (aligns toward player when standing at node C)
        data class WingBone(val entity: Entity, val mz: Float, val my: Float, val az: Float, var curZ: Float, var curY: Float)
        val op = h.group(0f, 6.5f, -9f)
        val bones = mutableListOf<WingBone>()
        if (h.addGlbProp("M02", 0f, 0f, 0f, 3.6f, 3.6f, 3.6f, rotDegY = 0f, parent = op) == null) {
            h.box(0.5f, 0.4f, 1.6f, "#8A6A4A", 0f, 0f, 0f, op)
            listOf(-1, 1).forEach { sd ->
                for (k in 0 until 5) {
                    val mz = ((k * 37 % 10) / 5f - 1f) * 60f + 12f
                    val my = ((k * 53 % 10) / 5f - 1f) * 45f
                    val az = sd * (6f + k * 10f)
                    val b = h.group(sd * 0.25f, 0f, -0.5f + k * 0.25f, op)
                    h.box(1.8f, 0.06f, 0.06f, OAK, sd * 0.9f, 0f, 0f, b)
                    bones.add(WingBone(b, mz, my, az, mz, my))
                }
            }
        }

        // Parachute M03
        val pc = h.group(7f, 5.5f, -5f)
        if (h.addGlbProp("M03", 0f, 0.1f, 0f, 3.6f, 3.6f, 3.6f, rotDegY = 0f, parent = pc) == null) {
            h.cone(1.5f, 1.4f, "#D6CCB4", 0f, 0.7f, 0f, pc, rotDegY = 45f)
            listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1).forEach { (a, b) ->
                h.cylinder(0.015f, 2.2f, OAK, a * 0.5f, -0.8f, b * 0.5f, pc, rotDegX = b * 11f, rotDegZ = -a * 11f)
            }
            h.sphere(0.12f, OAK, 0f, -1.9f, 0f, pc)
        }
        h.box(0.4f, 0.25f, 0.02f, "#E8E2D6", 0f, -2.15f, 0.1f, pc)

        val cecco = h.addCecco(2f, 7f)
        h.addHotspot("screw", "空气螺旋", -6f, 5f, -6f, 1.8f, labelOffsetY = -1.65f)
        h.addHotspot("wing", "扑翼机", 0f, 6.5f, -9f, 2.0f, labelOffsetY = -1.75f)
        h.addHotspot("chute", "降落伞绳结", 7f, 3.4f, -4.9f, 1.2f, labelOffsetY = -0.65f)
        h.addHotspot("john", "施洗者约翰", 7f, 2.1f, 2.3f, 1.3f, labelOffsetY = 1.55f)
        h.addHotspot("anne", "圣母子与圣安妮", -7f, 2.1f, 2.3f, 1.3f, labelOffsetY = 1.55f)

        val nodes = listOf(
            TeleportNode("A", 0f, 10f, 0f, -4f, 2f, 7f, ringY = 0.03f, label = "山顶入口"),
            TeleportNode("B", -4f, 0f, -6f, -6f, -2f, -2f, ringY = 0.03f, label = "空气螺旋"),
            TeleportNode("C", 0f, 2f, 0f, -9f, 2f, 0f, ringY = 0.03f, label = "扑翼机正前"),
            TeleportNode("D", 5f, 0f, 7f, -5f, 3f, -2f, ringY = 0.03f, label = "降落伞下"),
            TeleportNode("E", 0f, -3f, 0f, -9f, 2f, -3f, ringY = 0.58f, label = "升空石台"),
        )
        h.addTeleportNodes(nodes)
        val liftMarker = h.teleportRings.first { it.node.id == "E" }

        var runtimeRef: ChapterRuntime? = null
        val runtime = ChapterRuntime(
            chapterIndex = 5,
            root = h.root,
            cecco = cecco,
            helper = h,
            nodes = nodes,
            onBegin = {
                host.say("切科", "山顶。从这儿看，整个镇就像一幅画。", 3600L)
                host.say("切科", "来，往上看。别看我，看天。", 3000L)
                host.say("旁白", "天上悬着三件东西。", 4200L)
            },
            onHotspot = { id ->
                when (id) {
                    "screw" -> if (screwTargetSpeed > 150f) {
                        host.say("旁白", "螺旋转得很稳。")
                    } else {
                        screwTargetSpeed = 210f
                        if (host.collectClue("screw", "证据 1 · 空气螺旋", "螺旋转起来，影子落进地上的圆里。他在画图纸前，先看了鸟怎么飞。")) {
                            host.say("旁白", "风从螺旋下面压过来。")
                            host.say("切科", "他一辈子都在看鸟。", 2800L)
                        }
                    }
                    "wing" -> if (runtimeRef?.currentNodeId != "C") {
                        host.say("旁白", "从这里看，只是一堆散开的骨架。")
                        host.say("切科", "换个位置试试，正对着它（点「扑翼机正前」蓝点）。", 3000L)
                    } else if (host.collectClue("wing", "证据 2 · 扑翼机的翼骨", "站在正前方，散乱的翼骨合成一只鸟的剪影。")) {
                        host.say("旁白", "骨架在你面前，慢慢合成一只鸟。")
                        host.say("切科", "你看，鸟。", 2400L)
                    }
                    "chute" -> if (host.collectClue("chute", "证据 3 · 降落伞的绳结", "绳结下系着一块布，镜像字：", "然后——飞")) {
                        host.say("旁白", "绳结下，系着一块小布。字是反的。")
                        host.say("切科", "看完了，再动手。顺序别反了。", 3200L)
                    } else {
                        host.say("旁白", "布上：然后——飞。")
                    }
                    "john" -> {
                        host.say("旁白", "画中人的手指，笔直向上。")
                        host.say("切科", "别看我，看天。", 2400L)
                    }
                    "anne" -> {
                        host.say("旁白", "画里的远山和天空，比人物更安静。")
                        host.say("切科", "他把天空也一层层画出来了。", 3000L)
                    }
                }
            },
            onNodeArrived = { nodeId ->
                platformY = 0f
                pf.components[TransformComponent::class.java]?.setPosition(Vector3(0f, 0f, -3f))
                liftMarker.hitEntity.components[TransformComponent::class.java]?.setPosition(
                    Vector3(0f, liftMarker.node.ringY + 0.009f, -3f),
                )
                host.setCameraLift(0f)
                if (seen.add(nodeId)) {
                    when (nodeId) {
                        "B" -> host.say("切科", "抬头，那个像大螺丝的。")
                        "C" -> host.say("切科", "站这儿，对着它。别眨眼。", 2800L)
                        "D" -> host.say("切科", "那顶像帐篷的，是降落伞。", 2800L)
                        "E" -> host.say("切科", "站稳。在 VR 舒适模式下石台不会强行升空，以防晕动。", 3200L)
                    }
                }
            },
            onFinale = {
                host.say("旁白", "镜像字拼出第五段：", 2400L) {
                    host.addMirrorCard("镜像字 · 第 5 段", "然后——飞")
                }
                host.say("切科", "先看，再量，再记，再问……然后——飞。", 4200L)
                host.say("旁白", "山下，全镇的钟，同时响了。", 3200L) {
                    host.audio.playFinaleChime()
                }
                host.say("切科", "该回去了。", 2800L) {
                    host.completeChapter(5)
                }
            },
            onTick = { dt, elapsed ->
                screwSpeed += (screwTargetSpeed - screwSpeed) * min(1f, dt * 2f)
                screwAngle += screwSpeed * dt
                sc.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(0f, screwAngle, 0f))

                op.components[TransformComponent::class.java]?.setPosition(Vector3(0f, 6.5f + sin(elapsed * 1.4f) * 0.08f, -9f))
                pc.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(0f, 0f, sin(elapsed * 0.9f) * 2f))

                val aligned = runtimeRef?.currentNodeId == "C"
                wingYaw += ((if (aligned) 0f else 48f) - wingYaw) * min(1f, dt * 3f)
                val tilt = if (aligned) 0f else sin(elapsed) * 6f
                op.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(0f, wingYaw, tilt))

                // In VR Stage, avoid involuntary vertical lift when comfortMode is enabled
                val atPlatform = runtimeRef?.currentNodeId == "E" && !host.settings.comfortMode
                val targetY = if (atPlatform) 2.2f else 0f
                if (platformY != targetY) {
                    val step = dt * 0.65f
                    platformY += (targetY - platformY).coerceIn(-step, step)
                    host.setCameraLift(platformY)
                    liftMarker.hitEntity.components[TransformComponent::class.java]?.setPosition(Vector3(0f, platformY + liftMarker.node.ringY + 0.009f, -3f))
                    pf.components[TransformComponent::class.java]?.setPosition(Vector3(0f, platformY, -3f))
                }
            },
        )
        runtimeRef = runtime
        return runtime
    }

    // ==================== CHAPTER 6: FINALE (THE NOON BELL) ====================
    private fun buildChapter6(h: SceneBuildHelper, host: ChapterHost): ChapterRuntime {
        val seen = mutableSetOf<String>()
        val puzzle = DiscPuzzleState()
        var lightBlend = 0f
        var bellSwing = 0f
        var uncovering = false
        var uncoverProgress = 0f

        h.box(18f, 0.2f, 20f, "#8A7258", 0f, -0.1f, 0f)
        h.surface("wood_floor_deck", 18f, 20f, 0.006f)
        h.box(0.4f, 7f, 20f, "#D6CCB4", -9f, 3.5f, 0f)
        h.box(0.4f, 7f, 20f, "#D6CCB4", 9f, 3.5f, 0f)
        h.box(18f, 7f, 0.4f, "#CDC2A8", 0f, 3.5f, -10f)
        h.box(18f, 7f, 0.4f, "#CDC2A8", 0f, 3.5f, 10f)
        h.box(18f, 0.3f, 20f, "#A9795E", 0f, 7f, 0f)

        val lamps = listOf(
            Vector3(-6f, 5f, -4f),
            Vector3(6f, 5f, -4f),
            Vector3(-6f, 5f, 4f),
            Vector3(6f, 5f, 4f),
            Vector3(0f, 5f, -7f),
        ).map { pos ->
            val lightComp = PointLightComponent(Color4(0.95f, 0.89f, 0.76f, 1f), 0.2f, 14f)
            Entity().apply {
                components.set(lightComp)
                components[TransformComponent::class.java]?.setPosition(pos)
                h.root.addChild(this)
            }
            lightComp
        }

        data class FinaleCloth(val entity: Entity, val basePos: Vector3, val w: Float, val h: Float)
        val cloths = mutableListOf<FinaleCloth>()
        DavinciCatalog.GALLERY_KEYS.forEachIndexed { i, key ->
            val meta = DavinciCatalog.PAINTINGS[key]!!
            val ph = 1.9f
            val pw = ph * meta.aspect
            val sd = if (i < 3) -1f else 1f
            val z = -5f + (i % 3) * 5f
            h.addFramedPainting(key, pw, ph, sd * 8.75f, 2.8f, z, rotDegY = -sd * 90f)
            val cPos = Vector3(sd * 8.58f, 2.8f, z)
            val c = h.plane(pw + 0.36f, ph + 0.36f, h.pbr("#B9B2A4", 1f, doubleSided = true), cPos.x, cPos.y, cPos.z, rotDegY = -sd * 90f)
            cloths.add(FinaleCloth(c, cPos, pw + 0.36f, ph + 0.36f))
        }

        // M10 Wall Mechanism with 6 Interactive Discs
        val m10 = h.group(0f, 2.8f, -9.4f)
        h.box(7.2f, 4.8f, 0.2f, "#2E2620", 0f, 0f, -0.15f, m10)
        val hasM10Glb = h.addGlbProp("M10", 0f, 0f, 0.02f, 1.0f, 4.5f, 7.6f, rotDegY = -90f, parent = m10) != null
        val needles = mutableListOf<Entity>()
        val targetDegs = FloatArray(6) { 0f }
        val curDegs = FloatArray(6) { 0f }
        val cols = listOf(-2.2f, 0f, 2.2f)
        val rodTilts = listOf(6f, -11f, 6f)
        cols.forEachIndexed { r, x ->
            if (!hasM10Glb) h.box(0.1f, 3.8f, 0.1f, OAK, x, 0f, 0f, m10, rotDegZ = rodTilts[r])
            listOf(1.3f, -1.3f).forEachIndexed { j, y ->
                val i = r * 2 + j
                h.cylinder(0.65f, 0.12f, "#8A6A4A", x, y, 0.26f, m10, rotDegX = 90f)
                h.plane(1.15f, 1.15f, h.createDiscFaceMaterial(DavinciCatalog.DISCS[i].glyph), x, y, 0.34f, m10)
                val nd = h.group(x, y, 0.37f, m10)
                h.box(0.08f, 0.5f, 0.02f, "#5A2640", 0f, 0.25f, 0f, nd)
                needles.add(nd)
            }
        }

        // Bronze Bell S13
        val bl = h.group(0f, 6.4f, -6f)
        h.cylinder(0.03f, 1.2f, OAK, 0f, 0.6f, 0f, bl)
        h.cylinder(0.55f, 1.1f, "#8A6A4A", 0f, -0.55f, 0f, bl)

        val cecco = h.addCecco(3.2f, 2f)
        cols.forEachIndexed { r, x ->
            listOf(1.3f, -1.3f).forEachIndexed { j, y ->
                val idx = r * 2 + j
                h.addHotspot(
                    "d$idx",
                    "转动圆盘 ${idx + 1}「${DavinciCatalog.DISCS[idx].glyph}」",
                    x,
                    2.8f + y,
                    -9.00f,
                    0.72f,
                    labelOffsetY = if (j == 0) 0.92f else -0.92f,
                )
            }
        }
        h.addHotspot("bell", "铜钟", 0f, 5.9f, -6f, 1.0f, labelOffsetY = -1.05f)

        val nodes = listOf(
            TeleportNode("A", 0f, 6f, 0f, -9f, 3.2f, 2f, label = "圆盘机关前"),
            TeleportNode("B", -3f, 1f, -9f, 0f, -1f, -1f, label = "左墙画廊"),
            TeleportNode("C", 3f, 1f, 9f, 0f, 1f, -1f, label = "右墙画廊"),
        )
        h.addTeleportNodes(nodes)

        fun triggerSolve() {
            host.setProgressText("圆盘 6/6")
            host.say("旁白", "最后一枚圆盘对上了。杆件联动，齿咬住齿。", 3400L) {
                bellSwing = 1f
                uncovering = true
                host.audio.playBellChime()
            }
            host.say("旁白", "钟响了。灯一盏一盏亮起，六幅画的灰布一起滑落，晨光射进回廊。", 4800L)
            host.say("切科", "你发现了吧。其实，我一直在带你绕路。", 3400L)
            host.say("切科", "不是骗你。是想看看你会不会自己看见。", 3400L)
            host.say("切科", "那句话，不是他写的。是我们一代代补的。", 3600L)
            host.say("切科", "先看，再量，再记，再问——最后一段，“然后——飞”，是留给你的。", 4800L)
            host.say("旁白", "钟声落下。小镇安静了一会儿，然后，又开始转动。", 4600L) {
                host.completeChapter(6)
            }
        }

        return ChapterRuntime(
            chapterIndex = 6,
            root = h.root,
            cecco = cecco,
            helper = h,
            nodes = nodes,
            onBegin = {
                host.setProgressText("圆盘 0/6")
                host.say("切科", "回到钟楼底层了。", 2400L)
                host.say("切科", "灯还是暗的，对吧？", 2400L)
                host.say("旁白", "墙上，六枚圆盘停在各自的角度。每一枚，对应你走过的一章。", 4200L)
                host.say("旁白", "点圆盘转动它。上面的圆盘动，会带着下面的一起动。右侧面板有每枚的符号和目标角度。", 5400L)
            },
            onHotspot = { id ->
                if (id == "bell") {
                    host.say("切科", "钟不会自己响。得先让六枚圆盘各就各位。", 3000L)
                    host.say("切科", "每枚圆盘，对应你走过的一章。看看右侧圆盘卡。", 3000L)
                } else if (id.startsWith("d")) {
                    val idx = id.removePrefix("d").toIntOrNull()
                    if (idx != null && idx in 0..5 && !puzzle.solved) {
                        val hit = puzzle.rotateDisc(idx)
                        targetDegs[idx] -= 45f
                        if (idx % 2 == 0) targetDegs[idx + 1] -= 45f
                        host.audio.playTone(if (hit) 660.0 else 300.0 + idx * 30.0, durationSec = 0.35, gain = 0.14)
                        if (hit) host.audio.playTone(880.0, delayMs = 90L, durationSec = 0.35, gain = 0.12)
                        host.setProgressText("圆盘 ${puzzle.matchedCount()}/6")
                        if (puzzle.solved) {
                            triggerSolve()
                        }
                    }
                }
            },
            onNodeArrived = { nodeId ->
                if (seen.add(nodeId)) {
                    when (nodeId) {
                        "B" -> host.say("切科", "左边三幅，右边三幅。灰布底下，都是你见过的。", 3000L)
                        "C" -> host.say("切科", "别光看画。圆盘在等你。", 2600L)
                    }
                }
            },
            onFinale = {},
            onTick = { dt, elapsed ->
                for (i in 0 until 6) {
                    curDegs[i] += (targetDegs[i] - curDegs[i]) * min(1f, dt * 9f)
                    needles[i].components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(0f, 0f, curDegs[i]))
                }
                val targetLight = if (puzzle.solved) 1f else 0.15f
                lightBlend += (targetLight - lightBlend) * min(1f, dt * 1.8f)
                lamps.forEach { it.intensity = 0.18f + lightBlend * 0.95f }
                bellSwing *= 0.992f
                bl.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(0f, 0f, sin(elapsed * 5f) * bellSwing * 18f))

                if (uncovering && uncoverProgress < 1f) {
                    uncoverProgress = (uncoverProgress + dt / 3f).coerceAtMost(1f)
                    cloths.forEach { fc ->
                        fc.entity.components[TransformComponent::class.java]?.apply {
                            setPosition(Vector3(fc.basePos.x, fc.basePos.y - uncoverProgress * 1.2f, fc.basePos.z))
                            setScaleVector(Vector3(fc.w, fc.h * (1f - uncoverProgress * 0.7f).coerceAtLeast(0.05f), 1f))
                        }
                        fc.entity.enabled = uncoverProgress < 0.98f
                    }
                }
            },
        )
    }
}

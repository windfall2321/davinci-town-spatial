package com.davincitown.spatial.resources

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.davincitown.spatial.domain.DavinciCatalog
import com.davincitown.spatial.domain.TeleportNode
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class HotspotEntry(
    val id: String,
    val label: String,
    val hitEntity: Entity,
    val pulseEntity: Entity,
    val labelEntity: Entity,
    val billboardLabel: Boolean = true,
)

data class TeleportRingEntry(
    val node: TeleportNode,
    val ringEntity: Entity,
    val hitEntity: Entity,
    val labelEntity: Entity,
)

/**
 * Shared unit primitives, cached bright Tuscan PBR/Unlit materials, and cached painting textures.
 */
class SharedSceneResources(private val context: Context) {
    val environment = Environment(context)
    val unitBox: MeshResource = MeshResource.createBox(Vector3(1f, 1f, 1f), 0f).apply { toGlobal() }
    val unitSphere: MeshResource = MeshResource.createSphere(1f).apply { toGlobal() }
    val unitCylinder: MeshResource = MeshResource.createCylinder(1f, 1f).apply { toGlobal() }
    val unitCone: MeshResource = MeshResource.createCone(1f, 1f).apply { toGlobal() }
    val unitPlane: MeshResource = MeshResource.createPlane(1f, 1f, 0f).apply { toGlobal() }
    val unitTorus: MeshResource = MeshResource.createTorus(1f, 0.14f).apply { toGlobal() }
    val physicsMat: PhysicsMaterialResource = PhysicsMaterialResource().apply { toGlobal() }

    private val pbrCache = mutableMapOf<String, PhysicallyBasedMaterial>()
    private val unlitCache = mutableMapOf<String, UnlitMaterial>()
    private val paintingTextures = mutableMapOf<String, TextureResource>()
    private val paintingMaterials = mutableMapOf<String, UnlitMaterial>()
    private val decodedBitmaps = mutableMapOf<String, Bitmap>()
    private val glbTemplates = mutableMapOf<String, Entity>()

    suspend fun preloadGlbModels() {
        val modelAssets = mapOf(
            "C01" to "asset://models/C01_cecco.glb",
            "S01" to "asset://models/S01_frame_vertical.glb",
            "S02" to "asset://models/S02_frame_arch.glb",
            "S03" to "asset://models/S03_easel.glb",
            "S04" to "asset://models/S04_workbench.glb",
            "S05" to "asset://models/S05_mortar_pigments.glb",
            "S06" to "asset://models/S06_writing_desk.glb",
            "M01" to "asset://models/M01_aerial_screw.glb",
            "M02" to "asset://models/M02_ornithopter.glb",
            "M03" to "asset://models/M03_parachute.glb",
            "M04" to "asset://models/M04_armored_car.glb",
            "M05" to "asset://models/M05_giant_crossbow.glb",
            "M06" to "asset://models/M06_self_propelled_cart.glb",
            "M07" to "asset://models/M07_odometer_cart.glb",
            "M08" to "asset://models/M08_archimedes_screw.glb",
            "M09" to "asset://models/M09_gears.glb",
            "M10" to "asset://models/M10_linkage.glb",
            "M11" to "asset://models/M11_diving_suit.glb",
            "M13" to "asset://models/M13_swing_bridge.glb",
            "M14" to "asset://models/M14_ideal_city.glb",
            "M15" to "asset://models/M15_horse_head_lyre.glb",
        )
        modelAssets.forEach { (id, uri) ->
            if (!glbTemplates.containsKey(id)) {
                runCatching {
                    Entity.loadSuspend(uriString = uri)
                }.onSuccess { entity ->
                    glbTemplates[id] = entity
                }
            }
        }
    }

    fun cloneGlb(id: String): Entity? = glbTemplates[id]?.let { template ->
        runCatching { template.clone() }.getOrNull()
    }

    suspend fun preloadPaintingBitmaps() = withContext(Dispatchers.IO) {
        DavinciCatalog.PAINTINGS.forEach { (key, meta) ->
            if (!decodedBitmaps.containsKey(key) && !paintingTextures.containsKey(key)) {
                runCatching {
                    context.assets.open(meta.assetPath).use { stream ->
                        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
                        BitmapFactory.decodeStream(stream, null, opts)?.let { bmp ->
                            synchronized(decodedBitmaps) {
                                decodedBitmaps[key] = bmp
                            }
                        }
                    }
                }
            }
        }
    }

    fun hexColor(hex: String, alpha: Float = 1f, boost: Float = 1f): Color4 {
        val parsed = Color.parseColor(hex)
        return Color4(
            (Color.red(parsed) / 255f * boost).coerceIn(0f, 1f),
            (Color.green(parsed) / 255f * boost).coerceIn(0f, 1f),
            (Color.blue(parsed) / 255f * boost).coerceIn(0f, 1f),
            alpha,
        )
    }

    fun pbr(hex: String, roughness: Float = 0.9f, opacity: Float = 1f, doubleSided: Boolean = false): PhysicallyBasedMaterial {
        val key = "$hex:$roughness:$opacity:$doubleSided"
        return pbrCache.getOrPut(key) {
            val mode = if (opacity < 0.99f) BlendingMode.TRANSPARENT else BlendingMode.OPAQUE
            PhysicallyBasedMaterial.create(mode).apply {
                toGlobal()
                setBaseColor(hexColor(hex, opacity, boost = 1.08f))
                // Gentle ambient-emissive lift reproduces Three.js HemisphereLight warmth in Stage without IBL
                setEmissiveColor(hexColor(hex, 1f, boost = 0.24f))
                setRoughness(roughness)
                setMetallic(0.02f)
                if (opacity < 0.99f) setOpacity(opacity)
                if (doubleSided) setCullingMode(MaterialCullingMode.NONE)
            }
        }
    }

    fun unlit(hex: String, opacity: Float = 1f, doubleSided: Boolean = false): UnlitMaterial {
        val key = "$hex:$opacity:$doubleSided"
        return unlitCache.getOrPut(key) {
            val mode = if (opacity < 0.99f) BlendingMode.TRANSPARENT else BlendingMode.OPAQUE
            UnlitMaterial.create(mode).apply {
                toGlobal()
                setBaseColor(hexColor(hex, opacity))
                if (opacity < 0.99f) setOpacity(opacity)
                if (doubleSided) setCullingMode(MaterialCullingMode.NONE)
            }
        }
    }

    fun paintingMaterial(key: String, tintHex: String = "#FFFFFF"): UnlitMaterial {
        val matKey = "$key:$tintHex"
        return paintingMaterials.getOrPut(matKey) {
            val tex = paintingTextures.getOrPut(key) {
                val bmp = synchronized(decodedBitmaps) { decodedBitmaps.remove(key) } ?: run {
                    val meta = DavinciCatalog.PAINTINGS[key] ?: error("Unknown painting key: $key")
                    context.assets.open(meta.assetPath).use { BitmapFactory.decodeStream(it) }
                }
                TextureResource.create(bmp).apply { toGlobal() }.also { bmp.recycle() }
            }
            UnlitMaterial.create().apply {
                toGlobal()
                setBaseColor(hexColor(tintHex))
                setBaseColorTexture(tex)
                setCullingMode(MaterialCullingMode.NONE)
            }
        }
    }

    fun release() {
        environment.release()
        synchronized(decodedBitmaps) {
            decodedBitmaps.values.forEach { it.recycle() }
            decodedBitmaps.clear()
        }
        paintingMaterials.values.forEach { runCatching { it.close() } }
        paintingMaterials.clear()
        paintingTextures.values.forEach { runCatching { it.close() } }
        paintingTextures.clear()
        pbrCache.values.forEach { runCatching { it.close() } }
        pbrCache.clear()
        unlitCache.values.forEach { runCatching { it.close() } }
        unlitCache.clear()
        glbTemplates.values.forEach { runCatching { it.destroy(true) } }
        glbTemplates.clear()
        runCatching { unitBox.close() }
        runCatching { unitSphere.close() }
        runCatching { unitCylinder.close() }
        runCatching { unitCone.close() }
        runCatching { unitPlane.close() }
        runCatching { unitTorus.close() }
        runCatching { physicsMat.close() }
    }
}

class SceneBuildHelper(
    private val shared: SharedSceneResources,
    val root: Entity,
) {
    val environment get() = shared.environment
    var tutorialRope: Entity? = null
    private var ropeHighlighted = false

    fun focusTutorial(target: String?) {
        val rope = tutorialRope ?: return
        val highlight = target == "rope"
        if (highlight == ropeHighlighted) return
        rope.components[ModelComponent::class.java]?.materials?.set(0,
            if (highlight) unlit("#FFD466", doubleSided = true) else pbr("#7A6045"))
        ropeHighlighted = highlight
    }

    private val dynamicTextures = mutableListOf<TextureResource>()

    val entityToHotspotId = mutableMapOf<Entity, String>()
    val entityToNodeId = mutableMapOf<Entity, String>()
    val hotspots = mutableListOf<HotspotEntry>()
    val teleportRings = mutableListOf<TeleportRingEntry>()

    fun pbr(hex: String, roughness: Float = 0.9f, opacity: Float = 1f, doubleSided: Boolean = false): PhysicallyBasedMaterial =
        shared.pbr(hex, roughness, opacity, doubleSided)

    fun unlit(hex: String, opacity: Float = 1f, doubleSided: Boolean = false): UnlitMaterial =
        shared.unlit(hex, opacity, doubleSided)

    fun loadPaintingMaterial(key: String, tintHex: String = "#FFFFFF"): UnlitMaterial =
        shared.paintingMaterial(key, tintHex)

    fun createLabelMaterial(text: String, accentHex: String = "#FFD466", bgHex: String = "#F01C1610"): UnlitMaterial {
        val w = 640
        val h = 160
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(bgHex)
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(accentHex)
            style = Paint.Style.STROKE
            strokeWidth = 10f
        }
        val rect = RectF(10f, 10f, w - 10f, h - 10f)
        c.drawRoundRect(rect, 44f, 44f, bgPaint)
        c.drawRoundRect(rect, 44f, 44f, borderPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFFFFF")
            textSize = when {
                text.length > 10 -> 40f
                text.length > 7 -> 48f
                else -> 56f
            }
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val fm = textPaint.fontMetrics
        val baseline = h / 2f - (fm.ascent + fm.descent) / 2f
        c.drawText(text, w / 2f, baseline, textPaint)

        val tex = TextureResource.create(bmp).also {
            bmp.recycle()
            dynamicTextures.add(it)
        }
        return UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColorTexture(tex)
            setCullingMode(MaterialCullingMode.NONE)
        }
    }

    fun createNoteMaterial(forward: Boolean): UnlitMaterial {
        val bmp = Bitmap.createBitmap(512, 380, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.parseColor("#E8E2D6"))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4A3A2A")
            textSize = 24f
            typeface = Typeface.SERIF
        }
        val lines = listOf(
            "光从窗来，影从光生。",
            "柔和的明暗，薄薄的罩色，",
            "一层又一层，看不出笔触。",
            "我写下它，是为了让别人读得懂。",
            "去问问，那个抱白鼬的女人。",
        )
        c.save()
        if (!forward) {
            c.translate(512f, 0f)
            c.scale(-1f, 1f)
        }
        lines.forEachIndexed { idx, line -> c.drawText(line, 28f, 70f + idx * 56f, p) }
        c.restore()
        val tex = TextureResource.create(bmp).also {
            bmp.recycle()
            dynamicTextures.add(it)
        }
        return UnlitMaterial.create().apply {
            setBaseColorTexture(tex)
            setCullingMode(MaterialCullingMode.NONE)
        }
    }

    fun createLetterMaterial(): UnlitMaterial {
        val bmp = Bitmap.createBitmap(512, 380, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.parseColor("#E8E2D6"))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4A3A2A")
            textSize = 24f
            typeface = Typeface.SERIF
        }
        val lines = listOf(
            "战争的器械：弩炮、战车……",
            "桥与水闸；",
            "乐器与机关；",
            "城的图纸；",
        )
        c.save()
        c.translate(512f, 0f)
        c.scale(-1f, 1f)
        lines.forEachIndexed { idx, line -> c.drawText(line, 28f, 70f + idx * 56f, p) }
        c.restore()
        val tex = TextureResource.create(bmp).also {
            bmp.recycle()
            dynamicTextures.add(it)
        }
        return UnlitMaterial.create().apply {
            setBaseColorTexture(tex)
            setCullingMode(MaterialCullingMode.NONE)
        }
    }

    fun createDiscFaceMaterial(glyph: String): UnlitMaterial {
        val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.parseColor("#E8E2D6"))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#7A6045")
            textSize = 62f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.SERIF
        }
        c.drawText(glyph, 64f, 84f, p)
        val tex = TextureResource.create(bmp).also {
            bmp.recycle()
            dynamicTextures.add(it)
        }
        return UnlitMaterial.create().apply {
            setBaseColorTexture(tex)
            setCullingMode(MaterialCullingMode.NONE)
        }
    }

    fun group(x: Float = 0f, y: Float = 0f, z: Float = 0f, parent: Entity = root): Entity {
        return Entity().apply {
            components[TransformComponent::class.java]?.setPosition(Vector3(x, y, z))
            parent.addChild(this)
        }
    }

    fun addMesh(
        mesh: MeshResource,
        material: Material,
        x: Float,
        y: Float,
        z: Float,
        parent: Entity = root,
        rotDegX: Float = 0f,
        rotDegY: Float = 0f,
        rotDegZ: Float = 0f,
        scaleX: Float = 1f,
        scaleY: Float = 1f,
        scaleZ: Float = 1f,
    ): Entity {
        return Entity().apply {
            val model = ModelComponent(mesh, material)
            components.set(model)
            components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(x, y, z))
                if (rotDegX != 0f || rotDegY != 0f || rotDegZ != 0f) {
                    setEulerAngles(EulerAngles(rotDegX, rotDegY, rotDegZ))
                }
                if (scaleX != 1f || scaleY != 1f || scaleZ != 1f) {
                    setScaleVector(Vector3(scaleX, scaleY, scaleZ))
                }
            }
            parent.addChild(this)
        }
    }

    private var sky: Entity? = null

    fun centerSky(position: Vector3) {
        sky?.components[TransformComponent::class.java]?.setPosition(position)
    }

    fun skyDome(hex: String, outdoor: Boolean): Entity = addMesh(
        if (outdoor) panoramaMesh() else shared.unitSphere,
        if (outdoor) environment.material("sky") else unlit(hex, doubleSided = true),
        0f, 0f, 0f,
        scaleX = 140f, scaleY = 140f, scaleZ = 140f,
    ).also { sky = it }

    private fun buildingMaterial(hex: String, roughness: Float): Material = when (hex) {
        "#A9A89A", "#8F8F86", "#B9B8A8", "#CDC2A8", "#C9BFA6" -> environment.material("marble")
        "#D6CCB4" -> environment.material("white_plaster_02")
        "#665444" -> environment.material("bark_willow")
        else -> pbr(hex, roughness)
    }

    fun box(
        w: Float,
        h: Float,
        d: Float,
        hex: String,
        x: Float,
        y: Float,
        z: Float,
        parent: Entity = root,
        roughness: Float = 0.9f,
        rotDegX: Float = 0f,
        rotDegY: Float = 0f,
        rotDegZ: Float = 0f,
    ): Entity = addMesh(
        shared.unitBox,
        buildingMaterial(hex, roughness),
        x, y, z, parent, rotDegX, rotDegY, rotDegZ,
        scaleX = w, scaleY = h, scaleZ = d,
    )

    fun cylinder(
        radius: Float,
        height: Float,
        hex: String,
        x: Float,
        y: Float,
        z: Float,
        parent: Entity = root,
        roughness: Float = 0.9f,
        rotDegX: Float = 0f,
        rotDegY: Float = 0f,
        rotDegZ: Float = 0f,
    ): Entity = addMesh(
        shared.unitCylinder,
        buildingMaterial(hex, roughness),
        x, y, z, parent, rotDegX, rotDegY, rotDegZ,
        scaleX = radius, scaleY = height, scaleZ = radius,
    )

    fun sphere(
        radius: Float,
        hex: String,
        x: Float,
        y: Float,
        z: Float,
        parent: Entity = root,
        roughness: Float = 0.9f,
        opacity: Float = 1f,
        scaleY: Float = 1f,
    ): Entity = addMesh(
        shared.unitSphere,
        pbr(hex, roughness, opacity),
        x, y, z, parent,
        scaleX = radius, scaleY = radius * scaleY, scaleZ = radius,
    )

    fun cone(
        radius: Float,
        height: Float,
        hex: String,
        x: Float,
        y: Float,
        z: Float,
        parent: Entity = root,
        roughness: Float = 0.9f,
        rotDegX: Float = 0f,
        rotDegY: Float = 0f,
        rotDegZ: Float = 0f,
    ): Entity = addMesh(
        shared.unitCone,
        pbr(hex, roughness),
        x, y, z, parent, rotDegX, rotDegY, rotDegZ,
        scaleX = radius, scaleY = height, scaleZ = radius,
    )

    fun plane(
        w: Float,
        h: Float,
        material: Material,
        x: Float,
        y: Float,
        z: Float,
        parent: Entity = root,
        rotDegX: Float = 0f,
        rotDegY: Float = 0f,
        rotDegZ: Float = 0f,
    ): Entity = addMesh(
        shared.unitPlane,
        material,
        x, y, z, parent, rotDegX, rotDegY, rotDegZ,
        scaleX = w, scaleY = h, scaleZ = 1f,
    )

    fun torus(
        majorRadius: Float,
        minorRadius: Float,
        hex: String,
        x: Float,
        y: Float,
        z: Float,
        parent: Entity = root,
        rotDegX: Float = 0f,
        rotDegY: Float = 0f,
        rotDegZ: Float = 0f,
    ): Entity = addMesh(
        shared.unitTorus,
        pbr(hex, 0.85f),
        x, y, z, parent, rotDegX, rotDegY, rotDegZ,
        scaleX = majorRadius, scaleY = majorRadius, scaleZ = (minorRadius / 0.14f).coerceAtLeast(0.2f),
    )

    fun addCecco(x: Float = 2f, z: Float = 6f): Entity {
        val g = group(x, 0f, z)
        val ceccoModel = shared.cloneGlb("C01")
        if (ceccoModel != null) {
            // C01_cecco.glb raw bounds: X=0.40 (depth), Y=1.00 (height, centered at 0), Z=0.816 (width)
            ceccoModel.components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(0f, 0.88f, 0f))
                setEulerAngles(EulerAngles(0f, -90f, 0f))
                setScaleVector(Vector3(1.76f, 1.76f, 1.76f))
            }
            g.addChild(ceccoModel)
        } else {
            cylinder(0.085f, 0.5f, "#7A6045", -0.12f, 0.25f, 0f, g)
            cylinder(0.085f, 0.5f, "#7A6045", 0.12f, 0.25f, 0f, g)
            cylinder(0.28f, 0.9f, "#66748A", 0f, 0.95f, 0f, g)
            sphere(0.17f, "#B58A6A", 0f, 1.62f, 0f, g)
            sphere(0.19f, "#8A6A4A", 0f, 1.68f, 0f, g, scaleY = 0.65f)
            sphere(0.19f, "#5A4030", 0f, 1.58f, -0.05f, g)
        }
        return g
    }

    // Clones share the GLB mesh and texture resources for the lifetime of this chapter.
    private val plants = mutableMapOf<String, Entity>()
    fun plant(name: String, x: Float, y: Float, z: Float, scale: Float, yaw: Float) {
        val model = plants[name]?.clone() ?: environment.loadModel(name).also { plants[name] = it }
        model.components[TransformComponent::class.java]?.apply {
            setPosition(Vector3(x, y, z))
            setScaleVector(Vector3(scale, scale, scale))
            setEulerAngles(EulerAngles(0f, yaw, 0f))
        }
        root.addChild(model)
    }

    /**
     * Adds an ornate 3D GLB painting frame (S02 arched frame for "rocks", S01 vertical frame for others)
     * with the painting texture plane Contain-fitted & recessed cleanly inside the frame's inner opening
     * (in front of the recessed backing board, behind the raised front molding, facing +Z in local holder space).
     */
    fun addFramedPainting(
        key: String,
        w: Float,
        h: Float,
        x: Float,
        y: Float,
        z: Float,
        rotDegY: Float = 0f,
        tintHex: String = "#FFFFFF",
        parent: Entity = root,
    ): Entity {
        val holder = group(x, y, z, parent).apply {
            setName("Framed_Painting_$key")
            if (rotDegY != 0f) {
                components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(0f, rotDegY, 0f))
            }
        }
        val isArch = key == "rocks"
        val frameId = if (isArch) "S02" else "S01"
        val frameModel = shared.cloneGlb(frameId)
        val frameDepth = 0.16f

        // Exact JPG aspect ratios so paintings are never stretched or cropped
        val actualAspect = when (key) {
            "ginevra" -> 620f / 640f
            "rocks" -> 415f / 640f
            "mona" -> 437f / 640f
            "ermine" -> 475f / 640f
            "anne" -> 480f / 640f
            "john" -> 494f / 640f
            "ms" -> 379f / 520f
            else -> (w / h).coerceAtLeast(0.1f)
        }

        if (frameModel != null) {
            // Raycast-verified GLB geometry (rotated -90 deg Y so local +X -> holder +Z):
            // S01_frame_vertical raw: X=0.2476 (depth), Y=0.9995 (h), Z=0.8247 (w);
            //   inner recessed cavity: |z| <= 0.32 (77.6% W), |y| <= 0.40 (80.0% H);
            //   flat wood backing front at raw X = +0.0510 -> scaled Z = +0.0330m;
            //   raised outer molding front at raw X = +0.085..+0.124 -> scaled Z = +0.055..+0.080m.
            // S02_frame_arch raw: X=0.1304 (depth), Y=0.9995 (h), Z=0.7017 (w);
            //   hollow arched opening: |z| < 0.19 (54.2% W), y in [-0.35, +0.31] (66.0% H, center y=-0.02);
            //   front arch molding at raw X = +0.0247..+0.0652 -> scaled Z = +0.030..+0.080m.
            val rawThick = if (isArch) 0.1304f else 0.2476f
            val rawWidth = if (isArch) 0.7017f else 0.8247f
            val innerWRatio = if (isArch) 0.56f else 0.72f
            val innerHRatio = if (isArch) 0.68f else 0.76f

            // Outer frame sized to wrap the target painting cleanly without overflowing walls/neighbors
            val targetW = (w / innerWRatio).coerceAtMost(w + 0.88f)
            val targetH = (h / innerHRatio).coerceAtMost(h + 0.88f)
            frameModel.setName("Frame_Mesh_$key")
            frameModel.components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(0f, 0f, 0f))
                setEulerAngles(EulerAngles(0f, -90f, 0f))
                setScaleVector(Vector3(frameDepth / rawThick, targetH / 0.9995f, targetW / rawWidth))
            }
            holder.addChild(frameModel)

            if (isArch) {
                // Arched mesh matching S02's semicircular opening (tucked slightly behind the +0.030m front molding,
                // excluding white scan borders of rocks.jpg so corners never clip across the arch).
                val archW = targetW * 0.58f
                val archH = targetH * 0.70f
                val paintY = -targetH * 0.02f
                val paintZ = 0.012f
                archedPainting(
                    width = archW,
                    height = archH,
                    x = 0f,
                    y = paintY,
                    z = paintZ,
                    parent = holder,
                    rotDegY = 0f,
                    tintHex = tintHex,
                ).apply {
                    setName("Painting_Texture_$key")
                }
            } else {
                // Contain-fit Painting_Texture inside S01's recessed cavity (zero spillover, zero stretching)
                val availW = targetW * innerWRatio
                val availH = targetH * innerHRatio
                val (paintW, paintH) = if (actualAspect > availW / availH) {
                    availW to (availW / actualAspect)
                } else {
                    (availH * actualAspect) to availH
                }
                // 9mm in front of the +0.033m wood backing, well behind the +0.055..+0.080m raised molding
                val paintZ = 0.042f
                plane(paintW, paintH, loadPaintingMaterial(key, tintHex), 0f, 0f, paintZ, holder).apply {
                    setName("Painting_Texture_$key")
                }
            }
        } else {
            box(w + 0.3f, h + 0.3f, 0.1f, "#7A6045", 0f, 0f, 0f, holder)
            plane(w, h, loadPaintingMaterial(key, tintHex), 0f, 0f, 0.06f, holder)
        }
        return holder
    }

    fun addGlbProp(
        id: String,
        x: Float,
        y: Float,
        z: Float,
        scaleX: Float,
        scaleY: Float,
        scaleZ: Float,
        rotDegY: Float = -90f,
        parent: Entity = root,
    ): Entity? {
        val model = shared.cloneGlb(id) ?: return null
        model.components[TransformComponent::class.java]?.apply {
            setPosition(Vector3(x, y, z))
            if (rotDegY != 0f) setEulerAngles(EulerAngles(0f, rotDegY, 0f))
            setScaleVector(Vector3(scaleX, scaleY, scaleZ))
        }
        parent.addChild(model)
        return model
    }

    /**
     * VR-adapted hotspot: visible golden orb + glowing outer halo + 3D floating label are ALL children
     * of the interactable hit entity, so HoverEffectComponent illuminates them immediately on ray hover!
     */
    fun addHotspot(
        id: String,
        label: String,
        x: Float,
        y: Float,
        z: Float,
        radius: Float = 0.85f,
        parent: Entity = root,
        labelOffsetY: Float = 0.58f,
        billboardLabel: Boolean = true,
        entityName: String? = null,
        markerX: Float = 0f,
        markerZ: Float = 0f,
    ): HotspotEntry {
        val hitRadius = radius.coerceAtLeast(0.85f)
        val hit = Entity().apply {
            if (!entityName.isNullOrBlank()) setName(entityName)
            components[TransformComponent::class.java]?.setPosition(Vector3(x, y, z))
            components.set(
                CollisionComponent(
                    collisionShape = listOf(ShapeResource.createSphere(hitRadius)),
                    physicsMaterial = shared.physicsMat,
                ),
            )
            components.set(InteractableComponent())
            components.set(HoverEffectComponent())
            parent.addChild(this)
        }
        // Bright golden core + translucent halo as children of hit so HoverEffectComponent highlights them!
        val pulseHolder = group(markerX, 0f, markerZ, hit)
        val core = addMesh(
            shared.unitSphere,
            unlit("#FFD86B"),
            0f, 0f, 0f, pulseHolder,
            scaleX = 0.14f, scaleY = 0.14f, scaleZ = 0.14f,
        )
        val halo = addMesh(
            shared.unitSphere,
            unlit("#FFF0A6", opacity = 0.35f),
            0f, 0f, 0f, pulseHolder,
            scaleX = 0.25f, scaleY = 0.25f, scaleZ = 0.25f,
        )
        // Floating 3D Chinese label plaque above the orb (billboarded toward player in DavinciAnimationSystem)
        val labelHolder = group(markerX, labelOffsetY, markerZ, hit)
        val labelPlane = plane(
            w = 1.45f,
            h = 0.38f,
            material = createLabelMaterial(label, "#FFD466"),
            x = 0f, y = 0f, z = 0f,
            parent = labelHolder,
        )

        entityToHotspotId[hit] = id
        entityToHotspotId[core] = id
        entityToHotspotId[halo] = id
        entityToHotspotId[labelPlane] = id

        val entry = HotspotEntry(id, label, hit, pulseHolder, labelHolder, billboardLabel)
        hotspots.add(entry)
        return entry
    }

    // The thin marker follows the floor, while the larger hit volume stays easy to select.
    fun addTeleportNodes(nodes: List<TeleportNode>) {
        val blue = unlit("#36B5FF", doubleSided = true)
        nodes.forEach { n ->
            val hit = Entity().apply {
                components[TransformComponent::class.java]?.setPosition(Vector3(n.posX, n.ringY + 0.009f, n.posZ))
                components.set(
                    CollisionComponent(
                        collisionShape = listOf(ShapeResource.createBox(Vector3(2.2f, 1.4f, 2.2f))),
                        physicsMaterial = shared.physicsMat,
                    ),
                )
                components.set(InteractableComponent())
                components.set(HoverEffectComponent())
                root.addChild(this)
            }
            val dot = addMesh(
                shared.unitCylinder, blue, 0f, 0f, 0f, hit,
                scaleX = 0.48f, scaleY = 0.006f, scaleZ = 0.48f,
            )
            val destText = if (n.label.isNotBlank()) "➜ 移动到 ${n.label}" else "➜ 移动到此处 (${n.id})"
            val labelHolder = group(0f, 0.83f, 0f, hit)
            val labelPlane = plane(
                w = 1.92f,
                h = 0.46f,
                material = createLabelMaterial(destText, accentHex = "#5CC8FF", bgHex = "#F2132436"),
                x = 0f, y = 0f, z = 0f,
                parent = labelHolder,
            )

            entityToNodeId[hit] = n.id
            entityToNodeId[dot] = n.id
            entityToNodeId[labelPlane] = n.id
            teleportRings.add(TeleportRingEntry(n, dot, hit, labelHolder))
        }
    }

    fun closeDynamicTextures() {
        dynamicTextures.forEach { runCatching { it.close() } }
        dynamicTextures.clear()
    }
}

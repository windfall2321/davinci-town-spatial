package com.davincitown.spatial.resources

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.pico.spatial.core.ecs.BoundingBox
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelFormat
import com.pico.spatial.core.ecs.resource.*
import com.pico.spatial.core.math.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// Poly Haven CC0: Leafy Grass, Kloofendal 48d Partly Cloudy (Pure Sky),
// Stone Floor, Rocky Terrain 02, Bark Willow, White Plaster 02 and Wood Floor Deck.
// Warm white marble: ambientCG Marble001 (CC0).
class Environment(private val context: Context) {
    private val materials = mutableMapOf<String, Material>()
    private val textures = mutableListOf<TextureResource>()

    private fun texture(name: String): TextureResource {
        val bitmap = if (name == "shadow") {
            Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).apply {
                val paint = Paint().apply {
                    shader = RadialGradient(64f, 64f, 64f, intArrayOf(0x780F160A, 0x580F160A, 0),
                        floatArrayOf(0f, 0.63f, 1f), Shader.TileMode.CLAMP)
                }
                Canvas(this).drawPaint(paint)
            }
        } else context.assets.open("environment/$name.jpg").use { BitmapFactory.decodeStream(it) }
        return try {
            TextureResource.create(bitmap).apply {
                toGlobal()
                textures.add(this)
            }
        } finally {
            bitmap.recycle()
        }
    }

    fun material(name: String): Material = materials.getOrPut(name) {
        if (name == "shadow") {
            UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
                toGlobal()
                setBaseColorTexture(texture(name))
                setCullingMode(MaterialCullingMode.NONE)
            }
        } else if (name == "sky") {
            UnlitMaterial.create().apply {
                toGlobal()
                setBaseColorTexture(texture(name))
                setCullingMode(MaterialCullingMode.NONE)
            }
        } else {
            PhysicallyBasedMaterial.create().apply {
                toGlobal()
                setBaseColorTexture(texture(name))
                if (name == "grass") {
                    setBaseColor(Color4(0.62f, 1f, 0.52f, 1f))
                    setNormalTexture(texture("grass_normal"))
                }
                if (name == "white_plaster_02") setEmissiveColor(Color4(0.15f, 0.13f, 0.1f, 1f))
                setMetallic(0f)
                setRoughness(0.94f)
            }
        }
    }

    fun loadModel(name: String): Entity =
        context.assets.open("environment/$name.glb").use { Entity.load(it, ModelFormat.GLTF) }

    fun release() {
        materials.values.forEach { it.close() }
        textures.forEach { it.close() }
        materials.clear()
        textures.clear()
    }
}

// One horizontal polygon with metre-based UVs, including the summit's circular lawn.
fun SceneBuildHelper.surface(name: String, width: Float, depth: Float, y: Float,
                             x: Float = 0f, z: Float = 0f, round: Boolean = false) {
    val points = if (round) List(64) { i ->
        val a = (-2 * PI * i / 64).toFloat()
        Vector3(cos(a) * width / 2, 0f, sin(a) * depth / 2)
    } else listOf(Vector3(-width/2, 0f, depth/2), Vector3(width/2, 0f, depth/2),
        Vector3(width/2, 0f, -depth/2), Vector3(-width/2, 0f, -depth/2))
    val indices = (1 until points.lastIndex).flatMap { listOf(0, it, it + 1) }
    val model = MeshModel(points, indices, points.map { Vector3(0f, 1f, 0f) },
        points.map { Vector4(1f, 0f, 0f, -1f) }, points.map { Vector2(it.x / 4f, it.z / 4f) })
    val bounds = BoundingBox(Vector3(0f, 0f, 0f), Vector3(width/2, 0.01f, depth/2))
    val mesh = MeshResource.createWithMeshModel(model, bounds, "floor_$name")
    addMesh(mesh, environment.material(name), x, y, z)
}

// Batch all tufts into a single opaque mesh. No per-blade entities or frame updates.
fun SceneBuildHelper.tufts(y: Float, vararg beds: Pair<Float, Float>) {
    val random = Random(1452)
    val vertices = mutableListOf<Vector3>()
    for ((x, z) in beds) repeat(135) {
        val cx = x + random.nextFloat() * 2.8f - 1.4f
        val cz = z + random.nextFloat() * 2f - 1f
        repeat(10) {
            val a = random.nextFloat() * 6.283f
            val dx = cos(a)
            val dz = sin(a)
            val height = 0.06f + random.nextFloat() * 0.18f
            vertices.add(Vector3(cx - dz * 0.014f, 0f, cz + dx * 0.014f))
            vertices.add(Vector3(cx + dz * 0.014f, 0f, cz - dx * 0.014f))
            vertices.add(Vector3(cx + dx * height * 0.6f, height, cz + dz * height * 0.6f))
        }
    }
    val model = MeshModel(vertices, vertices.indices.toList(), vertices.map { Vector3(0f, 1f, 0f) })
    val bounds = BoundingBox(Vector3(0f, 0f, 0f), Vector3(40f, 1f, 40f))
    val mesh = MeshResource.createWithMeshModel(model, bounds, "meadow")
    addMesh(mesh, unlit("#607938", doubleSided = true), 0f, y, 0f)
}

// Two opaque silhouettes hide the edge of the valley without a full terrain mesh.
fun SceneBuildHelper.ridge(radius: Float, elevation: Float, color: String) {
    val points = mutableListOf<Vector3>()
    val indices = mutableListOf<Int>()
    for (i in 0..192) {
        val a = (2 * PI * i / 192).toFloat()
        val height = elevation + 2.5f * sin(5 * a + radius) + 1.4f * cos(9 * a) +
            0.6f * sin(23 * a + radius) + 0.25f * cos(48 * a)
        val x = cos(a) * radius
        val z = sin(a) * radius
        val j = points.size
        points.add(Vector3(x, -40f, z))
        points.add(Vector3(x, height, z))
        if (i > 0) indices.addAll(listOf(j - 2, j - 1, j, j, j - 1, j + 1))
    }
    val bounds = BoundingBox(Vector3(0f, 0f, 0f), Vector3(radius, 45f, radius))
    val mesh = MeshResource.createWithMeshModel(MeshModel(points, indices), bounds, "ridge_$radius")
    addMesh(mesh, unlit(color, doubleSided = true), 0f, 0f, 0f)
}

// Separate cap and rim UVs prevent the full stone slab from being squeezed into a narrow band.
fun SceneBuildHelper.marbleStep(radius: Float, height: Float, y: Float, parent: Entity) {
    val points = mutableListOf<Vector3>()
    val normals = mutableListOf<Vector3>()
    val uv = mutableListOf<Vector2>()
    val faces = mutableListOf<Int>()
    for (i in 0..64) {
        val angle = (i * PI / 32).toFloat()
        val x = radius * cos(angle)
        val z = radius * sin(angle)
        val j = points.size
        points.add(Vector3(x, height, z))
        normals.add(Vector3(0f, 1f, 0f))
        uv.add(Vector2(x / 3f, z / 3f))
        for (level in 0..1) {
            points.add(Vector3(x, height * level, z))
            normals.add(Vector3(cos(angle), 0f, sin(angle)))
            uv.add(Vector2(i / 16f, height * level / 2.5f))
        }
        if (i > 0) faces.addAll(listOf(j - 2, j - 1, j + 1, j + 1, j - 1, j + 2))
        if (i in 2..63) faces.addAll(listOf(0, j, j - 3))
    }
    val model = MeshModel(points, faces, normals, emptyList(), uv)
    val bounds = BoundingBox(Vector3(0f, height/2, 0f), Vector3(radius, height/2, radius))
    val mesh = MeshResource.createWithMeshModel(model, bounds, "marble_$radius")
    addMesh(mesh, environment.material("marble"), 0f, y, 0f, parent)
}

// Match the semicircular top of the original painting, excluding its white scan margins.
fun SceneBuildHelper.archedPainting(
    width: Float,
    height: Float,
    x: Float,
    y: Float,
    z: Float,
    parent: Entity = root,
    rotDegY: Float = -90f,
    tintHex: String = "#FFFFFF",
): Entity {
    val radius = width / 2f
    val bottom = -height / 2f
    val points = mutableListOf<Vector3>()
    val uv = mutableListOf<Vector2>()
    val indices = mutableListOf<Int>()
    for (i in 0..32) {
        val angle = (PI * i / 32).toFloat()
        val horizontal = -radius * cos(angle)
        val top = height / 2f - radius + radius * sin(angle)
        val u = 0.5f + horizontal / width * 0.94f
        points.add(Vector3(horizontal, bottom, 0f))
        points.add(Vector3(horizontal, top, 0f))
        uv.add(Vector2(u, 0.02f))
        uv.add(Vector2(u, 0.5f + top / height * 0.96f))
        val j = i * 2
        if (i > 0) indices.addAll(listOf(j - 2, j, j - 1, j - 1, j, j + 1))
    }
    val mesh = MeshModel(points, indices, points.map { Vector3(0f, 0f, 1f) }, emptyList(), uv)
    val bounds = BoundingBox(Vector3(0f, 0f, 0f), Vector3(radius, height / 2f, 0.01f))
    return addMesh(
        MeshResource.createWithMeshModel(mesh, bounds, "rocks_arch_${width}_${height}"),
        loadPaintingMaterial("rocks", tintHex),
        x,
        y,
        z,
        parent = parent,
        rotDegY = rotDegY,
    )
}

// Equirectangular panorama: the horizon must stay at v=0.5 for every azimuth.
// Duplicate the seam vertices so no triangle interpolates across the whole texture.
fun panoramaMesh(): MeshResource {
    val columns = 96
    val rows = 48
    val points = mutableListOf<Vector3>()
    val uv = mutableListOf<Vector2>()
    val indices = mutableListOf<Int>()
    for (row in 0..rows) {
        val v = row.toFloat() / rows
        val latitude = (v - 0.5f) * PI
        val radius = cos(latitude).toFloat()
        for (column in 0..columns) {
            val u = column.toFloat() / columns
            val angle = (u - 0.5f) * 2 * PI
            val i = points.size
            points.add(Vector3(radius * sin(angle).toFloat(), sin(latitude).toFloat(), -radius * cos(angle).toFloat()))
            uv.add(Vector2(u, v))
            if (row == 0 || column == 0) continue
            val below = i - columns - 1
            if (row > 1) indices.addAll(listOf(below - 1, below, i))
            if (row < rows) indices.addAll(listOf(below - 1, i, i - 1))
        }
    }
    val normals = points.map { Vector3(-it.x, -it.y, -it.z) }
    val bounds = BoundingBox(Vector3(0f, 0f, 0f), Vector3(1f, 1f, 1f))
    return MeshResource.createWithMeshModel(MeshModel(points, indices, normals, emptyList(), uv), bounds, "panorama")
}

package com.davincitown.spatial.domain

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class ChapterInfo(
    val index: Int,
    val label: String,
    val title: String,
    val englishSubtitle: String,
    val bgHex: String,
)

data class DiscInfo(
    val index: Int,
    val glyph: String,
    val targetAngleDeg: Int,
) {
    val directionLabel: String
        get() = DavinciCatalog.DIRECTIONS[(targetAngleDeg / 45) % 8]
}

data class PaintingMeta(
    val key: String,
    val assetPath: String,
    val width: Int,
    val height: Int,
    val displayName: String,
) {
    val aspect: Float get() = width.toFloat() / height.toFloat()
}

data class TeleportNode(
    val id: String,
    val posX: Float,
    val posZ: Float,
    val lookX: Float,
    val lookZ: Float,
    val ceccoX: Float,
    val ceccoZ: Float,
    val ringY: Float = 0.006f,
    val label: String = "",
)

data class ClueCard(
    val chapterIndex: Int,
    val id: String,
    val title: String,
    val body: String,
    val mirrorText: String? = null,
)

data class GameSettings(
    val volume: Float = 0.8f,
    val subtitleSpeed: Float = 0f,
    val fontSizeSp: Float = 19f,
    val comfortMode: Boolean = false,
    val tutorialFocus: Boolean = true,
    val showHints: Boolean = true,
    val unlockAll: Boolean = false,
)

data class GameProgress(
    val doneChapters: Set<Int> = emptySet(),
)

enum class GamePhase {
    MENU,
    PLAYING,
    CHAPTER_COMPLETE,
    END_SCREEN,
}

enum class OverlayTab {
    EVIDENCE,
    CHAPTERS,
    SETTINGS,
}

data class InverseRootTransform(
    val posX: Float,
    val posY: Float,
    val posZ: Float,
    val yawDeg: Float,
)

object DavinciCatalog {
    val DIRECTIONS = listOf("正上", "右上", "正右", "右下", "正下", "左下", "正左", "左上")

    val CHAPTERS = listOf(
        ChapterInfo(0, "序章 · 新手教程", "无人拉绳的钟", "Prologue · Tutorial · The Bell Without a Hand", "#B7C6D2"),
        ChapterInfo(1, "第一章", "刺柏与流水", "Chapter I · Juniper and Running Water", "#A3BACB"),
        ChapterInfo(2, "第二章", "岩缝里的路", "Chapter II · The Path Through the Rocks", "#4A5A58"),
        ChapterInfo(3, "第三章", "镜中字", "Chapter III · Words in the Mirror", "#C9C2AE"),
        ChapterInfo(4, "第四章", "两张面孔", "Chapter IV · Two Faces", "#8A949C"),
        ChapterInfo(5, "第五章", "向上看", "Chapter V · Look Up", "#A3BACB"),
        ChapterInfo(6, "终章", "正午的钟", "Finale · The Noon Bell", "#8A7A66"),
    )

    val DISCS = listOf(
        DiscInfo(0, "钟", 45),
        DiscInfo(1, "水", 135),
        DiscInfo(2, "路", 270),
        DiscInfo(3, "镜", 90),
        DiscInfo(4, "琴", 180),
        DiscInfo(5, "翼", 315),
    )

    val PAINTINGS = mapOf(
        "ginevra" to PaintingMeta("ginevra", "paintings/ginevra.jpg", 620, 640, "《吉内薇拉·班琪》"),
        "rocks" to PaintingMeta("rocks", "paintings/rocks.jpg", 415, 640, "《岩间圣母》"),
        "mona" to PaintingMeta("mona", "paintings/mona.jpg", 437, 640, "《蒙娜丽莎》"),
        "ermine" to PaintingMeta("ermine", "paintings/ermine.jpg", 475, 640, "《抱貂女郎》"),
        "anne" to PaintingMeta("anne", "paintings/anne.jpg", 480, 640, "《圣母子与圣安妮》"),
        "john" to PaintingMeta("john", "paintings/john.jpg", 494, 640, "《施洗者圣约翰》"),
        "ms" to PaintingMeta("ms", "paintings/ms.jpg", 379, 520, "笔记手稿页"),
    )

    val GALLERY_KEYS = listOf("ginevra", "rocks", "mona", "ermine", "anne", "john")
    val GALLERY_NAMES = listOf(
        "《吉内薇拉·班琪》",
        "《岩间圣母》",
        "《蒙娜丽莎》",
        "《抱貂女郎》",
        "《圣母子与圣安妮》",
        "《施洗者圣约翰》",
    )
    val GALLERY_CHAPTER_MAP = listOf(1, 2, 3, 4, 5, 5)

    // Fixed UNC mapping: Chapter 5 uncovers both painting 4 (anne) and 5 (john); Chapter 6 safely has no extra cloth index.
    private val UNCOVER_MAP = mapOf(
        1 to listOf(0),
        2 to listOf(1),
        3 to listOf(2),
        4 to listOf(3),
        5 to listOf(4, 5),
    )

    fun isChapterUnlocked(chapterIndex: Int, progress: GameProgress, settings: GameSettings): Boolean {
        return chapterIndex == 0 || settings.unlockAll || progress.doneChapters.contains(chapterIndex - 1)
    }

    fun nextUnfinishedChapter(progress: GameProgress): Int {
        var i = 0
        while (progress.doneChapters.contains(i) && i < 6) {
            i++
        }
        return i.coerceAtMost(6)
    }

    fun uncoverIndicesForCompletedChapters(doneChapters: Set<Int>): List<Int> {
        return doneChapters
            .sorted()
            .flatMap { chapter -> UNCOVER_MAP[chapter].orEmpty() }
            .distinct()
    }

    /**
     * Converts a first-person camera node (posX, posZ) looking at (lookX, lookZ) into the inverse
     * transform applied to the Stage worldRoot so the user stands at (0, 0, 0) facing -Z.
     */
    fun computeInverseWorldRootTransform(
        nodePosX: Float,
        nodePosZ: Float,
        lookX: Float,
        lookZ: Float,
        liftY: Float = 0f,
        extraYawDeg: Float = 0f,
    ): InverseRootTransform {
        val yawRad = atan2(-(lookX - nodePosX).toDouble(), -(lookZ - nodePosZ).toDouble()) +
            Math.toRadians(extraYawDeg.toDouble())
        val invYawRad = -yawRad
        val c = cos(invYawRad)
        val s = sin(invYawRad)
        val tx = -nodePosX.toDouble()
        val tz = -nodePosZ.toDouble()
        val rx = tx * c + tz * s
        val rz = -tx * s + tz * c
        return InverseRootTransform(
            posX = rx.toFloat(),
            posY = -liftY,
            posZ = rz.toFloat(),
            yawDeg = Math.toDegrees(invYawRad).toFloat(),
        )
    }
}

class DiscPuzzleState {
    private val angles = IntArray(6) { 0 }
    var solved: Boolean = false
        private set

    fun angleOf(index: Int): Int = angles[index]

    fun matchedCount(): Int = (0 until 6).count { angles[it] == DavinciCatalog.DISCS[it].targetAngleDeg }

    fun rotateDisc(index: Int): Boolean {
        if (solved || index !in 0..5) return false
        angles[index] = (angles[index] + 45) % 360
        if (index % 2 == 0) {
            angles[index + 1] = (angles[index + 1] + 45) % 360
        }
        if (matchedCount() == 6) {
            solved = true
        }
        return angles[index] == DavinciCatalog.DISCS[index].targetAngleDeg
    }

    fun reset() {
        for (i in 0 until 6) angles[i] = 0
        solved = false
    }
}

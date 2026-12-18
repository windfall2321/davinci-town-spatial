package com.davincitown.spatial

import com.davincitown.spatial.domain.ClueCard
import com.davincitown.spatial.domain.explorationGuide
import com.davincitown.spatial.domain.DavinciCatalog
import com.davincitown.spatial.domain.DiscPuzzleState
import com.davincitown.spatial.domain.GameProgress
import com.davincitown.spatial.domain.GameSettings
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DavinciDomainTest {
    @Test
    fun tutorialTracksLocationAndOutOfOrderClues() {
        fun target(node: String, vararg ids: String) =
            explorationGuide(0, node, ids.map { ClueCard(0, it, it, "") }).target
        assertEquals("B", target("A"))
        assertEquals("rope", target("B"))
        assertEquals("case", target("B", "rope"))
        assertEquals("D", target("B", "rope", "case"))
        assertEquals("page", target("D", "rope", "case"))
        assertEquals("page", target("D"))
        assertEquals("B", target("D", "page"))
        assertEquals("rope", target("B", "page", "case"))
        assertEquals(null, target("B", "page", "case", "rope"))
    }

    @Test
    fun inverseWorldRootTransform_placesNodeAtOriginFacingNegativeZ() {
        // Prologue Node A: pos=(0, 9), look=(0, -12) -> looking straight along -Z, yaw = 0
        val invA = DavinciCatalog.computeInverseWorldRootTransform(0f, 9f, 0f, -12f)
        assertEquals(0f, invA.posX, 1e-4f)
        assertEquals(-9f, invA.posZ, 1e-4f)
        assertEquals(0f, invA.yawDeg, 1e-3f)

        // Prologue Node D: pos=(14, 0), look=(23, 0) -> looking along +X
        val invD = DavinciCatalog.computeInverseWorldRootTransform(14f, 0f, 23f, 0f)
        assertEquals(90f, abs(invD.yawDeg), 1e-2f)
    }

    @Test
    fun chapterUnlock_respectsProgressAndUnlockAllFlag() {
        val empty = GameProgress(emptySet())
        val defaultSettings = GameSettings(unlockAll = false)
        assertTrue(DavinciCatalog.isChapterUnlocked(0, empty, defaultSettings)) // Prologue tutorial unlocked by default
        assertFalse(DavinciCatalog.isChapterUnlocked(1, empty, defaultSettings))

        val done0 = GameProgress(setOf(0))
        assertTrue(DavinciCatalog.isChapterUnlocked(1, done0, defaultSettings))
        assertFalse(DavinciCatalog.isChapterUnlocked(2, done0, defaultSettings))

        val unlockAll = GameSettings(unlockAll = true)
        assertTrue(DavinciCatalog.isChapterUnlocked(6, empty, unlockAll))
    }

    @Test
    fun uncoverIndices_handlesChapter5DualPaintingsAndChapter6Safely() {
        // Regression test for original web bug: UNC[5] must uncover BOTH 4 and 5, and completed Chapter 6 must not crash!
        val indices = DavinciCatalog.uncoverIndicesForCompletedChapters(setOf(0, 1, 2, 3, 4, 5, 6))
        assertEquals(listOf(0, 1, 2, 3, 4, 5), indices)
    }

    @Test
    fun finaleDiscPuzzle_coupledRotationAndSolveCondition() {
        val puzzle = DiscPuzzleState()
        assertFalse(puzzle.solved)
        assertEquals(0, puzzle.matchedCount())

        // Rotating top disc 0 (target 45) also rotates bottom disc 1 (target 135)
        puzzle.rotateDisc(0) // d0=45 (match), d1=45
        assertEquals(45, puzzle.angleOf(0))
        assertEquals(45, puzzle.angleOf(1))
        assertEquals(1, puzzle.matchedCount())

        // Rotate bottom disc 1 twice more to reach 135 without affecting d0
        puzzle.rotateDisc(1) // d1=90
        puzzle.rotateDisc(1) // d1=135 (match)
        assertEquals(45, puzzle.angleOf(0))
        assertEquals(135, puzzle.angleOf(1))

        // Solve remaining pairs: (d2=270, d3=90) and (d4=180, d5=315)
        repeat(6) { puzzle.rotateDisc(2) } // d2=270, d3=270
        repeat(4) { puzzle.rotateDisc(3) } // d3=90
        repeat(4) { puzzle.rotateDisc(4) } // d4=180, d5=180
        repeat(3) { puzzle.rotateDisc(5) } // d5=315

        assertTrue(puzzle.solved)
        assertEquals(6, puzzle.matchedCount())
    }
}

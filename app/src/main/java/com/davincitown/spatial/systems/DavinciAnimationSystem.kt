package com.davincitown.spatial.systems

import com.davincitown.spatial.interaction.DavinciGameController
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.System
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlin.math.atan2
import kotlin.math.sin

class DavinciAnimationSystem : System() {
    private var elapsed = 0f

    override fun update(context: SceneUpdateContext) {
        val dt = context.deltaTime.coerceIn(0.001f, 0.1f)
        elapsed += dt
        val controller = activeController ?: return
        val runtime = controller.activeRuntime ?: return
        val settings = controller.uiState.settings
        val curNode = runtime.nodes.firstOrNull { it.id == runtime.currentNodeId }

        val state = controller.uiState
        val focus = if (settings.tutorialFocus && runtime.chapterIndex == 0 &&
            state.phase == com.davincitown.spatial.domain.GamePhase.PLAYING) {
            state.guide.target
        } else null
        runtime.helper.focusTutorial(focus)

        // Pulse golden hotspot spheres & billboard 3D labels toward the player's current node
        val pulseScale = 1f + sin(elapsed * 4f) * 0.22f
        runtime.hotspots.forEach { entry ->
            val visible = if (focus == null) settings.showHints else entry.id == focus
            entry.pulseEntity.enabled = visible
            entry.labelEntity.enabled = visible
            if (visible) {
                entry.pulseEntity.components[TransformComponent::class.java]?.setScaleVector(
                    Vector3(pulseScale, pulseScale, pulseScale),
                )
                if (curNode != null && entry.billboardLabel) {
                    val pos = entry.hitEntity.components[TransformComponent::class.java]?.position ?: Vector3(0f, 0f, 0f)
                    val yawDeg = Math.toDegrees(
                        atan2((curNode.posX - pos.x).toDouble(), (curNode.posZ - pos.z).toDouble()),
                    ).toFloat()
                    entry.labelEntity.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(0f, yawDeg, 0f))
                }
            }
        }

        // Billboard teleport ring labels toward the player
        if (curNode != null) {
            runtime.teleportRings.forEach { entry ->
                if (runtime.chapterIndex == 0) {
                    entry.hitEntity.enabled = entry.node.id != curNode.id && (focus == null || focus == entry.node.id)
                }
                if (entry.hitEntity.enabled) {
                    val yawDeg = Math.toDegrees(
                        atan2((curNode.posX - entry.node.posX).toDouble(), (curNode.posZ - entry.node.posZ).toDouble()),
                    ).toFloat()
                    entry.labelEntity.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(0f, yawDeg, 0f))
                }
            }

            // Gentle Cecco bobbing & facing the player's current node
            val bobY = if (settings.comfortMode) 0f else sin(elapsed * 2f) * 0.015f
            val faceYaw = Math.toDegrees(
                atan2((curNode.posX - curNode.ceccoX).toDouble(), (curNode.posZ - curNode.ceccoZ).toDouble()),
            ).toFloat()
            runtime.cecco.components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(curNode.ceccoX, bobY, curNode.ceccoZ))
                setEulerAngles(EulerAngles(0f, faceYaw, 0f))
            }
        }

        runtime.onTick(dt, elapsed)
    }

    companion object {
        @Volatile
        var activeController: DavinciGameController? = null
    }
}

package com.davincitown.spatial.content

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import com.davincitown.spatial.domain.GamePhase
import com.davincitown.spatial.interaction.DavinciGameController
import com.davincitown.spatial.systems.DavinciAnimationSystem
import com.davincitown.spatial.ui.ClueAndDiscPanel
import com.davincitown.spatial.ui.HudMiniButtonPanel
import com.davincitown.spatial.ui.ModalOverlayPanel
import com.davincitown.spatial.ui.StartMenuPanel
import com.davincitown.spatial.ui.SubtitlePanel
import com.davincitown.spatial.ui.TopHudPanel
import com.pico.spatial.core.ecs.AnchorEntity
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.System
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.anchor.AnchorTarget
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture

@Composable
fun HomeStage() {
    val context = LocalContext.current
    val controller = remember { DavinciGameController(context.applicationContext) }
    val worldRoot = remember { Entity().apply { setName("migrated_scene_root") } }
    val headAnchor = remember { AnchorEntity(AnchorTarget.createCameraTarget()).apply { setName("head_hud_anchor") } }

    DisposableEffect(Unit) {
        DavinciAnimationSystem.activeController = controller
        System.register(DavinciAnimationSystem::class.java)
        onDispose {
            System.unregister(DavinciAnimationSystem::class.java)
            DavinciAnimationSystem.activeController = null
            controller.dispose()
            runCatching { headAnchor.destroy(true) }
            runCatching { worldRoot.destroy(true) }
        }
    }

    val state = controller.uiState
    val exploring = state.phase == GamePhase.PLAYING && !state.overlayOpen

    SpatialView(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectSpatialTapGesture(context, targetedToEntity = TargetEntity.any()) { tapValue ->
                    controller.handleEntityTap(tapValue.targetEntity)
                }
            },
        initial = { content, attachments ->
            controller.bindWorldRoot(worldRoot)
            content.addEntity(worldRoot)
            content.addEntity(headAnchor)

            // Attach all UI panels to headAnchor (camera-space offsets: eye is at (0, 0, 0), forward is -Z)
            // Scale panels 1.55x-1.65x so typography and buttons are unmistakably large and crisp in 104° VR FOV
            attachments.entity(id = "start_menu")?.apply {
                components[TransformComponent::class.java]?.apply {
                    setPosition(Vector3(0f, 0f, -1.25f))
                    setScaleVector(Vector3(1.60f, 1.60f, 1f))
                }
                enabled = (state.phase == GamePhase.MENU)
                headAnchor.addChild(this)
            }
            attachments.entity(id = "top_hud")?.apply {
                components[TransformComponent::class.java]?.apply {
                    setPosition(Vector3(-0.92f, -0.24f, -1.68f))
                    setEulerAngles(EulerAngles(-6f, 22f, 0f))
                    setScaleVector(Vector3(1.45f, 1.45f, 1f))
                }
                enabled = (state.phase != GamePhase.MENU && state.hudExpanded)
                headAnchor.addChild(this)
            }
            attachments.entity(id = "hud_mini_btn")?.apply {
                components[TransformComponent::class.java]?.apply {
                    setPosition(Vector3(-0.96f, -0.44f, -1.48f))
                    setEulerAngles(EulerAngles(-8f, 20f, 0f))
                    setScaleVector(Vector3(1.45f, 1.45f, 1f))
                }
                enabled = (state.phase != GamePhase.MENU && !state.hudExpanded)
                headAnchor.addChild(this)
            }
            attachments.entity(id = "subtitle_bar")?.apply {
                components[TransformComponent::class.java]?.apply {
                    setPosition(Vector3(0f, -0.42f, -1.48f))
                    setEulerAngles(EulerAngles(-10f, 0f, 0f))
                    setScaleVector(Vector3(1.60f, 1.60f, 1f))
                }
                enabled = false
                headAnchor.addChild(this)
            }
            attachments.entity(id = "clue_panel")?.apply {
                components[TransformComponent::class.java]?.apply {
                    setPosition(Vector3(1.12f, 0.02f, -1.70f))
                    setEulerAngles(EulerAngles(0f, -24f, 0f))
                    setScaleVector(Vector3(1.55f, 1.55f, 1f))
                }
                enabled = false
                headAnchor.addChild(this)
            }
            attachments.entity(id = "modal_overlay")?.apply {
                components[TransformComponent::class.java]?.apply {
                    setPosition(Vector3(0f, 0f, -1.32f))
                    setScaleVector(Vector3(1.55f, 1.55f, 1f))
                }
                enabled = false
                headAnchor.addChild(this)
            }
        },
        update = { _, attachments ->
            attachments.entity(id = "start_menu")?.enabled = (state.phase == GamePhase.MENU && !state.overlayOpen)
            attachments.entity(id = "top_hud")?.enabled = (state.phase != GamePhase.MENU && state.hudExpanded)
            attachments.entity(id = "hud_mini_btn")?.enabled = (state.phase != GamePhase.MENU && !state.hudExpanded)
            attachments.entity(id = "subtitle_bar")?.enabled =
                !state.overlayOpen && (state.subtitleText.isNotBlank() || state.toastText.isNotBlank())
            attachments.entity(id = "clue_panel")?.enabled =
                exploring && (state.clueCards.isNotEmpty() || state.chapterIndex == 6)
            attachments.entity(id = "modal_overlay")?.enabled =
                (state.overlayOpen || state.phase == GamePhase.CHAPTER_COMPLETE || state.phase == GamePhase.END_SCREEN)
        },
        attachments = {
            AttachmentPanel(id = "start_menu") {
                StartMenuPanel(state = state, controller = controller)
            }
            AttachmentPanel(id = "top_hud") {
                TopHudPanel(state = state, controller = controller)
            }
            AttachmentPanel(id = "hud_mini_btn") {
                HudMiniButtonPanel(state = state, controller = controller)
            }
            AttachmentPanel(id = "subtitle_bar") {
                SubtitlePanel(state = state, controller = controller)
            }
            AttachmentPanel(id = "clue_panel") {
                ClueAndDiscPanel(state = state)
            }
            AttachmentPanel(id = "modal_overlay") {
                ModalOverlayPanel(state = state, controller = controller)
            }
        },
    )
}

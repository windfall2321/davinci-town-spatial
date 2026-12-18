package com.davincitown.spatial.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.davincitown.spatial.domain.DavinciCatalog
import com.davincitown.spatial.domain.GamePhase
import com.davincitown.spatial.domain.OverlayTab
import com.davincitown.spatial.interaction.DavinciGameController
import com.davincitown.spatial.interaction.GameUiState
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.HorizontalDivider
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Slider
import com.pico.spatial.ui.design.Switch
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.material.backgroundMaterial
import com.pico.spatial.ui.platform.Material

private val AmberAccent = Color(0xFFB87E1E)
private val WineAccent = Color(0xFF6E2B4B)
private val SecondaryBtnBg = Color(0xFFE9E0D0)
private val SecondaryBtnText = Color(0xFF2A2017)
private val TertiaryBtnBg = Color(0xFFDDD2C0)

@Composable
private fun secondaryColors() = ButtonDefaults.buttonColors(
    containerColor = SecondaryBtnBg,
    contentColor = SecondaryBtnText,
)

@Composable
private fun tertiaryColors() = ButtonDefaults.buttonColors(
    containerColor = TertiaryBtnBg,
    contentColor = SecondaryBtnText,
)

@Composable
fun StartMenuPanel(
    state: GameUiState,
    controller: DavinciGameController,
) {
    if (state.phase != GamePhase.MENU) return
    val nextCh = DavinciCatalog.nextUnfinishedChapter(state.progress)
    val nextInfo = DavinciCatalog.CHAPTERS[nextCh]

    Column(
        modifier = Modifier
            .width(980.dp)
            .clip(RoundedCornerShape(40.dp))
            .backgroundMaterial(true, Material.Regular)
            .padding(horizontal = 48.dp, vertical = 42.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(
            text = "达芬奇镇",
            style = PicoTheme.typography.titleLarge.copy(fontSize = 62.sp, fontWeight = FontWeight.Bold),
            color = PicoTheme.colorScheme.labelPrimary,
        )
        Text(
            text = "Leonardo da Vinci, 1452",
            style = PicoTheme.typography.titleMedium.copy(fontSize = 28.sp, fontStyle = FontStyle.Italic),
            color = WineAccent,
        )
        Text(
            text = "谁敲响了钟？每章找齐 3 条线索，最后用 6 枚圆盘解谜。",
            style = PicoTheme.typography.bodyLarge.copy(fontSize = 28.sp, lineHeight = 38.sp),
            color = PicoTheme.colorScheme.labelPrimary,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "点蓝点移动，点金色光球调查。字幕下方点「下一句」阅读。\n头显用手柄扳机，模拟器用鼠标左键，按住右键拖动视角。",
            style = PicoTheme.typography.bodyMedium.copy(fontSize = 23.sp, lineHeight = 32.sp),
            color = PicoTheme.colorScheme.labelSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = { controller.continueOrStart() },
                modifier = Modifier.heightIn(min = 92.dp).widthIn(min = 280.dp),
                contentPadding = PaddingValues(horizontal = 36.dp, vertical = 22.dp),
            ) {
                Text(
                    text = if (state.progress.doneChapters.isNotEmpty()) {
                        "继续：${nextInfo.label}"
                    } else {
                        "开始新手教程"
                    },
                    maxLines = 1,
                    style = PicoTheme.typography.titleMedium.copy(fontSize = 28.sp, fontWeight = FontWeight.Bold),
                )
            }
            if (state.progress.doneChapters.isNotEmpty()) {
                Button(
                    onClick = { controller.startTutorial() },
                    modifier = Modifier.heightIn(min = 92.dp),
                    contentPadding = PaddingValues(horizontal = 28.dp, vertical = 22.dp),
                    colors = secondaryColors(),
                ) {
                    Text("新手教程", maxLines = 1, style = PicoTheme.typography.titleSmall.copy(fontSize = 28.sp, fontWeight = FontWeight.Bold))
                }
            }
            Button(
                onClick = {
                    controller.openOverlay(
                        if (state.progress.doneChapters.isNotEmpty()) OverlayTab.CHAPTERS else OverlayTab.SETTINGS,
                    )
                },
                modifier = Modifier.heightIn(min = 92.dp).widthIn(min = 230.dp),
                contentPadding = PaddingValues(horizontal = 30.dp, vertical = 22.dp),
                colors = secondaryColors(),
            ) {
                Text("章节 / 设置", maxLines = 1, style = PicoTheme.typography.titleSmall.copy(fontSize = 28.sp, fontWeight = FontWeight.Bold))
            }
        }
    }
}

@Composable
fun TopHudPanel(
    state: GameUiState,
    controller: DavinciGameController,
) {
    if (state.phase == GamePhase.MENU) return
    val ch = DavinciCatalog.CHAPTERS[state.chapterIndex]
    var quickExpanded by remember(state.chapterIndex) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .width(740.dp)
            .clip(RoundedCornerShape(30.dp))
            .backgroundMaterial(true, Material.Regular)
            .padding(horizontal = 24.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "${ch.label} · ${ch.title}",
                    style = PicoTheme.typography.titleLarge.copy(fontSize = 30.sp, fontWeight = FontWeight.Bold),
                    color = PicoTheme.colorScheme.labelPrimary,
                )
                Text(
                    text = state.progressText,
                    style = PicoTheme.typography.titleSmall.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                    color = AmberAccent,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = { controller.snapTurn(45f) },
                    modifier = Modifier.heightIn(min = 66.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                    colors = secondaryColors(),
                ) { Text("↶ 左转", style = PicoTheme.typography.bodyLarge.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold)) }
                Button(
                    onClick = { controller.snapTurn(-45f) },
                    modifier = Modifier.heightIn(min = 66.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                    colors = secondaryColors(),
                ) { Text("右转 ↷", style = PicoTheme.typography.bodyLarge.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold)) }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = {
                    controller.openOverlay(OverlayTab.EVIDENCE)
                    controller.setHudExpanded(false)
                },
                modifier = Modifier.heightIn(min = 66.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                colors = secondaryColors(),
            ) { Text("证据", style = PicoTheme.typography.bodyLarge.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold)) }
            Button(
                onClick = {
                    controller.openOverlay(OverlayTab.CHAPTERS)
                    controller.setHudExpanded(false)
                },
                modifier = Modifier.heightIn(min = 66.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                colors = secondaryColors(),
            ) { Text("章节", style = PicoTheme.typography.bodyLarge.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold)) }
            Button(
                onClick = {
                    controller.openOverlay(OverlayTab.SETTINGS)
                    controller.setHudExpanded(false)
                },
                modifier = Modifier.heightIn(min = 66.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                colors = secondaryColors(),
            ) { Text("设置", style = PicoTheme.typography.bodyLarge.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold)) }
            Button(
                onClick = { quickExpanded = !quickExpanded },
                modifier = Modifier.heightIn(min = 66.dp),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                colors = tertiaryColors(),
            ) {
                Text(
                    if (quickExpanded) "快捷 ▲" else "快捷 ▼",
                    style = PicoTheme.typography.bodyLarge.copy(fontSize = 23.sp, fontWeight = FontWeight.Bold),
                )
            }
            Button(
                onClick = {
                    quickExpanded = false
                    controller.setHudExpanded(false)
                },
                modifier = Modifier.heightIn(min = 66.dp),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                colors = tertiaryColors(),
            ) {
                Text("收起 ▾", style = PicoTheme.typography.bodyLarge.copy(fontSize = 23.sp, fontWeight = FontWeight.Bold))
            }
        }

        if (state.phase == GamePhase.PLAYING && (state.chapterIndex == 0 || state.settings.showHints)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xE82A2114))
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    modifier = Modifier.weight(1f),
                    text = state.guide.instruction,
                    style = PicoTheme.typography.bodyLarge.copy(
                        fontSize = 22.sp,
                        lineHeight = 30.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = Color(0xFFFFE27A),
                )
                if (state.availableNodes.any { it.id == state.guide.target }) {
                    Button(onClick = controller::faceDestination, colors = secondaryColors()) {
                        Text("面向目标", style = PicoTheme.typography.bodyLarge.copy(fontSize = 22.sp))
                    }
                }
            }
        }

        if (quickExpanded) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("传送:", style = PicoTheme.typography.bodyLarge.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold), color = SecondaryBtnText)
                state.availableNodes.forEach { node ->
                    val nodeId = node.id
                    val isCurrent = nodeId == state.currentNodeId
                    Button(
                        onClick = {
                            controller.teleportTo(nodeId)
                            quickExpanded = false
                            controller.setHudExpanded(false)
                        },
                        modifier = Modifier.heightIn(min = 62.dp).widthIn(min = 80.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                        colors = if (isCurrent) ButtonDefaults.buttonColors() else tertiaryColors(),
                    ) {
                        Text(if (isCurrent) "当前 · ${node.label}" else node.label, style = PicoTheme.typography.bodyLarge.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold))
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("互动:", style = PicoTheme.typography.bodyLarge.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold), color = SecondaryBtnText)
                state.availableHotspots.forEach { item ->
                    Button(
                        onClick = {
                            controller.triggerHotspot(item.id)
                            quickExpanded = false
                            controller.setHudExpanded(false)
                        },
                        modifier = Modifier.heightIn(min = 62.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                        colors = secondaryColors(),
                    ) {
                        Text(item.label, style = PicoTheme.typography.bodyLarge.copy(fontSize = 23.sp, fontWeight = FontWeight.Bold))
                    }
                }
            }
        }
    }
}

@Composable
fun HudMiniButtonPanel(
    state: GameUiState,
    controller: DavinciGameController,
) {
    Box(
        modifier = Modifier
            .widthIn(min = 240.dp)
            .heightIn(min = 88.dp)
            .clip(RoundedCornerShape(44.dp))
            .backgroundMaterial(true, Material.Regular)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Button(
            onClick = { controller.setHudExpanded(true) },
            modifier = Modifier.heightIn(min = 72.dp).widthIn(min = 216.dp),
            contentPadding = PaddingValues(horizontal = 26.dp, vertical = 14.dp),
            colors = secondaryColors(),
        ) {
            Text(
                text = "☰ 工具栏 · ${state.progressText}",
                maxLines = 1,
                style = PicoTheme.typography.titleSmall.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
            )
        }
    }
}

@Composable
fun SubtitlePanel(
    state: GameUiState,
    controller: DavinciGameController,
) {
    // Always keep a non-zero outer Box so PICO AttachmentPanel never collapses to 0x0 on initial empty state!
    val hasText = state.subtitleText.isNotBlank() || state.toastText.isNotBlank()
    val textToShow = if (state.toastText.isNotBlank()) state.toastText else state.subtitleText
    val isNarration = state.subtitleSpeaker == "旁白" && state.toastText.isBlank()
    val vrFontSp = (state.settings.fontSizeSp + 14f).coerceIn(30f, 44.sp.value)

    Box(
        modifier = Modifier
            .width(960.dp)
            .heightIn(min = 128.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (hasText) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(32.dp))
                    .background(Color(0xEB201A14))
                    .padding(horizontal = 42.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.toastText.isBlank() && state.subtitleSpeaker.isNotBlank()) {
                        Text(
                            text = if (isNarration) "【旁白】" else "${state.subtitleSpeaker}：",
                            style = PicoTheme.typography.titleMedium.copy(
                                fontSize = vrFontSp.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = Color(0xFFFFD466),
                        )
                    }
                    Text(
                        text = textToShow,
                        style = PicoTheme.typography.titleMedium.copy(
                            fontSize = vrFontSp.sp,
                            lineHeight = (vrFontSp * 1.35f).sp,
                            fontStyle = if (isNarration) FontStyle.Italic else FontStyle.Normal,
                        ),
                        color = Color(0xFFFFF8EB),
                        textAlign = TextAlign.Center,
                    )
                }
                if (state.toastText.isBlank()) {
                    val mode = when (state.settings.subtitleSpeed) {
                        1f -> "自动 1×"
                        1.5f -> "自动 1.5×"
                        2f -> "自动 2×"
                        else -> "手动"
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Button(onClick = controller::advanceSubtitle, colors = secondaryColors()) { Text("下一句", fontSize = 22.sp) }
                        Button(onClick = controller::cycleSubtitleMode, colors = secondaryColors()) { Text("播放模式 · $mode", fontSize = 22.sp) }
                    }
                }
            }
        }
    }
}

@Composable
fun ClueAndDiscPanel(
    state: GameUiState,
) {
    if (state.phase == GamePhase.MENU) return
    val showFinaleLegend = state.chapterIndex == 6
    if (state.clueCards.isEmpty() && !showFinaleLegend) return

    Column(
        modifier = Modifier
            .width(430.dp)
            .clip(RoundedCornerShape(28.dp))
            .backgroundMaterial(true, Material.Regular)
            .padding(22.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (showFinaleLegend) {
            Text(
                text = "圆盘卡参考（终章）",
                style = PicoTheme.typography.titleMedium.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                color = AmberAccent,
            )
            DavinciCatalog.DISCS.forEach { d ->
                val unlocked = state.progress.doneChapters.contains(d.index) || state.settings.unlockAll
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(PicoTheme.colorScheme.fillTertiary)
                        .padding(14.dp),
                ) {
                    Text(
                        text = if (unlocked) "圆盘 ${d.index + 1} · 「${d.glyph}」" else "圆盘 ${d.index + 1} · 「？」",
                        style = PicoTheme.typography.bodyLarge.copy(fontSize = 21.sp, fontWeight = FontWeight.Bold),
                        color = PicoTheme.colorScheme.labelPrimary,
                    )
                    Text(
                        text = if (unlocked) "指针指向${d.directionLabel}（${d.targetAngleDeg}°）" else "尚未取得",
                        style = PicoTheme.typography.bodyMedium.copy(fontSize = 18.sp),
                        color = PicoTheme.colorScheme.labelSecondary,
                    )
                }
            }
        }
        if (state.clueCards.isNotEmpty()) {
            Text(
                text = "本章线索",
                style = PicoTheme.typography.titleMedium.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                color = AmberAccent,
            )
            state.clueCards.forEach { card ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(PicoTheme.colorScheme.fillTertiary)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = card.title,
                        style = PicoTheme.typography.bodyLarge.copy(fontSize = 21.sp, fontWeight = FontWeight.Bold),
                        color = PicoTheme.colorScheme.labelPrimary,
                    )
                    if (card.body.isNotBlank()) {
                        Text(
                            text = card.body,
                            style = PicoTheme.typography.bodyMedium.copy(fontSize = 18.sp, lineHeight = 25.sp),
                            color = PicoTheme.colorScheme.labelSecondary,
                        )
                    }
                    if (!card.mirrorText.isNullOrBlank()) {
                        Text(
                            text = card.mirrorText,
                            modifier = Modifier.graphicsLayer { scaleX = -1f },
                            style = PicoTheme.typography.titleLarge.copy(fontSize = 30.sp, fontWeight = FontWeight.Bold),
                            color = WineAccent,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ModalOverlayPanel(
    state: GameUiState,
    controller: DavinciGameController,
) {
    if (state.overlayOpen) {
        Column(
            modifier = Modifier
                .width(740.dp)
                .clip(RoundedCornerShape(32.dp))
                .backgroundMaterial(true, Material.Thick)
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf(
                        OverlayTab.EVIDENCE to "证据",
                        OverlayTab.CHAPTERS to "章节",
                        OverlayTab.SETTINGS to "设置",
                    ).forEach { (tab, label) ->
                        Button(
                            onClick = { controller.openOverlay(tab) },
                            modifier = Modifier.heightIn(min = 62.dp).widthIn(min = 120.dp),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                            colors = if (state.overlayTab == tab) {
                                ButtonDefaults.buttonColors()
                            } else {
                                secondaryColors()
                            },
                        ) { Text(label, style = PicoTheme.typography.bodyLarge.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold)) }
                    }
                }
                Button(
                    onClick = { controller.closeOverlay() },
                    modifier = Modifier.heightIn(min = 62.dp).widthIn(min = 120.dp),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                    colors = secondaryColors(),
                ) { Text("关闭", style = PicoTheme.typography.bodyLarge.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold)) }
            }

            HorizontalDivider()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when (state.overlayTab) {
                    OverlayTab.EVIDENCE -> {
                        Text("圆盘卡", style = PicoTheme.typography.titleMedium.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold), color = AmberAccent)
                        val unlockedDiscs = DavinciCatalog.DISCS.filter {
                            state.progress.doneChapters.contains(it.index) || state.settings.unlockAll
                        }
                        if (unlockedDiscs.isEmpty()) {
                            Text("完成每一章后获得。", style = PicoTheme.typography.bodyMedium.copy(fontSize = 20.sp), color = PicoTheme.colorScheme.labelSecondary)
                        } else {
                            unlockedDiscs.forEach { d ->
                                Text(
                                    text = "圆盘 ${d.index + 1} · 「${d.glyph}」 — 指针指向${d.directionLabel}（${d.targetAngleDeg}°）",
                                    style = PicoTheme.typography.bodyLarge.copy(fontSize = 21.sp),
                                    color = PicoTheme.colorScheme.labelPrimary,
                                )
                            }
                        }
                        HorizontalDivider()
                        Text("本次线索", style = PicoTheme.typography.titleMedium.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold), color = AmberAccent)
                        if (state.allEvidence.isEmpty()) {
                            Text("还没有收集到线索。", style = PicoTheme.typography.bodyMedium.copy(fontSize = 20.sp), color = PicoTheme.colorScheme.labelSecondary)
                        } else {
                            state.allEvidence.forEach { ev ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(PicoTheme.colorScheme.fillTertiary)
                                        .padding(14.dp),
                                ) {
                                    Text(ev.title, style = PicoTheme.typography.bodyLarge.copy(fontSize = 21.sp, fontWeight = FontWeight.Bold), color = PicoTheme.colorScheme.labelPrimary)
                                    Text(
                                        ev.body + (ev.mirrorText?.let { " $it" } ?: ""),
                                        style = PicoTheme.typography.bodyMedium.copy(fontSize = 18.sp),
                                        color = PicoTheme.colorScheme.labelSecondary,
                                    )
                                }
                            }
                        }
                    }

                    OverlayTab.CHAPTERS -> {
                        DavinciCatalog.CHAPTERS.forEach { ch ->
                            val done = state.progress.doneChapters.contains(ch.index)
                            val unlocked = controller.isChapterUnlocked(ch.index)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${if (done) "✓ " else ""}${ch.label} · ${ch.title}",
                                    style = PicoTheme.typography.bodyLarge.copy(fontSize = 22.sp),
                                    color = PicoTheme.colorScheme.labelPrimary,
                                )
                                Button(
                                    onClick = { controller.startChapter(ch.index) },
                                    enabled = unlocked,
                                    modifier = Modifier.heightIn(min = 60.dp).widthIn(min = 136.dp),
                                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                                    colors = if (unlocked) {
                                        ButtonDefaults.buttonColors()
                                    } else {
                                        ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFFD6CEC0),
                                            contentColor = Color(0xFF3E342B),
                                        )
                                    },
                                ) {
                                    Text(
                                        text = if (unlocked) "进入" else "未解锁",
                                        style = PicoTheme.typography.bodyLarge.copy(fontSize = 21.sp, fontWeight = FontWeight.Bold),
                                    )
                                }
                            }
                        }
                    }

                    OverlayTab.SETTINGS -> {
                        val s = state.settings
                        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("音量 (${(s.volume * 100).toInt()}%)", style = PicoTheme.typography.bodyLarge.copy(fontSize = 22.sp), color = PicoTheme.colorScheme.labelPrimary)
                                Slider(
                                    value = s.volume,
                                    onValueChange = { v -> controller.updateSettings { it.copy(volume = v) } },
                                    modifier = Modifier.width(300.dp),
                                )
                            }
                            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("字幕字号 (${s.fontSizeSp.toInt()}sp)", style = PicoTheme.typography.bodyLarge.copy(fontSize = 22.sp), color = PicoTheme.colorScheme.labelPrimary)
                                Slider(
                                    value = ((s.fontSizeSp - 14f) / 14f).coerceIn(0f, 1f),
                                    onValueChange = { v -> controller.updateSettings { it.copy(fontSizeSp = 14f + v * 14f) } },
                                    modifier = Modifier.width(300.dp),
                                )
                            }
                            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("舒适模式（防晕动）", style = PicoTheme.typography.bodyLarge.copy(fontSize = 22.sp), color = PicoTheme.colorScheme.labelPrimary)
                                Switch(
                                    checked = s.comfortMode,
                                    onCheckedChange = { c -> controller.updateSettings { it.copy(comfortMode = c) } },
                                )
                            }
                            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("教程聚焦（只显示当前目标的提示）", style = PicoTheme.typography.bodyLarge.copy(fontSize = 22.sp), color = PicoTheme.colorScheme.labelPrimary)
                                Switch(checked = s.tutorialFocus, onCheckedChange = { enabled ->
                                    controller.updateSettings { it.copy(tutorialFocus = enabled) }
                                })
                            }
                            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("金色热点与章节提示", style = PicoTheme.typography.bodyLarge.copy(fontSize = 22.sp), color = PicoTheme.colorScheme.labelPrimary)
                                Switch(
                                    checked = s.showHints,
                                    onCheckedChange = { c -> controller.updateSettings { it.copy(showHints = c) } },
                                )
                            }
                            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("解锁全部章节（跳关体验）", style = PicoTheme.typography.bodyLarge.copy(fontSize = 22.sp), color = PicoTheme.colorScheme.labelPrimary)
                                Switch(
                                    checked = s.unlockAll,
                                    onCheckedChange = { c -> controller.updateSettings { it.copy(unlockAll = c) } },
                                )
                            }
                            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("清除进度", style = PicoTheme.typography.bodyLarge.copy(fontSize = 22.sp), color = PicoTheme.colorScheme.labelPrimary)
                                Button(
                                    onClick = { controller.resetProgress() },
                                    modifier = Modifier.heightIn(min = 60.dp).widthIn(min = 136.dp),
                                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = PicoTheme.colorScheme.error),
                                ) { Text("重置", style = PicoTheme.typography.bodyLarge.copy(fontSize = 21.sp)) }
                            }
                        }
                    }
                }
            }
        }
        return
    }

    if (state.phase == GamePhase.CHAPTER_COMPLETE) {
        val curCh = DavinciCatalog.CHAPTERS[state.chapterIndex]
        val nextCh = DavinciCatalog.CHAPTERS[(state.chapterIndex + 1).coerceAtMost(6)]
        Column(
            modifier = Modifier
                .width(640.dp)
                .clip(RoundedCornerShape(32.dp))
                .backgroundMaterial(true, Material.Thick)
                .padding(34.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(
                text = "${curCh.label}完成",
                style = PicoTheme.typography.titleLarge.copy(fontSize = 36.sp, fontWeight = FontWeight.Bold),
                color = AmberAccent,
            )
            Text(
                text = "已获得圆盘卡 ${state.chapterIndex + 1}/6，可在“证据”里随时查看。",
                style = PicoTheme.typography.bodyLarge.copy(fontSize = 22.sp),
                color = PicoTheme.colorScheme.labelPrimary,
                textAlign = TextAlign.Center,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Button(
                    onClick = { controller.startChapter(nextCh.index) },
                    modifier = Modifier.heightIn(min = 72.dp),
                    contentPadding = PaddingValues(horizontal = 28.dp, vertical = 16.dp),
                ) {
                    Text(
                        "前往${nextCh.label}：${nextCh.title}",
                        style = PicoTheme.typography.titleSmall.copy(fontSize = 23.sp, fontWeight = FontWeight.Bold),
                    )
                }
                Button(
                    onClick = { controller.dismissCompleteDialog() },
                    modifier = Modifier.heightIn(min = 72.dp),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                    colors = secondaryColors(),
                ) { Text("留在这里继续逛", style = PicoTheme.typography.titleSmall.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold)) }
            }
        }
    } else if (state.phase == GamePhase.END_SCREEN) {
        Column(
            modifier = Modifier
                .width(640.dp)
                .clip(RoundedCornerShape(32.dp))
                .backgroundMaterial(true, Material.Thick)
                .padding(34.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(
                text = "交棒 · 完",
                style = PicoTheme.typography.titleLarge.copy(fontSize = 38.sp, fontWeight = FontWeight.Bold),
                color = AmberAccent,
            )
            Text(
                text = "先看，再量，再记，再问，然后——飞。",
                style = PicoTheme.typography.titleMedium.copy(fontSize = 26.sp),
                color = PicoTheme.colorScheme.labelPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "钟声落下。小镇安静了一会儿，然后，又开始转动。",
                style = PicoTheme.typography.bodyLarge.copy(fontSize = 20.sp),
                color = PicoTheme.colorScheme.labelSecondary,
                textAlign = TextAlign.Center,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Button(
                    onClick = { controller.startChapter(0) },
                    modifier = Modifier.heightIn(min = 72.dp),
                    contentPadding = PaddingValues(horizontal = 28.dp, vertical = 16.dp),
                ) { Text("回到序章", style = PicoTheme.typography.titleSmall.copy(fontSize = 23.sp, fontWeight = FontWeight.Bold)) }
                Button(
                    onClick = { controller.dismissCompleteDialog() },
                    modifier = Modifier.heightIn(min = 72.dp),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                    colors = secondaryColors(),
                ) { Text("留在钟楼", style = PicoTheme.typography.titleSmall.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold)) }
            }
        }
    }
}

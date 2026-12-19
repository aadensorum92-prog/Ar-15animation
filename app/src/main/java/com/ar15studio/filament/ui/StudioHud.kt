package com.ar15studio.filament.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ar15studio.filament.model.CameraPreset
import com.ar15studio.filament.model.CycleStage
import com.ar15studio.filament.model.StudioUiState

private val PanelBg = Color(0xCC0D1117)
private val PanelBorder = Color(0x33FFFFFF)
private val AccentBronze = Color(0xFFD49A52)
private val TextPrimary = Color(0xFFF0F4F8)
private val TextMuted = Color(0xFF9BA6B5)

@Composable
fun StudioHud(
    state: StudioUiState,
    onPickGlb: () -> Unit,
    onTogglePlay: () -> Unit,
    onScrub: (Float) -> Unit,
    onSelectStage: (CycleStage) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onToggleCutaway: () -> Unit,
    onExplodeChange: (Float) -> Unit,
    onCameraPreset: (CameraPreset) -> Unit,
    onIblIntensityChange: (Float) -> Unit,
    onIblRotationChange: (Float) -> Unit,
    onKeyLightChange: (Float) -> Unit,
    onToggleSsao: (Boolean) -> Unit,
    onToggleBloom: (Boolean) -> Unit,
    onTogglePartVisibility: (Int) -> Unit
) {
    var hudVisible by remember { mutableStateOf(true) }
    var showLightingPanel by remember { mutableStateOf(false) }
    var showPartsDrawer by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(14.dp)
    ) {
        // Minimal Eye button always accessible to restore HUD in Showcase mode
        if (!hudVisible) {
            IconButton(
                onClick = { hudVisible = true },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .clip(CircleShape)
                    .background(PanelBg)
                    .border(1.dp, PanelBorder, CircleShape)
            ) {
                Icon(Icons.Rounded.Visibility, contentDescription = "Show HUD", tint = TextPrimary)
            }
        }

        AnimatedVisibility(
            visible = hudVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // TOP STUDIO BAR
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Brand + Status Badge
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(PanelBg)
                            .border(1.dp, PanelBorder, RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (state.isModelLoaded) Color(0xFF3FB950) else AccentBronze)
                        )
                        Column {
                            Text(
                                text = "AR-15 STUDIO  •  FILAMENT ${state.backendName.uppercase()}",
                                color = AccentBronze,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = state.modelName,
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Action Pills
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioChip(
                            label = "Load .GLB",
                            icon = Icons.Rounded.FolderOpen,
                            active = !state.isModelLoaded,
                            onClick = onPickGlb
                        )
                        StudioChip(
                            label = if (state.cutawayEnabled) "Cutaway ON" else "Solid",
                            icon = Icons.Rounded.LayersClear,
                            active = state.cutawayEnabled,
                            onClick = onToggleCutaway
                        )
                        StudioChip(
                            label = "Lighting",
                            icon = Icons.Rounded.WbSunny,
                            active = showLightingPanel,
                            onClick = {
                                showLightingPanel = !showLightingPanel
                                if (showLightingPanel) showPartsDrawer = false
                            }
                        )
                        StudioChip(
                            label = "Parts (${state.parts.size})",
                            icon = Icons.Rounded.AccountTree,
                            active = showPartsDrawer,
                            onClick = {
                                showPartsDrawer = !showPartsDrawer
                                if (showPartsDrawer) showLightingPanel = false
                            }
                        )
                        IconButton(
                            onClick = { hudVisible = false },
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(PanelBg)
                                .border(1.dp, PanelBorder, RoundedCornerShape(12.dp))
                        ) {
                            Icon(Icons.Rounded.VisibilityOff, contentDescription = "Hide UI", tint = TextMuted)
                        }
                    }
                }

                // EMPTY STATE CALLOUT WHEN NO .GLB IS LOADED YET
                if (!state.isModelLoaded) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .widthIn(max = 460.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(PanelBg)
                            .border(1.dp, AccentBronze.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.ViewInAr,
                            contentDescription = null,
                            tint = AccentBronze,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            "Drop Your Rigged AR-15 .GLB Model",
                            color = TextPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Place 'ar15_cutaway.glb' into app/src/main/assets/models/ for instant auto-load, or tap below to load any .glb directly from your Android phone storage.",
                            color = TextMuted,
                            fontSize = 12.sp
                        )
                        Button(
                            onClick = onPickGlb,
                            colors = ButtonDefaults.buttonColors(containerColor = AccentBronze, contentColor = Color.Black)
                        ) {
                            Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Select .GLB File", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // RIGHT DRAWER: LIGHTING & PBR STUDIO CONTROLS
                if (showLightingPanel) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .width(290.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(PanelBg)
                            .border(1.dp, PanelBorder, RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("STUDIO LIGHTING & PBR", color = AccentBronze, fontSize = 11.sp, fontWeight = FontWeight.Bold)

                        SliderControl(
                            label = "Softbox Spin (${state.iblRotationDeg.toInt()}°)",
                            value = state.iblRotationDeg,
                            range = 0f..360f,
                            onValueChange = onIblRotationChange
                        )
                        SliderControl(
                            label = "IBL Exposure (${(state.iblIntensity / 1000f).toInt()}k)",
                            value = state.iblIntensity,
                            range = 5_000f..90_000f,
                            onValueChange = onIblIntensityChange
                        )
                        SliderControl(
                            label = "Key Light (${(state.keyLightLux / 1000f).toInt()}k lux)",
                            value = state.keyLightLux,
                            range = 20_000f..220_000f,
                            onValueChange = onKeyLightChange
                        )
                        SliderControl(
                            label = "Exploded Assembly (${(state.explodeFactor * 100).toInt()}%)",
                            value = state.explodeFactor,
                            range = 0f..1f,
                            onValueChange = onExplodeChange
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Ultra SSAO + Bent Normals", color = TextPrimary, fontSize = 12.sp)
                            Switch(checked = state.ssaoEnabled, onCheckedChange = onToggleSsao)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Metallic Rim Bloom", color = TextPrimary, fontSize = 12.sp)
                            Switch(checked = state.bloomEnabled, onCheckedChange = onToggleBloom)
                        }
                    }
                }

                // RIGHT DRAWER: PER-NODE PARTS INSPECTOR
                if (showPartsDrawer) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .width(280.dp)
                            .fillMaxHeight(0.62f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(PanelBg)
                            .border(1.dp, PanelBorder, RoundedCornerShape(16.dp))
                            .padding(12.dp)
                    ) {
                        Text(
                            "MESH HIERARCHY (${state.parts.size})",
                            color = AccentBronze,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(state.parts, key = { it.entity }) { part ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (part.isVisible) Color(0x18FFFFFF) else Color(0x08FFFFFF))
                                        .clickable { onTogglePartVisibility(part.entity) }
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = part.name,
                                        color = if (part.isVisible) TextPrimary else TextMuted,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = if (part.isVisible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                        contentDescription = "Toggle part",
                                        tint = if (part.isVisible) AccentBronze else TextMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // BOTTOM KINEMATIC TIMELINE & CAMERA PRESETS
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(PanelBg)
                        .border(1.dp, PanelBorder, RoundedCornerShape(18.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Stage Telemetry
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "STAGE ${state.currentStage.index}/8  •  ${state.currentStage.title.uppercase()}",
                                color = AccentBronze,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = state.currentStage.summary,
                                color = TextMuted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Camera Presets
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CameraPreset.entries.forEach { preset ->
                                val selected = state.activeCamera == preset
                                Text(
                                    text = preset.label,
                                    color = if (selected) Color.Black else TextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) AccentBronze else Color(0x22FFFFFF))
                                        .clickable { onCameraPreset(preset) }
                                        .padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    // Scrubber + Play/Speed
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        IconButton(
                            onClick = onTogglePlay,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(AccentBronze)
                        ) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = Color.Black
                            )
                        }

                        Slider(
                            value = state.progress,
                            onValueChange = onScrub,
                            valueRange = 0f..1f,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = AccentBronze,
                                activeTrackColor = AccentBronze,
                                inactiveTrackColor = Color(0x33FFFFFF)
                            )
                        )

                        // Speed Selector
                        listOf(0.05f to "0.05x", 0.25f to "0.25x", 1.0f to "1x").forEach { (spd, lbl) ->
                            val active = state.playbackSpeed == spd
                            Text(
                                text = lbl,
                                color = if (active) Color.Black else TextMuted,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (active) AccentBronze else Color(0x18FFFFFF))
                                    .clickable { onSelectSpeed(spd) }
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // 8-Stage Quick Jump Pills
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(CycleStage.entries) { stage ->
                            val isCurrent = state.currentStage == stage
                            Text(
                                text = "${stage.index}. ${stage.title}",
                                color = if (isCurrent) Color.Black else TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isCurrent) AccentBronze else Color(0x19FFFFFF))
                                    .clickable { onSelectStage(stage) }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) AccentBronze else PanelBg)
            .border(1.dp, if (active) AccentBronze else PanelBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) Color.Black else TextPrimary,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            color = if (active) Color.Black else TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SliderControl(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Text(label, color = TextPrimary, fontSize = 11.sp)
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = AccentBronze,
                activeTrackColor = AccentBronze
            )
        )
    }
}

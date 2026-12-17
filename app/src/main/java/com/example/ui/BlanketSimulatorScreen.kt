package com.example.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.FabricPreset
import com.example.model.SceneMode
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.MutedLinen
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.WarmLinen
import com.example.ui.theme.WarmTerracotta
import kotlinx.coroutines.delay

@Composable
fun BlanketSimulatorScreen(
    viewModel: BlanketViewModel,
    modifier: Modifier = Modifier,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current

    var showSettingsSheet by remember { mutableStateOf(false) }
    var showHint by remember { mutableStateOf(true) }
    var frameTick by remember { mutableLongStateOf(0L) }

    // Auto-hide initial hint after a few seconds
    LaunchedEffect(Unit) {
        delay(5000L)
        showHint = false
    }

    // Optional accelerometer/gravity sensor for phone tilt physics
    DisposableEffect(settings.tiltGravityEnabled) {
        if (!settings.tiltGravityEnabled) {
            onDispose { }
        } else {
            val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
                ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            var fx = 0f
            var fy = 9.81f
            var fz = 0f
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val alpha = 0.18f
                    fx += alpha * (-event.values[0] - fx)
                    fy += alpha * (event.values[1] - fy)
                    fz += alpha * (-event.values[2] * 0.5f - fz)
                    viewModel.updateTiltSensor(fx, fy, fz)
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            if (sensor != null) {
                sensorManager?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
            }
            onDispose {
                sensorManager?.unregisterListener(listener)
            }
        }
    }

    // 60/120Hz physics loop synchronized to display vsync
    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dt = (nanos - lastNanos) / 1_000_000_000f
                    viewModel.simulation.step(dt, settings)
                }
                lastNanos = nanos
                frameTick++
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(StudioObsidian),
    ) {
        // Full-bleed interactive 3D cloth simulation canvas
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("cloth_canvas")
                .onSizeChanged { size ->
                    viewModel.simulation.initialize(
                        width = size.width.toFloat(),
                        height = size.height.toFloat(),
                        mode = settings.sceneMode,
                    )
                }
                .pointerInput(settings.sceneMode) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            when (event.type) {
                                PointerEventType.Press -> {
                                    showHint = false
                                    var grabbedAny = false
                                    event.changes.forEach { change ->
                                        if (change.pressed && !change.previousPressed) {
                                            val hit = viewModel.simulation.onPointerDown(
                                                pointerId = change.id.value.toInt(),
                                                sx = change.position.x,
                                                sy = change.position.y,
                                                sceneMode = settings.sceneMode,
                                            )
                                            if (hit) {
                                                grabbedAny = true
                                                change.consume()
                                            }
                                        }
                                    }
                                    if (grabbedAny) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }

                                PointerEventType.Move -> {
                                    event.changes.forEach { change ->
                                        if (change.pressed) {
                                            viewModel.simulation.onPointerMove(
                                                pointerId = change.id.value.toInt(),
                                                sx = change.position.x,
                                                sy = change.position.y,
                                            )
                                            change.consume()
                                        }
                                    }
                                }

                                PointerEventType.Release -> {
                                    event.changes.forEach { change ->
                                        if (!change.pressed) {
                                            viewModel.simulation.onPointerUp(change.id.value.toInt())
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
        ) {
            // Read frameTick so Compose invalidates the DrawScope cleanly every frame
            @Suppress("UNUSED_EXPRESSION")
            frameTick
            with(viewModel.renderer) {
                render(settings)
            }
        }

        // Top Floating Action Pill Bar
        Surface(
            color = StudioSurface.copy(alpha = 0.84f),
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(1.dp, StudioBorder.copy(alpha = 0.7f)),
            tonalElevation = 6.dp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .widthIn(max = 580.dp)
                .fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(settings.selectedFabric.swatchColor)
                            .border(1.dp, ChampagneGold, CircleShape),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleSmall,
                            color = WarmLinen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${stringResource(settings.selectedFabric.titleRes)} • ${stringResource(settings.sceneMode.titleRes)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = ChampagneGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.triggerGust()
                        },
                        modifier = Modifier.testTag("gust_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Air,
                            contentDescription = stringResource(R.string.action_gust),
                            tint = if (settings.windEnabled) ChampagneGold else MutedLinen,
                        )
                    }

                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.shakeBlanket()
                        },
                        modifier = Modifier.testTag("shake_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Waves,
                            contentDescription = stringResource(R.string.action_shake),
                            tint = WarmLinen,
                        )
                    }

                    IconButton(
                        onClick = { viewModel.toggleTiltGravity() },
                        modifier = Modifier.testTag("tilt_toggle_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ScreenRotation,
                            contentDescription = stringResource(R.string.action_tilt),
                            tint = if (settings.tiltGravityEnabled) WarmTerracotta else MutedLinen,
                        )
                    }

                    IconButton(
                        onClick = { viewModel.resetCloth() },
                        modifier = Modifier.testTag("reset_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.action_reset),
                            tint = WarmLinen,
                        )
                    }
                }
            }
        }

        // Transient Hint Pill
        AnimatedVisibility(
            visible = showHint,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 32.dp),
        ) {
            Surface(
                color = StudioObsidian.copy(alpha = 0.72f),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.35f)),
            ) {
                Text(
                    text = if (settings.sceneMode == SceneMode.OVER_CUSHION) {
                        stringResource(R.string.hint_cushion_drag)
                    } else {
                        stringResource(R.string.hint_touch_blanket)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = WarmLinen,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                )
            }
        }

        // Bottom Material & Scene Dock
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .widthIn(max = 580.dp)
                .fillMaxWidth(),
        ) {
            // Scene Mode Quick Switcher Pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 10.dp),
            ) {
                SceneMode.entries.forEach { mode ->
                    val isSelected = settings.sceneMode == mode
                    Surface(
                        color = if (isSelected) {
                            WarmTerracotta.copy(alpha = 0.92f)
                        } else {
                            StudioSurface.copy(alpha = 0.78f)
                        },
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) WarmTerracotta else StudioBorder.copy(alpha = 0.7f),
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.selectSceneMode(mode)
                            }
                            .testTag("quick_scene_${mode.name.lowercase()}"),
                    ) {
                        Text(
                            text = stringResource(mode.titleRes),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) StudioObsidian else WarmLinen,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                }
            }

            // Fabric Material Dock + Tune Button
            Surface(
                color = StudioSurface.copy(alpha = 0.88f),
                shape = RoundedCornerShape(28.dp),
                border = BorderStroke(1.dp, StudioBorder.copy(alpha = 0.75f)),
                tonalElevation = 8.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                    ) {
                        FabricPreset.entries.forEach { fabric ->
                            FabricSwatchItem(
                                fabric = fabric,
                                selected = settings.selectedFabric == fabric,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.selectFabric(fabric)
                                },
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Surface(
                        color = StudioSurfaceElevated,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { showSettingsSheet = true }
                            .testTag("open_settings_button"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = stringResource(R.string.action_settings),
                                tint = ChampagneGold,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_settings),
                                style = MaterialTheme.typography.labelLarge,
                                color = WarmLinen,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSettingsSheet) {
        PhysicsSettingsSheet(
            settings = settings,
            onSelectSceneMode = viewModel::selectSceneMode,
            onWindStrengthChange = viewModel::updateWindStrength,
            onWindAngleChange = viewModel::updateWindAngle,
            onGravityChange = viewModel::updateGravityScale,
            onSoftnessChange = viewModel::updateSoftness,
            onLightAngleChange = viewModel::updateLightAngle,
            onToggleMesh = viewModel::toggleShowMesh,
            onToggleTassels = viewModel::toggleShowTassels,
            onShake = viewModel::shakeBlanket,
            onReset = viewModel::resetCloth,
            onDismiss = { showSettingsSheet = false },
        )
    }
}

@Composable
private fun FabricSwatchItem(
    fabric: FabricPreset,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .testTag("fabric_swatch_${fabric.name.lowercase()}"),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(fabric.swatchColor)
                .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) ChampagneGold else Color.White.copy(alpha = 0.25f),
                    shape = CircleShape,
                ),
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(fabric.accentColor),
                )
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = stringResource(fabric.titleRes),
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) ChampagneGold else MutedLinen,
            maxLines = 1,
        )
    }
}

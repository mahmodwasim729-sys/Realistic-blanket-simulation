package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Texture
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.SceneMode
import com.example.model.SimulationSettings
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.MutedLinen
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.WarmLinen
import com.example.ui.theme.WarmTerracotta
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PhysicsSettingsSheet(
    settings: SimulationSettings,
    onSelectSceneMode: (SceneMode) -> Unit,
    onWindStrengthChange: (Float) -> Unit,
    onWindAngleChange: (Float) -> Unit,
    onGravityChange: (Float) -> Unit,
    onSoftnessChange: (Float) -> Unit,
    onLightAngleChange: (Float) -> Unit,
    onToggleMesh: () -> Unit,
    onToggleTassels: () -> Unit,
    onShake: () -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioSurface,
        contentColor = WarmLinen,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = WarmLinen,
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = MutedLinen,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.label_scene_mode),
                style = MaterialTheme.typography.titleSmall,
                color = ChampagneGold,
            )
            Spacer(modifier = Modifier.height(10.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SceneMode.entries.forEach { mode ->
                    val selected = settings.sceneMode == mode
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectSceneMode(mode) },
                        label = {
                            Text(
                                text = stringResource(mode.titleRes),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = WarmTerracotta,
                            selectedLabelColor = StudioObsidian,
                            containerColor = StudioSurfaceElevated,
                            labelColor = WarmLinen,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = StudioBorder,
                            selectedBorderColor = WarmTerracotta,
                        ),
                        modifier = Modifier.testTag("scene_chip_${mode.name.lowercase()}"),
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            HorizontalDivider(color = StudioBorder.copy(alpha = 0.6f))
            Spacer(modifier = Modifier.height(16.dp))

            SliderControlRow(
                icon = Icons.Rounded.Air,
                label = stringResource(R.string.label_wind_strength),
                valueText = "${(settings.windStrength * 100).roundToInt()}%",
                value = settings.windStrength,
                valueRange = 0f..1f,
                onValueChange = onWindStrengthChange,
                testTag = "slider_wind_strength",
            )

            SliderControlRow(
                icon = Icons.Rounded.Waves,
                label = stringResource(R.string.label_wind_direction),
                valueText = "${settings.windAngleDegrees.roundToInt()}°",
                value = settings.windAngleDegrees,
                valueRange = -90f..90f,
                onValueChange = onWindAngleChange,
                testTag = "slider_wind_angle",
            )

            SliderControlRow(
                icon = Icons.Rounded.Texture,
                label = stringResource(R.string.label_softness),
                valueText = "${(settings.softness * 100).roundToInt()}%",
                value = settings.softness,
                valueRange = 0f..1f,
                onValueChange = onSoftnessChange,
                testTag = "slider_softness",
            )

            SliderControlRow(
                icon = Icons.Rounded.Refresh,
                label = stringResource(R.string.label_gravity),
                valueText = String.format(java.util.Locale.US, "%.1fx", settings.gravityScale),
                value = settings.gravityScale,
                valueRange = 0.2f..1.8f,
                onValueChange = onGravityChange,
                testTag = "slider_gravity",
            )

            SliderControlRow(
                icon = Icons.Rounded.WbSunny,
                label = stringResource(R.string.label_light_angle),
                valueText = "${settings.lightAngleDegrees.roundToInt()}°",
                value = settings.lightAngleDegrees,
                valueRange = -75f..75f,
                onValueChange = onLightAngleChange,
                testTag = "slider_light_angle",
            )

            HorizontalDivider(color = StudioBorder.copy(alpha = 0.6f))
            Spacer(modifier = Modifier.height(12.dp))

            SwitchControlRow(
                icon = Icons.Rounded.GridOn,
                label = stringResource(R.string.label_show_mesh),
                checked = settings.showMesh,
                onCheckedChange = { onToggleMesh() },
                testTag = "switch_show_mesh",
            )

            SwitchControlRow(
                icon = Icons.Rounded.Texture,
                label = stringResource(R.string.label_tassels),
                checked = settings.showTassels,
                onCheckedChange = { onToggleTassels() },
                testTag = "switch_show_tassels",
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = {
                        onShake()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WarmTerracotta,
                        contentColor = StudioObsidian,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("sheet_shake_button"),
                ) {
                    Icon(imageVector = Icons.Rounded.Waves, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_shake),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                OutlinedButton(
                    onClick = {
                        onReset()
                        onDismiss()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = WarmLinen),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("sheet_reset_button"),
                ) {
                    Icon(imageVector = Icons.Rounded.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_reset),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun SliderControlRow(
    icon: ImageVector,
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    testTag: String,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = ChampagneGold,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = WarmLinen,
                )
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                color = ChampagneGold,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = ChampagneGold,
                activeTrackColor = WarmTerracotta,
                inactiveTrackColor = StudioSurfaceElevated,
            ),
            modifier = Modifier.fillMaxWidth().testTag(testTag),
        )
    }
}

@Composable
private fun SwitchControlRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = ChampagneGold,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = WarmLinen,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = StudioObsidian,
                checkedTrackColor = WarmTerracotta,
                uncheckedThumbColor = MutedLinen,
                uncheckedTrackColor = StudioSurfaceElevated,
            ),
            modifier = Modifier.testTag(testTag),
        )
    }
}

package com.example.ui

import androidx.lifecycle.ViewModel
import com.example.graphics.ClothRenderer
import com.example.model.FabricPreset
import com.example.model.SceneMode
import com.example.model.SimulationSettings
import com.example.physics.ClothSimulation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class BlanketViewModel : ViewModel() {

    private val _settings = MutableStateFlow(SimulationSettings())
    val settings: StateFlow<SimulationSettings> = _settings.asStateFlow()

    val simulation = ClothSimulation(cols = 22, rows = 28)
    val renderer = ClothRenderer(simulation)

    fun selectFabric(fabric: FabricPreset) {
        _settings.update { it.copy(selectedFabric = fabric) }
    }

    fun selectSceneMode(mode: SceneMode) {
        _settings.update { it.copy(sceneMode = mode) }
        simulation.reset(mode)
    }

    fun toggleWind() {
        _settings.update { it.copy(windEnabled = !it.windEnabled) }
    }

    fun updateWindStrength(strength: Float) {
        _settings.update {
            it.copy(
                windStrength = strength.coerceIn(0f, 1f),
                windEnabled = strength > 0.02f,
            )
        }
    }

    fun updateWindAngle(angleDegrees: Float) {
        _settings.update { it.copy(windAngleDegrees = angleDegrees.coerceIn(-90f, 90f)) }
    }

    fun updateGravityScale(scale: Float) {
        _settings.update { it.copy(gravityScale = scale.coerceIn(0.1f, 2.0f)) }
    }

    fun updateSoftness(softness: Float) {
        _settings.update { it.copy(softness = softness.coerceIn(0f, 1f)) }
    }

    fun updateLightAngle(angleDegrees: Float) {
        _settings.update { it.copy(lightAngleDegrees = angleDegrees.coerceIn(-75f, 75f)) }
    }

    fun toggleTiltGravity() {
        _settings.update { it.copy(tiltGravityEnabled = !it.tiltGravityEnabled) }
    }

    fun toggleShowMesh() {
        _settings.update { it.copy(showMesh = !it.showMesh) }
    }

    fun toggleShowTassels() {
        _settings.update { it.copy(showTassels = !it.showTassels) }
    }

    fun resetCloth() {
        simulation.reset(_settings.value.sceneMode)
    }

    fun triggerGust() {
        simulation.triggerGust()
    }

    fun shakeBlanket() {
        simulation.shakeBlanket()
    }

    fun updateTiltSensor(ax: Float, ay: Float, az: Float) {
        simulation.tiltAccelX = ax
        simulation.tiltAccelY = ay
        simulation.tiltAccelZ = az
    }
}

package com.example.model

data class SimulationSettings(
    val selectedFabric: FabricPreset = FabricPreset.VELVET,
    val sceneMode: SceneMode = SceneMode.TOP_CURTAIN,
    val windEnabled: Boolean = true,
    val windStrength: Float = 0.35f,       // 0f .. 1f
    val windAngleDegrees: Float = 18f,     // -90f .. 90f
    val gravityScale: Float = 1.0f,        // 0.1f .. 2.0f
    val softness: Float = 0.55f,           // 0f (crisp) .. 1f (ultra soft)
    val tiltGravityEnabled: Boolean = false,
    val lightAngleDegrees: Float = -35f,   // -75f .. 75f
    val showMesh: Boolean = false,
    val showTassels: Boolean = true,
)

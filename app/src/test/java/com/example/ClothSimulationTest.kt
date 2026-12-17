package com.example

import com.example.model.FabricPreset
import com.example.model.SceneMode
import com.example.model.SimulationSettings
import com.example.physics.ClothSimulation
import kotlin.math.sqrt
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClothSimulationTest {

    @Test
    fun `simulation remains finite across all modes and fabrics`() {
        val sim = ClothSimulation(cols = 14, rows = 18)
        sim.initialize(1080f, 2200f, SceneMode.TOP_CURTAIN)

        for (mode in SceneMode.entries) {
            sim.reset(mode)
            for (fabric in FabricPreset.entries) {
                val settings = SimulationSettings(
                    selectedFabric = fabric,
                    sceneMode = mode,
                    windEnabled = true,
                    windStrength = 0.7f,
                )
                sim.shakeBlanket()
                repeat(45) {
                    sim.step(0.016f, settings)
                }

                for (i in 0 until sim.vertexCount) {
                    assertFalse("x[$i] became NaN", sim.x[i].isNaN())
                    assertFalse("y[$i] became NaN", sim.y[i].isNaN())
                    assertFalse("z[$i] became NaN", sim.z[i].isNaN())
                    val nLen = sqrt(sim.nx[i] * sim.nx[i] + sim.ny[i] * sim.ny[i] + sim.nz[i] * sim.nz[i])
                    assertTrue("Normal length invalid: $nLen", nLen in 0.9f..1.1f)
                }
            }
        }
    }

    @Test
    fun `over cushion mode keeps cloth outside cushion sphere`() {
        val sim = ClothSimulation(cols = 16, rows = 20)
        sim.initialize(1080f, 2200f, SceneMode.OVER_CUSHION)
        val settings = SimulationSettings(sceneMode = SceneMode.OVER_CUSHION, windEnabled = false)

        repeat(90) {
            sim.step(0.016f, settings)
        }

        val minAllowed = sim.cushionRadius - 1f
        for (i in 0 until sim.vertexCount) {
            val dx = sim.x[i] - sim.cushionX
            val dy = sim.y[i] - sim.cushionY
            val dz = sim.z[i] - sim.cushionZ
            val dist = sqrt(dx * dx + dy * dy + dz * dz)
            assertTrue("Vertex $i penetrated cushion ($dist < $minAllowed)", dist >= minAllowed)
        }
    }

    @Test
    fun `pointer grab moves nearby cloth vertices`() {
        val sim = ClothSimulation(cols = 12, rows = 14)
        sim.initialize(1000f, 2000f, SceneMode.TOP_CURTAIN)
        val settings = SimulationSettings(windEnabled = false)
        sim.step(0.016f, settings)

        val targetIdx = (sim.rows / 2) * sim.cols + (sim.cols / 2)
        val startX = sim.screenX[targetIdx]
        val startY = sim.screenY[targetIdx]

        val grabbed = sim.onPointerDown(1, startX, startY, SceneMode.TOP_CURTAIN)
        assertTrue("Expected pointer to grab center cloth vertex", grabbed)

        sim.onPointerMove(1, startX + 140f, startY - 80f)
        repeat(15) {
            sim.step(0.016f, settings)
        }
        sim.onPointerUp(1)

        assertTrue("Dragged vertex should move right", sim.screenX[targetIdx] > startX + 30f)
    }
}

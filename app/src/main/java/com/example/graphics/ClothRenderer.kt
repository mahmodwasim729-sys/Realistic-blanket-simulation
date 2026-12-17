package com.example.graphics

import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.example.model.FabricPreset
import com.example.model.SceneMode
import com.example.model.SimulationSettings
import com.example.physics.ClothSimulation
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Renders the 3D cloth simulation onto a Compose DrawScope with:
 * - Atmospheric studio spotlight & floor perspective
 * - Projected soft 3D drop shadow
 * - Back-to-front Z-sorted textured & Blinn-Phong + Velvet-Rim shaded triangle mesh
 * - Stitched hem, swaying tassels, brass anchor clips, and optional physics wireframe
 */
class ClothRenderer(private val sim: ClothSimulation) {

    private val vertexCount = sim.vertexCount
    private val cols = sim.cols
    private val rows = sim.rows
    private val triangleCount = sim.triangleCount

    private val verts = FloatArray(vertexCount * 2)
    private val shadowVerts = FloatArray(vertexCount * 2)
    private val texs = FloatArray(vertexCount * 2)
    private val colors = IntArray(vertexCount)
    private val shadowColors = IntArray(vertexCount)

    // Static triangle definitions (a, b, c) and depth-sorted draw index buffer
    private val triA = IntArray(triangleCount)
    private val triB = IntArray(triangleCount)
    private val triC = IntArray(triangleCount)
    private val triDepth = FloatArray(triangleCount)
    private val triOrder = IntArray(triangleCount)
    private val sortedIndices = ShortArray(triangleCount * 3)
    private val shadowIndices = ShortArray(triangleCount * 3)

    private var cachedFabric: FabricPreset? = null
    private val clothPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val tasselPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val wireframePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.4f
        color = 0x77E6C280
    }
    private val clipPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hemPath = Path()
    private val wirePath = Path()

    init {
        var t = 0
        for (r in 0 until rows - 1) {
            for (c in 0 until cols - 1) {
                val tl = r * cols + c
                val tr = tl + 1
                val bl = tl + cols
                val br = bl + 1

                triA[t] = tl; triB[t] = tr; triC[t] = bl
                triOrder[t] = t
                val baseIdx0 = t * 3
                shadowIndices[baseIdx0] = tl.toShort()
                shadowIndices[baseIdx0 + 1] = tr.toShort()
                shadowIndices[baseIdx0 + 2] = bl.toShort()
                t++

                triA[t] = tr; triB[t] = br; triC[t] = bl
                triOrder[t] = t
                val baseIdx1 = t * 3
                shadowIndices[baseIdx1] = tr.toShort()
                shadowIndices[baseIdx1 + 1] = br.toShort()
                shadowIndices[baseIdx1 + 2] = bl.toShort()
                t++
            }
        }

        // Precompute static UV coordinates (tile 2x2 across the blanket using 256px texture)
        val tileSpan = 512f
        for (r in 0 until rows) {
            val v = r.toFloat() / (rows - 1) * tileSpan
            for (c in 0 until cols) {
                val u = c.toFloat() / (cols - 1) * tileSpan
                val i2 = (r * cols + c) * 2
                texs[i2] = u
                texs[i2 + 1] = v
            }
        }

        shadowColors.fill(0x2E070504)
    }

    private fun ensureTexture(preset: FabricPreset) {
        if (cachedFabric != preset) {
            cachedFabric = preset
            val bmp = FabricTextureGenerator.getTexture(preset)
            clothPaint.shader = BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        }
    }

    fun DrawScope.render(settings: SimulationSettings) {
        if (sim.viewportWidth <= 10f || sim.viewportHeight <= 10f) return
        ensureTexture(settings.selectedFabric)

        val lightRad = (settings.lightAngleDegrees * PI / 180.0).toFloat()
        val lxRaw = sin(lightRad) * 0.78f
        val lyRaw = -0.62f
        val lzRaw = cos(lightRad) * 0.68f + 0.25f
        val lLen = sqrt(lxRaw * lxRaw + lyRaw * lyRaw + lzRaw * lzRaw).coerceAtLeast(0.001f)
        val lx = lxRaw / lLen
        val ly = lyRaw / lLen
        val lz = lzRaw / lLen

        drawStudioBackdrop(settings, lx, ly)

        if (settings.sceneMode == SceneMode.OVER_CUSHION) {
            drawCushionOrb()
        }

        prepareVertexAndLightingBuffers(settings.selectedFabric, lx, ly, lz)
        sortTrianglesBackToFront()

        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas

            // 1. Soft projected drop shadow onto studio backdrop
            native.drawVertices(
                Canvas.VertexMode.TRIANGLES,
                vertexCount * 2,
                shadowVerts,
                0,
                null,
                0,
                shadowColors,
                0,
                shadowIndices,
                0,
                triangleCount * 3,
                shadowPaint,
            )

            // 2. Z-sorted textured & shaded cloth mesh
            native.drawVertices(
                Canvas.VertexMode.TRIANGLES,
                vertexCount * 2,
                verts,
                0,
                texs,
                0,
                colors,
                0,
                sortedIndices,
                0,
                triangleCount * 3,
                clothPaint,
            )

            // 3. Finished stitched hem border
            drawStitchedHem(native, settings.selectedFabric)

            // 4. Optional swaying tassels on the bottom edge
            if (settings.showTassels) {
                drawBottomTassels(native, settings.selectedFabric)
            }

            // 5. Anchor clips in curtain/corner modes
            if (settings.sceneMode == SceneMode.TOP_CURTAIN || settings.sceneMode == SceneMode.CORNERS_HANG) {
                drawAnchorClips(native)
            }

            // 6. Optional physics wireframe overlay
            if (settings.showMesh) {
                drawWireframe(native)
            }
        }
    }

    private fun DrawScope.drawStudioBackdrop(settings: SimulationSettings, lx: Float, ly: Float) {
        drawRect(color = Color(0xFF12100E))

        val spotCenter = Offset(
            x = size.width * (0.5f + lx * 0.25f),
            y = size.height * (0.34f + ly * 0.12f),
        )
        val spotRadius = max(size.width, size.height) * 0.85f
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    settings.selectedFabric.swatchColor.copy(alpha = 0.22f),
                    Color(0xFF261F1A).copy(alpha = 0.55f),
                    Color(0xFF100E0C),
                ),
                center = spotCenter,
                radius = spotRadius,
            )
        )

        if (settings.sceneMode == SceneMode.FREE_BED) {
            val horizonY = sim.floorY - 28f
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color(0xFF231C18).copy(alpha = 0.88f),
                        Color(0xFF171310),
                    ),
                    startY = horizonY,
                    endY = size.height,
                ),
                topLeft = Offset(0f, horizonY),
                size = androidx.compose.ui.geometry.Size(size.width, size.height - horizonY),
            )
        }
    }

    private fun DrawScope.drawCushionOrb() {
        val focal = 1250f
        val scale = focal / (focal - sim.cushionZ).coerceAtLeast(250f)
        val cx = size.width * 0.5f + (sim.cushionX - size.width * 0.5f) * scale
        val cy = size.height * 0.5f + (sim.cushionY - size.height * 0.5f) * scale
        val r = sim.cushionRadius * scale

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF5D5046),
                    Color(0xFF332B25),
                    Color(0xFF181411),
                ),
                center = Offset(cx - r * 0.28f, cy - r * 0.28f),
                radius = r * 1.15f,
            ),
            radius = r,
            center = Offset(cx, cy),
        )

        // Subtle draggable handle indicator below cushion
        val handleCenter = Offset(cx, cy + r * 0.55f)
        drawCircle(
            color = Color(0xFFE6C280).copy(alpha = 0.30f),
            radius = 16f,
            center = handleCenter,
        )
        drawCircle(
            color = Color(0xFFE6C280).copy(alpha = 0.78f),
            radius = 6f,
            center = handleCenter,
        )
    }

    private fun prepareVertexAndLightingBuffers(
        fabric: FabricPreset,
        lx: Float,
        ly: Float,
        lz: Float,
    ) {
        // Blinn-Phong half-vector with view vector (0, 0, 1)
        val hxRaw = lx
        val hyRaw = ly
        val hzRaw = lz + 1f
        val hLen = sqrt(hxRaw * hxRaw + hyRaw * hyRaw + hzRaw * hzRaw).coerceAtLeast(0.001f)
        val hx = hxRaw / hLen
        val hy = hyRaw / hLen
        val hz = hzRaw / hLen

        val shadowShiftX = -lx * 46f
        val shadowShiftY = -ly * 34f + 22f

        for (i in 0 until vertexCount) {
            val sx = sim.screenX[i]
            val sy = sim.screenY[i]
            val i2 = i * 2
            verts[i2] = sx
            verts[i2 + 1] = sy

            // Shadow displacement scales with cloth z-distance from backdrop
            val heightFactor = ((sim.z[i] + 180f) / 360f).coerceIn(0.15f, 1.35f)
            shadowVerts[i2] = sx + shadowShiftX * heightFactor
            shadowVerts[i2 + 1] = sy + shadowShiftY * heightFactor

            var nxi = sim.nx[i]
            var nyi = sim.ny[i]
            var nzi = sim.nz[i]
            val isBackFace = nzi < 0f
            if (isBackFace) {
                nxi = -nxi
                nyi = -nyi
                nzi = -nzi
            }

            // Wrap diffuse for soft cloth subsurface feel
            val rawDot = nxi * lx + nyi * ly + nzi * lz
            val wrap = fabric.wrapFactor
            val ndotl = ((rawDot + wrap) / (1f + wrap)).coerceIn(0f, 1f)

            // Blinn-Phong specular sheen
            val ndoth = (nxi * hx + nyi * hy + nzi * hz).coerceIn(0f, 1f)
            val spec = ndoth.pow(fabric.specularPower) * fabric.specularStrength

            // Grazing velvet/fleece rim sheen (Fresnel)
            val fresnel = (1f - abs(nzi)).coerceIn(0f, 1f)
            val rim = fresnel.pow(2.1f) * fabric.rimSheen * (0.35f + 0.65f * ndotl)

            // Fold valley ambient occlusion + slight underside darkening
            val ao = 1f - sim.creaseOcclusion[i] * 0.52f
            val backFactor = if (isBackFace) 0.78f else 1f

            val baseShade = (0.24f + 0.76f * ndotl) * ao * backFactor
            val highlight = (spec + rim) * backFactor

            // Slight warm light tint on highlights, cool-warm shadow depth
            val rShade = (baseShade * 0.98f + highlight * 1.06f).coerceIn(0.08f, 1.32f)
            val gShade = (baseShade * 0.96f + highlight * 1.01f).coerceIn(0.07f, 1.28f)
            val bShade = (baseShade * 0.94f + highlight * 0.93f).coerceIn(0.07f, 1.24f)

            val rInt = (rShade * 212f).toInt().coerceIn(0, 255)
            val gInt = (gShade * 210f).toInt().coerceIn(0, 255)
            val bInt = (bShade * 208f).toInt().coerceIn(0, 255)

            colors[i] = (0xFF shl 24) or (rInt shl 16) or (gInt shl 8) or bInt
        }
    }

    private fun sortTrianglesBackToFront() {
        val z = sim.z
        for (t in 0 until triangleCount) {
            triDepth[t] = z[triA[t]] + z[triB[t]] + z[triC[t]]
        }

        // Insertion sort on triOrder (extremely fast for nearly-sorted frame-to-frame order)
        for (i in 1 until triangleCount) {
            val key = triOrder[i]
            val keyDepth = triDepth[key]
            var j = i - 1
            while (j >= 0 && triDepth[triOrder[j]] > keyDepth) {
                triOrder[j + 1] = triOrder[j]
                j--
            }
            triOrder[j + 1] = key
        }

        var out = 0
        for (i in 0 until triangleCount) {
            val t = triOrder[i]
            sortedIndices[out++] = triA[t].toShort()
            sortedIndices[out++] = triB[t].toShort()
            sortedIndices[out++] = triC[t].toShort()
        }
    }

    private fun drawStitchedHem(canvas: Canvas, fabric: FabricPreset) {
        hemPath.reset()
        hemPath.moveTo(sim.screenX[0], sim.screenY[0])
        for (c in 1 until cols) {
            hemPath.lineTo(sim.screenX[c], sim.screenY[c])
        }
        for (r in 1 until rows) {
            val idx = r * cols + (cols - 1)
            hemPath.lineTo(sim.screenX[idx], sim.screenY[idx])
        }
        for (c in cols - 2 downTo 0) {
            val idx = (rows - 1) * cols + c
            hemPath.lineTo(sim.screenX[idx], sim.screenY[idx])
        }
        for (r in rows - 2 downTo 0) {
            val idx = r * cols
            hemPath.lineTo(sim.screenX[idx], sim.screenY[idx])
        }
        hemPaint.color = fabric.accentColor.copy(alpha = 0.35f).toArgb()
        hemPaint.strokeWidth = 3.2f
        canvas.drawPath(hemPath, hemPaint)
    }

    private fun drawBottomTassels(canvas: Canvas, fabric: FabricPreset) {
        tasselPaint.color = fabric.accentColor.copy(alpha = 0.85f).toArgb()
        tasselPaint.strokeWidth = 3.4f
        val bottomRow = rows - 1
        for (c in 0 until cols step 2) {
            val idx = bottomRow * cols + c
            val aboveIdx = (bottomRow - 1) * cols + c
            val sx = sim.screenX[idx]
            val sy = sim.screenY[idx]
            // Sway slightly with local fabric tangent
            val tx = (sx - sim.screenX[aboveIdx]) * 0.45f
            val len = 20f * sim.projScale[idx]
            canvas.drawLine(sx, sy, sx + tx, sy + len, tasselPaint)
        }
    }

    private fun drawAnchorClips(canvas: Canvas) {
        for (i in 0 until cols) {
            if (sim.pinned[i]) {
                val px = sim.screenX[i]
                val py = sim.screenY[i]
                clipPaint.color = 0x55000000
                canvas.drawCircle(px, py + 2f, 9f, clipPaint)
                clipPaint.color = 0xFFE6C280.toInt()
                canvas.drawCircle(px, py, 7f, clipPaint)
                clipPaint.color = 0xFF5A4528.toInt()
                canvas.drawCircle(px, py, 3f, clipPaint)
            }
        }
    }

    private fun drawWireframe(canvas: Canvas) {
        wirePath.reset()
        for (r in 0 until rows) {
            val rowStart = r * cols
            wirePath.moveTo(sim.screenX[rowStart], sim.screenY[rowStart])
            for (c in 1 until cols) {
                val idx = rowStart + c
                wirePath.lineTo(sim.screenX[idx], sim.screenY[idx])
            }
        }
        for (c in 0 until cols) {
            wirePath.moveTo(sim.screenX[c], sim.screenY[c])
            for (r in 1 until rows) {
                val idx = r * cols + c
                wirePath.lineTo(sim.screenX[idx], sim.screenY[idx])
            }
        }
        canvas.drawPath(wirePath, wireframePaint)
    }
}

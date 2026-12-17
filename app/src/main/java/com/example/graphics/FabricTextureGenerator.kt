package com.example.graphics

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import com.example.model.FabricPreset
import kotlin.math.sin

/**
 * Generates seamless tileable 256x256 fabric textures procedurally for realistic weave,
 * quilting stitches, tartan plaid, velvet nap, and fleece fibers.
 */
object FabricTextureGenerator {

    private const val SIZE = 256
    private val cache = mutableMapOf<FabricPreset, Bitmap>()

    fun getTexture(preset: FabricPreset): Bitmap {
        return cache.getOrPut(preset) { generate(preset) }
    }

    private fun generate(preset: FabricPreset): Bitmap {
        val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(SIZE * SIZE)

        when (preset) {
            FabricPreset.VELVET -> fillVelvet(pixels)
            FabricPreset.QUILTED_WOOL -> fillQuiltedWool(pixels)
            FabricPreset.SILK -> fillSilk(pixels)
            FabricPreset.PLAID_COTTON -> fillPlaidCotton(pixels)
            FabricPreset.PLUSH_FLEECE -> fillPlushFleece(pixels)
        }

        bitmap.setPixels(pixels, 0, SIZE, 0, 0, SIZE, SIZE)

        if (preset == FabricPreset.QUILTED_WOOL) {
            addQuiltStitchOverlay(bitmap)
        }
        return bitmap
    }

    private fun hashNoise(x: Int, y: Int): Float {
        var n = x * 374761393 + y * 668265263
        n = (n xor (n shr 13)) * 1274126177
        return ((n xor (n shr 16)) and 0xFF) / 255f
    }

    private fun packRgb(r: Float, g: Float, b: Float): Int {
        val ri = r.toInt().coerceIn(0, 255)
        val gi = g.toInt().coerceIn(0, 255)
        val bi = b.toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
    }

    private fun fillVelvet(pixels: IntArray) {
        // Rich deep crimson-burgundy velvet with subtle directional micro-pile
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val n = hashNoise(x, y)
                val brushed = hashNoise(x / 2, y) * 0.6f + n * 0.4f
                val weave = sin((x * 0.78f)) * 0.03f + sin((y * 0.78f)) * 0.03f
                val shade = 0.86f + (brushed - 0.5f) * 0.14f + weave
                pixels[y * SIZE + x] = packRgb(
                    152f * shade,
                    44f * shade,
                    62f * shade,
                )
            }
        }
    }

    private fun fillQuiltedWool(pixels: IntArray) {
        // Warm terracotta & oatmeal padded diamond-quilted wool
        val cell = 64
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val d1 = ((x + y) % cell).toFloat() / cell
                val d2 = (((x - y) % cell + cell) % cell).toFloat() / cell
                val puff1 = sin(d1 * Math.PI).toFloat()
                val puff2 = sin(d2 * Math.PI).toFloat()
                val puff = (puff1 * puff2)
                val yarn = ((x % 4 == 0) || (y % 4 == 0))
                val grain = (hashNoise(x, y) - 0.5f) * 0.08f
                val weaveShade = (if (yarn) 0.94f else 1.03f) + grain + puff * 0.18f

                pixels[y * SIZE + x] = packRgb(
                    196f * weaveShade,
                    108f * weaveShade,
                    72f * weaveShade,
                )
            }
        }
    }

    private fun addQuiltStitchOverlay(bitmap: Bitmap) {
        val canvas = Canvas(bitmap)
        val stitchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x99EADBC8.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(6f, 5f), 0f)
        }
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x553B1D10
            style = Paint.Style.STROKE
            strokeWidth = 4f
        }
        val step = 64f
        val path = Path()
        var offset = -SIZE.toFloat()
        while (offset <= SIZE * 2f) {
            path.moveTo(offset, 0f)
            path.lineTo(offset + SIZE, SIZE.toFloat())
            path.moveTo(offset, SIZE.toFloat())
            path.lineTo(offset + SIZE, 0f)
            offset += step
        }
        canvas.drawPath(path, shadowPaint)
        canvas.drawPath(path, stitchPaint)
    }

    private fun fillSilk(pixels: IntArray) {
        // Ultra-fine champagne gold satin weave
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val satin = sin((x * 1.57f + y * 0.78f)) * 0.025f
                val sheenBand = sin((x + y) * 0.049f) * 0.04f
                val micro = (hashNoise(x, y) - 0.5f) * 0.03f
                val shade = 0.92f + satin + sheenBand + micro
                pixels[y * SIZE + x] = packRgb(
                    224f * shade,
                    188f * shade,
                    126f * shade,
                )
            }
        }
    }

    private fun fillPlaidCotton(pixels: IntArray) {
        // Authentic woven tartan plaid: deep forest emerald, warm ochre, burgundy & cream lines
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val tx = x % 128
                val ty = y % 128

                // Warp & weft thread alternation (2x2 twill)
                val twill = ((x + y) % 4) < 2
                val threadNoise = (hashNoise(x, y) - 0.5f) * 0.06f

                val wx = warpColor(tx)
                val wy = warpColor(ty)

                val r = (if (twill) wx[0] * 0.65f + wy[0] * 0.35f else wx[0] * 0.35f + wy[0] * 0.65f) * (1f + threadNoise)
                val g = (if (twill) wx[1] * 0.65f + wy[1] * 0.35f else wx[1] * 0.35f + wy[1] * 0.65f) * (1f + threadNoise)
                val b = (if (twill) wx[2] * 0.65f + wy[2] * 0.35f else wx[2] * 0.35f + wy[2] * 0.65f) * (1f + threadNoise)

                pixels[y * SIZE + x] = packRgb(r, g, b)
            }
        }
    }

    private fun warpColor(t: Int): FloatArray {
        return when {
            t in 60..64 -> floatArrayOf(228f, 188f, 112f) // warm gold pinstripe
            t in 18..30 || t in 96..108 -> floatArrayOf(42f, 52f, 50f) // charcoal band
            t in 54..70 -> floatArrayOf(148f, 46f, 48f) // crimson accent band
            else -> floatArrayOf(58f, 102f, 88f) // deep forest green base
        }
    }

    private fun fillPlushFleece(pixels: IntArray) {
        // Soft midnight indigo fleece with clustered curly fiber tufts
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val tuft1 = hashNoise(x / 3, y / 3)
                val tuft2 = hashNoise((x + 1) / 2, (y + 2) / 2)
                val fine = hashNoise(x, y)
                val curl = sin(x * 0.35f + tuft1 * 3f) * sin(y * 0.35f + tuft2 * 3f) * 0.06f
                val shade = 0.85f + (tuft1 * 0.5f + tuft2 * 0.3f + fine * 0.2f - 0.5f) * 0.22f + curl
                pixels[y * SIZE + x] = packRgb(
                    66f * shade,
                    86f * shade,
                    124f * shade,
                )
            }
        }
    }
}

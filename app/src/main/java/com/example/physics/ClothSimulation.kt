package com.example.physics

import com.example.model.FabricPreset
import com.example.model.SceneMode
import com.example.model.SimulationSettings
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 3D Verlet Cloth Physics Engine with structural, shear, and bending constraints,
 * aerodynamic normal-based wind turbulence, multi-touch Gaussian grab, and 3D colliders.
 */
class ClothSimulation(
    val cols: Int = 22,
    val rows: Int = 28,
) {
    val vertexCount: Int = cols * rows
    val quadCount: Int = (cols - 1) * (rows - 1)
    val triangleCount: Int = quadCount * 2

    // Particle positions & previous positions (3D world space in viewport pixels)
    val x = FloatArray(vertexCount)
    val y = FloatArray(vertexCount)
    val z = FloatArray(vertexCount)
    val oldX = FloatArray(vertexCount)
    val oldY = FloatArray(vertexCount)
    val oldZ = FloatArray(vertexCount)

    // Projected 2D screen coordinates & perspective scale
    val screenX = FloatArray(vertexCount)
    val screenY = FloatArray(vertexCount)
    val projScale = FloatArray(vertexCount)

    // Vertex normals
    val nx = FloatArray(vertexCount)
    val ny = FloatArray(vertexCount)
    val nz = FloatArray(vertexCount)

    // Compression metric per vertex for fold ambient occlusion (0 = relaxed, 1 = deep crease)
    val creaseOcclusion = FloatArray(vertexCount)

    // Pinning state
    val pinned = BooleanArray(vertexCount)
    val pinX = FloatArray(vertexCount)
    val pinY = FloatArray(vertexCount)
    val pinZ = FloatArray(vertexCount)

    // Flat constraint buffers
    private var constraintCount = 0
    private lateinit var cA: IntArray
    private lateinit var cB: IntArray
    private lateinit var cRest: FloatArray
    private lateinit var cKind: ByteArray // 0=structural, 1=shear, 2=bend

    // Viewport & geometry
    var viewportWidth: Float = 0f
        private set
    var viewportHeight: Float = 0f
        private set
    var restSpacingX: Float = 24f
        private set
    var restSpacingY: Float = 24f
        private set

    // 3D Cushion Sphere Collider (used in OVER_CUSHION mode)
    var cushionX: Float = 0f
    var cushionY: Float = 0f
    var cushionZ: Float = -10f
    var cushionRadius: Float = 110f
    var floorY: Float = 800f

    // Device tilt gravity normalized vector (updated from SensorManager when enabled)
    var tiltAccelX: Float = 0f
    var tiltAccelY: Float = 9.81f
    var tiltAccelZ: Float = 0f

    // Dynamic gust & time
    private var simTime: Float = 0f
    private var gustBurst: Float = 0f

    // Multi-touch active grabs
    private data class ActiveGrab(
        val pointerId: Int,
        var targetScreenX: Float,
        var targetScreenY: Float,
        var centerIdx: Int,
        var grabRadiusPx: Float,
        var liftZ: Float,
    )

    private val activeGrabs = mutableListOf<ActiveGrab>()
    private var isDraggingCushion = false
    private var cushionPointerId = -1

    private val focalLength = 1250f

    init {
        allocateConstraints()
    }

    private fun allocateConstraints() {
        val maxConstraints =
            (cols - 1) * rows +
                cols * (rows - 1) +
                (cols - 1) * (rows - 1) * 2 +
                (cols - 2) * rows +
                cols * (rows - 2)
        cA = IntArray(maxConstraints)
        cB = IntArray(maxConstraints)
        cRest = FloatArray(maxConstraints)
        cKind = ByteArray(maxConstraints)
    }

    fun initialize(width: Float, height: Float, mode: SceneMode) {
        if (width <= 10f || height <= 10f) return
        val firstInit = viewportWidth <= 10f ||
            kotlin.math.abs(width - viewportWidth) > 40f ||
            kotlin.math.abs(height - viewportHeight) > 40f
        viewportWidth = width
        viewportHeight = height
        if (firstInit) {
            reset(mode)
        } else {
            floorY = height * 0.78f
            updateProjection()
        }
    }

    fun reset(mode: SceneMode) {
        if (viewportWidth <= 10f || viewportHeight <= 10f) return
        activeGrabs.clear()
        isDraggingCushion = false
        cushionPointerId = -1
        gustBurst = 0f

        val clothW = min(viewportWidth * 0.78f, viewportHeight * 0.72f).coerceAtLeast(240f)
        val clothH = min(viewportHeight * 0.56f, clothW * 1.18f).coerceAtLeast(260f)
        restSpacingX = clothW / (cols - 1)
        restSpacingY = clothH / (rows - 1)

        val startX = (viewportWidth - clothW) * 0.5f
        floorY = viewportHeight * 0.78f

        cushionX = viewportWidth * 0.5f
        cushionY = viewportHeight * 0.50f
        cushionZ = -18f
        cushionRadius = min(viewportWidth, viewportHeight) * 0.165f

        pinned.fill(false)

        when (mode) {
            SceneMode.TOP_CURTAIN -> {
                val startY = viewportHeight * 0.15f
                val gather = 0.94f // slight horizontal gather for immediate natural drape folds
                val gatheredW = clothW * gather
                val gStartX = (viewportWidth - gatheredW) * 0.5f
                for (r in 0 until rows) {
                    val vFrac = r.toFloat() / (rows - 1)
                    for (c in 0 until cols) {
                        val idx = r * cols + c
                        val uFrac = c.toFloat() / (cols - 1)
                        val px = gStartX + uFrac * gatheredW
                        val py = startY + vFrac * clothH * 0.98f
                        val pz = sin(uFrac * PI.toFloat() * 5f) * 14f * (0.2f + vFrac)
                        setParticle(idx, px, py, pz)
                    }
                }
                val clipCols = intArrayOf(0, 5, 10, 16, cols - 1)
                for (c in clipCols) {
                    pinVertex(c)
                }
            }

            SceneMode.CORNERS_HANG -> {
                val startY = viewportHeight * 0.16f
                val gather = 0.88f
                val gatheredW = clothW * gather
                val gStartX = (viewportWidth - gatheredW) * 0.5f
                for (r in 0 until rows) {
                    val vFrac = r.toFloat() / (rows - 1)
                    for (c in 0 until cols) {
                        val idx = r * cols + c
                        val uFrac = c.toFloat() / (cols - 1)
                        val sag = sin(uFrac * PI.toFloat()) * (1f - vFrac * 0.4f) * 26f
                        val px = gStartX + uFrac * gatheredW
                        val py = startY + vFrac * clothH * 0.96f + sag
                        val pz = sin(uFrac * PI.toFloat() * 3f) * 16f
                        setParticle(idx, px, py, pz)
                    }
                }
                pinVertex(0)
                pinVertex(cols - 1)
            }

            SceneMode.OVER_CUSHION -> {
                val centerY = cushionY - cushionRadius - 24f
                for (r in 0 until rows) {
                    val vFrac = r.toFloat() / (rows - 1) - 0.5f
                    for (c in 0 until cols) {
                        val idx = r * cols + c
                        val uFrac = c.toFloat() / (cols - 1) - 0.5f
                        val px = cushionX + uFrac * clothW
                        val pz = cushionZ + vFrac * clothH * 0.92f
                        val distFromCenter = sqrt((px - cushionX) * (px - cushionX) + (pz - cushionZ) * (pz - cushionZ))
                        val dome = if (distFromCenter < cushionRadius * 1.15f) {
                            -sqrt(max(0f, (cushionRadius * 1.15f) * (cushionRadius * 1.15f) - distFromCenter * distFromCenter)) * 0.35f
                        } else 0f
                        val py = centerY + dome + 8f
                        setParticle(idx, px, py, pz)
                    }
                }
            }

            SceneMode.FREE_BED -> {
                val startY = viewportHeight * 0.24f
                for (r in 0 until rows) {
                    val vFrac = r.toFloat() / (rows - 1)
                    for (c in 0 until cols) {
                        val idx = r * cols + c
                        val uFrac = c.toFloat() / (cols - 1)
                        val px = startX + uFrac * clothW
                        val py = startY + vFrac * clothH * 0.65f
                        val pz = (vFrac - 0.5f) * 140f + sin(uFrac * PI.toFloat() * 4f) * 22f
                        setParticle(idx, px, py, pz)
                    }
                }
            }
        }

        buildConstraints()
        computeNormalsAndOcclusion()
        updateProjection()
    }

    private fun setParticle(idx: Int, px: Float, py: Float, pz: Float) {
        x[idx] = px
        y[idx] = py
        z[idx] = pz
        oldX[idx] = px
        oldY[idx] = py
        oldZ[idx] = pz
    }

    private fun pinVertex(idx: Int) {
        pinned[idx] = true
        pinX[idx] = x[idx]
        pinY[idx] = y[idx]
        pinZ[idx] = z[idx]
    }

    private fun buildConstraints() {
        constraintCount = 0
        val diagRest = sqrt(restSpacingX * restSpacingX + restSpacingY * restSpacingY)

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val idx = r * cols + c
                // Structural
                if (c < cols - 1) addConstraint(idx, idx + 1, restSpacingX, 0)
                if (r < rows - 1) addConstraint(idx, idx + cols, restSpacingY, 0)
                // Shear
                if (c < cols - 1 && r < rows - 1) {
                    addConstraint(idx, idx + cols + 1, diagRest, 1)
                    addConstraint(idx + 1, idx + cols, diagRest, 1)
                }
                // Bending (skip-one)
                if (c < cols - 2) addConstraint(idx, idx + 2, restSpacingX * 2f, 2)
                if (r < rows - 2) addConstraint(idx, idx + cols * 2, restSpacingY * 2f, 2)
            }
        }
    }

    private fun addConstraint(a: Int, b: Int, rest: Float, kind: Byte) {
        val i = constraintCount++
        cA[i] = a
        cB[i] = b
        cRest[i] = rest
        cKind[i] = kind
    }

    fun triggerGust() {
        gustBurst = 1.4f
    }

    fun shakeBlanket() {
        gustBurst = 1.2f
        val wavePhase = simTime * 2f
        for (i in 0 until vertexCount) {
            if (!pinned[i]) {
                val c = i % cols
                val r = i / cols
                val u = c.toFloat() / (cols - 1)
                val v = r.toFloat() / (rows - 1)
                val impulseY = -12f - 10f * sin(u * PI.toFloat())
                val impulseZ = (20f * sin(u * PI.toFloat() * 2f + wavePhase) + 12f) * (0.3f + v)
                oldY[i] -= impulseY
                oldZ[i] -= impulseZ
            }
        }
    }

    fun onPointerDown(pointerId: Int, sx: Float, sy: Float, sceneMode: SceneMode): Boolean {
        // In OVER_CUSHION mode, allow dragging the cushion directly if touched near its lower/center handle
        if (sceneMode == SceneMode.OVER_CUSHION && !isDraggingCushion) {
            val cScale = focalLength / (focalLength - cushionZ).coerceAtLeast(250f)
            val cScreenX = viewportWidth * 0.5f + (cushionX - viewportWidth * 0.5f) * cScale
            val cScreenY = viewportHeight * 0.5f + (cushionY - viewportHeight * 0.5f) * cScale
            val handleY = cScreenY + cushionRadius * 0.55f * cScale
            val dxC = sx - cScreenX
            val dyC = sy - handleY
            if (dxC * dxC + dyC * dyC < (46f * 46f)) {
                isDraggingCushion = true
                cushionPointerId = pointerId
                return true
            }
        }

        var bestIdx = -1
        var bestDistSq = Float.MAX_VALUE
        for (i in 0 until vertexCount) {
            val dx = screenX[i] - sx
            val dy = screenY[i] - sy
            val d2 = dx * dx + dy * dy
            if (d2 < bestDistSq) {
                bestDistSq = d2
                bestIdx = i
            }
        }

        val maxPickRadius = max(restSpacingX, restSpacingY) * 4.5f
        if (bestIdx >= 0 && bestDistSq <= maxPickRadius * maxPickRadius) {
            val grabRadius = max(restSpacingX, restSpacingY) * 3.1f
            activeGrabs.removeAll { it.pointerId == pointerId }
            activeGrabs.add(
                ActiveGrab(
                    pointerId = pointerId,
                    targetScreenX = sx,
                    targetScreenY = sy,
                    centerIdx = bestIdx,
                    grabRadiusPx = grabRadius,
                    liftZ = 65f,
                )
            )
            return true
        }
        return false
    }

    fun onPointerMove(pointerId: Int, sx: Float, sy: Float) {
        if (isDraggingCushion && pointerId == cushionPointerId) {
            val cScale = focalLength / (focalLength - cushionZ).coerceAtLeast(250f)
            val cx = viewportWidth * 0.5f
            val cy = viewportHeight * 0.5f
            cushionX = (cx + (sx - cx) / cScale).coerceIn(cushionRadius, viewportWidth - cushionRadius)
            cushionY = (cy + (sy - cy) / cScale - cushionRadius * 0.55f)
                .coerceIn(viewportHeight * 0.24f, floorY - cushionRadius * 0.4f)
            return
        }
        for (grab in activeGrabs) {
            if (grab.pointerId == pointerId) {
                grab.targetScreenX = sx
                grab.targetScreenY = sy
                break
            }
        }
    }

    fun onPointerUp(pointerId: Int) {
        if (isDraggingCushion && pointerId == cushionPointerId) {
            isDraggingCushion = false
            cushionPointerId = -1
        }
        activeGrabs.removeAll { it.pointerId == pointerId }
    }

    fun step(dtSeconds: Float, settings: SimulationSettings) {
        if (viewportWidth <= 10f || viewportHeight <= 10f) return
        val dt = dtSeconds.coerceIn(0.004f, 0.022f)
        simTime += dt
        if (gustBurst > 0f) {
            gustBurst = (gustBurst - dt * 1.15f).coerceAtLeast(0f)
        }

        val fabric = settings.selectedFabric
        val subSteps = 2
        val subDt = dt / subSteps
        val subDtSq = subDt * subDt

        // Gravity vector (pixels/s^2)
        val baseGravity = 980f * settings.gravityScale * (0.75f + fabric.mass * 0.25f)
        val gx: Float
        val gy: Float
        val gz: Float
        if (settings.tiltGravityEnabled) {
            val norm = sqrt(tiltAccelX * tiltAccelX + tiltAccelY * tiltAccelY + tiltAccelZ * tiltAccelZ)
                .coerceAtLeast(0.1f)
            gx = (tiltAccelX / norm) * baseGravity
            gy = (tiltAccelY / norm) * baseGravity
            gz = (tiltAccelZ / norm) * baseGravity * 0.45f
        } else {
            gx = 0f
            gy = baseGravity
            gz = 0f
        }

        // Wind parameters
        val activeWind = if (settings.windEnabled) settings.windStrength else 0f
        val effectiveWind = activeWind + gustBurst * 0.85f
        val windRad = (settings.windAngleDegrees * PI / 180.0).toFloat()
        val windDirX = cos(windRad)
        val windDirZ = sin(windRad) * 0.85f + 0.35f
        val windBaseForce = effectiveWind * 2100f / fabric.mass

        // Fabric stiffness adjusted by user softness slider (softness=1 -> lower bend/shear)
        val softnessMul = 1.35f - settings.softness * 0.7f
        val structuralStiffness = 0.96f
        val shearStiffness = (fabric.shearStiffness * softnessMul).coerceIn(0.25f, 0.95f)
        val bendStiffness = (fabric.bendStiffness * softnessMul).coerceIn(0.06f, 0.85f)

        val damping = fabric.damping

        for (stepIdx in 0 until subSteps) {
            computeNormalsAndOcclusion()

            // 1. Integrate forces
            for (i in 0 until vertexCount) {
                if (pinned[i]) {
                    x[i] = pinX[i]
                    y[i] = pinY[i]
                    z[i] = pinZ[i]
                    oldX[i] = pinX[i]
                    oldY[i] = pinY[i]
                    oldZ[i] = pinZ[i]
                    continue
                }

                val px = x[i]
                val py = y[i]
                val pz = z[i]

                val vx = (px - oldX[i]) * damping
                val vy = (py - oldY[i]) * damping
                val vz = (pz - oldZ[i]) * damping

                oldX[i] = px
                oldY[i] = py
                oldZ[i] = pz

                var ax = gx
                var ay = gy
                var az = gz

                if (windBaseForce > 1f) {
                    val wave1 = sin(simTime * 2.4f + px * 0.008f + py * 0.005f)
                    val wave2 = cos(simTime * 4.1f - py * 0.011f + pz * 0.01f)
                    val gust = 0.65f + 0.35f * wave1 + 0.20f * wave2

                    val wx = windDirX * windBaseForce * gust
                    val wy = -windBaseForce * 0.14f * (0.5f + 0.5f * wave2)
                    val wz = windDirZ * windBaseForce * gust

                    // Aerodynamic coupling: force projects onto cloth surface normal for realistic billowing
                    val normalX = nx[i]
                    val normalY = ny[i]
                    val normalZ = nz[i]
                    val dotNW = normalX * wx + normalY * wy + normalZ * wz

                    // Blend direct drag + normal aerodynamic pressure
                    ax += wx * 0.32f + normalX * dotNW * 0.85f
                    ay += wy * 0.32f + normalY * dotNW * 0.85f
                    az += wz * 0.32f + normalZ * dotNW * 0.85f
                }

                x[i] = px + vx + ax * subDtSq
                y[i] = py + vy + ay * subDtSq
                z[i] = pz + vz + az * subDtSq
            }

            // 2. Apply multi-touch Gaussian grab pulls
            applyGrabs()

            // 3. Constraint Relaxation (7 iterations)
            val iterations = 7
            for (iter in 0 until iterations) {
                for (ci in 0 until constraintCount) {
                    val a = cA[ci]
                    val b = cB[ci]
                    val pinA = pinned[a]
                    val pinB = pinned[b]
                    if (pinA && pinB) continue

                    val dx = x[b] - x[a]
                    val dy = y[b] - y[a]
                    val dz = z[b] - z[a]
                    val dist = sqrt(dx * dx + dy * dy + dz * dz)
                    if (dist < 0.0001f) continue

                    val rest = cRest[ci]
                    val kind = cKind[ci]
                    val stiffness = when (kind.toInt()) {
                        0 -> structuralStiffness
                        1 -> shearStiffness
                        else -> bendStiffness
                    }

                    // For bending constraints, allow compression slightly easier than tension
                    val diff = (dist - rest) / dist
                    val effectiveStiffness = if (kind.toInt() == 2 && dist < rest) {
                        stiffness * 0.55f
                    } else {
                        stiffness
                    }

                    val corrX = dx * diff * effectiveStiffness
                    val corrY = dy * diff * effectiveStiffness
                    val corrZ = dz * diff * effectiveStiffness

                    if (pinA) {
                        x[b] -= corrX
                        y[b] -= corrY
                        z[b] -= corrZ
                    } else if (pinB) {
                        x[a] += corrX
                        y[a] += corrY
                        z[a] += corrZ
                    } else {
                        x[a] += corrX * 0.5f
                        y[a] += corrY * 0.5f
                        z[a] += corrZ * 0.5f
                        x[b] -= corrX * 0.5f
                        y[b] -= corrY * 0.5f
                        z[b] -= corrZ * 0.5f
                    }
                }

                // 4. Colliders & Boundaries inside solver for crisp non-clipping contact
                applyColliders(settings.sceneMode)
            }
        }

        computeNormalsAndOcclusion()
        updateProjection()
    }

    private fun applyGrabs() {
        if (activeGrabs.isEmpty()) return
        val cx = viewportWidth * 0.5f
        val cy = viewportHeight * 0.5f

        for (grab in activeGrabs) {
            val cIdx = grab.centerIdx
            if (cIdx !in 0 until vertexCount) continue
            val centerScale = focalLength / (focalLength - z[cIdx]).coerceAtLeast(250f)
            val targetWorldX = cx + (grab.targetScreenX - cx) / centerScale
            val targetWorldY = cy + (grab.targetScreenY - cy) / centerScale
            val targetWorldZ = grab.liftZ

            val deltaX = targetWorldX - x[cIdx]
            val deltaY = targetWorldY - y[cIdx]
            val deltaZ = targetWorldZ - z[cIdx]

            val cRow = cIdx / cols
            val cCol = cIdx % cols
            val twoSigmaSq = 2f * grab.grabRadiusPx * grab.grabRadiusPx

            val rowRadius = 4
            val colRadius = 4
            val rMin = max(0, cRow - rowRadius)
            val rMax = min(rows - 1, cRow + rowRadius)
            val cMin = max(0, cCol - colRadius)
            val cMax = min(cols - 1, cCol + colRadius)

            for (r in rMin..rMax) {
                for (c in cMin..cMax) {
                    val idx = r * cols + c
                    if (pinned[idx]) continue
                    val ddx = (c - cCol) * restSpacingX
                    val ddy = (r - cRow) * restSpacingY
                    val distSq = ddx * ddx + ddy * ddy
                    val weight = exp(-distSq / twoSigmaSq) * 0.58f
                    x[idx] += deltaX * weight
                    y[idx] += deltaY * weight
                    z[idx] += deltaZ * weight
                }
            }
        }
    }

    private fun applyColliders(mode: SceneMode) {
        val margin = 12f
        val minZ = -180f
        val maxZ = 280f
        val softFloorY = if (mode == SceneMode.FREE_BED) floorY else viewportHeight * 0.89f

        for (i in 0 until vertexCount) {
            if (pinned[i]) {
                x[i] = pinX[i]
                y[i] = pinY[i]
                z[i] = pinZ[i]
                continue
            }

            // 3D Cushion Sphere Collider
            if (mode == SceneMode.OVER_CUSHION) {
                val dx = x[i] - cushionX
                val dy = y[i] - cushionY
                val dz = z[i] - cushionZ
                val distSq = dx * dx + dy * dy + dz * dz
                val minR = cushionRadius + 4f
                if (distSq < minR * minR && distSq > 0.0001f) {
                    val dist = sqrt(distSq)
                    val invDist = 1f / dist
                    val nxC = dx * invDist
                    val nyC = dy * invDist
                    val nzC = dz * invDist
                    val targetX = cushionX + nxC * minR
                    val targetY = cushionY + nyC * minR
                    val targetZ = cushionZ + nzC * minR
                    // Tangential friction so cloth drapes stably over cushion
                    x[i] = targetX
                    y[i] = targetY
                    z[i] = targetZ
                    oldX[i] = oldX[i] + (targetX - oldX[i]) * 0.25f
                    oldY[i] = oldY[i] + (targetY - oldY[i]) * 0.25f
                    oldZ[i] = oldZ[i] + (targetZ - oldZ[i]) * 0.25f
                }
            }

            // Floor / Bed Plane Collision with realistic friction
            if (y[i] > softFloorY) {
                y[i] = softFloorY
                // Friction on horizontal & depth movement when resting on floor
                oldX[i] = oldX[i] + (x[i] - oldX[i]) * 0.45f
                oldZ[i] = oldZ[i] + (z[i] - oldZ[i]) * 0.45f
                if (oldY[i] < softFloorY) {
                    oldY[i] = softFloorY
                }
            }

            // Keep inside horizontal and depth studio bounds
            if (x[i] < margin) x[i] = margin
            if (x[i] > viewportWidth - margin) x[i] = viewportWidth - margin
            if (y[i] < margin) y[i] = margin
            if (z[i] < minZ) z[i] = minZ
            if (z[i] > maxZ) z[i] = maxZ
        }
    }

    fun computeNormalsAndOcclusion() {
        val twoRestX = restSpacingX * 2f
        val twoRestY = restSpacingY * 2f

        for (r in 0 until rows) {
            val rPrev = max(0, r - 1)
            val rNext = min(rows - 1, r + 1)
            for (c in 0 until cols) {
                val cPrev = max(0, c - 1)
                val cNext = min(cols - 1, c + 1)
                val idx = r * cols + c

                val idxL = r * cols + cPrev
                val idxR = r * cols + cNext
                val idxU = rPrev * cols + c
                val idxD = rNext * cols + c

                val txX = x[idxR] - x[idxL]
                val txY = y[idxR] - y[idxL]
                val txZ = z[idxR] - z[idxL]

                val tyX = x[idxD] - x[idxU]
                val tyY = y[idxD] - y[idxU]
                val tyZ = z[idxD] - z[idxU]

                // Cross product ty x tx -> facing +z for upright front face
                var cnx = txY * tyZ - txZ * tyY
                var cny = txZ * tyX - txX * tyZ
                var cnz = txX * tyY - txY * tyX

                // Ensure standard orientation points toward +z when flat
                val len = sqrt(cnx * cnx + cny * cny + cnz * cnz).coerceAtLeast(0.0001f)
                nx[idx] = cnx / len
                ny[idx] = cny / len
                nz[idx] = cnz / len

                // Crease occlusion: compare local span vs rest span
                val spanX = sqrt(txX * txX + txY * txY + txZ * txZ)
                val spanY = sqrt(tyX * tyX + tyY * tyY + tyZ * tyZ)
                val expectedX = if (c == 0 || c == cols - 1) restSpacingX else twoRestX
                val expectedY = if (r == 0 || r == rows - 1) restSpacingY else twoRestY
                val ratio = ((spanX / expectedX) + (spanY / expectedY)) * 0.5f
                creaseOcclusion[idx] = (1f - ratio).coerceIn(0f, 0.55f)
            }
        }
    }

    private fun updateProjection() {
        val cx = viewportWidth * 0.5f
        val cy = viewportHeight * 0.5f
        for (i in 0 until vertexCount) {
            val scale = focalLength / (focalLength - z[i]).coerceAtLeast(250f)
            projScale[i] = scale
            screenX[i] = cx + (x[i] - cx) * scale
            screenY[i] = cy + (y[i] - cy) * scale
        }
    }
}

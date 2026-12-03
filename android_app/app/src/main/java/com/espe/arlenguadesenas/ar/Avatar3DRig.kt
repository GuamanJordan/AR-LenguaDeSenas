package com.espe.arlenguadesenas.ar

import com.espe.arlenguadesenas.domain.model.LsecVocabulary
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Esqueleto anatómico de 54 huesos (columna, cabeza, clavículas, brazos, muñecas y 5 dedos por mano
 * con 3 falanges cada uno) calibrado por perfil (RigProfile) para cada modelo normalizado a 1.85 m.
 * Calcula pesos de skinning suaves por zonas anatómicas y resuelve poses de señas LSEC en tiempo real.
 */
class Avatar3DRig(private val profile: RigProfile = RigProfile.ACTIVE) {

    companion object {
        const val BONE_COUNT = 54
        const val TARGET_HEIGHT = 1.85f
    }

    /**
     * Posiciones anatómicas de las articulaciones (lado izquierdo, +X) medidas sobre la malla
     * normalizada a 1.85 m. Copiadas de RIG_PROFILES en selector-modelos-3d/rigSystem.js.
     * El lado derecho se refleja automáticamente.
     */
    class RigProfile internal constructor(
        val zHips: Float,
        val zSpine: Float,
        val zChest: Float,
        val zNeck: Float,
        val zHead: Float,
        internal val clavicle: Vec3,
        internal val shoulder: Vec3,
        internal val elbow: Vec3,
        internal val wrist: Vec3,
        internal val palm: Vec3,
        internal val fingersL: List<FingerDef>
    ) {
        companion object {
            /** "Escultura Detallada" (tripo-highres): modelo gris sin color. */
            val TRIPO_HIGHRES = RigProfile(
                zHips = -0.002f, zSpine = -0.005f, zChest = -0.008f, zNeck = -0.036f, zHead = 0.02f,
                clavicle = Vec3(0.11f, 1.372f, -0.042f),
                shoulder = Vec3(0.20f, 1.365f, -0.065f),
                elbow = Vec3(0.36f, 1.172f, -0.087f),
                wrist = Vec3(0.505f, 1.012f, -0.077f),
                palm = Vec3(0.558f, 0.962f, -0.066f),
                fingersL = listOf(
                    FingerDef("thumb", Vec3(0.566f, 1.015f, -0.052f), Vec3(0.648f, 1.031f, -0.001f), isThumb = true),
                    FingerDef("index", Vec3(0.604f, 0.946f, -0.060f), Vec3(0.678f, 0.918f, -0.036f)),
                    FingerDef("middle", Vec3(0.596f, 0.922f, -0.060f), Vec3(0.663f, 0.868f, -0.040f)),
                    FingerDef("ring", Vec3(0.579f, 0.910f, -0.062f), Vec3(0.614f, 0.845f, -0.051f)),
                    FingerDef("pinky", Vec3(0.554f, 0.908f, -0.067f), Vec3(0.554f, 0.844f, -0.059f))
                )
            )

            /** "Modelo a Color PBR" (sample-pbr): TRELLIS.2 con manos de 5 dedos. */
            val SAMPLE_PBR = RigProfile(
                zHips = 0.02f, zSpine = 0.01f, zChest = 0.0f, zNeck = -0.042f, zHead = 0.045f,
                clavicle = Vec3(0.11f, 1.388f, -0.025f),
                shoulder = Vec3(0.199f, 1.382f, -0.046f),
                elbow = Vec3(0.36f, 1.191f, -0.043f),
                wrist = Vec3(0.508f, 1.015f, -0.031f),
                palm = Vec3(0.544f, 0.979f, -0.026f),
                fingersL = listOf(
                    FingerDef("thumb", Vec3(0.551f, 1.027f, -0.014f), Vec3(0.625f, 1.042f, 0.032f), isThumb = true),
                    FingerDef("index", Vec3(0.586f, 0.965f, -0.021f), Vec3(0.653f, 0.941f, 0.000f)),
                    FingerDef("middle", Vec3(0.579f, 0.943f, -0.021f), Vec3(0.640f, 0.896f, -0.003f)),
                    FingerDef("ring", Vec3(0.564f, 0.932f, -0.023f), Vec3(0.596f, 0.874f, -0.013f)),
                    FingerDef("pinky", Vec3(0.541f, 0.930f, -0.027f), Vec3(0.542f, 0.872f, -0.020f))
                )
            )

            /** Perfil del modelo que carga la app (debe corresponder a Avatar3DAssetCache). */
            val ACTIVE = SAMPLE_PBR
        }
    }

    data class Vec3(val x: Float, val y: Float, val z: Float) {
        operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
        operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
        operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
        fun length(): Float = sqrt(x * x + y * y + z * z)
        fun normalized(): Vec3 {
            val len = length()
            return if (len > 1e-6f) Vec3(x / len, y / len, z / len) else Vec3(0f, 1f, 0f)
        }
        fun cross(o: Vec3) = Vec3(
            y * o.z - z * o.y,
            z * o.x - x * o.z,
            x * o.y - y * o.x
        )
        fun lerp(o: Vec3, t: Float) = Vec3(
            x + (o.x - x) * t,
            y + (o.y - y) * t,
            z + (o.z - z) * t
        )
    }

    data class Quat(var x: Float = 0f, var y: Float = 0f, var z: Float = 0f, var w: Float = 1f) {
        fun setIdentity() {
            x = 0f; y = 0f; z = 0f; w = 1f
        }

        fun setFromAxisAngle(axis: Vec3, angleRad: Float): Quat {
            val half = angleRad * 0.5f
            val s = sin(half)
            x = axis.x * s
            y = axis.y * s
            z = axis.z * s
            w = cos(half)
            return this
        }

        fun setFromEulerXYZ(rx: Float, ry: Float, rz: Float): Quat {
            val c1 = cos(rx * 0.5f)
            val s1 = sin(rx * 0.5f)
            val c2 = cos(ry * 0.5f)
            val s2 = sin(ry * 0.5f)
            val c3 = cos(rz * 0.5f)
            val s3 = sin(rz * 0.5f)
            x = s1 * c2 * c3 + c1 * s2 * s3
            y = c1 * s2 * c3 - s1 * c2 * s3
            z = c1 * c2 * s3 + s1 * s2 * c3
            w = c1 * c2 * c3 - s1 * s2 * s3
            return this
        }

        fun setMultiply(a: Quat, b: Quat): Quat {
            val nx = a.w * b.x + a.x * b.w + a.y * b.z - a.z * b.y
            val ny = a.w * b.y - a.x * b.z + a.y * b.w + a.z * b.x
            val nz = a.w * b.z + a.x * b.y - a.y * b.x + a.z * b.w
            val nw = a.w * b.w - a.x * b.x - a.y * b.y - a.z * b.z
            x = nx; y = ny; z = nz; w = nw
            return this
        }
    }

    internal data class FingerDef(
        val key: String,
        val base: Vec3,
        val tip: Vec3,
        val isThumb: Boolean = false
    )

    private data class FingerChain(
        val key: String,
        val isThumb: Boolean,
        val base: Vec3,
        val tip: Vec3,
        val j1Idx: Int,
        val j2Idx: Int,
        val j3Idx: Int,
        val curlAxis: Vec3,
        val spreadAxis: Vec3
    )

    private data class ArmInfo(
        val sign: Float,
        val shoulder: Vec3,
        val elbow: Vec3,
        val wrist: Vec3,
        val palm: Vec3,
        val clavIdx: Int,
        val upperIdx: Int,
        val foreIdx: Int,
        val handIdx: Int,
        val upperDir: Vec3,
        val foreDir: Vec3,
        val handDir: Vec3,
        val elbowBendAxis: Vec3,
        val wristFlexAxis: Vec3,
        val wristWaveAxis: Vec3,
        val fingers: List<FingerChain>
    )

    private data class ArmPose(
        val raise: Float = 0f,
        val forward: Float = 0f,
        val twist: Float = 0f,
        val elbow: Float = 0f,
        val foreTwist: Float = 0f,
        val wristFlex: Float = 0f,
        val wristWave: Float = 0f,
        val wristRoll: Float = 0f,
        val spread: Float = 0f,
        val thumb: Float = 0f,
        val index: Float = 0f,
        val middle: Float = 0f,
        val ring: Float = 0f,
        val pinky: Float = 0f
    ) {
        fun fingerCurl(key: String): Float = when (key) {
            "thumb" -> thumb
            "index" -> index
            "middle" -> middle
            "ring" -> ring
            "pinky" -> pinky
            else -> 0f
        }
    }

    private val xAxis = Vec3(1f, 0f, 0f)
    private val yAxis = Vec3(0f, 1f, 0f)
    private val zAxis = Vec3(0f, 0f, 1f)

    private val parentIndices = IntArray(BONE_COUNT) { -1 }
    private val worldPositions = Array(BONE_COUNT) { Vec3(0f, 0f, 0f) }
    private val localPositions = Array(BONE_COUNT) { Vec3(0f, 0f, 0f) }
    private val localQuats = Array(BONE_COUNT) { Quat() }

    private var boneCount = 0
    private val hipsIdx: Int
    private val spineIdx: Int
    private val chestIdx: Int
    private val neckIdx: Int
    private val headIdx: Int
    private val armL: ArmInfo
    private val armR: ArmInfo

    // Buffers temporales pre-asignados para cero GC en el ciclo de renderizado
    private val worldMatrices = FloatArray(BONE_COUNT * 16)
    private val localMatrix = FloatArray(16)
    val skinMatrices = FloatArray(BONE_COUNT * 16)

    private val tmpQ1 = Quat()
    private val tmpQ2 = Quat()
    private val tmpQ3 = Quat()
    private val tmpQ12 = Quat()

    init {
        val p = profile
        hipsIdx = addBone(-1, Vec3(0f, 0.94f, p.zHips))
        spineIdx = addBone(hipsIdx, Vec3(0f, 1.12f, p.zSpine))
        chestIdx = addBone(spineIdx, Vec3(0f, 1.32f, p.zChest))
        neckIdx = addBone(chestIdx, Vec3(0f, 1.47f, p.zNeck))
        headIdx = addBone(neckIdx, Vec3(0f, 1.56f, p.zHead))
        addBone(headIdx, Vec3(0f, 1.82f, p.zHead)) // HeadTop

        armL = buildArm(
            sign = 1f,
            claviclePos = p.clavicle,
            shoulderPos = p.shoulder,
            elbowPos = p.elbow,
            wristPos = p.wrist,
            palmPos = p.palm,
            fingersDef = p.fingersL
        )

        armR = buildArm(
            sign = -1f,
            claviclePos = mirrorX(p.clavicle),
            shoulderPos = mirrorX(p.shoulder),
            elbowPos = mirrorX(p.elbow),
            wristPos = mirrorX(p.wrist),
            palmPos = mirrorX(p.palm),
            fingersDef = p.fingersL.map { f ->
                FingerDef(f.key, mirrorX(f.base), mirrorX(f.tip), f.isThumb)
            }
        )

        updateSkinMatrices()
    }

    private fun mirrorX(v: Vec3) = Vec3(-v.x, v.y, v.z)

    private fun addBone(parentIdx: Int, worldPos: Vec3): Int {
        val idx = boneCount++
        parentIndices[idx] = parentIdx
        worldPositions[idx] = worldPos
        localPositions[idx] = if (parentIdx >= 0) worldPos - worldPositions[parentIdx] else worldPos
        return idx
    }

    private fun buildArm(
        sign: Float,
        claviclePos: Vec3,
        shoulderPos: Vec3,
        elbowPos: Vec3,
        wristPos: Vec3,
        palmPos: Vec3,
        fingersDef: List<FingerDef>
    ): ArmInfo {
        val clavIdx = addBone(chestIdx, claviclePos)
        val upperIdx = addBone(clavIdx, shoulderPos)
        val foreIdx = addBone(upperIdx, elbowPos)
        val handIdx = addBone(foreIdx, wristPos)

        val upperDir = (elbowPos - shoulderPos).normalized()
        val foreDir = (wristPos - elbowPos).normalized()
        val handDir = (palmPos - wristPos).normalized()

        val elbowTarget = Vec3(-sign * 0.22f, 0.78f, 0.65f).normalized()
        val elbowBendAxis = foreDir.cross(elbowTarget).normalized()
        val wristFlexAxis = handDir.cross(zAxis).normalized()
        val wristWaveAxis = wristFlexAxis.cross(handDir).normalized()

        val chains = fingersDef.map { f ->
            val p1Pos = f.base.lerp(f.tip, 0.36f)
            val p2Pos = f.base.lerp(f.tip, 0.68f)
            val fDir = (f.tip - f.base).normalized()
            val curlTarget = if (f.isThumb) {
                Vec3(-sign * 0.28f, -0.72f, 0.85f).normalized()
            } else {
                zAxis
            }
            val curlAxis = fDir.cross(curlTarget).normalized()
            val spreadAxis = curlAxis.cross(fDir).normalized()

            val j1 = addBone(handIdx, f.base)
            val j2 = addBone(j1, p1Pos)
            val j3 = addBone(j2, p2Pos)
            addBone(j3, f.tip) // Tip

            FingerChain(
                key = f.key,
                isThumb = f.isThumb,
                base = f.base,
                tip = f.tip,
                j1Idx = j1,
                j2Idx = j2,
                j3Idx = j3,
                curlAxis = curlAxis,
                spreadAxis = spreadAxis
            )
        }

        return ArmInfo(
            sign = sign,
            shoulder = shoulderPos,
            elbow = elbowPos,
            wrist = wristPos,
            palm = palmPos,
            clavIdx = clavIdx,
            upperIdx = upperIdx,
            foreIdx = foreIdx,
            handIdx = handIdx,
            upperDir = upperDir,
            foreDir = foreDir,
            handDir = handDir,
            elbowBendAxis = elbowBendAxis,
            wristFlexAxis = wristFlexAxis,
            wristWaveAxis = wristWaveAxis,
            fingers = chains
        )
    }

    /**
     * Calcula índices (4 huesos) y pesos normalizados por vértice con aislamiento por dedo.
     */
    fun computeSkinWeights(positions: FloatArray): Pair<ShortArray, FloatArray> {
        val vertexCount = positions.size / 3
        val skinIndices = ShortArray(vertexCount * 4)
        val skinWeights = FloatArray(vertexCount * 4)

        val idxBuf = IntArray(8)
        val wBuf = FloatArray(8)

        fun setWeights(vi: Int, pairs: List<Pair<Int, Float>>) {
            var uniqueCount = 0
            for ((bi, w) in pairs) {
                if (w <= 1e-5f) continue
                var found = -1
                for (j in 0 until uniqueCount) {
                    if (idxBuf[j] == bi) {
                        found = j
                        break
                    }
                }
                if (found >= 0) {
                    wBuf[found] += w
                } else if (uniqueCount < 8) {
                    idxBuf[uniqueCount] = bi
                    wBuf[uniqueCount] = w
                    uniqueCount++
                }
            }

            if (uniqueCount == 0) {
                skinIndices[vi * 4] = hipsIdx.toShort()
                skinWeights[vi * 4] = 1f
                return
            }

            // Ordenar descendente para conservar los 4 huesos principales
            for (a in 0 until uniqueCount - 1) {
                for (b in a + 1 until uniqueCount) {
                    if (wBuf[b] > wBuf[a]) {
                        val tw = wBuf[a]; wBuf[a] = wBuf[b]; wBuf[b] = tw
                        val ti = idxBuf[a]; idxBuf[a] = idxBuf[b]; idxBuf[b] = ti
                    }
                }
            }

            val top = min(4, uniqueCount)
            var sum = 0f
            for (k in 0 until top) sum += wBuf[k]
            if (sum <= 1e-6f) {
                skinIndices[vi * 4] = hipsIdx.toShort()
                skinWeights[vi * 4] = 1f
                return
            }

            val base = vi * 4
            for (k in 0 until top) {
                skinIndices[base + k] = idxBuf[k].toShort()
                skinWeights[base + k] = wBuf[k] / sum
            }
        }

        for (i in 0 until vertexCount) {
            val x = positions[i * 3]
            val y = positions[i * 3 + 1]
            val z = positions[i * 3 + 2]
            val absX = abs(x)

            // 1. Piernas y pelvis baja ancladas a Hips
            if (y < 0.96f && absX < 0.25f) {
                setWeights(i, listOf(hipsIdx to 1f))
                continue
            }

            // 2. Cuello y cabeza
            if (y >= 1.46f && absX < 0.16f) {
                val tHead = smoothstep(1.47f, 1.56f, y)
                val tNeck = smoothstep(1.42f, 1.48f, y)
                setWeights(
                    i,
                    listOf(
                        chestIdx to (1f - tNeck) * 0.6f,
                        neckIdx to tNeck * (1f - tHead),
                        headIdx to tHead
                    )
                )
                continue
            }

            val arm = if (x >= 0f) armL else armR
            val isArmHeight = y in 0.80f..1.52f

            // 3. Torso central
            if (!isArmHeight || absX < 0.145f || (absX < 0.205f && y < 1.18f)) {
                when {
                    y < 1.08f -> {
                        val t = smoothstep(0.96f, 1.10f, y)
                        setWeights(i, listOf(hipsIdx to (1f - t), spineIdx to t))
                    }
                    y < 1.30f -> {
                        val t = smoothstep(1.12f, 1.30f, y)
                        setWeights(i, listOf(spineIdx to (1f - t), chestIdx to t))
                    }
                    else -> {
                        val tNeck = smoothstep(1.39f, 1.48f, y)
                        setWeights(i, listOf(chestIdx to (1f - tNeck), neckIdx to tNeck))
                    }
                }
                continue
            }

            // 4. Manos y dedos individuales
            val wristAbsX = abs(arm.wrist.x)
            if (absX >= wristAbsX - 0.015f && y in 0.80f..1.12f) {
                var bestFinger: FingerChain? = null
                var bestDist = Float.POSITIVE_INFINITY
                var bestU = -1f

                for (fg in arm.fingers) {
                    val (rawT, dist) = closestPointOnSegment(x, y, z, fg.base, fg.tip)
                    if (dist < bestDist) {
                        bestDist = dist
                        bestU = rawT
                        bestFinger = fg
                    }
                }

                val fingerRadius = if (bestFinger != null && bestFinger.isThumb) 0.036f else 0.032f
                if (bestFinger != null && bestU > -0.18f && bestDist < fingerRadius) {
                    val wFinger = smoothstep(-0.18f, 0.14f, bestU)
                    val wHand = 1f - wFinger

                    val tMid = smoothstep(0.24f, 0.48f, bestU)
                    val tDist = smoothstep(0.56f, 0.78f, bestU)

                    val wJ1 = wFinger * (1f - tMid)
                    val wJ2 = wFinger * tMid * (1f - tDist)
                    val wJ3 = wFinger * tMid * tDist

                    setWeights(
                        i,
                        listOf(
                            arm.handIdx to wHand,
                            bestFinger.j1Idx to wJ1,
                            bestFinger.j2Idx to wJ2,
                            bestFinger.j3Idx to wJ3
                        )
                    )
                    continue
                }

                val wPalm = smoothstep(wristAbsX - 0.035f, wristAbsX + 0.03f, absX)
                setWeights(i, listOf(arm.foreIdx to (1f - wPalm), arm.handIdx to wPalm))
                continue
            }

            // 5. Hombros, brazos y antebrazos
            val segUpper = closestPointOnSegment(x, y, z, arm.shoulder, arm.elbow)
            val segFore = closestPointOnSegment(x, y, z, arm.elbow, arm.wrist)

            val wArm = smoothstep(0.145f, 0.245f, absX)
            if (wArm < 0.999f) {
                val wClav = sin(wArm * PI.toFloat()) * 0.35f
                val wChest = max(0f, 1f - wArm - wClav * 0.5f)
                val wUpper = max(0f, wArm - wClav * 0.5f)
                setWeights(i, listOf(chestIdx to wChest, arm.clavIdx to wClav, arm.upperIdx to wUpper))
                continue
            }

            val dElbow = hypot3(x - arm.elbow.x, y - arm.elbow.y, z - arm.elbow.z)
            val dWrist = hypot3(x - arm.wrist.x, y - arm.wrist.y, z - arm.wrist.z)

            if (segUpper.second <= segFore.second && segUpper.first < 0.92f) {
                val blendElbow = if (dElbow < 0.065f) smoothstep(0.70f, 1.05f, segUpper.first) * 0.5f else 0f
                setWeights(i, listOf(arm.upperIdx to (1f - blendElbow), arm.foreIdx to blendElbow))
            } else {
                val fromElbow = smoothstep(-0.08f, 0.28f, segFore.first)
                val toWrist = if (dWrist < 0.048f) smoothstep(0.78f, 1.06f, segFore.first) else 0f
                val wUpper = 1f - fromElbow
                val wHand = fromElbow * toWrist
                val wFore = fromElbow * (1f - toWrist)
                setWeights(i, listOf(arm.upperIdx to wUpper, arm.foreIdx to wFore, arm.handIdx to wHand))
            }
        }

        return Pair(skinIndices, skinWeights)
    }

    /**
     * Evalúa la postura corporal completa (columna, cabeza, brazos y dedos) para una glosa LSEC.
     */
    fun evaluateSignAnimation(gloss: String, t: Float) {
        for (q in localQuats) q.setIdentity()

        val breath = sin(t * 2.1f)
        localQuats[spineIdx].setFromAxisAngle(xAxis, breath * 0.015f)
        localQuats[chestIdx].setFromAxisAngle(xAxis, -breath * 0.02f)

        // Coincidencia exacta con el vocabulario: "SI" o "NO" dentro de otra palabra no disparan señas
        val upper = LsecVocabulary.find(gloss)?.gloss ?: ""
        val relaxedLeft = ArmPose(
            raise = -0.46f + 0.02f * breath,
            forward = 0.10f,
            twist = 0.08f,
            elbow = 0.24f,
            foreTwist = 0.20f,
            wristFlex = 0.05f,
            thumb = 0.32f,
            index = 0.38f,
            middle = 0.46f,
            ring = 0.52f,
            pinky = 0.56f
        )

        when {
            // 1. HOLA / SALUDO: brazo derecho en alto saludando con mano abierta
            upper.contains("HOLA") || upper.contains("SALUDO") -> {
                val wave = sin(t * 5.2f)
                val fingerFloat = 0.08f + 0.07f * sin(t * 5.2f - 0.5f)
                localQuats[headIdx].setFromEulerXYZ(0.03f * sin(t * 2.1f), -0.10f, 0.08f * sin(t * 2.6f))
                setArmPose(
                    armR,
                    ArmPose(
                        raise = 0.72f + 0.05f * sin(t * 2.6f),
                        forward = 0.36f,
                        twist = -0.25f,
                        elbow = 1.32f + 0.14f * wave,
                        foreTwist = -0.22f,
                        wristFlex = -0.08f,
                        wristWave = 0.34f * sin(t * 5.2f - 0.45f),
                        spread = 0.85f,
                        thumb = 0.08f,
                        index = fingerFloat,
                        middle = fingerFloat * 1.1f,
                        ring = fingerFloat * 1.25f,
                        pinky = fingerFloat * 1.4f
                    )
                )
                setArmPose(armL, relaxedLeft)
            }

            // 2. BUENOS DÍAS: antebrazo izquierdo base horizontal + mano derecha ascendiendo (amanecer)
            upper.contains("BUENOS DÍAS") || upper.contains("BUENO DIA") || upper.contains("DIAS") || upper.contains("DÍAS") -> {
                val rise = 0.5f + 0.5f * sin(t * 2.6f)
                localQuats[headIdx].setFromEulerXYZ(0.04f * rise, -0.08f, 0.04f)
                setArmPose(
                    armL,
                    ArmPose(
                        raise = -0.15f,
                        forward = 0.78f,
                        twist = 0.12f,
                        elbow = 1.25f,
                        foreTwist = 0.45f,
                        wristFlex = 0.05f,
                        spread = 0.15f,
                        thumb = 0.1f,
                        index = 0.08f,
                        middle = 0.08f,
                        ring = 0.1f,
                        pinky = 0.1f
                    )
                )
                setArmPose(
                    armR,
                    ArmPose(
                        raise = -0.05f + 0.55f * rise,
                        forward = 0.65f,
                        twist = -0.16f,
                        elbow = 1.15f + 0.22f * rise,
                        foreTwist = -0.20f,
                        wristFlex = -0.10f,
                        spread = 0.75f,
                        thumb = 0.06f,
                        index = 0.05f,
                        middle = 0.06f,
                        ring = 0.08f,
                        pinky = 0.10f
                    )
                )
            }

            // 3. BUENAS TARDES: antebrazo izquierdo horizonte + mano derecha descendiendo suavemente
            upper.contains("BUENAS TARDES") || upper.contains("TARDES") -> {
                val dip = 0.5f + 0.5f * sin(t * 2.4f)
                localQuats[headIdx].setFromEulerXYZ(0.05f, -0.06f, 0f)
                setArmPose(
                    armL,
                    ArmPose(
                        raise = -0.18f,
                        forward = 0.80f,
                        twist = 0.15f,
                        elbow = 1.28f,
                        foreTwist = 0.50f,
                        wristFlex = 0.05f,
                        thumb = 0.12f,
                        index = 0.1f,
                        middle = 0.1f,
                        ring = 0.12f,
                        pinky = 0.12f
                    )
                )
                setArmPose(
                    armR,
                    ArmPose(
                        raise = 0.25f - 0.34f * dip,
                        forward = 0.74f,
                        twist = -0.14f,
                        elbow = 1.18f - 0.15f * dip,
                        foreTwist = -0.35f,
                        wristFlex = 0.22f * dip,
                        spread = 0.25f,
                        thumb = 0.1f,
                        index = 0.12f,
                        middle = 0.12f,
                        ring = 0.14f,
                        pinky = 0.16f
                    )
                )
            }

            // 4. BUENAS NOCHES: ambas manos cubriendo simétricamente hacia el centro y descendiendo
            upper.contains("BUENAS NOCHES") || upper.contains("NOCHES") -> {
                val cycle = 0.5f + 0.5f * sin(t * 2.3f)
                localQuats[headIdx].setFromEulerXYZ(0.08f * cycle, 0f, 0f)
                val curl = 0.15f + 0.65f * cycle
                val poseBoth = ArmPose(
                    raise = 0.32f - 0.42f * cycle,
                    forward = 0.65f + 0.20f * cycle,
                    twist = -0.15f,
                    elbow = 1.20f + 0.15f * cycle,
                    foreTwist = -0.15f,
                    wristFlex = 0.15f * cycle,
                    spread = 0.35f * (1f - cycle),
                    thumb = curl * 0.8f,
                    index = curl,
                    middle = curl,
                    ring = curl,
                    pinky = curl
                )
                setArmPose(armL, poseBoth)
                setArmPose(armR, poseBoth)
            }

            // 5. CHAO / ADIÓS: saludo rápido de despedida
            upper.contains("CHAO") || upper.contains("ADIÓS") || upper.contains("ADIOS") -> {
                val wave = sin(t * 5.8f)
                localQuats[headIdx].setFromEulerXYZ(0.04f, -0.10f, 0.06f * wave)
                setArmPose(
                    armR,
                    ArmPose(
                        raise = 0.65f,
                        forward = 0.42f,
                        twist = -0.22f,
                        elbow = 1.28f + 0.10f * wave,
                        foreTwist = -0.18f,
                        wristWave = 0.42f * wave,
                        spread = 0.70f,
                        thumb = 0.10f,
                        index = 0.12f,
                        middle = 0.12f,
                        ring = 0.14f,
                        pinky = 0.16f
                    )
                )
                setArmPose(armL, relaxedLeft)
            }

            // 6. ¿CÓMO ESTÁS?: ambas manos abiertas hacia arriba frente al pecho
            upper.contains("ESTAS") || upper.contains("ESTÁS") || upper.contains("COMO") || upper.contains("CÓMO") -> {
                val rock = sin(t * 3.0f)
                localQuats[headIdx].setFromEulerXYZ(0.08f, 0.08f * rock, 0.07f)
                val poseQ = ArmPose(
                    raise = -0.02f + 0.06f * rock,
                    forward = 0.78f,
                    twist = -0.12f,
                    elbow = 1.05f + 0.10f * rock,
                    foreTwist = -0.55f,
                    wristFlex = -0.18f,
                    wristWave = 0.16f * rock,
                    spread = 0.70f,
                    thumb = 0.12f,
                    index = 0.15f,
                    middle = 0.18f,
                    ring = 0.22f,
                    pinky = 0.24f
                )
                setArmPose(armL, poseQ)
                setArmPose(armR, poseQ)
            }

            // 7. MUCHO GUSTO: mano plana sobre el pecho con movimiento circular suave
            upper.contains("GUSTO") -> {
                val cx = cos(t * 3.2f)
                val cy = sin(t * 3.2f)
                localQuats[headIdx].setFromEulerXYZ(0.05f, -0.06f, 0.04f)
                setArmPose(
                    armR,
                    ArmPose(
                        raise = -0.04f + 0.10f * cy,
                        forward = 0.85f + 0.06f * cx,
                        twist = 0.20f,
                        elbow = 1.38f + 0.08f * cy,
                        foreTwist = 0.45f,
                        wristFlex = 0.20f,
                        spread = 0.15f,
                        thumb = 0.15f,
                        index = 0.10f,
                        middle = 0.10f,
                        ring = 0.12f,
                        pinky = 0.14f
                    )
                )
                setArmPose(armL, relaxedLeft)
            }

            // 8. GRACIAS: mano desde la barbilla extendiéndose hacia adelante con inclinación amable
            upper.contains("GRACIAS") -> {
                val ext = 0.5f + 0.5f * sin(t * 2.8f)
                localQuats[headIdx].setFromEulerXYZ(0.10f * ext, -0.05f, 0f)
                setArmPose(
                    armR,
                    ArmPose(
                        raise = 0.42f - 0.22f * ext,
                        forward = 0.65f + 0.30f * ext,
                        twist = -0.08f,
                        elbow = 1.38f - 0.48f * ext,
                        foreTwist = -0.25f,
                        wristFlex = -0.12f + 0.18f * ext,
                        spread = 0.20f,
                        thumb = 0.10f,
                        index = 0.06f,
                        middle = 0.06f,
                        ring = 0.08f,
                        pinky = 0.08f
                    )
                )
                setArmPose(armL, relaxedLeft)
            }

            // 9. POR FAVOR: ambas manos reunidas al centro del pecho
            upper.contains("POR-FAVOR") || upper.contains("POR FAVOR") || upper.contains("FAVOR") -> {
                val pulse = sin(t * 2.8f)
                localQuats[headIdx].setFromEulerXYZ(0.08f, 0f, 0.04f * pulse)
                val poseCenter = ArmPose(
                    raise = -0.06f + 0.05f * pulse,
                    forward = 0.88f,
                    twist = 0.15f,
                    elbow = 1.24f,
                    foreTwist = 0.10f,
                    wristFlex = 0.08f,
                    spread = 0.10f,
                    thumb = 0.15f,
                    index = 0.08f,
                    middle = 0.08f,
                    ring = 0.10f,
                    pinky = 0.12f
                )
                setArmPose(armL, poseCenter)
                setArmPose(armR, poseCenter)
            }

            // 10. DE NADA: desprendimiento hacia adelante desde la barbilla/pecho
            upper.contains("DE NADA") || upper.contains("NADA") -> {
                val ext = 0.5f + 0.5f * sin(t * 3.0f)
                localQuats[headIdx].setFromEulerXYZ(0.04f, -0.08f, 0.04f * ext)
                setArmPose(
                    armR,
                    ArmPose(
                        raise = 0.25f - 0.15f * ext,
                        forward = 0.60f + 0.32f * ext,
                        twist = -0.18f,
                        elbow = 1.25f - 0.42f * ext,
                        foreTwist = -0.45f,
                        wristFlex = -0.18f,
                        spread = 0.55f,
                        thumb = 0.08f,
                        index = 0.08f,
                        middle = 0.10f,
                        ring = 0.12f,
                        pinky = 0.14f
                    )
                )
                setArmPose(armL, relaxedLeft)
            }

            // 11. AYUDA: palma izquierda base hacia arriba + puño derecho en 'A' impulsando hacia arriba
            upper.contains("AYUDAR") || upper.contains("AYUDA") -> {
                val lift = 0.5f + 0.5f * sin(t * 3.2f)
                localQuats[headIdx].setFromEulerXYZ(0.05f, 0f, 0f)
                setArmPose(
                    armL,
                    ArmPose(
                        raise = -0.12f + 0.14f * lift,
                        forward = 0.82f,
                        twist = 0.10f,
                        elbow = 1.15f,
                        foreTwist = -0.45f,
                        wristFlex = -0.10f,
                        spread = 0.20f,
                        thumb = 0.12f,
                        index = 0.08f,
                        middle = 0.08f,
                        ring = 0.10f,
                        pinky = 0.10f
                    )
                )
                setArmPose(
                    armR,
                    ArmPose(
                        raise = -0.02f + 0.16f * lift,
                        forward = 0.84f,
                        twist = 0.12f,
                        elbow = 1.22f,
                        foreTwist = 0.15f,
                        wristFlex = 0.05f,
                        thumb = 0.08f,
                        index = 1.05f,
                        middle = 1.08f,
                        ring = 1.08f,
                        pinky = 1.05f
                    )
                )
            }

            // 12. SÍ (AFIRMACIÓN): puño cerrado asintiendo + asentimiento de cabeza
            upper == "SÍ" || upper == "SI" || upper.contains("AFIRMAC") -> {
                val nod = sin(t * 4.8f)
                localQuats[headIdx].setFromEulerXYZ(0.14f * nod, 0f, 0f)
                setArmPose(
                    armR,
                    ArmPose(
                        raise = 0.12f,
                        forward = 0.78f,
                        twist = -0.15f,
                        elbow = 1.18f,
                        foreTwist = -0.12f,
                        wristFlex = 0.28f * nod,
                        thumb = 0.92f,
                        index = 1.05f,
                        middle = 1.08f,
                        ring = 1.08f,
                        pinky = 1.05f
                    )
                )
                setArmPose(armL, relaxedLeft)
            }

            // 13. NO (NEGACIÓN): dedo índice / pinza oscilando + negación con la cabeza
            upper == "NO" || upper.contains("NEGAC") -> {
                val shake = sin(t * 5.2f)
                localQuats[headIdx].setFromEulerXYZ(0.03f, 0.16f * shake, 0f)
                setArmPose(
                    armR,
                    ArmPose(
                        raise = 0.15f,
                        forward = 0.78f,
                        twist = -0.16f,
                        elbow = 1.18f,
                        foreTwist = -0.10f,
                        wristWave = 0.30f * shake,
                        thumb = 0.55f,
                        index = 0.08f,
                        middle = 1.05f,
                        ring = 1.08f,
                        pinky = 1.05f
                    )
                )
                setArmPose(armL, relaxedLeft)
            }

            // 14. TE QUIERO / AMOR (ILY): pulgar, índice y meñique extendidos; medio y anular cerrados
            upper.contains("QUIERO") || upper.contains("AMOR") -> {
                val pulse = sin(t * 3.4f)
                localQuats[headIdx].setFromEulerXYZ(0.04f, -0.08f, 0.05f)
                setArmPose(
                    armR,
                    ArmPose(
                        raise = 0.20f + 0.04f * pulse,
                        forward = 0.76f + 0.08f * pulse,
                        twist = -0.18f,
                        elbow = 1.15f,
                        foreTwist = -0.18f,
                        wristFlex = -0.06f,
                        spread = 0.80f,
                        thumb = 0.06f,
                        index = 0.05f,
                        middle = 1.08f,
                        ring = 1.08f,
                        pinky = 0.08f
                    )
                )
                setArmPose(armL, relaxedLeft)
            }

            // Pose conversacional / espera relajada
            else -> {
                val p1 = sin(t * 1.8f)
                val p2 = cos(t * 1.8f)
                localQuats[spineIdx].setFromEulerXYZ(0.02f * p1, 0.04f * p2, 0f)
                localQuats[headIdx].setFromEulerXYZ(0.05f * sin(t * 2.1f), 0.06f * p1, 0.03f * p2)
                setArmPose(
                    armR,
                    ArmPose(
                        raise = 0.04f + 0.12f * p1,
                        forward = 0.74f + 0.08f * p2,
                        twist = -0.15f,
                        elbow = 1.02f + 0.14f * p2,
                        foreTwist = 0.18f * p1,
                        wristFlex = 0.10f * p1,
                        spread = 0.55f,
                        thumb = 0.16f,
                        index = 0.18f,
                        middle = 0.22f,
                        ring = 0.26f,
                        pinky = 0.28f
                    )
                )
                setArmPose(
                    armL,
                    ArmPose(
                        raise = -0.32f + 0.05f * breath,
                        forward = 0.28f,
                        twist = 0.10f,
                        elbow = 0.52f,
                        foreTwist = 0.15f,
                        wristFlex = 0.06f,
                        spread = 0.15f,
                        thumb = 0.25f,
                        index = 0.32f,
                        middle = 0.38f,
                        ring = 0.44f,
                        pinky = 0.48f
                    )
                )
            }
        }

        updateSkinMatrices()
    }

    private fun setArmPose(arm: ArmInfo, p: ArmPose) {
        val s = arm.sign

        val clavLift = (p.raise * 0.22f).coerceIn(-0.08f, 0.22f)
        localQuats[arm.clavIdx].setFromAxisAngle(zAxis, s * clavLift)

        tmpQ1.setFromAxisAngle(yAxis, -s * p.forward)
        tmpQ2.setFromAxisAngle(zAxis, s * p.raise)
        tmpQ3.setFromAxisAngle(arm.upperDir, s * p.twist)
        tmpQ12.setMultiply(tmpQ1, tmpQ2)
        localQuats[arm.upperIdx].setMultiply(tmpQ12, tmpQ3)

        tmpQ1.setFromAxisAngle(arm.elbowBendAxis, p.elbow)
        tmpQ2.setFromAxisAngle(arm.foreDir, s * p.foreTwist)
        localQuats[arm.foreIdx].setMultiply(tmpQ1, tmpQ2)

        tmpQ1.setFromAxisAngle(arm.wristFlexAxis, p.wristFlex)
        tmpQ2.setFromAxisAngle(arm.wristWaveAxis, s * p.wristWave)
        tmpQ3.setFromAxisAngle(arm.handDir, s * p.wristRoll)
        tmpQ12.setMultiply(tmpQ1, tmpQ2)
        localQuats[arm.handIdx].setMultiply(tmpQ12, tmpQ3)

        for (fg in arm.fingers) {
            val curl = p.fingerCurl(fg.key).coerceIn(-0.18f, 1.25f)
            val spreadAmt = when (fg.key) {
                "thumb" -> 0.16f
                "index" -> 0.12f
                "middle" -> 0.02f
                "ring" -> -0.07f
                "pinky" -> -0.15f
                else -> 0f
            } * p.spread

            val a1 = if (fg.isThumb) curl * 0.72f else curl * 1.05f
            val a2 = if (fg.isThumb) curl * 0.65f else curl * 1.12f
            val a3 = if (fg.isThumb) curl * 0.55f else curl * 0.85f

            tmpQ1.setFromAxisAngle(fg.curlAxis, a1)
            tmpQ2.setFromAxisAngle(fg.spreadAxis, s * spreadAmt)
            localQuats[fg.j1Idx].setMultiply(tmpQ1, tmpQ2)
            localQuats[fg.j2Idx].setFromAxisAngle(fg.curlAxis, a2)
            localQuats[fg.j3Idx].setFromAxisAngle(fg.curlAxis, a3)
        }
    }

    private fun updateSkinMatrices() {
        for (i in 0 until boneCount) {
            val lp = localPositions[i]
            quatToMat4(localQuats[i], lp.x, lp.y, lp.z, localMatrix)
            val parentIdx = parentIndices[i]
            val worldOff = i * 16
            if (parentIdx < 0) {
                System.arraycopy(localMatrix, 0, worldMatrices, worldOff, 16)
            } else {
                mulMat4(worldMatrices, parentIdx * 16, localMatrix, 0, worldMatrices, worldOff)
            }

            // skinMatrix = worldMatrix * Translate(-bindWorldPos)
            val bp = worldPositions[i]
            val skinOff = i * 16
            System.arraycopy(worldMatrices, worldOff, skinMatrices, skinOff, 16)
            val bx = -bp.x
            val by = -bp.y
            val bz = -bp.z
            skinMatrices[skinOff + 12] = worldMatrices[worldOff + 0] * bx +
                worldMatrices[worldOff + 4] * by +
                worldMatrices[worldOff + 8] * bz +
                worldMatrices[worldOff + 12]
            skinMatrices[skinOff + 13] = worldMatrices[worldOff + 1] * bx +
                worldMatrices[worldOff + 5] * by +
                worldMatrices[worldOff + 9] * bz +
                worldMatrices[worldOff + 13]
            skinMatrices[skinOff + 14] = worldMatrices[worldOff + 2] * bx +
                worldMatrices[worldOff + 6] * by +
                worldMatrices[worldOff + 10] * bz +
                worldMatrices[worldOff + 14]
            skinMatrices[skinOff + 15] = worldMatrices[worldOff + 3] * bx +
                worldMatrices[worldOff + 7] * by +
                worldMatrices[worldOff + 11] * bz +
                worldMatrices[worldOff + 15]
        }
    }

    private fun quatToMat4(q: Quat, tx: Float, ty: Float, tz: Float, out: FloatArray) {
        val x2 = q.x + q.x
        val y2 = q.y + q.y
        val z2 = q.z + q.z
        val xx = q.x * x2
        val xy = q.x * y2
        val xz = q.x * z2
        val yy = q.y * y2
        val yz = q.y * z2
        val zz = q.z * z2
        val wx = q.w * x2
        val wy = q.w * y2
        val wz = q.w * z2

        out[0] = 1f - (yy + zz)
        out[1] = xy + wz
        out[2] = xz - wy
        out[3] = 0f

        out[4] = xy - wz
        out[5] = 1f - (xx + zz)
        out[6] = yz + wx
        out[7] = 0f

        out[8] = xz + wy
        out[9] = yz - wx
        out[10] = 1f - (xx + yy)
        out[11] = 0f

        out[12] = tx
        out[13] = ty
        out[14] = tz
        out[15] = 1f
    }

    private fun mulMat4(
        a: FloatArray, aOff: Int,
        b: FloatArray, bOff: Int,
        out: FloatArray, outOff: Int
    ) {
        for (col in 0 until 4) {
            val b0 = b[bOff + col * 4 + 0]
            val b1 = b[bOff + col * 4 + 1]
            val b2 = b[bOff + col * 4 + 2]
            val b3 = b[bOff + col * 4 + 3]
            for (row in 0 until 4) {
                out[outOff + col * 4 + row] =
                    a[aOff + 0 + row] * b0 +
                    a[aOff + 4 + row] * b1 +
                    a[aOff + 8 + row] * b2 +
                    a[aOff + 12 + row] * b3
            }
        }
    }

    private fun closestPointOnSegment(
        px: Float, py: Float, pz: Float,
        a: Vec3, b: Vec3
    ): Pair<Float, Float> {
        val abx = b.x - a.x
        val aby = b.y - a.y
        val abz = b.z - a.z
        val lenSq = abx * abx + aby * aby + abz * abz
        if (lenSq < 1e-8f) {
            return Pair(0f, hypot3(px - a.x, py - a.y, pz - a.z))
        }
        val rawT = ((px - a.x) * abx + (py - a.y) * aby + (pz - a.z) * abz) / lenSq
        val t = rawT.coerceIn(0f, 1f)
        val cx = a.x + abx * t
        val cy = a.y + aby * t
        val cz = a.z + abz * t
        return Pair(rawT, hypot3(px - cx, py - cy, pz - cz))
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun hypot3(dx: Float, dy: Float, dz: Float): Float =
        sqrt(dx * dx + dy * dy + dz * dz)
}

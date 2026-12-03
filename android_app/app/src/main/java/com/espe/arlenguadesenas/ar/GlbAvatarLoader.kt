package com.espe.arlenguadesenas.ar

import android.content.Context
import android.opengl.GLES30
import org.json.JSONObject
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Datos de malla 3D normalizada y con pesos de esqueleto listos para subir a OpenGL ES 3.0.
 */
class GlbAvatarData(
    val positions: FloatArray,
    val normals: FloatArray,
    val jointIndices: ShortArray,
    val jointWeights: FloatArray,
    val indicesInt: IntArray?,
    val indicesShort: ShortArray?,
    val indexCount: Int,
    val indexGlType: Int,
    /** Coordenadas de textura (u, v) por vértice; null si el modelo no trae color. */
    val uvs: FloatArray? = null,
    /** Imagen de color base (PNG, JPEG o WebP) embebida en el GLB; null si no hay. */
    val baseColorImage: ByteArray? = null
) {
    fun toPositionBuffer(): FloatBuffer = floatArrayToBuffer(positions)
    fun toNormalBuffer(): FloatBuffer = floatArrayToBuffer(normals)
    fun toUvBuffer(): FloatBuffer? = uvs?.let { floatArrayToBuffer(it) }
    fun toJointBuffer(): ShortBuffer = shortArrayToBuffer(jointIndices)
    fun toWeightBuffer(): FloatBuffer = floatArrayToBuffer(jointWeights)

    fun toIndexByteBuffer(): ByteBuffer {
        return if (indicesInt != null) {
            ByteBuffer.allocateDirect(indicesInt.size * 4).run {
                order(ByteOrder.nativeOrder())
                asIntBuffer().put(indicesInt)
                position(0)
                this
            }
        } else {
            val shorts = indicesShort ?: ShortArray(0)
            ByteBuffer.allocateDirect(shorts.size * 2).run {
                order(ByteOrder.nativeOrder())
                asShortBuffer().put(shorts)
                position(0)
                this
            }
        }
    }

    private fun floatArrayToBuffer(arr: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(arr.size * 4).run {
            order(ByteOrder.nativeOrder())
            asFloatBuffer().apply {
                put(arr)
                position(0)
            }
        }

    private fun shortArrayToBuffer(arr: ShortArray): ShortBuffer =
        ByteBuffer.allocateDirect(arr.size * 2).run {
            order(ByteOrder.nativeOrder())
            asShortBuffer().apply {
                put(arr)
                position(0)
            }
        }
}

/**
 * Caché en memoria del avatar detallado para evitar re-procesar el GLB al cambiar de pantalla.
 */
object Avatar3DAssetCache {
    /** Modelo a color PBR (TRELLIS.2 + manos de 5 dedos), el mismo del selector de modelos 3D. */
    const val DETAILED_AVATAR_ASSET = "avatar_color.glb"

    @Volatile
    private var cachedAvatar: GlbAvatarData? = null

    fun getOrLoad(context: Context, assetName: String = DETAILED_AVATAR_ASSET): GlbAvatarData {
        cachedAvatar?.let { return it }
        synchronized(this) {
            cachedAvatar?.let { return it }
            val loaded = context.assets.open(assetName).use { stream ->
                GlbAvatarLoader.load(stream)
            }
            cachedAvatar = loaded
            return loaded
        }
    }
}

/**
 * Cargador binario de modelos glTF 2.0 (.glb) sin dependencias externas.
 * Extrae geometría, normaliza la altura a 1.85 m y genera los atributos de skinning (54 huesos).
 */
object GlbAvatarLoader {

    private const val GLB_MAGIC = 0x46546C67 // "glTF"
    private const val CHUNK_JSON = 0x4E4F534A // "JSON"
    private const val CHUNK_BIN = 0x004E4942  // "BIN\0"

    private const val COMPONENT_UNSIGNED_SHORT = 5123
    private const val COMPONENT_UNSIGNED_INT = 5125
    private const val COMPONENT_FLOAT = 5126

    fun load(stream: InputStream): GlbAvatarData {
        val rawBytes = stream.readBytes()
        val buf = ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN)

        if (buf.remaining() < 12) {
            throw IllegalArgumentException("Archivo GLB demasiado pequeño")
        }
        val magic = buf.int
        val version = buf.int
        val totalLength = buf.int
        if (magic != GLB_MAGIC || version != 2) {
            throw IllegalArgumentException("Formato GLB inválido (magic=$magic, version=$version)")
        }

        var jsonStr: String? = null
        var binOffset = -1
        var binLength = 0

        val endLimit = min(rawBytes.size, totalLength)
        while (buf.position() + 8 <= endLimit) {
            val chunkLen = buf.int
            val chunkType = buf.int
            val chunkStart = buf.position()
            if (chunkType == CHUNK_JSON) {
                jsonStr = String(rawBytes, chunkStart, chunkLen, Charsets.UTF_8)
            } else if (chunkType == CHUNK_BIN) {
                binOffset = chunkStart
                binLength = chunkLen
            }
            buf.position(chunkStart + chunkLen)
        }

        val gltf = JSONObject(jsonStr ?: throw IllegalStateException("GLB sin chunk JSON"))
        if (binOffset < 0 || binLength <= 0) {
            throw IllegalStateException("GLB sin chunk binario")
        }

        val accessors = gltf.getJSONArray("accessors")
        val bufferViews = gltf.getJSONArray("bufferViews")
        val meshes = gltf.getJSONArray("meshes")
        val primitive = meshes.getJSONObject(0).getJSONArray("primitives").getJSONObject(0)
        val attributes = primitive.getJSONObject("attributes")

        val posAccessorIdx = attributes.getInt("POSITION")
        val positions = readVec3FloatAccessor(rawBytes, binOffset, accessors, bufferViews, posAccessorIdx)

        normalizePositions(positions, Avatar3DRig.TARGET_HEIGHT)

        val (indicesInt, indicesShort, indexCount, indexType) = if (primitive.has("indices")) {
            readIndicesAccessor(rawBytes, binOffset, accessors, bufferViews, primitive.getInt("indices"))
        } else {
            val count = positions.size / 3
            val seq = IntArray(count) { it }
            Quad<IntArray?, ShortArray?, Int, Int>(seq, null, count, GLES30.GL_UNSIGNED_INT)
        }

        val normals = if (attributes.has("NORMAL")) {
            readVec3FloatAccessor(rawBytes, binOffset, accessors, bufferViews, attributes.getInt("NORMAL"))
        } else {
            computeNormals(positions, indicesInt, indicesShort, indexCount)
        }

        val rig = Avatar3DRig()
        val (jointIndices, jointWeights) = rig.computeSkinWeights(positions)

        val uvs = if (attributes.has("TEXCOORD_0")) {
            readFloatAccessor(rawBytes, binOffset, accessors, bufferViews, attributes.getInt("TEXCOORD_0"), 2)
        } else {
            null
        }
        val baseColorImage = if (uvs != null) {
            readBaseColorImage(gltf, primitive, rawBytes, binOffset, bufferViews)
        } else {
            null
        }

        return GlbAvatarData(
            positions = positions,
            normals = normals,
            jointIndices = jointIndices,
            jointWeights = jointWeights,
            indicesInt = indicesInt,
            indicesShort = indicesShort,
            indexCount = indexCount,
            indexGlType = indexType,
            uvs = uvs,
            baseColorImage = baseColorImage
        )
    }

    /**
     * Devuelve los bytes de la imagen baseColorTexture del material de la primitiva.
     * Admite la fuente estándar y la extensión EXT_texture_webp.
     */
    private fun readBaseColorImage(
        gltf: JSONObject,
        primitive: JSONObject,
        rawBytes: ByteArray,
        binOffset: Int,
        bufferViews: org.json.JSONArray
    ): ByteArray? {
        if (!primitive.has("material")) return null
        val material = gltf.optJSONArray("materials")?.optJSONObject(primitive.getInt("material")) ?: return null
        val texIdx = material.optJSONObject("pbrMetallicRoughness")
            ?.optJSONObject("baseColorTexture")
            ?.optInt("index", -1) ?: -1
        if (texIdx < 0) return null
        val texture = gltf.optJSONArray("textures")?.optJSONObject(texIdx) ?: return null
        val sourceIdx = when {
            texture.has("source") -> texture.getInt("source")
            else -> texture.optJSONObject("extensions")
                ?.optJSONObject("EXT_texture_webp")
                ?.optInt("source", -1) ?: -1
        }
        if (sourceIdx < 0) return null
        val image = gltf.optJSONArray("images")?.optJSONObject(sourceIdx) ?: return null
        if (!image.has("bufferView")) return null
        val bv = bufferViews.getJSONObject(image.getInt("bufferView"))
        val start = binOffset + bv.optInt("byteOffset", 0)
        val length = bv.getInt("byteLength")
        return rawBytes.copyOfRange(start, start + length)
    }

    private fun readFloatAccessor(
        rawBytes: ByteArray,
        binOffset: Int,
        accessors: org.json.JSONArray,
        bufferViews: org.json.JSONArray,
        accessorIdx: Int,
        components: Int
    ): FloatArray {
        val acc = accessors.getJSONObject(accessorIdx)
        val compType = acc.getInt("componentType")
        if (compType != COMPONENT_FLOAT) {
            throw IllegalStateException("Se esperaba FLOAT en accessor $accessorIdx, recibido $compType")
        }
        val count = acc.getInt("count")
        val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
        val baseOffset = binOffset + bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
        val tightStride = components * 4
        val stride = bv.optInt("byteStride", tightStride).let { if (it <= 0) tightStride else it }

        val result = FloatArray(count * components)
        val bb = ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until count) {
            val p = baseOffset + i * stride
            for (c in 0 until components) {
                result[i * components + c] = bb.getFloat(p + c * 4)
            }
        }
        return result
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    private fun readVec3FloatAccessor(
        rawBytes: ByteArray,
        binOffset: Int,
        accessors: org.json.JSONArray,
        bufferViews: org.json.JSONArray,
        accessorIdx: Int
    ): FloatArray {
        val acc = accessors.getJSONObject(accessorIdx)
        val compType = acc.getInt("componentType")
        if (compType != COMPONENT_FLOAT) {
            throw IllegalStateException("Se esperaba FLOAT en accessor $accessorIdx, recibido $compType")
        }
        val count = acc.getInt("count")
        val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
        val baseOffset = binOffset + bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
        val stride = bv.optInt("byteStride", 12).let { if (it <= 0) 12 else it }

        val result = FloatArray(count * 3)
        val bb = ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until count) {
            val p = baseOffset + i * stride
            result[i * 3 + 0] = bb.getFloat(p)
            result[i * 3 + 1] = bb.getFloat(p + 4)
            result[i * 3 + 2] = bb.getFloat(p + 8)
        }
        return result
    }

    private fun readIndicesAccessor(
        rawBytes: ByteArray,
        binOffset: Int,
        accessors: org.json.JSONArray,
        bufferViews: org.json.JSONArray,
        accessorIdx: Int
    ): Quad<IntArray?, ShortArray?, Int, Int> {
        val acc = accessors.getJSONObject(accessorIdx)
        val compType = acc.getInt("componentType")
        val count = acc.getInt("count")
        val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
        val baseOffset = binOffset + bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
        val bb = ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN)

        return when (compType) {
            COMPONENT_UNSIGNED_INT -> {
                val stride = bv.optInt("byteStride", 4).let { if (it <= 0) 4 else it }
                val arr = IntArray(count)
                for (i in 0 until count) {
                    arr[i] = bb.getInt(baseOffset + i * stride)
                }
                Quad(arr, null, count, GLES30.GL_UNSIGNED_INT)
            }
            COMPONENT_UNSIGNED_SHORT -> {
                val stride = bv.optInt("byteStride", 2).let { if (it <= 0) 2 else it }
                val arr = ShortArray(count)
                for (i in 0 until count) {
                    arr[i] = bb.getShort(baseOffset + i * stride)
                }
                Quad(null, arr, count, GLES30.GL_UNSIGNED_SHORT)
            }
            else -> throw IllegalStateException("Tipo de índice no soportado: $compType")
        }
    }

    private fun normalizePositions(positions: FloatArray, targetHeight: Float) {
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY

        val count = positions.size / 3
        for (i in 0 until count) {
            val x = positions[i * 3]
            val y = positions[i * 3 + 1]
            val z = positions[i * 3 + 2]
            if (x < minX) minX = x
            if (x > maxX) maxX = x
            if (y < minY) minY = y
            if (y > maxY) maxY = y
            if (z < minZ) minZ = z
            if (z > maxZ) maxZ = z
        }

        val cx = (minX + maxX) * 0.5f
        val cz = (minZ + maxZ) * 0.5f
        val scale = targetHeight / max(maxY - minY, 0.001f)

        for (i in 0 until count) {
            positions[i * 3 + 0] = (positions[i * 3 + 0] - cx) * scale
            positions[i * 3 + 1] = (positions[i * 3 + 1] - minY) * scale
            positions[i * 3 + 2] = (positions[i * 3 + 2] - cz) * scale
        }
    }

    private fun computeNormals(
        positions: FloatArray,
        indicesInt: IntArray?,
        indicesShort: ShortArray?,
        indexCount: Int
    ): FloatArray {
        val normals = FloatArray(positions.size)
        val triCount = indexCount / 3
        for (t in 0 until triCount) {
            val i0 = indicesInt?.get(t * 3) ?: (indicesShort!![t * 3].toInt() and 0xFFFF)
            val i1 = indicesInt?.get(t * 3 + 1) ?: (indicesShort!![t * 3 + 1].toInt() and 0xFFFF)
            val i2 = indicesInt?.get(t * 3 + 2) ?: (indicesShort!![t * 3 + 2].toInt() and 0xFFFF)

            val ax = positions[i0 * 3]; val ay = positions[i0 * 3 + 1]; val az = positions[i0 * 3 + 2]
            val bx = positions[i1 * 3]; val by = positions[i1 * 3 + 1]; val bz = positions[i1 * 3 + 2]
            val cx = positions[i2 * 3]; val cy = positions[i2 * 3 + 1]; val cz = positions[i2 * 3 + 2]

            val ux = bx - ax; val uy = by - ay; val uz = bz - az
            val vx = cx - ax; val vy = cy - ay; val vz = cz - az

            val nx = uy * vz - uz * vy
            val ny = uz * vx - ux * vz
            val nz = ux * vy - uy * vx

            for (idx in intArrayOf(i0, i1, i2)) {
                normals[idx * 3 + 0] += nx
                normals[idx * 3 + 1] += ny
                normals[idx * 3 + 2] += nz
            }
        }
        val vCount = normals.size / 3
        for (i in 0 until vCount) {
            val nx = normals[i * 3]
            val ny = normals[i * 3 + 1]
            val nz = normals[i * 3 + 2]
            val len = sqrt(nx * nx + ny * ny + nz * nz)
            if (len > 1e-6f) {
                normals[i * 3] = nx / len
                normals[i * 3 + 1] = ny / len
                normals[i * 3 + 2] = nz / len
            } else {
                normals[i * 3 + 1] = 1f
            }
        }
        return normals
    }
}

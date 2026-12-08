package com.espe.arlenguadesenas.ar

import android.content.Context
import android.graphics.BitmapFactory
import android.opengl.GLUtils
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.Log
import android.os.SystemClock
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Renderizador OpenGL ES 3.0 con GPU Linear Blend Skinning (54 huesos) para el avatar humano
 * 3D detallado ("Escultura Detallada"), iluminación de estudio de 3 puntos, rotación orbital 360°,
 * soporte de fondo transparente para Realidad Aumentada sobre cámara y animación de señas LSEC.
 */
class Hand3DRenderer(
    private val context: Context,
    transparentBackground: Boolean = false,
    private val onFirstFrame: () -> Unit = {}
) : GLSurfaceView.Renderer {

    private val rendererCreatedAt = SystemClock.elapsedRealtime()
    private var firstFramePending = true
    @Volatile var clearToTransparent = transparentBackground
    private var appliedTransparency: Boolean? = null
    private val rig = Avatar3DRig()

    private var vaoId: Int = 0
    private val vboIds = IntArray(6)
    private var textureId: Int = 0
    private var hasTexture: Boolean = false
    private var indexCount: Int = 0
    private var indexGlType: Int = GLES30.GL_UNSIGNED_INT

    private val modelMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val projectionMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    // Parámetros orbitales 360° y anclaje espacial (accedidos desde hilo UI y hilo GL)
    @Volatile var rotationX: Float = 4f
    @Volatile var rotationY: Float = 0f
    @Volatile var scale: Float = 1.0f
    @Volatile var anchorX: Float = 0f
    @Volatile var anchorY: Float = -0.22f
    @Volatile var anchorZ: Float = 0f

    // Estado y animación
    @Volatile var activeGloss: String = "HOLA"
    @Volatile var isPlaying: Boolean = true
    @Volatile var playbackSpeed: Float = 1.0f
    @Volatile private var resetRequested: Boolean = false
    private var animationTime: Float = 0f
    private var lastFrameNanos: Long = 0L

    fun resetAnimation() {
        resetRequested = true
    }

    private var program: Int = 0
    private var uMVPMatrixHandle: Int = -1
    private var uModelMatrixHandle: Int = -1
    private var uBoneMatricesHandle: Int = -1
    private var uBaseColorHandle: Int = -1
    private var uHasTextureHandle: Int = -1
    private var uBaseColorTexHandle: Int = -1

    private val vertexShaderCode = """#version 300 es
        layout(location = 0) in vec3 aPosition;
        layout(location = 1) in vec3 aNormal;
        layout(location = 2) in uvec4 aJoints;
        layout(location = 3) in vec4 aWeights;
        layout(location = 4) in vec2 aUv;

        uniform mat4 uMVPMatrix;
        uniform mat4 uModelMatrix;
        uniform mat4 uBoneMatrices[54];

        out vec3 vNormal;
        out vec3 vWorldPos;
        out vec2 vUv;

        void main() {
            vUv = aUv;
            mat4 skinMat = aWeights.x * uBoneMatrices[aJoints.x]
                         + aWeights.y * uBoneMatrices[aJoints.y]
                         + aWeights.z * uBoneMatrices[aJoints.z]
                         + aWeights.w * uBoneMatrices[aJoints.w];

            vec4 localPos = skinMat * vec4(aPosition, 1.0);
            vec3 localNorm = mat3(skinMat) * aNormal;

            gl_Position = uMVPMatrix * localPos;
            vWorldPos = vec3(uModelMatrix * localPos);
            vNormal = normalize(mat3(uModelMatrix) * localNorm);
        }
    """.trimIndent()

    private val fragmentShaderCode = """#version 300 es
        precision mediump float;

        uniform vec3 uBaseColor;
        uniform bool uHasTexture;
        uniform sampler2D uBaseColorTex;
        in vec3 vNormal;
        in vec3 vWorldPos;
        in vec2 vUv;

        out vec4 fragColor;

        void main() {
            // Color del modelo PBR (textura) o gris de escultura si el modelo no trae color
            vec3 albedo = uHasTexture ? texture(uBaseColorTex, vUv).rgb : uBaseColor;
            vec3 n = normalize(vNormal);
            vec3 viewDir = normalize(vec3(0.0, 1.08, 2.95) - vWorldPos);

            // Iluminación de estudio de 3 puntos (clave cálida + relleno frío + contorno)
            vec3 keyDir = normalize(vec3(1.8, 2.6, 2.4));
            vec3 fillDir = normalize(vec3(-2.0, 1.1, 1.6));
            vec3 rimDir = normalize(vec3(0.0, 1.8, -2.2));

            float keyDiff = max(dot(n, keyDir), 0.0);
            float fillDiff = max(dot(n, fillDir), 0.0);
            float hemi = n.y * 0.5 + 0.5;

            vec3 ambient = mix(vec3(0.18, 0.20, 0.25), vec3(0.34, 0.36, 0.40), hemi);
            vec3 diffuse = keyDiff * vec3(0.95, 0.93, 0.89)
                         + fillDiff * vec3(0.32, 0.38, 0.48);

            vec3 halfVec = normalize(keyDir + viewDir);
            float spec = pow(max(dot(n, halfVec), 0.0), 28.0) * 0.22;

            float rim = pow(1.0 - max(dot(n, viewDir), 0.0), 3.0) * max(dot(n, rimDir) * 0.5 + 0.5, 0.2) * 0.30;

            // La piel y la ropa con textura brillan menos que la escultura gris
            float specScale = uHasTexture ? 0.35 : 1.0;
            vec3 finalColor = (ambient + diffuse) * albedo + vec3(spec * specScale) + rim * vec3(0.75, 0.86, 1.0);
            fragColor = vec4(clamp(finalColor, 0.0, 1.0), 1.0);
        }
    """.trimIndent()

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        val startedAt = SystemClock.elapsedRealtime()
        firstFramePending = true
        appliedTransparency = null
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)

        val avatarData = try {
            Avatar3DAssetCache.getOrLoad(context)
        } catch (e: Exception) {
            Log.e("Avatar3DRenderer", "Error cargando el avatar, usando malla de respaldo", e)
            buildFallbackMeshData()
        }

        val meshReadyAt = SystemClock.elapsedRealtime()
        val vertexShader = loadShader(GLES30.GL_VERTEX_SHADER, vertexShaderCode)
        val fragmentShader = loadShader(GLES30.GL_FRAGMENT_SHADER, fragmentShaderCode)

        program = GLES30.glCreateProgram().also {
            GLES30.glAttachShader(it, vertexShader)
            GLES30.glAttachShader(it, fragmentShader)
            GLES30.glLinkProgram(it)
            val linkStatus = IntArray(1)
            GLES30.glGetProgramiv(it, GLES30.GL_LINK_STATUS, linkStatus, 0)
            if (linkStatus[0] == 0) {
                Log.e("Avatar3DRenderer", "Error enlazando programa GL: ${GLES30.glGetProgramInfoLog(it)}")
            }
        }

        uMVPMatrixHandle = GLES30.glGetUniformLocation(program, "uMVPMatrix")
        uModelMatrixHandle = GLES30.glGetUniformLocation(program, "uModelMatrix")
        uBoneMatricesHandle = GLES30.glGetUniformLocation(program, "uBoneMatrices")
        uBaseColorHandle = GLES30.glGetUniformLocation(program, "uBaseColor")
        uHasTextureHandle = GLES30.glGetUniformLocation(program, "uHasTexture")
        uBaseColorTexHandle = GLES30.glGetUniformLocation(program, "uBaseColorTex")

        val shadersReadyAt = SystemClock.elapsedRealtime()
        uploadMeshToGpu(avatarData)
        val finishedAt = SystemClock.elapsedRealtime()
        Log.d(
            "LsecAvatarTiming",
            "gpu_init transparent=$clearToTransparent mesh_ms=${meshReadyAt - startedAt} " +
                "shaders_ms=${shadersReadyAt - meshReadyAt} upload_ms=${finishedAt - shadersReadyAt}"
        )
        lastFrameNanos = System.nanoTime()
    }

    private fun uploadMeshToGpu(data: GlbAvatarData) {
        indexCount = data.indexCount
        indexGlType = data.indexGlType

        val vaos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        vaoId = vaos[0]
        GLES30.glGenBuffers(6, vboIds, 0)

        GLES30.glBindVertexArray(vaoId)

        // 0: Positions (vec3 float)
        val posBuf = data.toPositionBuffer()
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboIds[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.positions.size * 4, posBuf, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 12, 0)

        // 1: Normals (vec3 float)
        val normBuf = data.toNormalBuffer()
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboIds[1])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.normals.size * 4, normBuf, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 12, 0)

        // 2: Joint indices (uvec4 unsigned short)
        val jointBuf = data.toJointBuffer()
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboIds[2])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.jointIndices.size * 2, jointBuf, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribIPointer(2, 4, GLES30.GL_UNSIGNED_SHORT, 8, 0)

        // 3: Joint weights (vec4 float)
        val weightBuf = data.toWeightBuffer()
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboIds[3])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.jointWeights.size * 4, weightBuf, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 4, GLES30.GL_FLOAT, false, 16, 0)

        // 4: Index buffer
        val idxBuf = data.toIndexByteBuffer()
        val idxBytes = if (data.indicesInt != null) data.indicesInt.size * 4 else (data.indicesShort?.size ?: 0) * 2
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, vboIds[4])
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, idxBytes, idxBuf, GLES30.GL_STATIC_DRAW)

        // 5: Coordenadas de textura (vec2 float), si el modelo trae color
        val uvBuf = data.toUvBuffer()
        if (uvBuf != null) {
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboIds[5])
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.uvs!!.size * 4, uvBuf, GLES30.GL_STATIC_DRAW)
            GLES30.glEnableVertexAttribArray(4)
            GLES30.glVertexAttribPointer(4, 2, GLES30.GL_FLOAT, false, 8, 0)
        } else {
            GLES30.glDisableVertexAttribArray(4)
            GLES30.glVertexAttrib2f(4, 0f, 0f)
        }

        GLES30.glBindVertexArray(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)

        hasTexture = uvBuf != null && uploadBaseColorTexture(data.baseColorImage)
    }

    /** Decodifica la imagen de color del GLB y la sube como textura con mipmaps. */
    private fun uploadBaseColorTexture(imageBytes: ByteArray?): Boolean {
        if (imageBytes == null) return false
        val bitmap = try {
            BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
        } catch (e: OutOfMemoryError) {
            // Teléfonos con poca memoria: reintentar a la mitad de resolución
            BitmapFactory.decodeByteArray(
                imageBytes, 0, imageBytes.size,
                BitmapFactory.Options().apply { inSampleSize = 2 }
            )
        } ?: run {
            Log.e("Avatar3DRenderer", "No se pudo decodificar la textura del avatar")
            return false
        }

        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        textureId = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        // glTF usa el origen arriba a la izquierda, igual que el Bitmap: no hace falta voltear.
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        bitmap.recycle()
        return true
    }

    private fun buildFallbackMeshData(): GlbAvatarData {
        val mesh = Hand3DMesh()
        val vCount = mesh.vertexBuffer.capacity() / 3
        val pos = FloatArray(vCount * 3)
        val norm = FloatArray(vCount * 3)
        mesh.vertexBuffer.rewind()
        mesh.vertexBuffer.get(pos)
        mesh.normalBuffer.rewind()
        mesh.normalBuffer.get(norm)
        // Desplazar malla de respaldo hacia arriba para encuadrar igual que el torso
        for (i in 0 until vCount) {
            pos[i * 3 + 1] += 1.05f
        }
        val idx = ShortArray(mesh.indexCount)
        mesh.indexBuffer.rewind()
        mesh.indexBuffer.get(idx)

        val joints = ShortArray(vCount * 4)
        val weights = FloatArray(vCount * 4)
        for (i in 0 until vCount) {
            weights[i * 4] = 1f
        }
        return GlbAvatarData(
            positions = pos,
            normals = norm,
            jointIndices = joints,
            jointWeights = weights,
            indicesInt = null,
            indicesShort = idx,
            indexCount = mesh.indexCount,
            indexGlType = GLES30.GL_UNSIGNED_SHORT
        )
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        val safeHeight = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, width, safeHeight)
        val aspect = width.toFloat() / safeHeight.toFloat()
        Matrix.perspectiveM(projectionMatrix, 0, 42f, aspect, 0.25f, 25f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val transparent = clearToTransparent
        if (appliedTransparency != transparent) {
            if (transparent) {
                GLES30.glClearColor(0f, 0f, 0f, 0f)
            } else {
                GLES30.glClearColor(0.125f, 0.161f, 0.263f, 1.0f)
            }
            appliedTransparency = transparent
        }
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glUseProgram(program)

        val now = System.nanoTime()
        val dt = if (lastFrameNanos > 0L) ((now - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f) else 0.016f
        lastFrameNanos = now

        if (resetRequested) {
            animationTime = 0f
            resetRequested = false
        }

        if (isPlaying) {
            animationTime += dt * playbackSpeed
        }

        rig.evaluateSignAnimation(activeGloss, animationTime)

        Matrix.setLookAtM(
            viewMatrix, 0,
            // Distancia suficiente para que las manos en alto (p. ej. HOLA) queden dentro del cuadro
            0f, 1.08f, 2.95f / scale.coerceIn(0.5f, 2.5f),
            0f, 1.02f, 0f,
            0f, 1f, 0f
        )

        // Rotación orbital centrada en el torso (y = 1.15 m) + desplazamiento de anclaje
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, anchorX, anchorY + 1.15f, anchorZ)
        Matrix.rotateM(modelMatrix, 0, rotationX, 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, rotationY, 0f, 1f, 0f)
        Matrix.translateM(modelMatrix, 0, 0f, -1.15f, 0f)

        Matrix.multiplyMM(mvpMatrix, 0, viewMatrix, 0, modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, projectionMatrix, 0, mvpMatrix, 0)

        GLES30.glUniformMatrix4fv(uMVPMatrixHandle, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(uModelMatrixHandle, 1, false, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(uBoneMatricesHandle, Avatar3DRig.BONE_COUNT, false, rig.skinMatrices, 0)
        GLES30.glUniform3f(uBaseColorHandle, 0.80f, 0.83f, 0.88f)
        GLES30.glUniform1i(uHasTextureHandle, if (hasTexture) 1 else 0)
        if (hasTexture) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureId)
            GLES30.glUniform1i(uBaseColorTexHandle, 0)
        }

        GLES30.glBindVertexArray(vaoId)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, indexGlType, 0)
        if (firstFramePending) {
            firstFramePending = false
            onFirstFrame()
            Log.d("LsecAvatarTiming", "first_draw transparent=$clearToTransparent ms=${SystemClock.elapsedRealtime() - rendererCreatedAt}")
        }
        GLES30.glBindVertexArray(0)
    }

    private fun loadShader(type: Int, shaderCode: String): Int {
        return GLES30.glCreateShader(type).also { shader ->
            GLES30.glShaderSource(shader, shaderCode)
            GLES30.glCompileShader(shader)
            val compiled = IntArray(1)
            GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, compiled, 0)
            if (compiled[0] == 0) {
                Log.e("Avatar3DRenderer", "Error compilando shader: ${GLES30.glGetShaderInfoLog(shader)}")
            }
        }
    }
}

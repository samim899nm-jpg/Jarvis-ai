package com.example.avatar

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.model.AvatarAppearanceConfig
import com.example.model.AvatarQualityMode
import com.example.model.AvatarState
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class JarvisAvatarGlRenderer(
    private val context: Context
) : GLSurfaceView.Renderer {

    @Volatile var avatarState: AvatarState = AvatarState.IDLE
    @Volatile var lipSyncLevel: Float = 0f
    @Volatile var appearance: AvatarAppearanceConfig = AvatarAppearanceConfig()
    @Volatile var neonColorRgb: Triple<Float, Float, Float> = Triple(0.0f, 0.90f, 1.0f)

    // User camera interaction
    @Volatile var userYawDeg: Float = 0f
    @Volatile var userPitchDeg: Float = 0f
    @Volatile var zoomFactor: Float = 1.0f
    @Volatile private var greetPulseEndMs: Long = 0L

    private var program = 0
    private var vaoId = 0
    private var eboId = 0
    private var indexCount = 0

    private val modelMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val tempMatrix = FloatArray(16)

    // Uniform locations
    private var uMvpLoc = -1
    private var uModelLoc = -1
    private var uCameraPosLoc = -1
    private var uMorphWeightsLoc = -1
    private var uNeonColorLoc = -1
    private var uEyeColorLoc = -1
    private var uHairColorLoc = -1
    private var uSuitColorLoc = -1
    private var uHoloIntensityLoc = -1
    private var uTimeLoc = -1
    private var uQualityLoc = -1
    private var uScanProgressLoc = -1

    private var startNs = System.nanoTime()
    private var smoothedLip = 0f
    private var smoothedBlink = 0f
    private var smoothedSmile = 0.15f
    private var smoothedBrow = 0f
    private var nextBlinkAtSec = 2.6f

    fun triggerGreeting() {
        greetPulseEndMs = System.currentTimeMillis() + 1800L
    }

    fun resetCamera() {
        userYawDeg = 0f
        userPitchDeg = 0f
        zoomFactor = 1.0f
    }

    override fun onSurfaceCreated(unused: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0f, 0f, 0f, 0f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)

        program = buildProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        uMvpLoc = GLES30.glGetUniformLocation(program, "uMvp")
        uModelLoc = GLES30.glGetUniformLocation(program, "uModel")
        uCameraPosLoc = GLES30.glGetUniformLocation(program, "uCameraPos")
        uMorphWeightsLoc = GLES30.glGetUniformLocation(program, "uMorphWeights")
        uNeonColorLoc = GLES30.glGetUniformLocation(program, "uNeonColor")
        uEyeColorLoc = GLES30.glGetUniformLocation(program, "uEyeColor")
        uHairColorLoc = GLES30.glGetUniformLocation(program, "uHairColor")
        uSuitColorLoc = GLES30.glGetUniformLocation(program, "uSuitColor")
        uHoloIntensityLoc = GLES30.glGetUniformLocation(program, "uHoloIntensity")
        uTimeLoc = GLES30.glGetUniformLocation(program, "uTime")
        uQualityLoc = GLES30.glGetUniformLocation(program, "uQuality")
        uScanProgressLoc = GLES30.glGetUniformLocation(program, "uScanProgress")

        val mesh = GlbModelLoader.loadFromAssets(context)
        indexCount = mesh.indexCount
        uploadMeshToGpu(mesh)
    }

    override fun onSurfaceChanged(unused: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 34f, aspect, 0.2f, 20f)
    }

    override fun onDrawFrame(unused: GL10?) {
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        if (program == 0 || vaoId == 0) return

        val t = (System.nanoTime() - startNs) / 1_000_000_000f
        val nowMs = System.currentTimeMillis()
        val isGreeting = nowMs < greetPulseEndMs

        // Natural blinking every 3-4.5s
        if (t > nextBlinkAtSec) {
            nextBlinkAtSec = t + 3.2f + (sin(t * 7f) * 0.6f + 0.6f)
        }
        val blinkAge = nextBlinkAtSec - t
        val targetBlink = if (blinkAge in 0.0f..0.16f) sin((blinkAge / 0.16f) * Math.PI).toFloat() else 0f

        val targetLip = when (avatarState) {
            AvatarState.SPEAKING -> (lipSyncLevel * 0.95f).coerceIn(0.05f, 1f)
            AvatarState.LISTENING -> 0.04f
            else -> 0f
        }
        val targetSmile = when {
            isGreeting -> 0.85f
            avatarState == AvatarState.SUCCESS -> 0.82f
            avatarState == AvatarState.SPEAKING -> 0.35f + lipSyncLevel * 0.25f
            avatarState == AvatarState.ERROR -> -0.20f
            avatarState == AvatarState.THINKING -> 0.10f
            else -> 0.24f
        }
        val targetBrow = when {
            isGreeting -> 0.55f
            avatarState == AvatarState.LISTENING -> 0.45f
            avatarState == AvatarState.SPEAKING -> 0.20f + lipSyncLevel * 0.35f
            avatarState == AvatarState.THINKING -> 0.30f
            avatarState == AvatarState.ERROR -> -0.35f
            else -> 0.08f * sin(t * 0.7f)
        }

        smoothedLip += (targetLip - smoothedLip) * 0.35f
        smoothedBlink += (targetBlink - smoothedBlink) * 0.55f
        smoothedSmile += (targetSmile - smoothedSmile) * 0.14f
        smoothedBrow += (targetBrow - smoothedBrow) * 0.18f

        // State-driven head posture & natural breathing
        val breathY = sin(t * 1.55f) * 0.012f
        val stateYaw = when {
            isGreeting -> sin(t * 4.5f) * 7f
            avatarState == AvatarState.LISTENING -> 6f * sin(t * 1.1f)
            avatarState == AvatarState.THINKING -> 10f * sin(t * 0.75f)
            avatarState == AvatarState.VISION -> sin(t * 2.1f) * 14f
            avatarState == AvatarState.CODING -> -6f + sin(t * 0.6f) * 3f
            avatarState == AvatarState.SPEAKING -> sin(t * 2.2f) * 5f
            else -> sin(t * 0.55f) * 6f
        }
        val statePitch = when {
            isGreeting -> -5f
            avatarState == AvatarState.THINKING -> -7f
            avatarState == AvatarState.CODING -> 6f
            avatarState == AvatarState.SUCCESS -> sin(t * 6f) * 4f
            else -> sin(t * 0.85f) * 2.5f
        }
        val stateRoll = when (avatarState) {
            AvatarState.LISTENING -> 4.5f
            AvatarState.THINKING -> -3.5f
            else -> sin(t * 0.45f) * 1.8f
        }

        val camDist = (2.35f / zoomFactor.coerceIn(0.65f, 1.9f))
        val camX = 0f
        val camY = -0.05f
        Matrix.setLookAtM(viewMatrix, 0, camX, camY, camDist, 0f, -0.08f, 0f, 0f, 1f, 0f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, breathY - 0.04f, 0f)
        Matrix.rotateM(modelMatrix, 0, (userYawDeg + stateYaw).coerceIn(-65f, 65f), 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, (userPitchDeg + statePitch).coerceIn(-25f, 25f), 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, stateRoll, 0f, 0f, 1f)

        Matrix.multiplyMM(tempMatrix, 0, viewMatrix, 0, modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, tempMatrix, 0)

        GLES30.glUseProgram(program)
        GLES30.glUniformMatrix4fv(uMvpLoc, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(uModelLoc, 1, false, modelMatrix, 0)
        GLES30.glUniform3f(uCameraPosLoc, camX, camY, camDist)
        GLES30.glUniform4f(uMorphWeightsLoc, smoothedLip, smoothedBlink, smoothedSmile, smoothedBrow)

        val (nr, ng, nb) = neonColorRgb
        val holo = when (avatarState) {
            AvatarState.OFFLINE -> appearance.hologramIntensity * 0.25f
            AvatarState.VISION -> (appearance.hologramIntensity * 1.25f).coerceAtMost(1.2f)
            AvatarState.LISTENING, AvatarState.SPEAKING -> (appearance.hologramIntensity * 1.1f).coerceAtMost(1.2f)
            else -> appearance.hologramIntensity
        }
        GLES30.glUniform3f(uNeonColorLoc, nr, ng, nb)
        val eye = appearance.eyeColor.rgb
        GLES30.glUniform3f(uEyeColorLoc, eye.first, eye.second, eye.third)
        val hair = appearance.hairTint.rgb
        GLES30.glUniform3f(uHairColorLoc, hair.first, hair.second, hair.third)
        val suit = appearance.outfitStyle.tintRgb
        GLES30.glUniform3f(uSuitColorLoc, suit.first, suit.second, suit.third)
        GLES30.glUniform1f(uHoloIntensityLoc, holo)
        GLES30.glUniform1f(uTimeLoc, t)
        val qVal = when (appearance.qualityMode) {
            AvatarQualityMode.LOW -> 0f
            AvatarQualityMode.MEDIUM -> 1f
            AvatarQualityMode.HIGH -> 2f
        }
        GLES30.glUniform1f(uQualityLoc, qVal)
        val scanPos = if (avatarState == AvatarState.VISION) abs(sin(t * 2.2f)) * 1.2f - 0.6f else -99f
        GLES30.glUniform1f(uScanProgressLoc, scanPos)

        GLES30.glBindVertexArray(vaoId)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_INT, 0)
        GLES30.glBindVertexArray(0)
    }

    private fun uploadMeshToGpu(mesh: GlbAvatarMesh) {
        val vaoArr = IntArray(1)
        GLES30.glGenVertexArrays(1, vaoArr, 0)
        vaoId = vaoArr[0]
        GLES30.glBindVertexArray(vaoId)

        val vbos = IntArray(7)
        GLES30.glGenBuffers(7, vbos, 0)

        fun bindFloatAttr(vbo: Int, loc: Int, size: Int, buf: java.nio.FloatBuffer) {
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, buf.capacity() * 4, buf, GLES30.GL_STATIC_DRAW)
            GLES30.glEnableVertexAttribArray(loc)
            GLES30.glVertexAttribPointer(loc, size, GLES30.GL_FLOAT, false, 0, 0)
        }

        bindFloatAttr(vbos[0], 0, 3, mesh.positions)
        bindFloatAttr(vbos[1], 1, 3, mesh.normals)
        bindFloatAttr(vbos[2], 2, 4, mesh.colors)
        bindFloatAttr(vbos[3], 3, 3, mesh.morphJawOpen)
        bindFloatAttr(vbos[4], 4, 3, mesh.morphBlink)
        bindFloatAttr(vbos[5], 5, 3, mesh.morphSmile)
        bindFloatAttr(vbos[6], 6, 3, mesh.morphBrowUp)

        val eboArr = IntArray(1)
        GLES30.glGenBuffers(1, eboArr, 0)
        eboId = eboArr[0]
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, eboId)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, mesh.indices.capacity() * 4, mesh.indices, GLES30.GL_STATIC_DRAW)

        GLES30.glBindVertexArray(0)
    }

    private fun buildProgram(vs: String, fs: String): Int {
        val vShader = compileShader(GLES30.GL_VERTEX_SHADER, vs)
        val fShader = compileShader(GLES30.GL_FRAGMENT_SHADER, fs)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vShader)
        GLES30.glAttachShader(prog, fShader)
        GLES30.glLinkProgram(prog)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val s = GLES30.glCreateShader(type)
        GLES30.glShaderSource(s, src)
        GLES30.glCompileShader(s)
        return s
    }

    companion object {
        private const val VERTEX_SHADER = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec4 aColor;
layout(location = 3) in vec3 aMorphJaw;
layout(location = 4) in vec3 aMorphBlink;
layout(location = 5) in vec3 aMorphSmile;
layout(location = 6) in vec3 aMorphBrow;

uniform mat4 uMvp;
uniform mat4 uModel;
uniform vec4 uMorphWeights;

out vec3 vWorldPos;
out vec3 vWorldNormal;
out vec4 vColor;
out vec3 vLocalPos;

void main() {
    vec3 morphed = aPos
        + aMorphJaw * uMorphWeights.x
        + aMorphBlink * uMorphWeights.y
        + aMorphSmile * uMorphWeights.z
        + aMorphBrow * uMorphWeights.w;

    vec4 world = uModel * vec4(morphed, 1.0);
    vWorldPos = world.xyz;
    vWorldNormal = normalize(mat3(uModel) * aNormal);
    vColor = aColor;
    vLocalPos = morphed;
    gl_Position = uMvp * vec4(morphed, 1.0);
}
"""

        private const val FRAGMENT_SHADER = """#version 300 es
precision mediump float;

in vec3 vWorldPos;
in vec3 vWorldNormal;
in vec4 vColor;
in vec3 vLocalPos;

uniform vec3 uCameraPos;
uniform vec3 uNeonColor;
uniform vec3 uEyeColor;
uniform vec3 uHairColor;
uniform vec3 uSuitColor;
uniform float uHoloIntensity;
uniform float uTime;
uniform float uQuality;
uniform float uScanProgress;

out vec4 fragColor;

void main() {
    vec3 N = normalize(vWorldNormal);
    vec3 V = normalize(uCameraPos - vWorldPos);

    // Key, fill, and cyber rim light directions
    vec3 L1 = normalize(vec3(0.45, 0.72, 0.85));
    vec3 L2 = normalize(vec3(-0.75, 0.25, 0.45));

    float diff1 = max(dot(N, L1), 0.0);
    float diff2 = max(dot(N, L2), 0.0);
    float fresnel = pow(1.0 - max(dot(N, V), 0.0), 2.6);

    // Material classification from GLB vertex colors
    vec3 baseCol = vColor.rgb;
    float isCyanGlow = step(0.65, baseCol.b) * step(baseCol.r, 0.42);
    float isHair = step(baseCol.r, 0.22) * step(baseCol.g, 0.24) * step(baseCol.b, 0.34);
    float isSuit = step(vLocalPos.y, -0.34) * (1.0 - isCyanGlow);

    vec3 albedo = baseCol;
    albedo = mix(albedo, uHairColor * (0.7 + 0.5 * baseCol.b), isHair * 0.85);
    albedo = mix(albedo, uSuitColor * 0.48 + vec3(0.06, 0.08, 0.12), isSuit * 0.78);
    albedo = mix(albedo, mix(uEyeColor, uNeonColor, 0.35), isCyanGlow);

    vec3 lit = albedo * (0.28 + diff1 * 0.78 + diff2 * 0.32);

    // Subtle specular highlight for skin, eyes, and suit armor
    if (uQuality >= 1.0) {
        vec3 H = normalize(L1 + V);
        float specPow = mix(22.0, 64.0, isCyanGlow + isSuit * 0.5);
        float spec = pow(max(dot(N, H), 0.0), specPow);
        lit += vec3(0.95) * spec * mix(0.22, 0.65, isCyanGlow + isSuit * 0.4);
    }

    // Emissive cyber nodes / iris / collar rings
    lit += mix(uEyeColor, uNeonColor, 0.45) * isCyanGlow * (0.75 + 0.35 * uHoloIntensity);

    // Holographic rim + subtle scanlines
    float scan = 1.0;
    if (uQuality >= 1.5) {
        scan = 0.94 + 0.06 * sin(vLocalPos.y * 120.0 - uTime * 5.0);
    }
    vec3 rimGlow = uNeonColor * fresnel * (0.45 + uHoloIntensity * 0.95);
    vec3 finalCol = lit * scan + rimGlow;

    // Vision mode vertical laser sweep
    float scanBand = exp(-pow((vLocalPos.y - uScanProgress) * 18.0, 2.0));
    finalCol += uNeonColor * scanBand * 0.85;

    fragColor = vec4(clamp(finalCol, 0.0, 1.0), 1.0);
}
"""
    }
}

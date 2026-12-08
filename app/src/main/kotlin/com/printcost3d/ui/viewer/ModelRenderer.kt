package com.printcost3d.ui.viewer

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.printcost3d.core.mesh.Mesh
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Rendu OpenGL ES maison : modèle solide (éclairage + liseré holographique) ou filaire,
 * sol en grille, ombre portée douce. Shaders GLSL ES 1.00, compatibles ES 2 et ES 3.
 */
class ModelRenderer : GLSurfaceView.Renderer {

    @Volatile var yaw = 35f

    @Volatile var pitch = 22f

    @Volatile var zoom = 1f

    @Volatile var wireframe = false

    @Volatile var autoRotate = true

    @Volatile var color = floatArrayOf(0f, 0.9f, 1f)

    @Volatile var background = floatArrayOf(0.02f, 0.03f, 0.07f)

    @Volatile var gridColor = floatArrayOf(0f, 0.9f, 1f)

    @Volatile private var pendingMesh: Mesh? = null
    private var hasMesh = false

    private var solidProgram = 0
    private var lineProgram = 0
    private var shadowProgram = 0
    private var solidBuffer: FloatBuffer? = null
    private var solidCount = 0
    private var wireBuffer: FloatBuffer? = null
    private var wireCount = 0
    private var gridBuffer: FloatBuffer? = null
    private var gridCount = 0
    private val shadowQuad = floatBuffer(floatArrayOf(-1f, 0f, -1f, 1f, 0f, -1f, -1f, 0f, 1f, 1f, 0f, 1f))

    private val proj = FloatArray(16)
    private val view = FloatArray(16)
    private val model = FloatArray(16)
    private val mvp = FloatArray(16)
    private val tmp = FloatArray(16)
    private var aspect = 1f
    private var lastFrame = 0L
    private var footprint = 1f

    fun setMesh(mesh: Mesh?) {
        pendingMesh = mesh ?: Mesh.EMPTY
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        solidProgram = program(SOLID_VS, SOLID_FS)
        lineProgram = program(LINE_VS, LINE_FS)
        shadowProgram = program(SHADOW_VS, SHADOW_FS)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        buildGrid()
        // Le contexte a pu être recréé : on renvoie le maillage courant.
        if (hasMesh && pendingMesh == null) hasMesh = false
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        aspect = if (height > 0) width.toFloat() / height else 1f
    }

    override fun onDrawFrame(gl: GL10?) {
        pendingMesh?.let {
            upload(it)
            pendingMesh = null
        }
        val now = System.nanoTime()
        val dt = if (lastFrame == 0L) 0f else (now - lastFrame) / 1_000_000_000f
        lastFrame = now
        if (autoRotate) yaw = (yaw + dt * 14f) % 360f

        val bg = background
        GLES20.glClearColor(bg[0], bg[1], bg[2], 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        Matrix.perspectiveM(proj, 0, 35f, aspect, 0.05f, 50f)
        val dist = 3.2f / zoom.coerceIn(0.3f, 6f)
        Matrix.setLookAtM(view, 0, 0f, 0f, dist, 0f, 0f, 0f, 0f, 1f, 0f)
        Matrix.rotateM(view, 0, pitch, 1f, 0f, 0f)
        Matrix.rotateM(view, 0, yaw, 0f, 1f, 0f)
        Matrix.setIdentityM(model, 0)
        Matrix.multiplyMM(tmp, 0, view, 0, model, 0)
        Matrix.multiplyMM(mvp, 0, proj, 0, tmp, 0)

        drawGrid()
        drawShadow()
        if (!hasMesh) return
        if (wireframe) drawWire() else drawSolid()
    }

    private fun upload(mesh: Mesh) {
        val n = mesh.triangleCount
        if (n == 0) {
            hasMesh = false
            return
        }
        // Décimation de l'aperçu au-delà de 400 000 triangles (le calcul reste exact).
        val step = max(1, n / 400_000)
        val kept = n / step
        val p = mesh.positions
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var minZ = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        var maxZ = -Float.MAX_VALUE
        for (i in 0 until n * 3) {
            val x = p[i * 3]
            val y = p[i * 3 + 1]
            val z = p[i * 3 + 2]
            if (x < minX) minX = x
            if (y < minY) minY = y
            if (z < minZ) minZ = z
            if (x > maxX) maxX = x
            if (y > maxY) maxY = y
            if (z > maxZ) maxZ = z
        }
        val cx = (minX + maxX) / 2f
        val cy = (minY + maxY) / 2f
        val sx = maxX - minX
        val sy = maxY - minY
        val sz = maxZ - minZ
        val scale = 1.6f / max(max(sx, sy), max(sz, 1e-6f))
        footprint = max(sx, sy) * scale * 0.5f
        val heightOffset = sz * scale / 2f

        // Repère OpenGL : Y vers le haut. Le Z de l'imprimante devient Y.
        fun tx(x: Float) = (x - cx) * scale
        fun ty(z: Float) = (z - minZ) * scale - heightOffset
        fun tz(y: Float) = -(y - cy) * scale

        val solid = FloatArray(kept * 18)
        var o = 0
        var t = 0
        while (t < n && o + 18 <= solid.size) {
            val b = t * 9
            val ax = tx(p[b])
            val ay = ty(p[b + 2])
            val az = tz(p[b + 1])
            val bx = tx(p[b + 3])
            val by = ty(p[b + 5])
            val bz = tz(p[b + 4])
            val cxx = tx(p[b + 6])
            val cyy = ty(p[b + 8])
            val czz = tz(p[b + 7])
            val ux = bx - ax
            val uy = by - ay
            val uz = bz - az
            val vx = cxx - ax
            val vy = cyy - ay
            val vz = czz - az
            var nx = uy * vz - uz * vy
            var ny = uz * vx - ux * vz
            var nz = ux * vy - uy * vx
            val len = sqrt(nx * nx + ny * ny + nz * nz)
            if (len > 0f) {
                nx /= len
                ny /= len
                nz /= len
            }
            for ((x, y, z) in arrayOf(Triple(ax, ay, az), Triple(bx, by, bz), Triple(cxx, cyy, czz))) {
                solid[o++] = x
                solid[o++] = y
                solid[o++] = z
                solid[o++] = nx
                solid[o++] = ny
                solid[o++] = nz
            }
            t += step
        }
        solidCount = o / 6
        solidBuffer = floatBuffer(solid, o)

        // Filaire : 3 segments par triangle, limité à 150 000 triangles.
        val wireStep = max(1, solidCount / 3 / 150_000)
        val triCount = solidCount / 3
        val wire = FloatArray((triCount / wireStep + 1) * 18)
        var w = 0
        var k = 0
        while (k < triCount && w + 18 <= wire.size) {
            val base = k * 18
            val verts = arrayOf(0, 6, 6, 12, 12, 0)
            for (v in verts) {
                wire[w++] = solid[base + v]
                wire[w++] = solid[base + v + 1]
                wire[w++] = solid[base + v + 2]
            }
            k += wireStep
        }
        wireCount = w / 3
        wireBuffer = floatBuffer(wire, w)
        hasMesh = true
    }

    private fun drawSolid() {
        val buf = solidBuffer ?: return
        GLES20.glUseProgram(solidProgram)
        val pos = GLES20.glGetAttribLocation(solidProgram, "aPos")
        val nor = GLES20.glGetAttribLocation(solidProgram, "aNormal")
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(solidProgram, "uMvp"), 1, false, mvp, 0)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(solidProgram, "uView"), 1, false, view, 0)
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(solidProgram, "uColor"), 1, color, 0)
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(solidProgram, "uRim"), 1, gridColor, 0)
        buf.position(0)
        GLES20.glVertexAttribPointer(pos, 3, GLES20.GL_FLOAT, false, 24, buf)
        GLES20.glEnableVertexAttribArray(pos)
        buf.position(3)
        GLES20.glVertexAttribPointer(nor, 3, GLES20.GL_FLOAT, false, 24, buf)
        GLES20.glEnableVertexAttribArray(nor)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, solidCount)
        GLES20.glDisableVertexAttribArray(pos)
        GLES20.glDisableVertexAttribArray(nor)
    }

    private fun drawLines(buf: FloatBuffer, count: Int, rgb: FloatArray, alpha: Float) {
        GLES20.glUseProgram(lineProgram)
        val pos = GLES20.glGetAttribLocation(lineProgram, "aPos")
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(lineProgram, "uMvp"), 1, false, mvp, 0)
        GLES20.glUniform4f(GLES20.glGetUniformLocation(lineProgram, "uColor"), rgb[0], rgb[1], rgb[2], alpha)
        buf.position(0)
        GLES20.glVertexAttribPointer(pos, 3, GLES20.GL_FLOAT, false, 12, buf)
        GLES20.glEnableVertexAttribArray(pos)
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, count)
        GLES20.glDisableVertexAttribArray(pos)
    }

    private fun drawWire() {
        val buf = wireBuffer ?: return
        GLES20.glDepthMask(false)
        drawLines(buf, wireCount, color, 0.85f)
        GLES20.glDepthMask(true)
    }

    private fun drawGrid() {
        val buf = gridBuffer ?: return
        GLES20.glDepthMask(false)
        drawLines(buf, gridCount, gridColor, 0.22f)
        GLES20.glDepthMask(true)
    }

    private fun drawShadow() {
        if (!hasMesh) return
        GLES20.glUseProgram(shadowProgram)
        GLES20.glDepthMask(false)
        val pos = GLES20.glGetAttribLocation(shadowProgram, "aPos")
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(shadowProgram, "uMvp"), 1, false, mvp, 0)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(shadowProgram, "uScale"), footprint * 1.4f + 0.1f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(shadowProgram, "uFloor"), FLOOR_Y + 0.002f)
        shadowQuad.position(0)
        GLES20.glVertexAttribPointer(pos, 3, GLES20.GL_FLOAT, false, 12, shadowQuad)
        GLES20.glEnableVertexAttribArray(pos)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(pos)
        GLES20.glDepthMask(true)
    }

    private fun buildGrid() {
        val lines = mutableListOf<Float>()
        val half = 1.6f
        val steps = 16
        for (i in 0..steps) {
            val v = -half + 2 * half * i / steps
            lines += listOf(v, FLOOR_Y, -half, v, FLOOR_Y, half, -half, FLOOR_Y, v, half, FLOOR_Y, v)
        }
        gridCount = lines.size / 3
        gridBuffer = floatBuffer(lines.toFloatArray())
    }

    private fun program(vs: String, fs: String): Int {
        fun shader(type: Int, src: String): Int {
            val s = GLES20.glCreateShader(type)
            GLES20.glShaderSource(s, src)
            GLES20.glCompileShader(s)
            return s
        }
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, vs))
        GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, fs))
        GLES20.glLinkProgram(p)
        return p
    }

    companion object {
        const val FLOOR_Y = -0.82f

        fun floatBuffer(data: FloatArray, count: Int = data.size): FloatBuffer = ByteBuffer.allocateDirect(count * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(data, 0, count)
            position(0)
        }

        private const val SOLID_VS = """
            uniform mat4 uMvp;
            uniform mat4 uView;
            attribute vec3 aPos;
            attribute vec3 aNormal;
            varying vec3 vNormal;
            void main() {
                vNormal = normalize((uView * vec4(aNormal, 0.0)).xyz);
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """

        private const val SOLID_FS = """
            precision mediump float;
            uniform vec3 uColor;
            uniform vec3 uRim;
            varying vec3 vNormal;
            void main() {
                vec3 n = normalize(vNormal);
                if (!gl_FrontFacing) n = -n;
                vec3 light = normalize(vec3(0.4, 0.8, 0.6));
                float diff = max(dot(n, light), 0.0);
                float fill = max(dot(n, normalize(vec3(-0.6, -0.2, 0.4))), 0.0) * 0.25;
                float rim = pow(1.0 - abs(n.z), 2.5);
                // Les filaments très sombres restent lisibles : luminosité minimale de la teinte.
                float lum = dot(uColor, vec3(0.299, 0.587, 0.114));
                vec3 base = mix(uColor, vec3(0.42, 0.46, 0.55), clamp((0.32 - lum) / 0.32, 0.0, 1.0) * 0.6);
                vec3 col = base * (0.28 + 0.72 * diff + fill) + uRim * rim * 0.8;
                gl_FragColor = vec4(col, 1.0);
            }
        """

        private const val LINE_VS = """
            uniform mat4 uMvp;
            attribute vec3 aPos;
            void main() { gl_Position = uMvp * vec4(aPos, 1.0); }
        """

        private const val LINE_FS = """
            precision mediump float;
            uniform vec4 uColor;
            void main() { gl_FragColor = uColor; }
        """

        private const val SHADOW_VS = """
            uniform mat4 uMvp;
            uniform float uScale;
            uniform float uFloor;
            attribute vec3 aPos;
            varying vec2 vUv;
            void main() {
                vUv = aPos.xz;
                gl_Position = uMvp * vec4(aPos.x * uScale, uFloor, aPos.z * uScale, 1.0);
            }
        """

        private const val SHADOW_FS = """
            precision mediump float;
            varying vec2 vUv;
            void main() {
                float d = length(vUv);
                float a = smoothstep(1.0, 0.1, d) * 0.55;
                gl_FragColor = vec4(0.0, 0.0, 0.0, a);
            }
        """
    }
}

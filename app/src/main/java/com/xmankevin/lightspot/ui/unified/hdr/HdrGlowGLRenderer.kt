package com.xmankevin.lightspot.ui.unified.hdr

import android.content.Context
import android.graphics.ColorSpace
import android.opengl.GLES20.*
import android.opengl.Matrix
import android.os.Build
import androidx.annotation.RequiresApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
class HdrGlowGLRenderer(context: Context) {
    private var program = 0
    private var muMVPMatrixHandle = 0
    private var maPositionHandle = 0
    private var maTextureHandle = 0
    private var uResolutionHandle = 0
    private var uCenterHandle = 0
    private var uRadiusHandle = 0
    private var uPeakHandle = 0
    private var uAlphaHandle = 0
    private var uGlowColorHandle = 0
    private var uCornerRadiusHandle = 0
    private var uComponentRectHandle = 0
    private var uMotionHandle = 0
    private var uBreathHandle = 0
    private var uShapeAaHandle = 0
    private var uShapePeakSoftHandle = 0
    private var breathEpochNs = 0L

    private val mvpMatrix = FloatArray(16)
    private val orthoMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)
    private val mMatrix = FloatArray(16)
    private val vMatrix = FloatArray(16)

    private val triangleVertices: FloatBuffer =
        ByteBuffer.allocateDirect(triangleVerticesData.size * FLOAT_SIZE_BYTES)
            .order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(triangleVerticesData).position(0)
            }

    private val vertexShader: String = context.assets
        .open(FILE_VERTEX_SHADER).bufferedReader().use { it.readText() }
    private val fragmentShader: String = context.assets
        .open(FILE_FRAGMENT_SHADER).bufferedReader().use { it.readText() }

    private fun loadShader(shaderType: Int, source: String): Int {
        var shader = glCreateShader(shaderType)
        if (shader != 0) {
            glShaderSource(shader, source)
            glCompileShader(shader)
            val compiled = IntArray(1)
            glGetShaderiv(shader, GL_COMPILE_STATUS, compiled, 0)
            if (compiled[0] == 0) {
                android.util.Log.e("LightSpot/HdrGlowGL", "shader compile fail: ${glGetShaderInfoLog(shader)}")
                glDeleteShader(shader)
                shader = 0
            }
        }
        return shader
    }

    private fun createProgram(vs: String, fs: String): Int {
        val vsh = loadShader(GL_VERTEX_SHADER, vs)
        if (vsh == 0) return 0
        val fsh = loadShader(GL_FRAGMENT_SHADER, fs)
        if (fsh == 0) return 0
        var program = glCreateProgram()
        if (program == 0) return 0
        glAttachShader(program, vsh)
        glAttachShader(program, fsh)
        glLinkProgram(program)
        val linkStatus = IntArray(1)
        glGetProgramiv(program, GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] != GL_TRUE) {
            android.util.Log.e("LightSpot/HdrGlowGL", "link fail: ${glGetProgramInfoLog(program)}")
            glDeleteProgram(program)
            program = 0
        }
        return program
    }

    fun onContextCreated(@Suppress("UNUSED_PARAMETER") destColorSpace: ColorSpace) {
        program = createProgram(vertexShader, fragmentShader)
        if (program == 0) {
            android.util.Log.e("LightSpot/HdrGlowGL", "program creation failed")
            return
        }
        maPositionHandle = glGetAttribLocation(program, "aPosition")
        maTextureHandle = glGetAttribLocation(program, "aTextureCoord")
        muMVPMatrixHandle = glGetUniformLocation(program, "uMVPMatrix")
        uResolutionHandle = glGetUniformLocation(program, "uResolution")
        uCenterHandle = glGetUniformLocation(program, "uCenter")
        uRadiusHandle = glGetUniformLocation(program, "uRadius")
        uPeakHandle = glGetUniformLocation(program, "uPeak")
        uAlphaHandle = glGetUniformLocation(program, "uAlpha")
        uGlowColorHandle = glGetUniformLocation(program, "uGlowColor")
        uCornerRadiusHandle = glGetUniformLocation(program, "uCornerRadius")
        uComponentRectHandle = glGetUniformLocation(program, "uComponentRect")
        uMotionHandle = glGetUniformLocation(program, "uMotion")
        uBreathHandle = glGetUniformLocation(program, "uBreath")
        uShapeAaHandle = glGetUniformLocation(program, "uShapeAa")
        uShapePeakSoftHandle = glGetUniformLocation(program, "uShapePeakSoft")
        Matrix.setLookAtM(vMatrix, 0, 0f, 0f, -5f, 0f, 0f, 0f, 0f, 1.0f, 0.0f)
        android.util.Log.i("LightSpot/HdrGlowGL", "onContextCreated OK")
    }

    fun onContextDestroyed() {
        if (program != 0) glDeleteProgram(program)
        program = 0
    }

    fun onDrawFrame(
        width: Int,
        height: Int,
        colorR: Float, colorG: Float, colorB: Float, colorA: Float,
        radiusPx: Float, centerX: Float, centerY: Float,
        peak: Float, featherMul: Float,
        cornerRadius: Float,
        bufferWidth: Int, bufferHeight: Int,
        transform: FloatArray,
    ) {
        if (program == 0) return
        glViewport(0, 0, bufferWidth, bufferHeight)
        Matrix.orthoM(orthoMatrix, 0, 0f, bufferWidth.toFloat(), 0f, bufferHeight.toFloat(), -1f, 1f)
        Matrix.multiplyMM(projMatrix, 0, orthoMatrix, 0, transform, 0)
        glClearColor(0.0f, 0.0f, 0.0f, 0.0f)
        glClear(GL_DEPTH_BUFFER_BIT or GL_COLOR_BUFFER_BIT)
        glUseProgram(program)

        // uResolution / uCenter 用 Surface 逻辑尺寸与 Compose 本地 px（非 buffer 预旋转空间）
        glUniform2f(uResolutionHandle, width.toFloat(), height.toFloat())
        glUniform2f(uCenterHandle, centerX, centerY)
        glUniform1f(uRadiusHandle, radiusPx)
        glUniform1f(uPeakHandle, peak)
        glUniform1f(uAlphaHandle, colorA)
        glUniform3f(uGlowColorHandle, colorR, colorG, colorB)
        glUniform1f(uCornerRadiusHandle, cornerRadius)
        // 单光晕路径：SurfaceView 自身矩形作为组件矩形（向后兼容，实际不再调用）
        glUniform4f(uComponentRectHandle, 0f, 0f, width.toFloat(), height.toFloat())
        // 单光晕路径无运动信息：显式清零，避免沿用上一次 draw 残留的 uniform 导致凭空拖尾
        glUniform3f(uMotionHandle, 0f, 0f, 0f)
        glUniform1f(uBreathHandle, currentBreathSec())
        glUniform1f(uShapeAaHandle, GlowShapeMaskAaPx)
        glUniform1f(uShapePeakSoftHandle, GlowShapeHdrPeakSoftPx)

        drawQuad(transform, 0f, 0f, width.toFloat(), height.toFloat(), width.toFloat(), height.toFloat())
    }

    /**
     * 多光晕渲染：单 GL 上下文内循环 N 次 setUniforms + glDrawArrays。
     *
     * - 开 [GL_BLEND] + `glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)`（premultiplied），
     *   多光晕 additive 叠加与 per-component 视觉一致。
     * - 首帧 [glClear] 清底，后续光晕 blend 叠加。
     * - 帧时间预算：N≤10 时 ~1-3ms < 16ms（单测 [HdrGlowGLRendererMultiGlowTest] 锁）。
     */
    fun onDrawFrameMulti(
        width: Int,
        height: Int,
        points: List<GlowPointParams>,
        bufferWidth: Int,
        bufferHeight: Int,
        transform: FloatArray,
    ) {
        if (program == 0) return
        // 空列表：仍需清屏，否则上一帧光晕留在 SurfaceView 上造成冻结
        if (points.isEmpty()) {
            breathEpochNs = 0L
            glViewport(0, 0, bufferWidth, bufferHeight)
            glClearColor(0.0f, 0.0f, 0.0f, 0.0f)
            glClear(GL_DEPTH_BUFFER_BIT or GL_COLOR_BUFFER_BIT)
            return
        }
        glViewport(0, 0, bufferWidth, bufferHeight)
        Matrix.orthoM(orthoMatrix, 0, 0f, bufferWidth.toFloat(), 0f, bufferHeight.toFloat(), -1f, 1f)
        Matrix.multiplyMM(projMatrix, 0, orthoMatrix, 0, transform, 0)
        glClearColor(0.0f, 0.0f, 0.0f, 0.0f)
        glClear(GL_DEPTH_BUFFER_BIT or GL_COLOR_BUFFER_BIT)
        glEnable(GL_BLEND)
        glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
        glUseProgram(program)

        glUniform2f(uResolutionHandle, width.toFloat(), height.toFloat())
        // 全帧共用同一呼吸秒：指尖按住即使 glowPoints 不变，Surface 续绘也会推进绒毛微动
        glUniform1f(uBreathHandle, currentBreathSec())
        for (p in points) {
            glUniform2f(uCenterHandle, p.centerX, p.centerY)
            glUniform1f(uRadiusHandle, p.radiusPx)
            glUniform1f(uPeakHandle, p.peak)
            glUniform1f(uAlphaHandle, p.colorA)
            glUniform3f(uGlowColorHandle, p.colorR, p.colorG, p.colorB)
            glUniform1f(uCornerRadiusHandle, p.cornerRadiusPx)
            glUniform1f(uShapeAaHandle, p.shapeAaPx.coerceAtLeast(0.5f))
            glUniform1f(uShapePeakSoftHandle, p.shapePeakSoftPx.coerceAtLeast(0.5f))
            glUniform4f(
                uComponentRectHandle,
                p.componentLeft, p.componentTop,
                p.componentWidth, p.componentHeight,
            )
            // 逐点必设：uniform 是 program 级状态，不设会沿用上一个光点的值
            // （静止光点会继承前一个移动光点的拖尾）。无邻域即清零 ⇒ shader 走普通距离分支。
            val n = p.neighborhood
            if (n == null) {
                glUniform3f(uMotionHandle, 0f, 0f, 0f)
            } else {
                glUniform3f(uMotionHandle, n.motionDirX, n.motionDirY, n.motionStrength)
            }
            val influence = p.influenceRect()
            val left = influence.left.coerceIn(0f, width.toFloat())
            val top = influence.top.coerceIn(0f, height.toFloat())
            val right = influence.right.coerceIn(0f, width.toFloat())
            val bottom = influence.bottom.coerceIn(0f, height.toFloat())
            val quadW = (right - left).coerceAtLeast(1f)
            val quadH = (bottom - top).coerceAtLeast(1f)
            drawQuad(transform, left, top, quadW, quadH, width.toFloat(), height.toFloat())
        }
        glDisable(GL_BLEND)
    }

    private fun currentBreathSec(): Float {
        val now = System.nanoTime()
        if (breathEpochNs == 0L) breathEpochNs = now
        return ((now - breathEpochNs).toDouble() / 1_000_000_000.0).toFloat()
    }

    /**
     * 只画光点影响矩形（D18）。UV 仍按全窗口映射，使 `vTextureCoord * uResolution` 等于窗口坐标。
     */
    private fun drawQuad(
        transform: FloatArray,
        left: Float,
        top: Float,
        quadW: Float,
        quadH: Float,
        surfaceW: Float,
        surfaceH: Float,
    ) {
        val sw = surfaceW.coerceAtLeast(1f)
        val sh = surfaceH.coerceAtLeast(1f)
        val u0 = left / sw
        val v0 = top / sh
        val u1 = (left + quadW) / sw
        val v1 = (top + quadH) / sh
        triangleVertices.position(0)
        triangleVertices.put(
            floatArrayOf(
                0f, 0f, .5f, u0, v0,
                0f, 1f, .5f, u0, v1,
                1f, 0f, .5f, u1, v0,
                1f, 1f, .5f, u1, v1,
                0f, 1f, .5f, u0, v1,
                1f, 0f, .5f, u1, v0,
            ),
        )
        triangleVertices.position(0)

        triangleVertices.position(TRIANGLE_VERTICES_DATA_POS_OFFSET)
        glVertexAttribPointer(maPositionHandle, 3, GL_FLOAT, false, TRIANGLE_VERTICES_DATA_STRIDE_BYTES, triangleVertices)
        triangleVertices.position(TRIANGLE_VERTICES_DATA_UV_OFFSET)
        glEnableVertexAttribArray(maPositionHandle)
        glVertexAttribPointer(maTextureHandle, 2, GL_FLOAT, false, TRIANGLE_VERTICES_DATA_STRIDE_BYTES, triangleVertices)
        glEnableVertexAttribArray(maTextureHandle)

        Matrix.setIdentityM(mMatrix, 0)
        Matrix.translateM(mMatrix, 0, left, top, 0f)
        Matrix.scaleM(mvpMatrix, 0, mMatrix, 0, quadW, quadH, 1f)
        Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, mvpMatrix, 0)
        glUniformMatrix4fv(muMVPMatrixHandle, 1, false, mvpMatrix, 0)
        glDrawArrays(GL_TRIANGLES, 0, 6)
    }

    companion object {
        private const val FILE_VERTEX_SHADER = "shaders/vs_uhdr_texture_sampling.vert"
        private const val FILE_FRAGMENT_SHADER = "shaders/fs_hdr_glow.frag"
        private const val FLOAT_SIZE_BYTES = 4
        private const val TRIANGLE_VERTICES_DATA_STRIDE_BYTES = 5 * FLOAT_SIZE_BYTES
        private const val TRIANGLE_VERTICES_DATA_POS_OFFSET = 0
        private const val TRIANGLE_VERTICES_DATA_UV_OFFSET = 3
        private val triangleVerticesData = floatArrayOf(
            0f, 0f, .5f, 0f, 0f,
            0f, 1f, .5f, 0f, 1f,
            1f, 0f, .5f, 1f, 0f,
            1f, 1f, .5f, 1f, 1f,
            0f, 1f, .5f, 0f, 1f,
            1f, 0f, .5f, 1f, 0f,
        )
    }
}

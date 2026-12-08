package com.printcost3d.ui.viewer

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.graphics.PixelFormat
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import com.printcost3d.core.mesh.Mesh

/** Vue OpenGL avec gestes : glisser pour tourner, pincer pour zoomer. */
@SuppressLint("ViewConstructor")
class ModelGlView(context: Context) : GLSurfaceView(context) {
    val renderer = ModelRenderer()
    private var lastX = 0f
    private var lastY = 0f
    private var autoRotateWanted = true
    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                renderer.zoom = (renderer.zoom * detector.scaleFactor).coerceIn(0.3f, 6f)
                return true
            }
        }
    )

    init {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val es3 = am.deviceConfigurationInfo.reqGlEsVersion >= 0x30000
        setEGLContextClientVersion(if (es3) 3 else 2)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        holder.setFormat(PixelFormat.RGBA_8888)
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun setAutoRotate(enabled: Boolean) {
        autoRotateWanted = enabled
        renderer.autoRotate = enabled
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                lastX = event.x
                lastY = event.y
                renderer.autoRotate = false
            }
            MotionEvent.ACTION_MOVE -> if (!scaleDetector.isInProgress && event.pointerCount == 1) {
                val dx = event.x - lastX
                val dy = event.y - lastY
                renderer.yaw += dx * 0.4f
                renderer.pitch = (renderer.pitch + dy * 0.3f).coerceIn(-85f, 85f)
                lastX = event.x
                lastY = event.y
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                renderer.autoRotate = autoRotateWanted
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val idx = if (event.actionIndex == 0) 1 else 0
                lastX = event.getX(idx)
                lastY = event.getY(idx)
            }
        }
        return true
    }
}

private fun Color.rgb() = floatArrayOf(red, green, blue)

@Composable
fun ModelViewer(
    mesh: Mesh?,
    color: Color,
    accent: Color,
    background: Color,
    wireframe: Boolean,
    autoRotate: Boolean,
    description: String,
    modifier: Modifier = Modifier
) {
    val holder = remember { arrayOfNulls<ModelGlView>(1) }
    AndroidView(
        factory = { ctx -> ModelGlView(ctx).also { holder[0] = it } },
        update = { view ->
            view.renderer.color = color.rgb()
            view.renderer.gridColor = accent.rgb()
            view.renderer.background = background.rgb()
            view.renderer.wireframe = wireframe
            view.setAutoRotate(autoRotate)
        },
        modifier = modifier.semantics { contentDescription = description }
    )
    DisposableEffect(mesh) {
        holder[0]?.renderer?.setMesh(mesh)
        onDispose { }
    }
    DisposableEffect(Unit) {
        onDispose {
            holder[0]?.onPause()
            holder[0] = null
        }
    }
}

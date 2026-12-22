package com.example.avatar3d

import android.annotation.SuppressLint
import android.opengl.GLSurfaceView
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Clean, Roblox-faithful OpenGL ES 2.0 3D Avatar viewport.
 * Supports 1-finger drag orbit 360°, pinch zoom, double-tap reset,
 * and automatic GL resource cleanup on exit.
 */
@SuppressLint("ClickableViewAccessibility")
@Composable
fun Avatar3DViewport(
    model: ParsedAvatarModel,
    modifier: Modifier = Modifier,
    stageBackground: Color? = null,
    shape: Shape = RectangleShape,
    badgeText: String? = null,
    animationState: AnimationState = AnimationState.IDLE,
    isAnimationPlaying: Boolean = true,
    actionSequence: RbxKeyframeSequence? = null,
    actionTriggerToken: Int = 0,
    onAnimationStateInfo: ((String?) -> Unit)? = null,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val bgColor = stageBackground ?: MaterialTheme.colorScheme.surfaceContainerLow

    val renderer = remember {
        Avatar3DRenderer(bgColor.red, bgColor.green, bgColor.blue)
    }

    LaunchedEffect(bgColor) {
        renderer.setBackgroundColor(bgColor.red, bgColor.green, bgColor.blue)
    }

    LaunchedEffect(model) {
        renderer.submitModel(model)
    }

    LaunchedEffect(animationState, isAnimationPlaying) {
        renderer.setAnimation(animationState, isAnimationPlaying)
    }

    LaunchedEffect(actionSequence, actionTriggerToken) {
        if (actionTriggerToken > 0) {
            renderer.playActionSequence(actionSequence, actionTriggerToken)
        }
    }

    LaunchedEffect(onAnimationStateInfo) {
        renderer.onAnimationStateInfo = onAnimationStateInfo
    }

    val glView = remember {
        GLSurfaceView(context).apply {
            setEGLContextClientVersion(2)
            preserveEGLContextOnPause = true
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY

            var lastX = 0f
            var lastY = 0f

            val scaleDetector = ScaleGestureDetector(
                context,
                object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    override fun onScale(detector: ScaleGestureDetector): Boolean {
                        renderer.zoomFactor = (renderer.zoomFactor * detector.scaleFactor)
                            .coerceIn(0.55f, 2.2f)
                        return true
                    }
                },
            )

            val tapDetector = GestureDetector(
                context,
                object : GestureDetector.SimpleOnGestureListener() {
                    override fun onDoubleTap(e: MotionEvent): Boolean {
                        renderer.resetCamera()
                        return true
                    }
                },
            )

            setOnTouchListener { _, event ->
                parent?.requestDisallowInterceptTouchEvent(true)
                scaleDetector.onTouchEvent(event)
                tapDetector.onTouchEvent(event)
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        lastX = event.x
                        lastY = event.y
                        renderer.markUserInteracted()
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (event.pointerCount == 1 && !scaleDetector.isInProgress) {
                            val dx = event.x - lastX
                            val dy = event.y - lastY
                            renderer.yawDegrees += dx * 0.48f
                            renderer.pitchDegrees = (renderer.pitchDegrees + dy * 0.35f)
                                .coerceIn(-38f, 48f)
                            lastX = event.x
                            lastY = event.y
                        }
                    }
                }
                true
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glView.onResume()
                Lifecycle.Event.ON_PAUSE -> glView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glView.queueEvent { renderer.releaseResources() }
            glView.onPause()
        }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(bgColor),
    ) {
        AndroidView(
            factory = { glView },
            modifier = Modifier.fillMaxSize(),
        )
        if (!badgeText.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                )
            }
        }
    }
}

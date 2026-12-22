package com.example.world3d

import android.annotation.SuppressLint
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.avatar3d.OfficialAnimPreset
import com.example.avatar3d.RobloxOfficialAnimations
import com.example.data.model.AvatarType
import com.example.ui.components.RuBloxLogo
import com.example.ui.viewmodel.RuBloxWorldSession
import kotlin.math.hypot

/**
 * RuBlox's own self-contained interactive 3D world screen (never connects to or launches official Roblox).
 * Features OpenGL ES 2.0 3D scene rendering, virtual analog thumbstick, jump button, multi-touch
 * orbit camera + pinch zoom, Respawn, R6/R15 switch, and live `rbxassetid://` Animator emotes.
 */
@SuppressLint("ClickableViewAccessibility")
@Composable
fun RuBloxWorldScreen(
    session: RuBloxWorldSession,
    onPlayPresetEmote: (OfficialAnimPreset) -> Unit,
    onLoadCustomRbxAsset: (String) -> Unit,
    onStopEmote: () -> Unit,
    onSwitchRigType: (AvatarType) -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onExit)

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val rigType = session.rigModel.articulatedRig?.rigType ?: AvatarType.R15
    val presets = remember(rigType) { RobloxOfficialAnimations.presetsForRig(rigType) }

    var showMenuDialog by remember { mutableStateOf(false) }
    var showRbxAssetDialog by remember { mutableStateOf(false) }
    var customRbxInput by remember { mutableStateOf("507770239") }

    var liveStateLabel by remember { mutableStateOf("Idle") }
    var liveAnimId by remember { mutableStateOf<String?>(null) }

    val renderer = remember {
        RuBloxWorldRenderer(session.worldScene, session.rigModel).apply {
            onHudUpdate = { st, animId, _ ->
                liveStateLabel = st
                liveAnimId = animId
            }
        }
    }

    LaunchedEffect(session.worldScene) {
        renderer.submitScene(session.worldScene)
    }

    LaunchedEffect(session.rigModel) {
        renderer.submitAvatarModel(session.rigModel)
    }

    LaunchedEffect(session.customEmoteSequence, session.emoteTriggerToken) {
        if (session.emoteTriggerToken > 0) {
            renderer.triggerEmote(session.customEmoteSequence, session.emoteTriggerToken)
        }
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
                        renderer.cameraDistance = (renderer.cameraDistance / detector.scaleFactor)
                            .coerceIn(5.5f, 36f)
                        return true
                    }
                },
            )

            setOnTouchListener { _, event ->
                scaleDetector.onTouchEvent(event)
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        lastX = event.x
                        lastY = event.y
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (event.pointerCount == 1 && !scaleDetector.isInProgress) {
                            val dx = event.x - lastX
                            val dy = event.y - lastY
                            renderer.cameraYawDeg -= dx * 0.42f
                            renderer.cameraPitchDeg = (renderer.cameraPitchDeg + dy * 0.28f)
                                .coerceIn(-18f, 68f)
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
            .fillMaxSize()
            .background(Color(0xFF151922))
            .testTag("rublox_world_screen"),
    ) {
        AndroidView(
            factory = { glView },
            modifier = Modifier.fillMaxSize(),
        )

        // Top HUD bar (Roblox TopBar style with RuBlox orange menu button)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .safeDrawingPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.62f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    IconButton(
                        onClick = { showMenuDialog = true },
                        modifier = Modifier.testTag("world_menu_btn"),
                    ) {
                        RuBloxLogo(size = 24.dp)
                    }
                }

                Surface(
                    color = Color.Black.copy(alpha = 0.56f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f, fill = false),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text(
                            text = session.game.name,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "$rigType • $liveStateLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFFF8C42),
                                maxLines = 1,
                            )
                            liveAnimId?.let { animUri ->
                                Text(
                                    text = animUri,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    color = Color.Black.copy(alpha = 0.62f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    IconButton(
                        onClick = { renderer.requestRespawn() },
                        modifier = Modifier.testTag("world_respawn_btn"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = stringResource(R.string.world_respawn),
                            tint = Color.White,
                        )
                    }
                }
                Surface(
                    color = Color.Black.copy(alpha = 0.62f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    IconButton(
                        onClick = onExit,
                        modifier = Modifier.testTag("world_exit_btn"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.world_exit),
                            tint = Color.White,
                        )
                    }
                }
            }
        }

        if (session.isLoadingWorld) {
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .safeDrawingPadding()
                    .padding(top = 66.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = stringResource(R.string.world_loading_scene),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
            }
        }

        // Emote & rbxassetid strip above Jump button
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .safeDrawingPadding()
                .padding(end = 18.dp, bottom = 18.dp),
        ) {
            session.emoteError?.let { err ->
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFFF8A80),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(horizontal = 2.dp),
            ) {
                items(presets, key = { it.rbxAssetId }) { preset ->
                    Surface(
                        color = Color.Black.copy(alpha = 0.62f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { onPlayPresetEmote(preset) }
                            .testTag("world_emote_${preset.label}"),
                    ) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.90f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { showRbxAssetDialog = true }
                            .testTag("world_rbx_anim_btn"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Outlined.Animation, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "rbxassetid://",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                            )
                        }
                    }
                }
                if (session.customEmoteSequence != null) {
                    item {
                        Surface(
                            color = Color.Black.copy(alpha = 0.62f),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    onStopEmote()
                                    renderer.triggerEmote(null, session.emoteTriggerToken + 1)
                                },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Stop,
                                contentDescription = "Parar emote",
                                tint = Color.White,
                                modifier = Modifier.padding(8.dp).size(18.dp),
                            )
                        }
                    }
                }
            }

            // Roblox-style circular Jump button (68.dp touch target)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.54f))
                    .border(2.dp, Color.White.copy(alpha = 0.38f), CircleShape)
                    .clickable { renderer.requestJump() }
                    .testTag("world_jump_btn"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.ArrowUpward,
                    contentDescription = stringResource(R.string.world_jump),
                    tint = Color.White,
                    modifier = Modifier.size(30.dp),
                )
            }
        }

        // Bottom-left Roblox-style virtual analog thumbstick
        VirtualThumbstick(
            onMoveChanged = { mx, my ->
                renderer.inputMoveX = mx
                renderer.inputMoveY = my
            },
            modifier = Modifier
                .align(Alignment.BottomStart)
                .safeDrawingPadding()
                .padding(start = 20.dp, bottom = 20.dp),
        )
    }

    if (showMenuDialog) {
        val accCount = session.rigModel.articulatedRig?.accessories?.size ?: 0
        val realCount = session.rigModel.articulatedRig?.realMeshAssetIds?.size ?: 0
        AlertDialog(
            onDismissRequest = { showMenuDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Menu, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(session.game.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = session.worldScene.summaryLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Avatar $rigType • $accCount acessório(s) ($realCount malha(s) 3D real)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    HorizontalDivider(thickness = 0.5.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { onSwitchRigType(AvatarType.R6) },
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Text("R6", fontWeight = if (rigType == AvatarType.R6) FontWeight.Bold else FontWeight.Normal)
                        }
                        OutlinedButton(
                            onClick = { onSwitchRigType(AvatarType.R15) },
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Text("R15", fontWeight = if (rigType == AvatarType.R15) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            renderer.requestRespawn()
                            showMenuDialog = false
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Text(stringResource(R.string.world_respawn))
                    }
                    Button(
                        onClick = {
                            showMenuDialog = false
                            onExit()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Text(stringResource(R.string.world_exit))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMenuDialog = false }) {
                    Text(stringResource(R.string.btn_close))
                }
            },
        )
    }

    if (showRbxAssetDialog) {
        AlertDialog(
            onDismissRequest = { showRbxAssetDialog = false },
            title = { Text(stringResource(R.string.animator_rbx_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.animator_rbx_dialog_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = customRbxInput,
                        onValueChange = { customRbxInput = it },
                        label = { Text("ID ou rbxassetid://") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onLoadCustomRbxAsset(customRbxInput)
                        showRbxAssetDialog = false
                    },
                ) {
                    Text(stringResource(R.string.animator_rbx_apply))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRbxAssetDialog = false }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            },
        )
    }
}

@Composable
private fun VirtualThumbstick(
    onMoveChanged: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var knobX by remember { mutableFloatStateOf(0f) }
    var knobY by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .size(134.dp)
            .clip(CircleShape)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = {
                        knobX = 0f
                        knobY = 0f
                        onMoveChanged(0f, 0f)
                    },
                    onDragCancel = {
                        knobX = 0f
                        knobY = 0f
                        onMoveChanged(0f, 0f)
                    },
                ) { change, dragAmount ->
                    change.consume()
                    val maxRadius = size.width * 0.34f
                    val nextX = knobX + dragAmount.x
                    val nextY = knobY + dragAmount.y
                    val dist = hypot(nextX, nextY)
                    if (dist > maxRadius && dist > 1e-4f) {
                        knobX = nextX * (maxRadius / dist)
                        knobY = nextY * (maxRadius / dist)
                    } else {
                        knobX = nextX
                        knobY = nextY
                    }
                    // Invert Y so dragging up on screen moves forward (+1)
                    onMoveChanged(
                        (knobX / maxRadius).coerceIn(-1f, 1f),
                        (-knobY / maxRadius).coerceIn(-1f, 1f),
                    )
                }
            }
            .testTag("world_thumbstick"),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.5f, size.height * 0.5f)
            val outerR = size.minDimension * 0.44f
            val innerR = size.minDimension * 0.19f
            drawCircle(
                color = Color.Black.copy(alpha = 0.42f),
                radius = outerR,
                center = center,
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.25f),
                radius = outerR,
                center = center,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.72f),
                radius = innerR,
                center = Offset(center.x + knobX, center.y + knobY),
            )
        }
    }
}

package com.example.ui

import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AudioInputDevice
import com.example.domain.AudioOutputDevice
import com.example.domain.AudioOutputType
import com.example.domain.RoutingEngineMode
import com.example.domain.RoutingSnapshot
import com.example.ui.components.NintendoPixelIcons
import com.example.ui.components.PixelSprite
import com.example.ui.theme.ExpressiveMotion
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun MicLockScreen(
    uiState: MicLockUiState,
    snackbarHostState: SnackbarHostState,
    onHeroToggleClick: () -> Unit,
    onEngineChipClick: () -> Unit,
    onOpenMicPicker: () -> Unit,
    onOpenSpeakerPicker: () -> Unit,
    onDismissDevicePicker: () -> Unit,
    onSelectInput: (AudioInputDevice) -> Unit,
    onSelectOutput: (AudioOutputDevice) -> Unit,
    onDismissSetupSheet: () -> Unit,
    onAuthorizeShizuku: () -> Unit,
    onReconnectShizuku: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onRequestNotificationsPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val routing = uiState.routing
    val haptics = LocalHapticFeedback.current
    val animationsEnabled = rememberAnimationsEnabled()

    val toggleWithHaptics: () -> Unit = {
        haptics.performHapticFeedback(
            if (routing.isEnabled) HapticFeedbackType.TextHandleMove else HapticFeedbackType.LongPress,
        )
        onHeroToggleClick()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(bottom = 12.dp),
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(18.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    actionColor = MaterialTheme.colorScheme.primary,
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // Whisper-subtle matte micro-dot grain on the anodized surface
            MatteBackdropTexture(
                dotColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f),
                modifier = Modifier.fillMaxSize(),
            )

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                val isWideLandscape = maxWidth >= 600.dp && maxHeight < 500.dp
                val isCompactHeight = maxHeight < 640.dp
                val landscapeTrackHeight = (maxHeight - 84.dp).coerceIn(196.dp, 300.dp)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 520.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    TopInstrumentBar(
                        routing = routing,
                        onEngineChipClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onEngineChipClick()
                        },
                    )

                    if (isWideLandscape) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                        ) {
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.Center,
                            ) {
                                VerticalHardwareLatch(
                                    routing = routing,
                                    trackWidth = 196.dp,
                                    trackHeight = landscapeTrackHeight,
                                    isCompact = true,
                                    animationsEnabled = animationsEnabled,
                                    onToggle = toggleWithHaptics,
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                SeparatedDevicePickers(
                                    routing = routing,
                                    onOpenMicPicker = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenMicPicker()
                                    },
                                    onOpenSpeakerPicker = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenSpeakerPicker()
                                    },
                                )
                            }
                        }
                    } else {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(vertical = if (isCompactHeight) 8.dp else 18.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            val latchWidth = (maxWidth * 0.64f).coerceIn(188.dp, 248.dp)
                            val latchHeight = (maxHeight * 0.86f).coerceIn(184.dp, 408.dp)

                            VerticalHardwareLatch(
                                routing = routing,
                                trackWidth = latchWidth,
                                trackHeight = latchHeight,
                                isCompact = latchHeight < 280.dp,
                                animationsEnabled = animationsEnabled,
                                onToggle = toggleWithHaptics,
                            )
                        }

                        SeparatedDevicePickers(
                            routing = routing,
                            onOpenMicPicker = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenMicPicker()
                            },
                            onOpenSpeakerPicker = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenSpeakerPicker()
                            },
                            modifier = Modifier.padding(bottom = if (isCompactHeight) 4.dp else 12.dp),
                        )
                    }
                }
            }
        }
    }

    if (uiState.isSetupSheetVisible) {
        SetupBottomSheet(
            shizukuStatus = routing.shizukuStatus,
            permissions = routing.permissions,
            onAuthorizeShizuku = onAuthorizeShizuku,
            onReconnectShizuku = onReconnectShizuku,
            onRequestMicPermission = onRequestMicPermission,
            onRequestBluetoothPermission = onRequestBluetoothPermission,
            onRequestNotificationsPermission = onRequestNotificationsPermission,
            onDismiss = onDismissSetupSheet,
        )
    }

    val activePicker = uiState.activePicker
    if (activePicker != null) {
        DevicePickerSheet(
            kind = activePicker,
            routing = routing,
            onSelectInput = onSelectInput,
            onSelectOutput = onSelectOutput,
            onDismiss = onDismissDevicePicker,
        )
    }
}

@Composable
private fun MatteBackdropTexture(
    dotColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val spacing = 26.dp.toPx()
        val radius = 0.85.dp.toPx()
        var y = spacing * 0.5f
        while (y < size.height) {
            var x = spacing * 0.5f
            while (x < size.width) {
                drawCircle(
                    color = dotColor,
                    radius = radius,
                    center = Offset(x, y),
                )
                x += spacing
            }
            y += spacing
        }
    }
}

@Composable
private fun TopInstrumentBar(
    routing: RoutingSnapshot,
    onEngineChipClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ledColor by animateColorAsState(
        targetValue = if (routing.isEnabled) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = ExpressiveMotion.effectsDefault(),
        label = "brandLedColor",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(ledColor),
            )
            Text(
                text = stringResource(R.string.brand_wordmark),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        EngineMattePill(
            routing = routing,
            onClick = onEngineChipClick,
        )
    }
}

@Composable
private fun EngineMattePill(
    routing: RoutingSnapshot,
    onClick: () -> Unit,
) {
    val isSetup = routing.isSetupAttentionNeeded
    val isShizuku = !isSetup && routing.preferredEnginePreview == RoutingEngineMode.SHIZUKU

    val label = when {
        isSetup -> stringResource(R.string.engine_setup)
        isShizuku -> stringResource(R.string.engine_shizuku)
        else -> stringResource(R.string.engine_standard)
    }

    val containerColor by animateColorAsState(
        targetValue = when {
            isSetup -> MaterialTheme.colorScheme.errorContainer
            routing.isEnabled && isShizuku -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = ExpressiveMotion.effectsDefault(),
        label = "enginePillBg",
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            isSetup -> MaterialTheme.colorScheme.onErrorContainer
            routing.isEnabled && isShizuku -> MaterialTheme.colorScheme.onPrimaryContainer
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = ExpressiveMotion.effectsDefault(),
        label = "enginePillFg",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isSetup -> MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
            routing.isEnabled && isShizuku -> MaterialTheme.colorScheme.primary.copy(alpha = 0.36f)
            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        },
        animationSpec = ExpressiveMotion.effectsDefault(),
        label = "enginePillBorder",
    )
    val dotColor by animateColorAsState(
        targetValue = when {
            isSetup -> MaterialTheme.colorScheme.error
            routing.isEnabled -> MaterialTheme.colorScheme.primary
            isShizuku -> MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
            else -> MaterialTheme.colorScheme.outline
        },
        animationSpec = ExpressiveMotion.effectsDefault(),
        label = "enginePillDot",
    )
    val cd = stringResource(R.string.engine_pill_cd, label)

    // Surface(onClick) preserves the 48dp accessible touch target while clipping the ripple strictly to the pill
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .semantics {
                role = Role.Button
                contentDescription = cd
            }
            .testTag("engine_status_chip"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            when {
                isSetup -> PixelSprite(
                    grid = NintendoPixelIcons.Alert,
                    tint = contentColor,
                    size = 11.dp,
                )
                isShizuku -> PixelSprite(
                    grid = NintendoPixelIcons.Bolt,
                    tint = dotColor,
                    size = 11.dp,
                )
                else -> Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

/**
 * Tactile matte vertical hardware slide-latch hero.
 * - Drag UP to lock the built-in phone mic (position 0f = top).
 * - Drag DOWN to unlock back to system default (position 1f = bottom).
 * - Tap anywhere on the chassis to smoothly latch/unlatch with spring physics.
 */
@Composable
private fun VerticalHardwareLatch(
    routing: RoutingSnapshot,
    trackWidth: Dp,
    trackHeight: Dp,
    isCompact: Boolean,
    animationsEnabled: Boolean,
    onToggle: () -> Unit,
) {
    val isLocked = routing.isEnabled
    val isTransitioning = routing.isTransitioning
    val latestIsLocked by rememberUpdatedState(isLocked)
    val latestOnToggle by rememberUpdatedState(onToggle)
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val bayPadding = if (isCompact) 9.dp else 11.dp
    val outerCorner = if (isCompact) 28.dp else 34.dp
    val thumbCorner = if (isCompact) 21.dp else 25.dp
    val innerHeight = (trackHeight - bayPadding * 2).coerceAtLeast(140.dp)
    val thumbHeight = (innerHeight * 0.52f).coerceIn(88.dp, 204.dp)
    val maxTravelDp = (innerHeight - thumbHeight).coerceAtLeast(1.dp)
    val maxTravelPx = with(density) { maxTravelDp.toPx() }

    // 0f = TOP (LOCKED), 1f = BOTTOM (IDLE)
    val latchProgress = remember { Animatable(if (isLocked) 0f else 1f) }
    var isDragging by remember { mutableStateOf(false) }
    var crossedMidpointDuringDrag by remember { mutableStateOf(false) }

    LaunchedEffect(isLocked, isDragging) {
        if (!isDragging) {
            val target = if (isLocked) 0f else 1f
            if (animationsEnabled) {
                latchProgress.animateTo(
                    targetValue = target,
                    animationSpec = ExpressiveMotion.spatialFast(),
                )
            } else {
                latchProgress.snapTo(target)
            }
        }
    }

    val liveLockedRatio = (1f - latchProgress.value).coerceIn(0f, 1f)

    val chassisBorderColor by animateColorAsState(
        targetValue = if (liveLockedRatio > 0.5f) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.52f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)
        },
        animationSpec = ExpressiveMotion.effectsDefault(),
        label = "chassisBorder",
    )

    val thumbTopColor by animateColorAsState(
        targetValue = if (liveLockedRatio > 0.5f) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        animationSpec = ExpressiveMotion.effectsDefault(),
        label = "thumbBgTop",
    )

    val thumbBottomColor by animateColorAsState(
        targetValue = if (liveLockedRatio > 0.5f) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.88f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = ExpressiveMotion.effectsDefault(),
        label = "thumbBgBottom",
    )

    val thumbContentColor by animateColorAsState(
        targetValue = if (liveLockedRatio > 0.5f) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = ExpressiveMotion.effectsDefault(),
        label = "thumbFg",
    )

    val thumbBorderColor by animateColorAsState(
        targetValue = if (liveLockedRatio > 0.5f) {
            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.18f)
        } else {
            MaterialTheme.colorScheme.outline.copy(alpha = 0.36f)
        },
        animationSpec = ExpressiveMotion.effectsDefault(),
        label = "thumbBorder",
    )

    val pulsePhase = if (isLocked && animationsEnabled) {
        val transition = rememberInfiniteTransition(label = "matrixPulse")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "phase",
        )
        phase
    } else {
        0f
    }

    val heroLabel = when {
        isTransitioning -> stringResource(R.string.hero_state_switching)
        isLocked -> stringResource(R.string.hero_state_locked)
        else -> stringResource(R.string.hero_state_default)
    }

    val toggleCd = if (isLocked) {
        stringResource(R.string.hero_toggle_cd_on)
    } else {
        stringResource(R.string.hero_toggle_cd_off)
    }

    val bayBrush = Brush.verticalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.72f),
            MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    )

    Box(
        modifier = Modifier
            .size(width = trackWidth, height = trackHeight)
            .clip(RoundedCornerShape(outerCorner))
            .background(bayBrush)
            .border(
                width = 1.25.dp,
                color = chassisBorderColor,
                shape = RoundedCornerShape(outerCorner),
            )
            .semantics(mergeDescendants = true) {
                role = Role.Switch
                contentDescription = toggleCd
                stateDescription = heroLabel
                onClick(label = toggleCd) {
                    latestOnToggle()
                    true
                }
            }
            .pointerInput(maxTravelPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var dragged = false
                    var dragSum = 0f
                    crossedMidpointDuringDrag = false

                    val dragStart = awaitVerticalTouchSlopOrCancellation(down.id) { change, overSlop ->
                        change.consume()
                        dragged = true
                        isDragging = true
                        dragSum += overSlop
                        val nextProgress = (latchProgress.value + (overSlop / maxTravelPx))
                            .coerceIn(0f, 1f)
                        scope.launch { latchProgress.snapTo(nextProgress) }
                    }

                    if (dragStart != null) {
                        val completed = verticalDrag(dragStart.id) { change ->
                            val dy = change.positionChange().y
                            change.consume()
                            dragSum += dy
                            val nextProgress = (latchProgress.value + (dy / maxTravelPx))
                                .coerceIn(0f, 1f)
                            val wasAbove = latchProgress.value < 0.5f
                            val isNowAbove = nextProgress < 0.5f
                            if (wasAbove != isNowAbove && !crossedMidpointDuringDrag) {
                                crossedMidpointDuringDrag = true
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            scope.launch { latchProgress.snapTo(nextProgress) }
                        }
                        isDragging = false
                        if (completed) {
                            val wantsLocked = when {
                                latchProgress.value < 0.45f -> true
                                latchProgress.value > 0.55f -> false
                                dragSum < -24f -> true
                                dragSum > 24f -> false
                                else -> latestIsLocked
                            }
                            if (wantsLocked != latestIsLocked) {
                                latestOnToggle()
                            } else {
                                val restTarget = if (latestIsLocked) 0f else 1f
                                scope.launch {
                                    latchProgress.animateTo(restTarget, ExpressiveMotion.spatialFast())
                                }
                            }
                        } else {
                            val restTarget = if (latestIsLocked) 0f else 1f
                            scope.launch {
                                latchProgress.animateTo(restTarget, ExpressiveMotion.spatialFast())
                            }
                        }
                    } else if (!dragged) {
                        // Clean tap without exceeding vertical drag slop -> toggle immediately
                        latestOnToggle()
                    }
                }
            }
            .padding(bayPadding)
            .testTag("force_phone_mic_toggle"),
    ) {
        // Soft matte micro-perforation LED matrix inside the recessed track bay
        LatchMatrixCanvas(
            isLocked = liveLockedRatio > 0.5f,
            pulsePhase = pulsePhase,
            activeColor = MaterialTheme.colorScheme.primary,
            idleDotColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxSize(),
        )

        // Purely visual pixel-chevron gesture affordances inside the exposed half of the bay
        if (liveLockedRatio < 0.45f) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = if (isCompact) 14.dp else 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PixelSprite(
                    grid = NintendoPixelIcons.ChevronUp,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f),
                    size = if (isCompact) 15.dp else 18.dp,
                )
                PixelSprite(
                    grid = NintendoPixelIcons.ChevronUp,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.30f),
                    size = if (isCompact) 15.dp else 18.dp,
                )
            }
        } else if (liveLockedRatio > 0.55f) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (isCompact) 14.dp else 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PixelSprite(
                    grid = NintendoPixelIcons.ChevronDown,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.42f),
                    size = if (isCompact) 15.dp else 18.dp,
                )
                PixelSprite(
                    grid = NintendoPixelIcons.ChevronDown,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.82f),
                    size = if (isCompact) 15.dp else 18.dp,
                )
            }
        }

        // Tactile velvety matte sliding latch block (fader cap)
        val thumbOffsetY = (latchProgress.value * maxTravelPx).roundToInt()

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(thumbHeight)
                .offset { IntOffset(x = 0, y = thumbOffsetY) }
                .clip(RoundedCornerShape(thumbCorner))
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(thumbTopColor, thumbBottomColor),
                    ),
                )
                .border(
                    width = 1.dp,
                    color = thumbBorderColor,
                    shape = RoundedCornerShape(thumbCorner),
                )
                .padding(horizontal = 16.dp, vertical = if (isCompact) 12.dp else 18.dp),
            contentAlignment = Alignment.Center,
        ) {
            // Soft machined 5-dot tactile grip at top edge
            GripNotchBar(
                color = thumbContentColor.copy(alpha = 0.34f),
                modifier = Modifier.align(Alignment.TopCenter),
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                PixelSprite(
                    grid = if (liveLockedRatio > 0.5f) {
                        NintendoPixelIcons.MicFilled
                    } else {
                        NintendoPixelIcons.MicOutline
                    },
                    tint = thumbContentColor,
                    size = if (isCompact) 36.dp else 54.dp,
                )

                Spacer(modifier = Modifier.height(if (isCompact) 8.dp else 14.dp))

                AnimatedContent(
                    targetState = heroLabel,
                    transitionSpec = {
                        fadeIn(ExpressiveMotion.effectsDefault()) togetherWith
                            fadeOut(ExpressiveMotion.effectsDefault())
                    },
                    label = "heroStateWord",
                ) { word ->
                    Text(
                        text = word,
                        style = if (isCompact) {
                            MaterialTheme.typography.titleLarge
                        } else {
                            MaterialTheme.typography.displaySmall
                        },
                        color = thumbContentColor,
                        maxLines = 1,
                        modifier = Modifier.testTag("hero_status_title"),
                    )
                }
            }

            // Soft machined 5-dot tactile grip at bottom edge
            GripNotchBar(
                color = thumbContentColor.copy(alpha = 0.34f),
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@Composable
private fun GripNotchBar(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(5) {
            Box(
                modifier = Modifier
                    .size(3.dp)
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}

@Composable
private fun LatchMatrixCanvas(
    isLocked: Boolean,
    pulsePhase: Float,
    activeColor: Color,
    idleDotColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val pitch = 13.dp.toPx()
        val radius = 1.4.dp.toPx()
        val cols = (size.width / pitch).toInt().coerceAtLeast(1)
        val rows = (size.height / pitch).toInt().coerceAtLeast(1)
        val offsetX = (size.width - (cols - 1) * pitch) / 2f
        val offsetY = (size.height - (rows - 1) * pitch) / 2f
        val centerCol = (cols - 1) / 2f

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val cx = offsetX + c * pitch
                val cy = offsetY + r * pitch

                if (isLocked && r >= rows / 2) {
                    val isChevronCutout = kotlin.math.abs(c - centerCol) <= 1.6f && r >= rows - 5
                    if (isChevronCutout) continue

                    val colDist = kotlin.math.abs(c - centerCol) / (centerCol.coerceAtLeast(1f))
                    val wave = 0.5f + 0.5f * sin(pulsePhase + c * 0.85f)
                    val litStrength = ((1f - colDist * 0.45f) * (0.48f + 0.52f * wave))
                    val normalizedRowFromBottom = (rows - 1 - r).toFloat() / (rows / 2f).coerceAtLeast(1f)
                    val isLit = normalizedRowFromBottom < litStrength * 0.78f
                    val dotColor = if (isLit) {
                        activeColor.copy(alpha = 0.56f)
                    } else {
                        activeColor.copy(alpha = 0.13f)
                    }
                    drawCircle(
                        color = dotColor,
                        radius = radius,
                        center = Offset(cx, cy),
                    )
                } else {
                    val isTopChevronCutout = !isLocked && kotlin.math.abs(c - centerCol) <= 1.6f && r in 1..4
                    if (isTopChevronCutout) continue
                    drawCircle(
                        color = idleDotColor,
                        radius = radius,
                        center = Offset(cx, cy),
                    )
                }
            }
        }
    }
}

@Composable
private fun SeparatedDevicePickers(
    routing: RoutingSnapshot,
    onOpenMicPicker: () -> Unit,
    onOpenSpeakerPicker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLocked = routing.isEnabled
    val effectiveOutput = routing.effectiveOutput
    val effectiveInput = routing.effectiveInput

    val inputLabel = when {
        isLocked -> stringResource(R.string.route_input_phone_mic)
        routing.selectedInputOverride != null -> formatInputShortLabel(routing.selectedInputOverride)
        routing.deviceSnapshot.hasExternalMicPresent -> formatInputShortLabel(effectiveInput)
        else -> stringResource(R.string.route_input_default)
    }
    val inputSprite = inputPixelSprite(effectiveInput.type, filled = isLocked)

    val outputLabel = formatOutputShortLabel(effectiveOutput)
    val outputSprite = outputPixelSprite(effectiveOutput.type)

    val detailTagText = when {
        isLocked && routing.hfpSuppressed -> stringResource(R.string.route_hfp_suppressed)
        isLocked && routing.iemOverrideApplied -> stringResource(R.string.route_iem_override)
        else -> null
    }

    val micBorderColor by animateColorAsState(
        targetValue = if (isLocked) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.36f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        },
        animationSpec = ExpressiveMotion.effectsDefault(),
        label = "micPickerBorder",
    )

    val micIconTint by animateColorAsState(
        targetValue = if (isLocked) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = ExpressiveMotion.effectsDefault(),
        label = "micIconTint",
    )

    val micCd = stringResource(R.string.picker_mic_cd, inputLabel)
    val speakerCd = stringResource(R.string.picker_speaker_cd, outputLabel)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Fixed-height slot prevents any layout jump when HFP OFF / IEM FIX pill appears
        Box(
            modifier = Modifier.height(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (detailTagText != null) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.36f)),
                    modifier = Modifier.testTag("routing_detail_badge"),
                ) {
                    Text(
                        text = detailTagText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        maxLines = 1,
                    )
                }
            }
        }

        // Two cleanly separated matte rounded capsules — individual Mic & Speaker switchers (no lock icon)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("signal_path_bar"),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MatteDevicePickerCapsule(
                sprite = inputSprite,
                iconTint = micIconTint,
                label = inputLabel,
                labelColor = if (isLocked || routing.selectedInputOverride != null) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                borderColor = micBorderColor,
                contentDesc = micCd,
                buttonTestTag = "mic_picker_button",
                valueTestTag = "routing_input_value",
                onClick = onOpenMicPicker,
                modifier = Modifier.weight(1f),
            )

            MatteDevicePickerCapsule(
                sprite = outputSprite,
                iconTint = MaterialTheme.colorScheme.onSurface,
                label = outputLabel,
                labelColor = MaterialTheme.colorScheme.onSurface,
                borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                contentDesc = speakerCd,
                buttonTestTag = "speaker_picker_button",
                valueTestTag = "routing_output_value",
                onClick = onOpenSpeakerPicker,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MatteDevicePickerCapsule(
    sprite: List<String>,
    iconTint: Color,
    label: String,
    labelColor: Color,
    borderColor: Color,
    contentDesc: String,
    buttonTestTag: String,
    valueTestTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val capsuleShape = RoundedCornerShape(22.dp)
    Surface(
        onClick = onClick,
        shape = capsuleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .heightIn(min = 56.dp)
            .semantics {
                role = Role.Button
                contentDescription = contentDesc
            }
            .testTag(buttonTestTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PixelSprite(
                grid = sprite,
                tint = iconTint,
                size = 18.dp,
            )

            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .testTag(valueTestTag),
            )

            PixelSprite(
                grid = NintendoPixelIcons.ChevronDown,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                size = 9.dp,
            )
        }
    }
}

@Composable
internal fun formatOutputShortLabel(device: AudioOutputDevice): String {
    val trimmed = device.name.trim()
    return when (device.type) {
        AudioOutputType.WIRED_IEM -> stringResource(R.string.route_output_wired_iem)
        AudioOutputType.USB_AUDIO -> {
            if (trimmed.isNotEmpty() && !trimmed.equals("USB Audio", ignoreCase = true)) {
                trimmed.uppercase()
            } else {
                stringResource(R.string.route_output_usb)
            }
        }
        AudioOutputType.BLUETOOTH_A2DP, AudioOutputType.BLUETOOTH_LE -> {
            if (trimmed.isNotEmpty() && !trimmed.equals("Bluetooth", ignoreCase = true)) {
                trimmed.uppercase()
            } else {
                stringResource(R.string.route_output_bluetooth)
            }
        }
        AudioOutputType.SPEAKER -> stringResource(R.string.route_output_speaker)
        AudioOutputType.EARPIECE -> stringResource(R.string.route_output_earpiece)
    }
}

internal fun outputPixelSprite(type: AudioOutputType): List<String> = when (type) {
    AudioOutputType.WIRED_IEM -> NintendoPixelIcons.Headphones
    AudioOutputType.USB_AUDIO -> NintendoPixelIcons.Usb
    AudioOutputType.BLUETOOTH_A2DP, AudioOutputType.BLUETOOTH_LE -> NintendoPixelIcons.Bluetooth
    AudioOutputType.SPEAKER -> NintendoPixelIcons.Speaker
    AudioOutputType.EARPIECE -> NintendoPixelIcons.Earpiece
}

@Composable
private fun rememberAnimationsEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) > 0f
        }.getOrDefault(true)
    }
}

package com.example.ldmusic.compose

import android.widget.ImageView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.bumptech.glide.Glide
import com.example.ldmusic.R
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * 外观按 Kyant0/AndroidLiquidGlass 官方 catalog 的 LiquidButton / LiquidBottomTabs：
 * 胶囊 shape + vibrancy / blur / lens，玻璃滴先模糊再折射并开启色散。
 *
 * 手感按官方 DampedDragAnimation 参数复刻（软跟随 / 果冻形变 / 速度拉伸 / 跟手偏移）。
 *
 * 迷你播放条参考灵动岛（Dynamic Island）的收放语言：4 秒无操作收成右侧圆形，
 * 播放时圆形显示旋转封面；展开时先轻微预备形变再弹开并带过冲回弹（squash & stretch）。
 */
@Composable
fun GlassBottomBar(
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    songTitle: String,
    songArtist: String,
    songCover: String?,
    darkTheme: Boolean,
    isPlaying: Boolean,
    onPlayPause: () -> Unit,
    onOpenPlayer: () -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier
) {
    val tabs = listOf(
        "首页" to Icons.Filled.Home,
        "歌单" to Icons.AutoMirrored.Filled.List,
        "音效" to Icons.Filled.Star,
        "我的" to Icons.Filled.Person,
    )

    val isLightTheme = !darkTheme
    val containerColor =
        if (isLightTheme) Color(0xFFFAFAFA).copy(alpha = 0.4f)
        else Color(0xFF121212).copy(alpha = 0.4f)
    val primaryText = if (isLightTheme) Color(0xFF1B1B1F) else Color(0xFFF2F2F5)
    val secondaryText = if (isLightTheme) Color(0xFF767A82) else Color(0xFFA9ADB6)

    val density = LocalDensity.current
    val blur8 = with(density) { 8f.dp.toPx() }
    val lens12 = with(density) { 12f.dp.toPx() }
    val lens24 = with(density) { 24f.dp.toPx() }
    val lens10 = with(density) { 10f.dp.toPx() }
    val lens14 = with(density) { 14f.dp.toPx() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // ===== 迷你播放条：4 秒无点击收成右侧圆形，点击圆形再展开 =====
        var miniExpanded by remember { mutableStateOf(true) }
        var resetToken by remember { mutableStateOf(0) }
        val expandProgress = remember { Animatable(1f) }
        val coverRotation = remember { Animatable(0f) }

        // 展开状态下 4 秒没点它就自动收起；任意点击通过 resetToken 重新计时
        LaunchedEffect(miniExpanded, resetToken) {
            if (miniExpanded) {
                delay(4000)
                miniExpanded = false
            }
        }

        // 展开：弹簧直接弹开并过冲回弹；收起：先轻微鼓起（预备动作）再弹回圆形
        LaunchedEffect(miniExpanded) {
            if (miniExpanded) {
                expandProgress.animateTo(1f, spring(0.6f, 320f))
            } else {
                expandProgress.animateTo(1.04f, tween(90, easing = FastOutSlowInEasing))
                expandProgress.animateTo(0f, spring(0.65f, 320f))
            }
        }

        // 播放中让圆形里的封面转圈；没有封面的歌用默认唱片图，同样转
        LaunchedEffect(isPlaying) {
            if (isPlaying) {
                while (true) {
                    coverRotation.animateTo(360f, tween(6000, easing = LinearEasing))
                    coverRotation.snapTo(0f)
                }
            } else {
                coverRotation.snapTo(0f)
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
        ) {
            val collapsedSize = 56.dp
            val fullWidth = maxWidth
            val progress = expandProgress.value.coerceIn(0f, 1f)
            val currentWidth = collapsedSize + (fullWidth - collapsedSize) * progress
            // 过冲量用于纵向挤压 / 横向拉伸，灵动岛的 squash & stretch
            val overshoot = expandProgress.value - progress

            // 播放按钮命中区（根坐标）与胶囊原点：整条胶囊只挂一个手势层，
            // 用坐标判定点没点中播放键，避免嵌套 clickable 出现父级吞点击的问题
            var playButtonBounds by remember { mutableStateOf<Rect?>(null) }
            var pillOrigin by remember { mutableStateOf(Offset.Zero) }
            val currentOnPlayPause by rememberUpdatedState(onPlayPause)
            val currentOnOpenPlayer by rememberUpdatedState(onOpenPlayer)

            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(currentWidth)
                    .height(56.dp)
                    .graphicsLayer {
                        scaleY = 1f + overshoot * 0.12f
                        scaleX = 1f - overshoot * 0.04f
                    }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { RoundedCornerShape(50) },
                        effects = {
                            vibrancy()
                            // 模糊足够强，避免背后列表的歌名文字透出来和"未播放"重叠
                            blur(blur8)
                            lens(lens12, lens24)
                        },
                        onDrawSurface = { drawRect(containerColor) }
                    )
                    .clip(RoundedCornerShape(50))
                    .onGloballyPositioned { pillOrigin = it.positionInRoot() }
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            resetToken++
                            if (miniExpanded) {
                                val bounds = playButtonBounds
                                val tapInRoot = pillOrigin + offset
                                if (bounds != null && bounds.contains(tapInRoot)) {
                                    currentOnPlayPause()
                                } else {
                                    currentOnOpenPlayer()
                                }
                            } else {
                                miniExpanded = true
                            }
                        }
                    }
            ) {
                // 展开态内容：完全折叠后移除，让折叠态成为唯一的视觉与命中主体
                if (progress > 0.02f) {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(fullWidth)
                        .height(56.dp)
                        .alpha(progress)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = null,
                        tint = secondaryText,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(text = songTitle, color = primaryText, fontSize = 14.sp, maxLines = 1)
                        Text(text = songArtist, color = secondaryText, fontSize = 11.sp, maxLines = 1)
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .onGloballyPositioned { playButtonBounds = it.boundsInRoot() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isPlaying) "❚❚" else "▶",
                            color = primaryText,
                            fontSize = 16.sp
                        )
                    }
                }
                }

                // 折叠态圆形：播放中显示旋转封面，否则保持原来的玻璃色 + 星形
                // （点击展开由胶囊的统一手势层处理，这里不再单独挂 clickable）
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(collapsedSize)
                        .alpha((1f - progress).coerceIn(0f, 1f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (isPlaying) {
                        AndroidView(
                            factory = { ctx ->
                                ImageView(ctx).apply {
                                    scaleType = ImageView.ScaleType.CENTER_CROP
                                }
                            },
                            update = { imageView ->
                                Glide.with(imageView)
                                    .load(songCover)
                                    .circleCrop()
                                    .fallback(R.drawable.cover_default)
                                    .placeholder(R.drawable.ic_music_note)
                                    .error(R.drawable.cover_default)
                                    .into(imageView)
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .graphicsLayer { rotationZ = coverRotation.value }
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = secondaryText,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // ===== 底部导航 =====
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
        ) {
            val tabInsetPx = with(density) { 4f.dp.toPx() }
            val containerStretchPx = with(density) { 16f.dp.toPx() }
            val tabWidthPx = (constraints.maxWidth.toFloat() - tabInsetPx * 2f) / tabs.size
            val animationScope = rememberCoroutineScope()

            val followSpec = spring<Float>(dampingRatio = 1f, stiffness = 1000f)
            val settleSpec = spring<Float>(dampingRatio = 0.5f, stiffness = 350f)
            val pressSpec = spring<Float>(1f, 1000f, 0.001f)
            val scaleXSpec = spring<Float>(0.6f, 250f, 0.001f)
            val scaleYSpec = spring<Float>(0.7f, 250f, 0.001f)
            val pressedScale = 1.15f

            val indicator = remember { Animatable(0f) }
            val pressProgress = remember { Animatable(0f) }
            val scaleXAnim = remember { Animatable(1f) }
            val scaleYAnim = remember { Animatable(1f) }
            val panelOffset = remember { Animatable(0f) }
            var dragVelocity by remember { mutableFloatStateOf(0f) }
            var gestureActive by remember { mutableStateOf(false) }

            val currentSelected by rememberUpdatedState(selectedTabIndex)
            val currentOnTabSelected by rememberUpdatedState(onTabSelected)

            fun pressIn() {
                animationScope.launch {
                    launch { pressProgress.animateTo(1f, pressSpec) }
                    launch { scaleXAnim.animateTo(pressedScale, scaleXSpec) }
                    launch { scaleYAnim.animateTo(pressedScale, scaleYSpec) }
                }
            }

            fun pressOut() {
                animationScope.launch {
                    launch { pressProgress.animateTo(0f, pressSpec) }
                    launch { scaleXAnim.animateTo(1f, scaleXSpec) }
                    launch { scaleYAnim.animateTo(1f, scaleYSpec) }
                    launch { panelOffset.animateTo(0f, settleSpec) }
                    launch { dragVelocity = 0f }
                }
            }

            fun followIndicator(target: Float) {
                animationScope.launch { indicator.animateTo(target, followSpec) }
            }

            LaunchedEffect(selectedTabIndex) {
                if (!gestureActive) {
                    indicator.animateTo(selectedTabIndex.toFloat(), settleSpec)
                }
            }

            // 1) 整条胶囊玻璃容器
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        translationX = panelOffset.value
                        scaleX = 1f + containerStretchPx / size.width.coerceAtLeast(1f) *
                                pressProgress.value
                    }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { RoundedCornerShape(50) },
                        effects = {
                            vibrancy()
                            blur(blur8)
                            lens(lens24, lens24)
                        },
                        onDrawSurface = { drawRect(containerColor) }
                    )
                    .clip(RoundedCornerShape(50))
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) { }

            // 2) 玻璃滴：显式靠左且垂直居中（BoxWithConstraints 默认 TopStart 会让它贴顶，
            //    造成选中块上下留白不一致）
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(horizontal = 4.dp)
                    .graphicsLayer {
                        translationX = indicator.value * tabWidthPx + panelOffset.value
                        val velocity = dragVelocity * pressProgress.value
                        scaleX = scaleXAnim.value /
                                (1f - (velocity * 0.75f).coerceIn(-0.2f, 0.2f))
                        scaleY = scaleYAnim.value *
                                (1f - (velocity * 0.25f).coerceIn(-0.2f, 0.2f))
                    }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { RoundedCornerShape(50) },
                        effects = {
                            blur(blur8)
                            val strength = 0.6f + 0.4f * pressProgress.value
                            lens(
                                lens10 * strength,
                                lens14 * strength,
                                chromaticAberration = true
                            )
                        },
                        highlight = { Highlight.Default.copy(alpha = 0.3f + 0.7f * pressProgress.value) },
                        shadow = { Shadow(alpha = 0.25f + 0.5f * pressProgress.value) },
                        innerShadow = { InnerShadow(radius = 8f.dp, alpha = 0.3f + 0.5f * pressProgress.value) },
                        onDrawSurface = {
                            val p = pressProgress.value
                            val base = if (isLightTheme) Color.Black else Color.White
                            drawRect(base.copy(alpha = 0.16f - 0.10f * p))
                        }
                    )
                    .height(56.dp)
                    .fillMaxWidth(1f / tabs.size)
            )

            // 3) 图标层
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .padding(horizontal = 4.dp)
                    .graphicsLayer { translationX = panelOffset.value },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                tabs.forEachIndexed { index, tab ->
                    val label: String = tab.first
                    val icon: ImageVector = tab.second
                    val selected = index == selectedTabIndex
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = if (selected) primaryText else secondaryText,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = label,
                            color = if (selected) primaryText else secondaryText,
                            fontSize = 10.sp
                        )
                    }
                }
            }

            // 4) 手势层
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .pointerInput(tabs.size, tabWidthPx) {
                        while (true) {
                            val gesture: TabGesture = awaitPointerEventScope {
                                val touchSlop = viewConfiguration.touchSlop
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val pointerId = down.id
                                val startX = down.position.x
                                val startIndex = indicator.value
                                var totalDrag = 0f
                                var isDragging = false
                                var endPosition = startIndex
                                var lastTime = down.uptimeMillis

                                gestureActive = true
                                pressIn()

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == pointerId }
                                        ?: break
                                    if (!change.pressed) break
                                    val delta = change.position.x - change.previousPosition.x
                                    totalDrag += delta
                                    if (!isDragging && abs(totalDrag) > touchSlop) {
                                        isDragging = true
                                    }
                                    if (isDragging) {
                                        change.consume()
                                        endPosition = (startIndex + totalDrag / tabWidthPx)
                                            .coerceIn(0f, (tabs.size - 1).toFloat())
                                        followIndicator(endPosition)

                                        val dt = (change.uptimeMillis - lastTime)
                                            .coerceAtLeast(1L)
                                        lastTime = change.uptimeMillis
                                        val v = (delta / tabWidthPx) / (dt / 1000f)
                                        dragVelocity = (v / 8f).coerceIn(-1f, 1f)

                                        val fraction =
                                            (totalDrag / constraints.maxWidth).coerceIn(-1f, 1f)
                                        val offset = tabInsetPx * fraction.sign *
                                                EaseOut.transform(abs(fraction))
                                        animationScope.launch { panelOffset.snapTo(offset) }
                                    }
                                }

                                gestureActive = false
                                pressOut()
                                TabGesture(isDragging, startX, endPosition)
                            }

                            if (gesture.dragged) {
                                val target = gesture.endPosition.roundToInt()
                                    .coerceIn(0, tabs.size - 1)
                                if (target != currentSelected) currentOnTabSelected(target)
                                animationScope.launch {
                                    indicator.animateTo(target.toFloat(), settleSpec)
                                }
                            } else {
                                val index = ((gesture.downX - tabInsetPx) / tabWidthPx)
                                    .toInt().coerceIn(0, tabs.size - 1)
                                if (index != currentSelected) currentOnTabSelected(index)
                                animationScope.launch {
                                    indicator.animateTo(index.toFloat(), settleSpec)
                                }
                            }
                        }
                    }
            )
        }
    }
}

private data class TabGesture(
    val dragged: Boolean,
    val downX: Float,
    val endPosition: Float
)

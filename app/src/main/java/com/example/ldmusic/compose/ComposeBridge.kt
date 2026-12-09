package com.example.ldmusic.compose

import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ldmusic.MainActivity
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/**
 * 主界面与 Compose 玻璃底栏之间的桥。
 *
 * 关键点（兼顾"不闪退"和"真实液态玻璃"）：
 * contentArea 先由 activity_main.xml 的 <include> 同步挂进 Activity 视图树，
 * 这样 FragmentManager 在 onCreate 和旋屏恢复时都能立刻找到 fragmentContainer；
 * 等 Compose 组合完成（View 已 attach 到窗口）后，再由 AndroidView 把它
 * 移入 layerBackdrop，玻璃底栏因此能捕获真实页面内容做模糊与折射。
 * 两种先后时序下 fragmentContainer 都在视图树中，不会重现启动崩溃。
 */
object ComposeBridge {
    val selectedTab = mutableStateOf(0)
    val songTitle = mutableStateOf("未播放")
    val songArtist = mutableStateOf("-")
    val playing = mutableStateOf(false)
    // 主题由 ThemeManager 运行时切换，不依赖系统 uiMode（固定 DAY）
    val darkMode = mutableStateOf(false)
    // 当前歌曲封面（网络 URL 或本地路径），折叠成圆形时显示并旋转
    val songCover = mutableStateOf<String?>(null)

    fun setup(activity: MainActivity, composeView: ComposeView, contentView: View) {
        composeView.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnLifecycleDestroyed(activity)
        )
        composeView.setContent {
            val dark = darkMode.value
            MaterialTheme(
                colorScheme = if (dark) darkColorScheme() else lightColorScheme()
            ) {
                val pageBackground = if (dark) Color(0xFF121212) else Color.White
                // layerBackdrop 把下方的内容层录制成图层，供玻璃组件采样
                val backdrop = rememberLayerBackdrop {
                    drawRect(pageBackground)
                    drawContent()
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.fillMaxSize().layerBackdrop(backdrop)) {
                        AndroidView(
                            factory = { _ ->
                                // 从 main 中摘下再交给 Compose，避免 "child already has a parent"
                                (contentView.parent as? ViewGroup)?.removeView(contentView)
                                contentView.layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                contentView
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // 玻璃底栏是 backdrop 的兄弟节点，自身不被捕获
                    GlassBottomBar(
                        modifier = Modifier.align(Alignment.BottomCenter),
                        selectedTabIndex = selectedTab.value,
                        onTabSelected = { activity.onComposeTabSelected(it) },
                        songTitle = songTitle.value,
                        songArtist = songArtist.value,
                        songCover = songCover.value,
                        darkTheme = darkMode.value,
                        isPlaying = playing.value,
                        onPlayPause = { activity.onComposePlayPause() },
                        onOpenPlayer = { activity.onComposeOpenPlayer() },
                        backdrop = backdrop
                    )
                }
            }
        }
    }
}

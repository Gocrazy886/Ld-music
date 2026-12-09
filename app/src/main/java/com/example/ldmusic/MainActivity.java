package com.example.ldmusic;

import android.Manifest;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.PixelCopy;
import android.speech.RecognizerIntent;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.app.ActivityCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.graphics.Insets;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.compose.ui.platform.ComposeView;

import com.example.ldmusic.compose.ComposeBridge;
import com.example.ldmusic.network.ApiClient;
import com.example.ldmusic.network.OnlineMusicSource;
import com.example.ldmusic.player.MusicPlayerManager;
import com.example.ldmusic.ui.fragment.EffectFragment;
import com.example.ldmusic.ui.fragment.HomeFragment;
import com.example.ldmusic.ui.fragment.MineFragment;
import com.example.ldmusic.ui.fragment.PlaylistFragment;
import com.example.ldmusic.utils.LyricsHelper;
import com.example.ldmusic.utils.SPUtils;
import com.example.ldmusic.utils.ThemeManager;
import com.example.ldmusic.utils.ToastUtils;
import com.example.ldmusic.utils.UpdateManager;
import com.example.ldmusic.view.ThemeRevealOverlay;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MainActivity";
    private static final int REQUEST_AUDIO_PERMISSION = 2001;
    private static final int REQUEST_SPEECH_RECOGNITION = 2002;

    private FrameLayout fragmentContainer;
    private ImageView btnMore, btnThemeToggle;

    private int selectedTabIndex = 0;

    private Fragment currentFragment;
    private List<Fragment> fragments;
    private MusicPlayerManager playerManager;

    private Handler timerHandler = new Handler(Looper.getMainLooper());
    private Runnable timerRunnable;
    private long shutdownTimeMillis = 0;
    private Dialog bottomSheetDialog;
    private Dialog recognizeDialog;
    private final Handler recognizeHandler = new Handler(Looper.getMainLooper());

    private View recognizeLayoutIdle, recognizeLayoutResult;
    private TextView recognizeTvStatus, recognizeTvFail, recognizeTvTitle, recognizeTvArtist;
    private ImageView recognizeBtnPlay;
    private TextView recognizeBtnAgain;

    private boolean isDarkMode = false;
    // 换肤截图 + 圆形揭示期间上锁，防止连点造成重复截图/叠层渲染错乱
    private boolean themeTransitionRunning = false;
    private int currentFragmentIndex = 0;

    private volatile boolean isRecording = false;
    private AudioRecord audioRecord;
    private Thread recordThread;
    private java.io.File tempAudioFile;
    private Call<JsonObject> currentRecognizeCall;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        SPUtils.init(getApplicationContext());
        isDarkMode = SPUtils.getBoolean("dark_mode", false);

        // Telegram 式主题：系统 uiMode 固定 DAY，深浅色由 ThemeManager 运行时换色，
        // 不调用 setDefaultNightMode，避免切主题时重建 Activity / 重载页面。
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);

        setContentView(R.layout.activity_main);
        setupEdgeToEdge();

        // 内容区由 activity_main.xml 通过 <include> 直接挂载到 Activity 视图树，
        // fragmentContainer 在 setContentView 之后立即可用，Fragment 事务不会再因
        // 找不到容器而崩溃（此前把它放进 Compose 的 AndroidView 属于异步挂载）。
        fragmentContainer = findViewById(R.id.fragmentContainer);
        btnMore = findViewById(R.id.btnMore);
        btnThemeToggle = findViewById(R.id.btnThemeToggle);

        initPlayer();
        setupFragments();
        setupMoreButton();
        setupThemeToggle();

        // Compose 液态玻璃层：组合完成后接管 contentArea，
        // 让底栏的 backdrop 能捕获并折射真实页面内容（酷安同款效果）。
        View contentView = findViewById(R.id.contentArea);
        ComposeView composeView = findViewById(R.id.composeRoot);
        ComposeBridge.INSTANCE.getDarkMode().setValue(isDarkMode);
        ComposeBridge.INSTANCE.setup(this, composeView, contentView);

        if (isDarkMode) {
            ThemeManager.apply(getWindow().getDecorView(), true);
            updateStatusBarIcons();
        }

        // selectedTab 存在单例里，Activity 重建后要与实际显示的页面对齐，
        // 否则会出现"底栏选中的是别的页、内容却是首页"的错位。
        if (savedInstanceState != null) {
            currentFragmentIndex = savedInstanceState.getInt("current_fragment_index", 0);
        } else {
            currentFragmentIndex = 0;
        }
        selectedTabIndex = currentFragmentIndex;
        ComposeBridge.INSTANCE.getSelectedTab().setValue(currentFragmentIndex);
        switchFragment(currentFragmentIndex, false);

        // 静默检查更新：发现新版本才弹提示，用户点「稍后」后同一版本不再打扰
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                () -> UpdateManager.checkAndPrompt(this, false), 1500);
    }

    private void setupEdgeToEdge() {
        View rootView = findViewById(R.id.main);
        ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, windowInsets) -> {
            Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(insets.left, insets.top, insets.right, insets.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        android.view.Window window = getWindow();
        window.setNavigationBarColor(android.graphics.Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.setNavigationBarContrastEnforced(false);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("current_fragment_index", currentFragmentIndex);
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateMiniPlayerFromCurrentSong();
    }

    // ===== Compose 底栏回调 =====
    public void onComposeTabSelected(int index) {
        if (fragments == null || index < 0 || index >= fragments.size()) return;
        int previousIndex = selectedTabIndex;
        selectedTabIndex = index;
        currentFragmentIndex = index;
        ComposeBridge.INSTANCE.getSelectedTab().setValue(index);
        switchFragment(index, index > previousIndex);
    }

    public void onComposePlayPause() {
        playerManager.togglePlay();
        ComposeBridge.INSTANCE.getPlaying().setValue(playerManager.isPlaying());
        if (currentFragment instanceof HomeFragment) {
            ((HomeFragment) currentFragment).updatePlayButtonState();
        }
    }

    public void onComposeOpenPlayer() {
        startActivity(new Intent(this, FullPlayerActivity.class));
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (timerRunnable != null) {
            timerHandler.removeCallbacks(timerRunnable);
        }
        recognizeHandler.removeCallbacksAndMessages(null);
        isRecording = false;
        if (audioRecord != null) {
            try {
                if (audioRecord.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
                    audioRecord.stop();
                }
                audioRecord.release();
            } catch (Exception e) {
                Log.e(TAG, "onDestroy释放录音器异常", e);
            }
            audioRecord = null;
        }
        if (currentRecognizeCall != null && !currentRecognizeCall.isCanceled()) {
            currentRecognizeCall.cancel();
        }
        if (recognizeDialog != null && recognizeDialog.isShowing()) {
            recognizeDialog.dismiss();
        }
        if (bottomSheetDialog != null && bottomSheetDialog.isShowing()) {
            bottomSheetDialog.dismiss();
        }
    }

    private int dpToPx(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    /**
     * 显式管理四个 Fragment 的 show / hide，不依赖 currentFragment 的历史状态。
     * 之前只在"当前 Fragment != 目标"时切换，状态一旦不同步就会出现"切走后回不到首页"。
     */
    private void switchFragment(int index, boolean slideFromRight) {
        if (fragments == null || index < 0 || index >= fragments.size()) return;

        FragmentManager fm = getSupportFragmentManager();
        // commit() 是异步的；先同步执行挂起的事务，保证下面 isAdded() 反映真实状态，
        // 否则连续快速点 tab 会把同一个 Fragment 添加两次而崩溃。
        fm.executePendingTransactions();

        FragmentTransaction transaction = fm.beginTransaction();
        if (slideFromRight) {
            transaction.setCustomAnimations(R.anim.slide_in_right, R.anim.slide_out_left);
        } else {
            transaction.setCustomAnimations(R.anim.slide_in_left, R.anim.slide_out_right);
        }

        for (int i = 0; i < fragments.size(); i++) {
            Fragment fragment = fragments.get(i);
            if (i == index) {
                if (fragment.isAdded()) {
                    transaction.show(fragment);
                } else {
                    transaction.add(R.id.fragmentContainer, fragment);
                }
            } else if (fragment.isAdded()) {
                transaction.hide(fragment);
            }
        }

        transaction.commit();
        currentFragment = fragments.get(index);
    }

    private MusicPlayerManager.OnPlayStateChangeListener playerListener;

    private void initPlayer() {
        playerManager = MusicPlayerManager.getInstance();
        playerManager.init(getApplicationContext());

        // 上一曲/下一曲在播放器内部切歌时，同步更新迷你播放条的歌名、歌手与封面
        playerListener = new MusicPlayerManager.OnPlayStateChangeListener() {
            @Override
            public void onPlayStateChanged(boolean isPlaying) {
                updateMiniPlayerButton();
            }

            @Override
            public void onProgressChanged(int position, int duration) {
            }

            @Override
            public void onSongChanged(com.example.ldmusic.model.SongInfo song) {
                if (song != null) {
                    updateMiniPlayer(song.getTitle(), song.getArtist(), playerManager.isPlaying());
                }
            }
        };
        playerManager.addListener(playerListener);
    }

    private void setupFragments() {
        FragmentManager fm = getSupportFragmentManager();

        // 旋转屏幕 / 切换主题会重建 Activity，FragmentManager 会自动恢复旧 Fragment。
        // 先统一清理，避免自动恢复的旧页面与新建页面重叠显示。
        List<Fragment> restored = fm.getFragments();
        if (!restored.isEmpty()) {
            FragmentTransaction cleanup = fm.beginTransaction();
            for (Fragment f : restored) {
                cleanup.remove(f);
            }
            cleanup.commitNowAllowingStateLoss();
        }

        fragments = new ArrayList<>();
        fragments.add(new HomeFragment());
        fragments.add(new PlaylistFragment());
        fragments.add(new EffectFragment());
        fragments.add(new MineFragment());
        // 不在这里 add：统一由 onCreate 末尾的 switchFragment 负责添加，
        // 避免两次 add 同一个 Fragment（真机上会抛 Fragment already added）。
        currentFragment = null;
    }

    private void setupMoreButton() {
        btnMore.setOnClickListener(v -> {
            showPopupMenu(v);
        });
    }

    private void setupThemeToggle() {
        updateThemeIcon();

        btnThemeToggle.setOnClickListener(v -> {
            toggleTheme();
        });
    }

    private void toggleTheme() {
        if (themeTransitionRunning) {
            Log.d("ThemeReveal", "transition running, ignore click");
            return;
        }
        themeTransitionRunning = true;
        isDarkMode = !isDarkMode;
        SPUtils.putBoolean("dark_mode", isDarkMode);

        // Telegram 式换肤：先把旧界面截下来，再换色，
        // 用圆形揭示动画让新主题从按钮位置扩散开
        snapshotWindow(bitmap -> {
            View decor = getWindow().getDecorView();

            // 只换色，不重建 Activity：页面、播放、列表滚动位置全部保留
            ThemeManager.apply(decor, isDarkMode);
            ComposeBridge.INSTANCE.getDarkMode().setValue(isDarkMode);
            updateThemeIcon();
            updateStatusBarIcons();

            startThemeReveal(decor, btnThemeToggle, bitmap);
        });
    }

    private interface SnapshotCallback {
        void onReady(Bitmap bitmap);
    }

    /**
     * 截取整个窗口。玻璃底栏的 Highlight 用了 AGSL RuntimeShader，
     * 只能在硬件渲染管线里画，普通 view.draw()（软件 Canvas）会直接抛
     * "Software rendering doesn't support RuntimeShader"，所以 API 26+ 走
     * PixelCopy 从 GPU 表面拷贝；老系统兜底用软件绘制。
     */
    private void snapshotWindow(final SnapshotCallback callback) {
        final View decor = getWindow().getDecorView();
        int w = decor.getWidth();
        int h = decor.getHeight();
        if (w <= 0 || h <= 0) {
            callback.onReady(null);
            return;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            final Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            try {
                PixelCopy.request(getWindow(), bitmap, result -> {
                    if (result == PixelCopy.SUCCESS) {
                        Log.d("ThemeReveal", "pixelcopy ok " + w + "x" + h);
                        callback.onReady(bitmap);
                    } else {
                        Log.d("ThemeReveal", "pixelcopy failed, result=" + result);
                        callback.onReady(snapshotView(decor));
                    }
                }, new Handler(Looper.getMainLooper()));
                return;
            } catch (Exception e) {
                Log.e("ThemeReveal", "pixelcopy error", e);
            }
        }
        callback.onReady(snapshotView(decor));
    }

    /** 软件渲染兜底：老系统没有 AGSL，可以直接画 */
    private Bitmap snapshotView(View view) {
        try {
            int w = view.getWidth();
            int h = view.getHeight();
            if (w <= 0 || h <= 0) {
                Log.d("ThemeReveal", "snapshot skipped, size=" + w + "x" + h);
                return null;
            }
            Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            view.draw(new Canvas(bitmap));
            Log.d("ThemeReveal", "snapshot ok " + w + "x" + h);
            return bitmap;
        } catch (Exception e) {
            Log.e("ThemeReveal", "snapshot failed", e);
            return null;
        }
    }

    /** 从按钮位置开始的圆形揭示：圆孔 0 -> 全屏对角线，结束后移除遮罩 */
    private void startThemeReveal(View decor, View anchor, Bitmap snapshot) {
        Log.d("ThemeReveal", "start, snapshot=" + (snapshot != null));
        if (snapshot == null || anchor == null) {
            // 截图失败时直接落地主题，不能把锁永远卡住
            themeTransitionRunning = false;
            return;
        }

        int[] windowOrigin = new int[2];
        decor.getLocationOnScreen(windowOrigin);
        int[] anchorPos = new int[2];
        anchor.getLocationOnScreen(anchorPos);
        float cx = anchorPos[0] - windowOrigin[0] + anchor.getWidth() / 2f;
        float cy = anchorPos[1] - windowOrigin[1] + anchor.getHeight() / 2f;

        int w = decor.getWidth();
        int h = decor.getHeight();
        float maxRadius = (float) Math.max(
                Math.hypot(cx, cy),
                Math.max(
                        Math.hypot(w - cx, cy),
                        Math.max(Math.hypot(cx, h - cy), Math.hypot(w - cx, h - cy))
                ));

        ThemeRevealOverlay overlay = new ThemeRevealOverlay(this, snapshot, cx, cy);
        overlay.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        ((ViewGroup) decor).addView(overlay);

        ValueAnimator animator = ValueAnimator.ofFloat(0f, maxRadius);
        animator.setDuration(480);
        animator.setInterpolator(new DecelerateInterpolator(1.6f));
        animator.addUpdateListener(a -> overlay.setRadius((float) a.getAnimatedValue()));
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (overlay.getParent() instanceof ViewGroup) {
                    ((ViewGroup) overlay.getParent()).removeView(overlay);
                }
                snapshot.recycle();
                themeTransitionRunning = false;
                Log.d("ThemeReveal", "finished, unlocked");
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                if (overlay.getParent() instanceof ViewGroup) {
                    ((ViewGroup) overlay.getParent()).removeView(overlay);
                }
                snapshot.recycle();
                themeTransitionRunning = false;
                Log.d("ThemeReveal", "cancelled, unlocked");
            }
        });
        animator.start();
    }

    private void updateStatusBarIcons() {
        View decor = getWindow().getDecorView();
        int flags = decor.getSystemUiVisibility();
        if (isDarkMode) {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        } else {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        }
        decor.setSystemUiVisibility(flags);
    }

    private void updateThemeIcon() {
        if (isDarkMode) {
            btnThemeToggle.setImageResource(R.drawable.ic_theme_moon);
        } else {
            btnThemeToggle.setImageResource(R.drawable.ic_theme_sun);
        }
    }

    private void showPopupMenu(View anchorView) {
        View popupView = LayoutInflater.from(this).inflate(R.layout.popup_menu_more, null);

        TextView menuTimer = popupView.findViewById(R.id.menuTimer);
        menuTimer.setOnClickListener(v -> {
            showTimerBottomSheet();
        });

        TextView menuRecognize = popupView.findViewById(R.id.menuRecognize);
        menuRecognize.setOnClickListener(v -> {
            android.widget.PopupWindow pw = (android.widget.PopupWindow) popupView.getTag();
            if (pw != null) pw.dismiss();
            showRecognizeBottomSheet();
        });

        android.widget.PopupWindow popupWindow = new android.widget.PopupWindow(
            popupView,
            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
            true
        );

        popupWindow.setOutsideTouchable(true);
        popupWindow.setFocusable(true);

        android.graphics.drawable.ColorDrawable backgroundDrawable = new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT);
        popupWindow.setBackgroundDrawable(backgroundDrawable);

        popupWindow.setElevation(8f);

        android.view.View dimView = new android.view.View(this);
        dimView.setBackgroundColor(android.graphics.Color.parseColor("#4D000000"));
        android.widget.FrameLayout.LayoutParams dimParams = new android.widget.FrameLayout.LayoutParams(
            android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
            android.widget.FrameLayout.LayoutParams.MATCH_PARENT
        );
        dimView.setLayoutParams(dimParams);

        android.view.ViewGroup decorView = (android.view.ViewGroup) getWindow().getDecorView();
        decorView.addView(dimView);

        dimView.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
                decorView.removeView(dimView);
                popupWindow.dismiss();
            }
        });

        popupWindow.setOnDismissListener(new android.widget.PopupWindow.OnDismissListener() {
            @Override
            public void onDismiss() {
                if (dimView.getParent() != null) {
                    decorView.removeView(dimView);
                }
            }
        });

        int[] location = new int[2];
        anchorView.getLocationOnScreen(location);

        int xOffset = anchorView.getWidth() - popupView.getMeasuredWidth();
        popupWindow.showAsDropDown(anchorView, xOffset, 0);
    }

    private void showTimerBottomSheet() {
        bottomSheetDialog = new Dialog(this, R.style.BottomSheetDialogTheme);
        View sheetView = LayoutInflater.from(this).inflate(R.layout.bottom_sheet_timer, null);

        SeekBar seekBarTimer = sheetView.findViewById(R.id.seekBarTimer);
        TextView tvTimerValue = sheetView.findViewById(R.id.tvTimerValue);
        TextView btnConfirm = sheetView.findViewById(R.id.btnConfirmTimer);
        TextView btnCancel = sheetView.findViewById(R.id.btnCancelTimer);

        seekBarTimer.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (progress < 5) {
                    seekBar.setProgress(5);
                    return;
                }
                tvTimerValue.setText(progress + " 分钟");
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        btnConfirm.setOnClickListener(v -> {
            int minutes = seekBarTimer.getProgress();
            if (minutes < 5) {
                minutes = 5;
            }
            startShutdownTimer(minutes);
            bottomSheetDialog.dismiss();
            ToastUtils.show(this, "已设置 " + minutes + " 分钟后关闭");
        });

        btnCancel.setOnClickListener(v -> {
            bottomSheetDialog.dismiss();
        });

        bottomSheetDialog.setContentView(sheetView);
        bottomSheetDialog.setCancelable(true);
        bottomSheetDialog.setCanceledOnTouchOutside(true);

        android.view.Window window = bottomSheetDialog.getWindow();
        if (window != null) {
            window.setLayout(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            );
            window.setGravity(android.view.Gravity.BOTTOM);
            window.setBackgroundDrawableResource(android.R.color.transparent);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                window.setStatusBarColor(android.graphics.Color.TRANSPARENT);
            }
        }

        bottomSheetDialog.show();
    }

    private void startShutdownTimer(int minutes) {
        if (timerRunnable != null) {
            timerHandler.removeCallbacks(timerRunnable);
        }

        shutdownTimeMillis = System.currentTimeMillis() + (minutes * 60 * 1000L);

        timerRunnable = new Runnable() {
            @Override
            public void run() {
                long remaining = shutdownTimeMillis - System.currentTimeMillis();

                if (remaining <= 0) {
                    ToastUtils.show(MainActivity.this, "定时关闭时间到，正在退出...");

                    if (playerManager != null && playerManager.isPlaying()) {
                        playerManager.togglePlay();
                    }

                    finishAffinity();
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                        finishAndRemoveTask();
                    }
                    System.exit(0);
                } else {
                    timerHandler.postDelayed(this, 1000);
                }
            }
        };

        timerHandler.post(timerRunnable);
    }

    private void updateMiniPlayerButton() {
        boolean isPlaying = playerManager.isPlaying();
        ComposeBridge.INSTANCE.getPlaying().setValue(isPlaying);

        if (currentFragment instanceof HomeFragment) {
            ((HomeFragment) currentFragment).updatePlayButtonState();
        }
    }

    private void updateMiniPlayerFromCurrentSong() {
        if (playerManager.getCurrentSong() != null) {
            com.example.ldmusic.model.SongInfo currentSong = playerManager.getCurrentSong();
            updateMiniPlayer(
                currentSong.getTitle(),
                currentSong.getArtist(),
                playerManager.isPlaying()
            );
        }
    }

    public void updateMiniPlayer(String title, String artist, boolean isPlaying) {
        ComposeBridge.INSTANCE.getSongTitle().setValue(title != null ? title : "未知歌曲");
        ComposeBridge.INSTANCE.getSongArtist().setValue(artist != null ? artist : "未知歌手");
        ComposeBridge.INSTANCE.getPlaying().setValue(isPlaying);

        // 折叠后的圆形需要当前歌曲封面；本地音乐用 albumArt，在线音乐用 imageUrl
        String cover = null;
        if (playerManager != null) {
            com.example.ldmusic.model.SongInfo song = playerManager.getCurrentSong();
            if (song != null) {
                cover = song.getImageUrl() != null ? song.getImageUrl() : song.getAlbumArt();
            }
        }
        ComposeBridge.INSTANCE.getSongCover().setValue(cover);
    }

    public MusicPlayerManager getPlayerManager() {
        return playerManager;
    }

    private void showRecognizeBottomSheet() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_AUDIO_PERMISSION);
            return;
        }

        recognizeDialog = new Dialog(this, R.style.BottomSheetDialogTheme);
        View sheetView = LayoutInflater.from(this).inflate(R.layout.bottom_sheet_recognize, null);

        recognizeLayoutIdle = sheetView.findViewById(R.id.layoutIdle);
        recognizeLayoutResult = sheetView.findViewById(R.id.layoutResult);
        ImageView btnStart = sheetView.findViewById(R.id.btnStartRecognize);
        recognizeTvStatus = sheetView.findViewById(R.id.tvRecognizeStatus);
        recognizeTvFail = sheetView.findViewById(R.id.tvRecognizeFail);
        recognizeTvTitle = sheetView.findViewById(R.id.tvResultTitle);
        recognizeTvArtist = sheetView.findViewById(R.id.tvResultArtist);
        recognizeBtnPlay = sheetView.findViewById(R.id.btnResultPlay);
        recognizeBtnAgain = sheetView.findViewById(R.id.btnRecognizeAgain);

        btnStart.setOnClickListener(v -> {
            recognizeTvFail.setVisibility(View.GONE);
            recognizeTvStatus.setText("正在录音，请靠近音源...");
            recordAndRecognize();
        });

        recognizeBtnAgain.setOnClickListener(v -> {
            recognizeLayoutResult.setVisibility(View.GONE);
            recognizeLayoutIdle.setVisibility(View.VISIBLE);
            recognizeTvStatus.setText("点击开始识曲");
            recognizeTvFail.setVisibility(View.GONE);
        });

        recognizeDialog.setOnDismissListener(dialog -> stopRecording());

        recognizeDialog.setContentView(sheetView);
        recognizeDialog.setCancelable(true);
        recognizeDialog.setCanceledOnTouchOutside(true);

        android.view.Window window = recognizeDialog.getWindow();
        if (window != null) {
                        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            window.setGravity(android.view.Gravity.BOTTOM);
            window.setBackgroundDrawableResource(android.R.color.transparent);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                window.setStatusBarColor(android.graphics.Color.TRANSPARENT);
            }
        }

        recognizeDialog.show();
    }

    private void recordAndRecognize() {
        isRecording = true;
        tempAudioFile = new java.io.File(getCacheDir(), "recognize_temp.wav");

        recognizeHandler.removeCallbacksAndMessages(null);

        recordThread = new Thread(() -> {
            try {
                int sampleRate = 44100;
                int channelConfig = AudioFormat.CHANNEL_IN_MONO;
                int audioFormat = AudioFormat.ENCODING_PCM_16BIT;
                int bufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat);

                if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                        != PackageManager.PERMISSION_GRANTED) {
                    runOnUiThread(() -> {
                        if (recognizeTvStatus != null) recognizeTvStatus.setText("缺少录音权限");
                    });
                    return;
                }

                audioRecord = new AudioRecord(MediaRecorder.AudioSource.MIC,
                        sampleRate, channelConfig, audioFormat, bufferSize);

                if (audioRecord.getState() != AudioRecord.STATE_INITIALIZED) {
                    runOnUiThread(() -> {
                        if (recognizeTvStatus != null) recognizeTvStatus.setText("麦克风初始化失败");
                        if (recognizeTvFail != null) recognizeTvFail.setVisibility(View.VISIBLE);
                    });
                    return;
                }

                audioRecord.startRecording();
                java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
                byte[] buffer = new byte[bufferSize];

                while (isRecording) {
                    int read = audioRecord.read(buffer, 0, buffer.length);
                    if (read > 0) {
                        baos.write(buffer, 0, read);
                    }
                }

                byte[] pcmData = baos.toByteArray();
                writeWavFile(tempAudioFile, pcmData, sampleRate);

                runOnUiThread(() -> {
                    if (recognizeTvStatus != null) recognizeTvStatus.setText("正在识别...");
                });
                uploadToAudD(tempAudioFile);

            } catch (Exception e) {
                Log.e(TAG, "录音失败", e);
                runOnUiThread(() -> {
                    if (recognizeTvStatus != null) recognizeTvStatus.setText("录音失败，请重试");
                    if (recognizeTvFail != null) recognizeTvFail.setVisibility(View.VISIBLE);
                });
            } finally {
                if (audioRecord != null) {
                    try {
                        if (audioRecord.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
                            audioRecord.stop();
                        }
                        audioRecord.release();
                    } catch (Exception e) {
                        Log.e(TAG, "线程释放录音器异常", e);
                    }
                    audioRecord = null;
                }
            }
        });
        recordThread.start();

        recognizeHandler.postDelayed(() -> {
            if (isRecording) {
                isRecording = false;
            }
        }, 8000);
    }

    private void stopRecording() {
        isRecording = false;
    }

    private void writeWavFile(java.io.File file, byte[] pcmData, int sampleRate) throws Exception {
        int channels = 1;
        int bitsPerSample = 16;
        int byteRate = sampleRate * channels * bitsPerSample / 8;
        int blockAlign = channels * bitsPerSample / 8;
        int dataSize = pcmData.length;

        java.io.FileOutputStream fos = new java.io.FileOutputStream(file);
        java.io.DataOutputStream dos = new java.io.DataOutputStream(fos);

        dos.writeBytes("RIFF");
        dos.writeInt(Integer.reverseBytes(36 + dataSize));
        dos.writeBytes("WAVE");
        dos.writeBytes("fmt ");
        dos.writeInt(Integer.reverseBytes(16));
        dos.writeShort(Short.reverseBytes((short) 1));
        dos.writeShort(Short.reverseBytes((short) channels));
        dos.writeInt(Integer.reverseBytes(sampleRate));
        dos.writeInt(Integer.reverseBytes(byteRate));
        dos.writeShort(Short.reverseBytes((short) blockAlign));
        dos.writeShort(Short.reverseBytes((short) bitsPerSample));
        dos.writeBytes("data");
        dos.writeInt(Integer.reverseBytes(dataSize));
        dos.write(pcmData);
        dos.close();
    }

    private void uploadToAudD(java.io.File audioFile) {
        okhttp3.RequestBody fileBody = okhttp3.RequestBody.create(
                audioFile, okhttp3.MediaType.parse("audio/wav"));
        okhttp3.MultipartBody.Part filePart = okhttp3.MultipartBody.Part.createFormData(
                "file", "audio.wav", fileBody);
        okhttp3.RequestBody tokenBody = okhttp3.RequestBody.create(
                com.example.ldmusic.utils.ApiKeys.auddToken(this), okhttp3.MediaType.parse("text/plain"));
        okhttp3.RequestBody returnBody = okhttp3.RequestBody.create(
                "apple_music,spotify", okhttp3.MediaType.parse("text/plain"));

        currentRecognizeCall = ApiClient.getApiService().recognizeMusic(filePart, tokenBody, returnBody);

        currentRecognizeCall.enqueue(new Callback<JsonObject>() {
            @Override
            public void onResponse(Call<JsonObject> call, Response<JsonObject> response) {
                if (call.isCanceled()) return;
                if (!response.isSuccessful() || response.body() == null) {
                    Log.e(TAG, "AudD请求失败, HTTP状态码: " + response.code());
                    fallbackToSpeechRecognition("AudD请求失败，切换语音识别...");
                    return;
                }

                JsonObject body = response.body();
                Log.d(TAG, "AudD完整响应: " + body.toString());

                String status = body.has("status") ? body.get("status").getAsString() : "";

                if ("error".equals(status)) {
                    String errorMsg = "未知错误";
                    if (body.has("error") && !body.get("error").isJsonNull()) {
                        JsonObject error = body.getAsJsonObject("error");
                        if (error.has("error_message")) {
                            errorMsg = error.get("error_message").getAsString();
                        }
                    }
                    Log.e(TAG, "AudD返回错误: " + errorMsg);
                    fallbackToSpeechRecognition("音频识别失败，切换语音识别...");
                    return;
                }

                if ("success".equals(status)
                        && body.has("result") && !body.get("result").isJsonNull()) {
                    JsonObject result = body.getAsJsonObject("result");
                    if (result.has("title")) {
                        String title = result.get("title").getAsString();
                        String artist = result.has("artist") ? result.get("artist").getAsString() : "未知歌手";
                        Log.d(TAG, "AudD识别成功: " + title + " - " + artist);
                        searchKugouWithRecognizedText(title + " " + artist);
                        return;
                    }
                }

                Log.d(TAG, "AudD未匹配到歌曲, status=" + status);
                fallbackToSpeechRecognition("未识别到歌曲，请说出歌名...");
            }

            @Override
            public void onFailure(Call<JsonObject> call, Throwable t) {
                if (call.isCanceled()) return;
                Log.e(TAG, "AudD网络请求失败", t);
                fallbackToSpeechRecognition("网络错误，切换语音识别...");
            }
        });
    }

    private void fallbackToSpeechRecognition(String hintMsg) {
        runOnUiThread(() -> {
            if (recognizeTvStatus != null) recognizeTvStatus.setText(hintMsg);
        });
        recognizeHandler.postDelayed(() -> {
            try {
                Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN");
                intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "请说出歌曲名称");
                intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
                startActivityForResult(intent, REQUEST_SPEECH_RECOGNITION);
            } catch (Exception e) {
                Log.e(TAG, "语音识别不可用", e);
                showRecognizeFail("语音识别不可用，请重试");
            }
        }, 800);
    }

    private void showRecognizeFail(String msg) {
        runOnUiThread(() -> {
            if (recognizeTvStatus != null) recognizeTvStatus.setText(msg);
            if (recognizeTvFail != null) recognizeTvFail.setVisibility(View.VISIBLE);
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_SPEECH_RECOGNITION && resultCode == RESULT_OK && data != null) {
            java.util.ArrayList<String> results = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (results != null && !results.isEmpty()) {
                String songName = results.get(0).trim();
                Log.d(TAG, "语音识别结果: " + songName);
                if (!songName.isEmpty()) {
                    searchKugouWithRecognizedText(songName);
                    return;
                }
            }
        }
        if (requestCode == REQUEST_SPEECH_RECOGNITION) {
            showRecognizeFail("未获取到语音内容，请重试");
        }
    }

    private void searchKugouWithRecognizedText(String text) {
        runOnUiThread(() -> {
            if (recognizeTvStatus != null) recognizeTvStatus.setText("识别到: " + text + "，正在搜索...");
        });

        currentRecognizeCall = null;
        OnlineMusicSource.search(text, new Callback<JsonObject>() {
            @Override
            public void onResponse(Call<JsonObject> call, Response<JsonObject> response) {
                if (response.isSuccessful() && response.body() != null) {
                    JsonObject body = response.body();
                    if (body.has("code") && body.get("code").getAsInt() == 200) {
                        JsonObject data = body.getAsJsonObject("data");
                        if (data.has("songs") && data.getAsJsonArray("songs").size() > 0) {
                            JsonObject songObj = data.getAsJsonArray("songs").get(0).getAsJsonObject();

                            String name = songObj.has("name") ? songObj.get("name").getAsString() : text;
                            String singer = songObj.has("singer") ? songObj.get("singer").getAsString() : "未知歌手";
                            long n = songObj.has("n") ? songObj.get("n").getAsLong() : 1;
                            String image = songObj.has("image") && !songObj.get("image").isJsonNull()
                                    ? songObj.get("image").getAsString() : "";
                            String hash = "";
                            if (songObj.has("hash") && songObj.get("hash").isJsonObject()) {
                                JsonObject hashObj = songObj.getAsJsonObject("hash");
                                if (hashObj.has("128") && !hashObj.get("128").isJsonNull()) {
                                    hash = hashObj.get("128").getAsString();
                                }
                            }
                            if (image.startsWith("http://")) {
                                image = image.replaceFirst("http://", "https://");
                            }

                            fetchPlayUrlAndShow(name, singer, String.valueOf(n), image, hash);
                            return;
                        }
                    }
                }
                showRecognizeFail("未在酷狗找到该歌曲");
            }

            @Override
            public void onFailure(Call<JsonObject> call, Throwable t) {
                showRecognizeFail("网络错误");
            }
        });
    }

    private void fetchPlayUrlAndShow(String songName, String singer, String n, String cover, String hash) {
        long songId;
        try {
            songId = Long.parseLong(n);
        } catch (Exception e) {
            showRecognizeFail("该歌曲暂无播放资源");
            return;
        }

        OnlineMusicSource.resolve(songId, new Callback<JsonObject>() {
            @Override
            public void onResponse(Call<JsonObject> call, Response<JsonObject> response) {
                if (response.isSuccessful() && response.body() != null) {
                    try {
                        JsonObject result = response.body();
                        if (result.has("code") && result.get("code").getAsInt() == 200) {
                            JsonObject data = result.getAsJsonObject("data");

                            String playUrl = null;
                            if (data.has("play_url") && !data.get("play_url").isJsonNull()) {
                                playUrl = data.get("play_url").getAsString();
                            } else if (data.has("proxyUrl") && !data.get("proxyUrl").isJsonNull()) {
                                playUrl = data.get("proxyUrl").getAsString();
                            } else if (data.has("url") && !data.get("url").isJsonNull()) {
                                playUrl = data.get("url").getAsString();
                            }

                            String realHash = hash;
                            if (data.has("hash") && data.get("hash").isJsonObject()) {
                                JsonObject hashObj = data.getAsJsonObject("hash");
                                if (hashObj.has("128") && !hashObj.get("128").isJsonNull()) {
                                    realHash = hashObj.get("128").getAsString();
                                }
                            }

                            final String finalHash = realHash;
                            final String finalUrl = playUrl;

                            if (finalUrl != null && !finalUrl.isEmpty()) {
                                runOnUiThread(() -> showRecognizeResult(songName, singer, finalUrl, cover, finalHash));
                            } else {
                                showRecognizeFail("该歌曲暂无播放资源");
                            }
                        } else {
                            showRecognizeFail("获取播放链接失败");
                        }
                    } catch (Exception e) {
                        showRecognizeFail("解析失败");
                    }
                }
            }

            @Override
            public void onFailure(Call<JsonObject> call, Throwable t) {
                showRecognizeFail("网络错误");
            }
        });
    }

    private void showRecognizeResult(String songName, String artist, String playUrl,
                                     String cover, String hash) {
        if (recognizeLayoutIdle == null || recognizeLayoutResult == null) return;
        recognizeLayoutIdle.setVisibility(View.GONE);
        recognizeLayoutResult.setVisibility(View.VISIBLE);
        recognizeTvTitle.setText(songName);
        recognizeTvArtist.setText(artist);

        recognizeBtnPlay.setOnClickListener(v -> {
            com.example.ldmusic.model.SongInfo song = new com.example.ldmusic.model.SongInfo(
                    songName, artist, playUrl, 0);
            song.setImageUrl(cover);
            song.setHash(hash);

            LyricsHelper.preloadLyrics(songName, artist, hash, song.getOnlineId(), new LyricsHelper.LyricsCallback() {
                @Override
                public void onLyricsFound(String p, String s) {
                    song.setLyrics(p);
                    song.setSyncedLyrics(s);
                    runOnUiThread(() -> {
                        playerManager.playSong(song);
                        updateMiniPlayer(songName, artist, true);
                        ToastUtils.show(MainActivity.this, "正在播放: " + songName);
                    });
                }
                @Override public void onLyricsNotFound() {
                    runOnUiThread(() -> {
                        playerManager.playSong(song);
                        updateMiniPlayer(songName, artist, true);
                        ToastUtils.show(MainActivity.this, "正在播放: " + songName);
                    });
                }
                @Override public void onError(String m) {
                    runOnUiThread(() -> {
                        playerManager.playSong(song);
                        updateMiniPlayer(songName, artist, true);
                        ToastUtils.show(MainActivity.this, "正在播放: " + songName);
                    });
                }
            });
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_AUDIO_PERMISSION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                showRecognizeBottomSheet();
            } else {
                ToastUtils.show(this, "需要麦克风权限才能使用听歌识曲");
            }
        }
    }

}




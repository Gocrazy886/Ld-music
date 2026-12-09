package com.example.ldmusic;

import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.Animation;
import android.view.animation.LinearInterpolator;
import android.view.animation.RotateAnimation;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.bumptech.glide.Glide;
import com.example.ldmusic.model.LyricLine;
import com.example.ldmusic.model.SongInfo;
import com.example.ldmusic.player.MusicPlayerManager;
import com.example.ldmusic.utils.FavoritesManager;
import com.example.ldmusic.utils.LyricsHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class FullPlayerActivity extends AppCompatActivity implements MusicPlayerManager.OnPlayStateChangeListener {

    private static final String TAG = "FullPlayerActivity";

    private ImageView btnBack, btnPrevious, btnPlayPause, btnNext, ivAlbumArt, btnFavorite;
    private TextView tvSongTitle, tvArtist, tvCurrentTime, tvTotalTime;
    private LinearLayout lyricsContainer, lyricsLineContainer;
    private ScrollView svLyrics;
    private SeekBar seekBar;

    private MusicPlayerManager playerManager;
    private RotateAnimation rotateAnimation;
    private boolean isRotating = false;
    private boolean isLyricsVisible = false;

    private List<LyricLine> lyricLines;
    private List<TextView> lyricLineViews;
    private int currentLyricLine = -1;
    private int normalColor;
    private int highlightColor;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_full_player);
        com.example.ldmusic.utils.SPUtils.init(this);
        com.example.ldmusic.utils.ThemeManager.apply(getWindow().getDecorView(),
                com.example.ldmusic.utils.SPUtils.getBoolean("dark_mode", false));

        setupEdgeToEdge();
        initViews();
        initPlayer();
        initRotateAnimation();
        initLyricsColors();
        setupListeners();
        updateUI();
    }

    private void setupEdgeToEdge() {
        View rootView = findViewById(android.R.id.content).getRootView();
        int currentNightMode = com.example.ldmusic.utils.SPUtils.getBoolean("dark_mode", false)
            ? android.content.res.Configuration.UI_MODE_NIGHT_YES
            : android.content.res.Configuration.UI_MODE_NIGHT_NO;
        boolean isDarkMode = currentNightMode == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        WindowInsetsControllerCompat controller = ViewCompat.getWindowInsetsController(rootView);
        if (controller != null) {
            controller.setAppearanceLightStatusBars(!isDarkMode);
        }
        View innerLayout = findViewById(R.id.innerLayout);
        ViewCompat.setOnApplyWindowInsetsListener(innerLayout, (v, windowInsets) -> {
            Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(insets.left, insets.top, insets.right, insets.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        initLyricsColors();
        if (playerManager != null) {
            updateUI();
            if (playerManager.isPlaying() && !isLyricsVisible) {
                startRotation();
            }
        }
    }

    private void initViews() {
        btnBack = findViewById(R.id.btnBack);
        btnPrevious = findViewById(R.id.btnPrevious);
        btnPlayPause = findViewById(R.id.btnPlayPause);
        btnNext = findViewById(R.id.btnNext);
        ivAlbumArt = findViewById(R.id.ivAlbumArt);
        btnFavorite = findViewById(R.id.btnFavorite);
        tvSongTitle = findViewById(R.id.tvSongTitle);
        tvArtist = findViewById(R.id.tvArtist);
        tvCurrentTime = findViewById(R.id.tvCurrentTime);
        tvTotalTime = findViewById(R.id.tvTotalTime);
        seekBar = findViewById(R.id.seekBar);
        lyricsContainer = findViewById(R.id.lyricsContainer);
        svLyrics = findViewById(R.id.svLyrics);
        lyricsLineContainer = findViewById(R.id.lyricsLineContainer);
    }

    private void initPlayer() {
        playerManager = MusicPlayerManager.getInstance();
        playerManager.init(getApplicationContext());
        playerManager.addListener(this);
    }

    private void initRotateAnimation() {
        rotateAnimation = new RotateAnimation(
                0f, 360f,
                Animation.RELATIVE_TO_SELF, 0.5f,
                Animation.RELATIVE_TO_SELF, 0.5f
        );
        rotateAnimation.setDuration(20000);
        rotateAnimation.setRepeatCount(Animation.INFINITE);
        rotateAnimation.setInterpolator(new LinearInterpolator());
    }

    private void initLyricsColors() {
        int currentNightMode = com.example.ldmusic.utils.SPUtils.getBoolean("dark_mode", false)
            ? android.content.res.Configuration.UI_MODE_NIGHT_YES
            : android.content.res.Configuration.UI_MODE_NIGHT_NO;
        boolean isDark = currentNightMode == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        normalColor = isDark ? Color.parseColor("#E0E0E0") : Color.parseColor("#333333");
        highlightColor = Color.parseColor("#667eea");
    }

    private void setupListeners() {
        btnBack.setOnClickListener(v -> finish());
        btnPrevious.setOnClickListener(v -> playerManager.previous());
        btnPlayPause.setOnClickListener(v -> playerManager.togglePlay());
        btnNext.setOnClickListener(v -> playerManager.next());

        btnFavorite.setOnClickListener(v -> {
            SongInfo song = playerManager.getCurrentSong();
            if (song == null) return;
            boolean isNowFav = FavoritesManager.toggleFavorite(song);
            btnFavorite.setImageResource(isNowFav ? R.drawable.ic_heart_filled : R.drawable.ic_heart_outline);
            btnFavorite.animate()
                    .scaleX(1.4f).scaleY(1.4f)
                    .setDuration(150)
                    .withEndAction(() -> {
                        btnFavorite.animate()
                                .scaleX(1f).scaleY(1f)
                                .setDuration(150)
                                .start();
                    })
                    .start();
            com.example.ldmusic.utils.ToastUtils.show(this,
                    isNowFav ? "已添加到我的喜欢" : "已取消收藏");
        });

        ivAlbumArt.setOnClickListener(v -> showLyrics());
        lyricsContainer.setOnClickListener(v -> showAlbumArt());
        svLyrics.setOnClickListener(v -> showAlbumArt());

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) playerManager.seekTo(progress);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
    }

    @Override
    public void onSongChanged(SongInfo song) {
        runOnUiThread(() -> {
            if (isLyricsVisible) {
                isLyricsVisible = false;
                lyricsContainer.setVisibility(View.GONE);
                ivAlbumArt.setVisibility(View.VISIBLE);
            }
            clearLyricsState();
            if (song != null) {
                tvSongTitle.setText(song.getTitle() != null && !song.getTitle().isEmpty() ? song.getTitle() : "未知歌曲");
                tvArtist.setText(song.getArtist() != null && !song.getArtist().isEmpty() ? song.getArtist() : "未知歌手");
                String imageUrl = song.getImageUrl();
                if (imageUrl != null && !imageUrl.isEmpty()) {
                    Glide.with(this).load(imageUrl).circleCrop().placeholder(R.drawable.cover_default).error(R.drawable.cover_default).into(ivAlbumArt);
                } else {
                    Glide.with(this).load(R.drawable.cover_default).circleCrop().into(ivAlbumArt);
                }
                btnFavorite.setImageResource(FavoritesManager.isFavorite(song)
                        ? R.drawable.ic_heart_filled : R.drawable.ic_heart_outline);
                preloadLyricsForSong(song);
            } else {
                tvSongTitle.setText("未播放");
                tvArtist.setText("-");
                Glide.with(this).load(R.drawable.cover_default).circleCrop().into(ivAlbumArt);
                btnFavorite.setImageResource(R.drawable.ic_heart_outline);
            }
            if (playerManager.isPlaying()) startRotation(); else stopRotation();
        });
    }

    private void preloadLyricsForSong(SongInfo song) {
        if (song.getSyncedLyrics() != null && !song.getSyncedLyrics().isEmpty()) return;

        LyricsHelper.preloadLyrics(song.getTitle(), song.getArtist(), song.getHash(), song.getOnlineId(), new LyricsHelper.LyricsCallback() {
            @Override
            public void onLyricsFound(String plainLyrics, String syncedLyrics) {
                song.setLyrics(plainLyrics);
                song.setSyncedLyrics(syncedLyrics);
                runOnUiThread(() -> {
                    if (isLyricsVisible) {
                        lyricLines = parseSyncedLyrics(syncedLyrics);
                        buildLyricLineViews();
                        currentLyricLine = -1;
                        updateLyricsHighlight(playerManager.getCurrentPosition());
                    }
                });
            }
            @Override
            public void onLyricsNotFound() {}
            @Override
            public void onError(String m) {}
        });
    }

    private void showLyrics() {
        if (isLyricsVisible) return;
        isLyricsVisible = true;
        stopRotation();

        ivAlbumArt.setVisibility(View.GONE);
        lyricsContainer.setVisibility(View.VISIBLE);

        SongInfo currentSong = playerManager.getCurrentSong();
        if (currentSong == null) {
            clearLyricsState();
            showPlainLyrics("未在播放");
            return;
        }

        if (currentSong.getSyncedLyrics() != null && !currentSong.getSyncedLyrics().isEmpty()) {
            lyricLines = parseSyncedLyrics(currentSong.getSyncedLyrics());
            buildLyricLineViews();
            currentLyricLine = -1;
            updateLyricsHighlight(playerManager.getCurrentPosition());
        } else if (currentSong.getLyrics() != null && !currentSong.getLyrics().isEmpty()) {
            clearLyricsState();
            showPlainLyrics(currentSong.getLyrics());
        } else {
            clearLyricsState();
            tvLyricsFallback("正在加载歌词...");
            fetchLyricsOnDemand(currentSong);
        }
    }

    private void showAlbumArt() {
        if (!isLyricsVisible) return;
        isLyricsVisible = false;
        lyricsContainer.setVisibility(View.GONE);
        ivAlbumArt.setVisibility(View.VISIBLE);
        if (playerManager.isPlaying()) startRotation();
    }

    private void showPlainLyrics(String text) {
        lyricsLineContainer.removeAllViews();
        lyricLineViews = null;
        lyricLines = null;
        TextView tv = createLineTextView();
        tv.setText(text);
        tv.setTextColor(normalColor);
        lyricsLineContainer.addView(tv);
    }

    private void tvLyricsFallback(String text) {
        lyricsLineContainer.removeAllViews();
        lyricLineViews = null;
        lyricLines = null;
        TextView tv = createLineTextView();
        tv.setText(text);
        tv.setTextColor(normalColor);
        lyricsLineContainer.addView(tv);
    }

    private void fetchLyricsOnDemand(SongInfo song) {
        LyricsHelper.preloadLyrics(song.getTitle(), song.getArtist(), song.getHash(), song.getOnlineId(), new LyricsHelper.LyricsCallback() {
            @Override
            public void onLyricsFound(String plainLyrics, String syncedLyrics) {
                song.setLyrics(plainLyrics);
                song.setSyncedLyrics(syncedLyrics);
                runOnUiThread(() -> {
                    if (isLyricsVisible) {
                        if (syncedLyrics != null && !syncedLyrics.isEmpty()) {
                            lyricLines = parseSyncedLyrics(syncedLyrics);
                            buildLyricLineViews();
                            currentLyricLine = -1;
                            updateLyricsHighlight(playerManager.getCurrentPosition());
                        } else {
                            showPlainLyrics(plainLyrics);
                        }
                    }
                });
            }
            @Override
            public void onLyricsNotFound() {
                runOnUiThread(() -> { if (isLyricsVisible) showPlainLyrics("暂无歌词"); });
            }
            @Override
            public void onError(String message) {
                runOnUiThread(() -> { if (isLyricsVisible) showPlainLyrics("歌词加载失败"); });
            }
        });
    }

    private TextView createLineTextView() {
        TextView tv = new TextView(this);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        tv.setTextColor(normalColor);
        tv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dpToPx(10);
        tv.setLayoutParams(params);
        tv.setOnClickListener(v -> showAlbumArt());
        return tv;
    }

    private void buildLyricLineViews() {
        lyricsLineContainer.removeAllViews();
        lyricLineViews = new ArrayList<>();

        if (lyricLines == null || lyricLines.isEmpty()) return;

        for (LyricLine line : lyricLines) {
            TextView tv = createLineTextView();
            tv.setText(line.getText());
            tv.setTextColor(normalColor);
            lyricsLineContainer.addView(tv);
            lyricLineViews.add(tv);
        }
    }

    private void updateLyricsHighlight(int positionMs) {
        if (lyricLines == null || lyricLines.isEmpty() || lyricLineViews == null) return;

        int newLine = -1;
        for (int i = lyricLines.size() - 1; i >= 0; i--) {
            if (positionMs >= lyricLines.get(i).getTimeMs()) {
                newLine = i;
                break;
            }
        }

        if (newLine == currentLyricLine) return;

        if (currentLyricLine >= 0 && currentLyricLine < lyricLineViews.size()) {
            TextView old = lyricLineViews.get(currentLyricLine);
            old.setTextColor(normalColor);
            old.setTypeface(Typeface.DEFAULT);
            old.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        }

        currentLyricLine = newLine;

        if (currentLyricLine >= 0 && currentLyricLine < lyricLineViews.size()) {
            TextView current = lyricLineViews.get(currentLyricLine);
            current.setTextColor(highlightColor);
            current.setTypeface(Typeface.DEFAULT_BOLD);
            current.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
            scrollToCurrentLine();
        }
    }

    private void scrollToCurrentLine() {
        if (currentLyricLine < 0 || currentLyricLine >= lyricLineViews.size()) return;
        svLyrics.post(() -> {
            View target = lyricLineViews.get(currentLyricLine);
            int scrollTarget = target.getTop() - svLyrics.getHeight() / 2 + target.getHeight() / 2;
            svLyrics.smoothScrollTo(0, Math.max(0, scrollTarget));
        });
    }

    private int dpToPx(int dp) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, getResources().getDisplayMetrics());
    }

    private List<LyricLine> parseSyncedLyrics(String synced) {
        List<LyricLine> lines = new ArrayList<>();
        Pattern pattern = Pattern.compile("\\[(\\d{2}):(\\d{2})[.:](\\d{2,3})\\]");
        String normalized = synced.replace("\r\n", "\n").replace("\r", "\n");
        for (String rawLine : normalized.split("\n")) {
            if (rawLine.trim().matches("^\\[(id|ar|ti|by|hash|al|sign|qq|total|offset):.*\\]")) continue;
            Matcher matcher = pattern.matcher(rawLine);
            if (matcher.find()) {
                int min = Integer.parseInt(matcher.group(1));
                int sec = Integer.parseInt(matcher.group(2));
                String msStr = matcher.group(3);
                int ms = msStr.length() == 2 ? Integer.parseInt(msStr) * 10 : Integer.parseInt(msStr);
                int timeMs = min * 60000 + sec * 1000 + ms;
                String text = rawLine.substring(matcher.end()).trim();
                if (!text.isEmpty()) {
                    lines.add(new LyricLine(timeMs, text));
                }
            }
        }
        return lines;
    }

    private void clearLyricsState() {
        lyricLines = null;
        lyricLineViews = null;
        currentLyricLine = -1;
        if (lyricsLineContainer != null) lyricsLineContainer.removeAllViews();
    }

    private void updateUI() {
        if (playerManager == null) return;
        SongInfo currentSong = playerManager.getCurrentSong();
        if (currentSong != null) {
            tvSongTitle.setText(currentSong.getTitle() != null && !currentSong.getTitle().isEmpty() ? currentSong.getTitle() : "未知歌曲");
            tvArtist.setText(currentSong.getArtist() != null && !currentSong.getArtist().isEmpty() ? currentSong.getArtist() : "未知歌手");
            String imageUrl = currentSong.getImageUrl();
            if (imageUrl != null && !imageUrl.isEmpty()) {
                Glide.with(this).load(imageUrl).circleCrop().placeholder(R.drawable.cover_default).error(R.drawable.cover_default).into(ivAlbumArt);
            } else {
                Glide.with(this).load(R.drawable.cover_default).circleCrop().into(ivAlbumArt);
            }
            btnFavorite.setImageResource(FavoritesManager.isFavorite(currentSong)
                    ? R.drawable.ic_heart_filled : R.drawable.ic_heart_outline);
        } else {
            tvSongTitle.setText("未播放");
            tvArtist.setText("-");
            Glide.with(this).load(R.drawable.cover_default).circleCrop().into(ivAlbumArt);
            btnFavorite.setImageResource(R.drawable.ic_heart_outline);
        }
        updatePlayButton();
        updateProgress();
        if (playerManager.isPlaying() && !isLyricsVisible) startRotation();
        else stopRotation();
    }

    private void updateProgress() {
        int position = playerManager.getCurrentPosition();
        int duration = playerManager.getDuration();
        seekBar.setMax(duration);
        seekBar.setProgress(position);
        tvCurrentTime.setText(formatTime(position));
        tvTotalTime.setText(formatTime(duration));
    }

    private void startRotation() {
        if (!isRotating) { ivAlbumArt.startAnimation(rotateAnimation); isRotating = true; }
    }

    private void stopRotation() {
        if (isRotating) { ivAlbumArt.clearAnimation(); isRotating = false; }
    }

    @Override
    public void onPlayStateChanged(boolean isPlaying) {
        runOnUiThread(() -> {
            updatePlayButton();
            if (isPlaying && !isLyricsVisible) startRotation(); else stopRotation();
        });
    }

    @Override
    public void onProgressChanged(int position, int duration) {
        runOnUiThread(() -> {
            seekBar.setMax(duration);
            seekBar.setProgress(position);
            tvCurrentTime.setText(formatTime(position));
            tvTotalTime.setText(formatTime(duration));
            if (isLyricsVisible && lyricLines != null) updateLyricsHighlight(position);
        });
    }

    private void updatePlayButton() {
        btnPlayPause.setImageResource(playerManager.isPlaying() ?
            android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play);
    }

    private String formatTime(int milliseconds) {
        int seconds = milliseconds / 1000;
        return String.format("%02d:%02d", seconds / 60, seconds % 60);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (isRotating) stopRotation();
        clearLyricsState();
        playerManager.removeListener(this);
    }
}
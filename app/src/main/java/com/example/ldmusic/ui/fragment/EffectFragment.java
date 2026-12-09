package com.example.ldmusic.ui.fragment;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.ldmusic.R;
import com.example.ldmusic.utils.ToastUtils;
import com.example.ldmusic.view.AudioSpectrumView;

public class EffectFragment extends Fragment {

    private AudioSpectrumView spectrumView;
    private LinearLayout spectrumCard, controlsCard;
    private LinearLayout themeChipsContainer;
    private TextView btnModeBars, btnModeWave, btnModePulse;
    private TextView tvBarCount, tvSpeed, tvWidth, tvStatus, tvModeLabel;
    private View statusDot;
    private SeekBar seekBarCount, seekSpeed, seekWidth;
    private Button btnToggle;
    private TextView btnReset;

    private boolean isSpectrumEnabled = false;
    private int currentMode = AudioSpectrumView.MODE_BARS;
    private int currentTheme = 0;

    private static final String[] THEME_NAMES = {"极光", "深海", "落日", "翡翠", "樱花"};
    private static final String[] MODE_LABELS = {"柱状", "波浪", "脉冲"};

    private static final int[][] THEMES = {
            {0xFF667eea, 0xFF764ba2},
            {0xFF00b4db, 0xFF0083b0},
            {0xFFf12711, 0xFFf5af19},
            {0xFF11998e, 0xFF38ef7d},
            {0xFFee9ca7, 0xFFffdde1}
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_effect, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        initViews(view);
        setupSpectrumCard();
        setupControlsCard();
        setupThemeChips();
        setupModeButtons();
        setupToggle();
        applyDefaults();
    }

    private void initViews(View view) {
        spectrumView = view.findViewById(R.id.spectrumView);
        spectrumCard = view.findViewById(R.id.spectrumCard);
        controlsCard = view.findViewById(R.id.controlsCard);
        themeChipsContainer = view.findViewById(R.id.themeChipsContainer);
        btnModeBars = view.findViewById(R.id.btnModeBars);
        btnModeWave = view.findViewById(R.id.btnModeWave);
        btnModePulse = view.findViewById(R.id.btnModePulse);
        tvBarCount = view.findViewById(R.id.tvBarCount);
        tvSpeed = view.findViewById(R.id.tvSpeed);
        tvWidth = view.findViewById(R.id.tvWidth);
        tvStatus = view.findViewById(R.id.tvStatus);
        tvModeLabel = view.findViewById(R.id.tvModeLabel);
        statusDot = view.findViewById(R.id.statusDot);
        seekBarCount = view.findViewById(R.id.seekBarCount);
        seekSpeed = view.findViewById(R.id.seekSpeed);
        seekWidth = view.findViewById(R.id.seekWidth);
        btnToggle = view.findViewById(R.id.btnToggle);
        btnReset = view.findViewById(R.id.btnReset);
    }

    private void setupSpectrumCard() {
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setCornerRadius(dpToPx(18));
        cardBg.setColor(ContextCompat.getColor(requireContext(), R.color.spectrum_card_bg));
        spectrumCard.setBackground(cardBg);
    }

    private void setupThemeChips() {
        for (int i = 0; i < THEME_NAMES.length; i++) {
            TextView chip = createChip(THEME_NAMES[i], i);
            themeChipsContainer.addView(chip);

            if (i < THEME_NAMES.length - 1) {
                View spacer = new View(requireContext());
                spacer.setLayoutParams(new LinearLayout.LayoutParams(dpToPx(8), 0));
                themeChipsContainer.addView(spacer);
            }
        }
        updateThemeChipStyles(0);
    }

    private TextView createChip(String name, int index) {
        TextView chip = new TextView(requireContext());
        chip.setText(name);
        chip.setTextSize(13);
        chip.setGravity(Gravity.CENTER);
        int pxH = dpToPx(36);
        int pxW = dpToPx(68);
        chip.setLayoutParams(new LinearLayout.LayoutParams(pxW, pxH));
        chip.setClickable(true);
        chip.setFocusable(true);
        chip.setOnClickListener(v -> {
            currentTheme = index;
            spectrumView.setColorTheme(THEMES[index][0], THEMES[index][1]);
            updateThemeChipStyles(index);
        });
        return chip;
    }

    private void updateThemeChipStyles(int selectedIndex) {
        for (int i = 0; i < themeChipsContainer.getChildCount(); i++) {
            View child = themeChipsContainer.getChildAt(i);
            if (!(child instanceof TextView)) continue;
            TextView chip = (TextView) child;
            int chipIndex = -1;
            for (int j = 0; j < THEME_NAMES.length; j++) {
                if (THEME_NAMES[j].equals(chip.getText().toString())) {
                    chipIndex = j;
                    break;
                }
            }
            if (chipIndex < 0) continue;

            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dpToPx(18));

            if (chipIndex == selectedIndex) {
                bg.setGradientType(GradientDrawable.LINEAR_GRADIENT);
                bg.setOrientation(GradientDrawable.Orientation.TL_BR);
                bg.setColors(
                        new int[]{THEMES[chipIndex][0], THEMES[chipIndex][1]}, null);
                chip.setBackground(bg);
                chip.setTextColor(Color.WHITE);
            } else {
                bg.setColor(Color.TRANSPARENT);
                int strokeColor = ContextCompat.getColor(requireContext(), R.color.divider);
                bg.setStroke(dpToPx(1), strokeColor);
                chip.setBackground(bg);
                chip.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
            }
        }
    }

    private void setupModeButtons() {
        btnModeBars.setOnClickListener(v -> switchMode(AudioSpectrumView.MODE_BARS));
        btnModeWave.setOnClickListener(v -> switchMode(AudioSpectrumView.MODE_WAVE));
        btnModePulse.setOnClickListener(v -> switchMode(AudioSpectrumView.MODE_PULSE));
        updateModeStyles();
    }

    private void switchMode(int mode) {
        currentMode = mode;
        spectrumView.setMode(mode);
        tvModeLabel.setText(MODE_LABELS[mode]);
        updateModeStyles();
    }

    private void updateModeStyles() {
        TextView[] buttons = {btnModeBars, btnModeWave, btnModePulse};
        int[] modes = {AudioSpectrumView.MODE_BARS, AudioSpectrumView.MODE_WAVE, AudioSpectrumView.MODE_PULSE};
        int accentColor = THEMES[currentTheme][0];

        for (int i = 0; i < buttons.length; i++) {
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dpToPx(12));

            if (modes[i] == currentMode) {
                bg.setColor(accentColor);
                buttons[i].setBackground(bg);
                buttons[i].setTextColor(Color.WHITE);
            } else {
                int bg2 = ContextCompat.getColor(requireContext(), R.color.card_background);
                bg.setColor(bg2);
                int strokeColor = ContextCompat.getColor(requireContext(), R.color.divider);
                bg.setStroke(dpToPx(1), strokeColor);
                buttons[i].setBackground(bg);
                buttons[i].setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
            }
        }
    }

    private void setupControlsCard() {
        int tint = ContextCompat.getColor(requireContext(), R.color.effect_slider_tint);
        seekBarCount.setProgressTintList(ColorStateList.valueOf(tint));
        seekBarCount.setThumbTintList(ColorStateList.valueOf(tint));
        seekSpeed.setProgressTintList(ColorStateList.valueOf(tint));
        seekSpeed.setThumbTintList(ColorStateList.valueOf(tint));
        seekWidth.setProgressTintList(ColorStateList.valueOf(tint));
        seekWidth.setThumbTintList(ColorStateList.valueOf(tint));

        seekBarCount.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int count = progress + 4;
                spectrumView.setBarCount(count);
                tvBarCount.setText(String.valueOf(count));
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        seekSpeed.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                spectrumView.setAnimationSpeed(progress);
                tvSpeed.setText(String.valueOf(progress));
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        seekWidth.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                spectrumView.setBarWidth(progress);
                tvWidth.setText(String.valueOf(progress));
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
    }

    private void setupToggle() {
        GradientDrawable toggleBg = new GradientDrawable();
        toggleBg.setCornerRadius(dpToPx(14));
        toggleBg.setColor(0xFF9E9E9E);
        btnToggle.setBackground(toggleBg);

        btnToggle.setOnClickListener(v -> {
            isSpectrumEnabled = !isSpectrumEnabled;
            if (isSpectrumEnabled) {
                spectrumView.startAnimation();
                btnToggle.setText("关闭特效");
                tvStatus.setText("● 运行中");
                statusDot.setVisibility(View.VISIBLE);
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(dpToPx(14));
                bg.setColors(
                        new int[]{THEMES[currentTheme][0], THEMES[currentTheme][1]}, null);
                btnToggle.setBackground(bg);
            } else {
                spectrumView.stopAnimation();
                btnToggle.setText("开启特效");
                tvStatus.setText("○ 已暂停");
                statusDot.setVisibility(View.GONE);
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(dpToPx(14));
                bg.setColor(0xFF9E9E9E);
                btnToggle.setBackground(bg);
            }
            ToastUtils.show(getContext(), isSpectrumEnabled ? "已开启" : "已关闭");
        });

        btnReset.setOnClickListener(v -> {
            resetToDefaults();
            ToastUtils.show(getContext(), "已重置为默认设置");
        });
    }

    private void applyDefaults() {
        seekBarCount.setProgress(20);
        seekSpeed.setProgress(50);
        seekWidth.setProgress(10);
        spectrumView.setBarCount(24);
        spectrumView.setAnimationSpeed(50);
        spectrumView.setBarWidth(10);
        spectrumView.setColorTheme(THEMES[0][0], THEMES[0][1]);
        spectrumView.setMode(AudioSpectrumView.MODE_BARS);
        tvBarCount.setText("24");
        tvSpeed.setText("50");
        tvWidth.setText("10");
        tvModeLabel.setText("柱状");
        tvStatus.setText("○ 已暂停");
        statusDot.setVisibility(View.GONE);
        btnToggle.setText("开启特效");
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dpToPx(14));
        bg.setColor(0xFF9E9E9E);
        btnToggle.setBackground(bg);
    }

    private void resetToDefaults() {
        currentTheme = 0;
        currentMode = AudioSpectrumView.MODE_BARS;
        isSpectrumEnabled = false;
        applyDefaults();
        spectrumView.stopAnimation();
        updateThemeChipStyles(0);
        updateModeStyles();
    }

    private int dpToPx(int dp) {
        return (int) (dp * getResources().getDisplayMetrics().density + 0.5f);
    }
}

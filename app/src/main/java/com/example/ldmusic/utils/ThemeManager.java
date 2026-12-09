package com.example.ldmusic.utils;

import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.widget.ImageViewCompat;

import com.example.ldmusic.R;

import java.util.HashMap;
import java.util.Map;

/**
 * Telegram 式主题切换。
 *
 * 核心思路和 Telegram 一样：不动系统 uiMode，因此 Activity 不会重建，
 * 页面、播放状态、列表滚动位置全部保留；切换时只把视图树上已有的颜色
 * 按映射表换一遍，并给每个 View 打上"第几代主题"的标记。
 *
 * 同时挂在根视图的全局布局监听上，任何之后才创建出来的 View
 * （Fragment 首次显示、RecyclerView 滚动复用出的新行、弹窗内容）
 * 在第一次布局时就会被自动补上当前主题，不会出现"深色背景里蹦出一块白色"。
 */
public final class ThemeManager {

    /** 背景色映射：浅 -> 深 */
    private static final Map<Integer, Integer> BG_L2D = new HashMap<>();
    private static final Map<Integer, Integer> BG_D2L = new HashMap<>();

    /** 文字色映射：浅 -> 深（纯白视为"强调色上的文字"，保持不动） */
    private static final Map<Integer, Integer> FG_L2D = new HashMap<>();
    private static final Map<Integer, Integer> FG_D2L = new HashMap<>();

    /** 图标着色映射：与文字同源，但更亮一档 */
    private static final Map<Integer, Integer> TINT_L2D = new HashMap<>();
    private static final Map<Integer, Integer> TINT_D2L = new HashMap<>();

    private static volatile boolean dark = false;
    private static volatile int generation = 0;

    static {
        // ---------- 背景：纸面/卡片/输入框 ----------
        bg(0xFFFFFFFF, 0xFF101014);   // page_background / card_background / search_bg / popup
        bg(0xFFFAFAFA, 0xFF17171A);   // bottom_nav_light / bottom_nav_background
        bg(0xFFF5F5F5, 0xFF17171A);   // online_list_background
        bg(0xFFF0F0F0, 0xFF26262A);   // card_cover_background / album_art_background
        bg(0xFFE0E0E0, 0xFF2E2E33);   // divider / btn_cancel_bg / search_stroke
        bg(0xFFE9EBEF, 0xFF2E2E33);   // nav_focus_background
        bg(0xFFEEF0F5, 0xFF26262A);   // index_circle_bg
        bg(0xFFF4F5FA, 0xFF1E1E22);   // spectrum_card_bg
        bg(0xFFF5F7FA, 0xFF26262B);   // control_button_start
        bg(0xFFC3CFE2, 0xFF3A3A42);   // control_button_end
        bg(0xFFE3F2FD, 0xFF1E1E22);   // mini_player_light
        bg(0xFF1A1A1A, 0xFF0A0A0C);   // top_bar_dark（浅色时不用，主要给反向着色）
        bg(0xFF2C2C2C, 0xFF232326);   // mini_player_dark / bottom_nav_dark

        // ---------- 文字 ----------
        fg(0xFF333333, 0xFFEAEAEA);   // text_primary
        fg(0xFF1B1B1F, 0xFFF2F2F5);   // nav_item_active
        fg(0xFF000000, 0xFFF5F5F7);   // black
        fg(0xFF444444, 0xFFD6D6D6);   // effect_section_title
        fg(0xFF666666, 0xFFB4B4B8);   // text_secondary / btn_cancel_text
        fg(0xFF999999, 0xFF8A8A90);   // text_hint
        fg(0xFF9BA0A6, 0xFF8A8A90);   // nav_item_inactive
        fg(0xFF667EEA, 0xFF8B9CF7);   // index_circle_text / effect_slider_tint

        // ---------- 图标着色 ----------
        tint(0xFF333333, 0xFFEAEAEA);
        tint(0xFF1B1B1F, 0xFFF2F2F5);
        tint(0xFF000000, 0xFFF5F5F7);
        tint(0xFF444444, 0xFFD6D6D6);
        tint(0xFF666666, 0xFFB4B4B8);
        tint(0xFF999999, 0xFF8A8A90);
        tint(0xFF9BA0A6, 0xFF8A8A90);
        tint(0xFF667EEA, 0xFF8B9CF7);
    }

    private static void bg(int light, int darkColor) {
        BG_L2D.put(light, darkColor);
        // 反向时若目标色已被占用，保留先注册的那条，避免来回切换串色
        if (!BG_D2L.containsKey(darkColor)) BG_D2L.put(darkColor, light);
    }

    private static void fg(int light, int darkColor) {
        FG_L2D.put(light, darkColor);
        if (!FG_D2L.containsKey(darkColor)) FG_D2L.put(darkColor, light);
    }

    private static void tint(int light, int darkColor) {
        TINT_L2D.put(light, darkColor);
        if (!TINT_D2L.containsKey(darkColor)) TINT_D2L.put(darkColor, light);
    }

    private ThemeManager() {
    }

    public static boolean isDark() {
        return dark;
    }

    /** 对整个窗口立即换色，并挂上监听，让之后新增的 View 自动补色 */
    public static void apply(View root, boolean darkMode) {
        if (root == null) return;
        dark = darkMode;
        generation++;
        visit(root, generation, true);
        attach(root);
    }

    /**
     * 挂上根视图，之后新增的 View 在被布局时自动补色。
     * 同一个根视图重复调用只会挂一次。
     */
    public static void attach(final View root) {
        if (root == null) return;
        if (Boolean.TRUE.equals(root.getTag(R.id.theme_listener_attached))) return;
        root.setTag(R.id.theme_listener_attached, Boolean.TRUE);
        root.getViewTreeObserver().addOnGlobalLayoutListener(
                new ViewTreeObserver.OnGlobalLayoutListener() {
                    @Override
                    public void onGlobalLayout() {
                        if (!root.isAttachedToWindow()) {
                            ViewTreeObserver obs = root.getViewTreeObserver();
                            if (obs.isAlive()) obs.removeOnGlobalLayoutListener(this);
                            return;
                        }
                        // 只处理这一代主题里还没染过色的 View
                        visit(root, generation, false);
                    }
                });
    }

    private static void visit(View view, int gen, boolean force) {
        Integer tagged = (Integer) view.getTag(R.id.theme_gen);
        boolean fresh = force || tagged == null || tagged != gen;
        if (fresh) {
            style(view);
            view.setTag(R.id.theme_gen, gen);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0, n = group.getChildCount(); i < n; i++) {
                visit(group.getChildAt(i), gen, force);
            }
        }
    }

    private static void style(View view) {
        styleBackground(view);

        if (view instanceof TextView) {
            TextView tv = (TextView) view;
            Integer origText = (Integer) view.getTag(R.id.theme_orig_text);
            if (origText == null) {
                origText = tv.getCurrentTextColor();
                view.setTag(R.id.theme_orig_text, origText);
            }
            tv.setTextColor(fgMap(origText));

            Integer origHint = (Integer) view.getTag(R.id.theme_orig_hint);
            if (origHint == null && tv.getHint() != null) {
                origHint = tv.getCurrentHintTextColor();
                view.setTag(R.id.theme_orig_hint, origHint);
            }
            if (origHint != null) {
                tv.setHintTextColor(fgMap(origHint));
            }
        }

        if (view instanceof ImageView) {
            ImageView iv = (ImageView) view;
            Integer origTint = (Integer) view.getTag(R.id.theme_orig_tint);
            if (origTint == null && iv.getImageTintList() != null) {
                origTint = iv.getImageTintList().getDefaultColor();
                view.setTag(R.id.theme_orig_tint, origTint);
            }
            if (origTint != null) {
                ImageViewCompat.setImageTintList(iv,
                        android.content.res.ColorStateList.valueOf(tintMap(origTint)));
            }
        }

        if (view instanceof CompoundButton) {
            CompoundButton cb = (CompoundButton) view;
            Integer origTint = (Integer) view.getTag(R.id.theme_orig_btn_tint);
            if (origTint == null && cb.getButtonTintList() != null) {
                origTint = cb.getButtonTintList().getDefaultColor();
                view.setTag(R.id.theme_orig_btn_tint, origTint);
            }
            if (origTint != null) {
                cb.setButtonTintList(
                        android.content.res.ColorStateList.valueOf(tintMap(origTint)));
            }
        }
    }

    // ---------------------------------------------------------------- 背景

    private static void styleBackground(View view) {
        Drawable bgDrawable = view.getBackground();
        if (bgDrawable == null) return;

        // Ripple 包裹层：只处理里面的内容，水波纹本身不动
        if (bgDrawable instanceof RippleDrawable) {
            RippleDrawable ripple = (RippleDrawable) bgDrawable;
            for (int i = 0; i < ripple.getNumberOfLayers(); i++) {
                Drawable layer = ripple.getDrawable(i);
                if (layer != null && !(layer instanceof ColorDrawable)) {
                    recolor(layer, view, i == 0);
                }
            }
            return;
        }
        recolor(bgDrawable, view, true);
    }

    private static void recolor(Drawable d, View view, boolean primary) {
        if (d instanceof ColorDrawable) {
            Integer orig = (Integer) view.getTag(R.id.theme_orig_bg);
            if (orig == null) {
                orig = ((ColorDrawable) d).getColor();
                view.setTag(R.id.theme_orig_bg, orig);
            }
            view.setBackground(new ColorDrawable(bgMap(orig)));
            return;
        }

        if (d instanceof GradientDrawable) {
            GradientDrawable gd = (GradientDrawable) d;
            GradientDrawable target = (GradientDrawable) gd.mutate();
            int[] colors = target.getColors();
            if (colors != null && colors.length > 0) {
                // 渐变（如按钮的 上浅下深）：逐段映射，保留渐变方向与圆角
                int[] mapped = new int[colors.length];
                for (int i = 0; i < colors.length; i++) mapped[i] = bgMap(colors[i]);
                if (colors.length >= 2) {
                    target.setColors(mapped);
                } else {
                    target.setColor(mapped[0]);
                }
                return;
            }
            if (target.getColor() != null) {
                target.setColor(bgMap(target.getColor().getDefaultColor()));
            }
            return;
        }

        if (d instanceof LayerDrawable) {
            LayerDrawable ld = (LayerDrawable) d.mutate();
            for (int i = 0; i < ld.getNumberOfLayers(); i++) {
                Drawable child = ld.getDrawable(i);
                if (child == null) continue;
                if (child instanceof ColorDrawable) {
                    Integer orig = (Integer) view.getTag(R.id.theme_orig_bg);
                    if (orig == null) {
                        orig = ((ColorDrawable) child).getColor();
                        view.setTag(R.id.theme_orig_bg, orig);
                    }
                    ld.setDrawable(i, new ColorDrawable(bgMap(orig)));
                } else if (child instanceof GradientDrawable) {
                    recolor(child, view, true);
                }
            }
        }
    }

    // ---------------------------------------------------------------- 映射

    private static int bgMap(int color) {
        Map<Integer, Integer> m = dark ? BG_L2D : BG_D2L;
        Integer v = m.get(color);
        return v != null ? v : color;
    }

    private static int fgMap(int color) {
        Map<Integer, Integer> m = dark ? FG_L2D : FG_D2L;
        Integer v = m.get(color);
        return v != null ? v : color;
    }

    private static int tintMap(int color) {
        Map<Integer, Integer> m = dark ? TINT_L2D : TINT_D2L;
        Integer v = m.get(color);
        return v != null ? v : color;
    }
}

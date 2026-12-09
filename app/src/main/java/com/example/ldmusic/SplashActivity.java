package com.example.ldmusic;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.Window;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;

import com.example.ldmusic.utils.SPUtils;
import com.example.ldmusic.view.ShatterLogoView;

/**
 * 开屏页：白底 + 音符图标的碎裂重拼动画，播完进入登录页。
 */
public class SplashActivity extends AppCompatActivity {

    private ShatterLogoView logoView;
    private boolean navigated;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        SPUtils.init(this);
        Window window = getWindow();
        window.setStatusBarColor(android.graphics.Color.TRANSPARENT);
        window.setNavigationBarColor(ContextCompat.getColor(this, R.color.white));
        WindowCompat.getInsetsController(window, window.getDecorView())
                .setAppearanceLightStatusBars(true);
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            WindowCompat.getInsetsController(window, window.getDecorView())
                    .setAppearanceLightNavigationBars(true);
        }

        View decor = window.getDecorView();
        decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);

        setContentView(R.layout.activity_splash);

        logoView = findViewById(R.id.logoAnim);
        logoView.setOnFinishedListener(this::goNext);
        logoView.postDelayed(() -> {
            if (!isFinishing()) logoView.start();
        }, 80);
    }

    private void goNext() {
        if (navigated || isFinishing()) return;
        navigated = true;
        startActivity(new Intent(this, LoginActivity.class));
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }

    @Override
    protected void onDestroy() {
        if (logoView != null) logoView.stop();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        // 开屏页不响应返回
    }
}

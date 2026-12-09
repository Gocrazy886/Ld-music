package com.example.ldmusic;

import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.view.animation.OvershootInterpolator;
import androidx.cardview.widget.CardView;

import com.example.ldmusic.utils.SPUtils;
import com.example.ldmusic.utils.ToastUtils;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class LoginActivity extends AppCompatActivity {

    private LinearLayout loginLayout, registerLayout;
    private TextView tvSwitchToRegister, tvSwitchToLogin;
    private EditText etLoginUsername, etLoginPassword;
    private EditText etRegUsername, etRegPassword, etRegPasswordConfirm;
    private CheckBox cbRememberPassword;
    private Button btnLogin, btnRegister;
    private CardView cardView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            Window window = getWindow();
            window.setStatusBarColor(android.graphics.Color.TRANSPARENT);
            window.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);

            window.setNavigationBarColor(ContextCompat.getColor(this, R.color.page_background));
        }

        setContentView(R.layout.activity_login);
        com.example.ldmusic.utils.SPUtils.init(this);
        com.example.ldmusic.utils.ThemeManager.apply(getWindow().getDecorView(),
                com.example.ldmusic.utils.SPUtils.getBoolean("dark_mode", false));

        View rootView = findViewById(android.R.id.content).getRootView();
        ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, windowInsets) -> {
            Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(insets.left, 0, insets.right, 0);
            return WindowInsetsCompat.CONSUMED;
        });

        SPUtils.init(this);

        initViews();
        setupListeners();
        checkAutoLogin();

        playEnterAnimation();
    }

    private void initViews() {
        cardView = findViewById(R.id.cardView);
        loginLayout = findViewById(R.id.loginLayout);
        registerLayout = findViewById(R.id.registerLayout);
        tvSwitchToRegister = findViewById(R.id.tvSwitchToRegister);
        tvSwitchToLogin = findViewById(R.id.tvSwitchToLogin);
        etLoginUsername = findViewById(R.id.etLoginUsername);
        etLoginPassword = findViewById(R.id.etLoginPassword);
        etRegUsername = findViewById(R.id.etRegUsername);
        etRegPassword = findViewById(R.id.etRegPassword);
        etRegPasswordConfirm = findViewById(R.id.etRegPasswordConfirm);
        cbRememberPassword = findViewById(R.id.cbRememberPassword);
        btnLogin = findViewById(R.id.btnLogin);
        btnRegister = findViewById(R.id.btnRegister);

        boolean rememberPassword = SPUtils.getBoolean("remember_password", false);
        if (rememberPassword) {
            String username = SPUtils.getString("username", "");
            String password = SPUtils.getString("password", "");
            etLoginUsername.setText(username);
            etLoginPassword.setText(password);
            cbRememberPassword.setChecked(true);
        }

        setupInputAnimations();
    }

    private void setupInputAnimations() {
        etLoginUsername.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                v.animate().scaleX(1.02f).scaleY(1.02f).setDuration(200).start();
            } else {
                v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(200).start();
            }
        });

        etLoginPassword.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                v.animate().scaleX(1.02f).scaleY(1.02f).setDuration(200).start();
            } else {
                v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(200).start();
            }
        });

        etRegUsername.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                v.animate().scaleX(1.02f).scaleY(1.02f).setDuration(200).start();
            } else {
                v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(200).start();
            }
        });

        etRegPassword.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                v.animate().scaleX(1.02f).scaleY(1.02f).setDuration(200).start();
            } else {
                v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(200).start();
            }
        });

        etRegPasswordConfirm.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                v.animate().scaleX(1.02f).scaleY(1.02f).setDuration(200).start();
            } else {
                v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(200).start();
            }
        });
    }

    private void playEnterAnimation() {
        ObjectAnimator titleFadeIn = ObjectAnimator.ofFloat(
            findViewById(android.R.id.content), "alpha", 0f, 1f);
        titleFadeIn.setDuration(800);

        cardView.setTranslationY(100f);
        cardView.setAlpha(0f);

        ObjectAnimator cardSlideUp = ObjectAnimator.ofFloat(cardView, "translationY", 100f, 0f);
        cardSlideUp.setDuration(600);
        cardSlideUp.setInterpolator(new OvershootInterpolator(0.5f));

        ObjectAnimator cardFadeIn = ObjectAnimator.ofFloat(cardView, "alpha", 0f, 1f);
        cardFadeIn.setDuration(600);

        AnimatorSet animatorSet = new AnimatorSet();
        animatorSet.playTogether(cardSlideUp, cardFadeIn);
        animatorSet.setStartDelay(200);
        animatorSet.start();
    }

    private void switchToRegister() {
        loginLayout.setVisibility(View.GONE);
        registerLayout.setVisibility(View.VISIBLE);

        registerLayout.setAlpha(0f);
        registerLayout.setTranslationX(50f);
        registerLayout.animate()
            .alpha(1f)
            .translationX(0f)
            .setDuration(400)
            .setInterpolator(new OvershootInterpolator(0.5f))
            .start();
    }

    private void switchToLogin() {
        registerLayout.setVisibility(View.GONE);
        loginLayout.setVisibility(View.VISIBLE);

        loginLayout.setAlpha(0f);
        loginLayout.setTranslationX(-50f);
        loginLayout.animate()
            .alpha(1f)
            .translationX(0f)
            .setDuration(400)
            .setInterpolator(new OvershootInterpolator(0.5f))
            .start();
    }

    private void setupListeners() {
        tvSwitchToRegister.setOnClickListener(v -> switchToRegister());

        tvSwitchToLogin.setOnClickListener(v -> switchToLogin());

        btnLogin.setOnClickListener(v -> {
            v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(100)
                .withEndAction(() -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(100).start();
                    handleLogin();
                })
                .start();
        });

        btnRegister.setOnClickListener(v -> {
            v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(100)
                .withEndAction(() -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(100).start();
                    handleRegister();
                })
                .start();
        });
    }

    private void checkAutoLogin() {
        boolean autoLogin = SPUtils.getBoolean("auto_login", false);
        boolean isLoggedIn = SPUtils.getBoolean("is_logged_in", false);

        if (autoLogin && isLoggedIn) {
            startActivity(new Intent(LoginActivity.this, MainActivity.class));
            finish();
        }
    }

    private void handleLogin() {
        String username = etLoginUsername.getText().toString().trim();
        String password = etLoginPassword.getText().toString().trim();

        if (TextUtils.isEmpty(username)) {
            ToastUtils.show(this, "请输入账号");
            return;
        }

        if (TextUtils.isEmpty(password)) {
            ToastUtils.show(this, "请输入密码");
            return;
        }

        String savedPassword = SPUtils.getString("user_" + username, null);
        if (savedPassword != null && savedPassword.equals(password)) {
            SPUtils.putString("username", username);
            SPUtils.putString("password", password);
            SPUtils.putBoolean("remember_password", cbRememberPassword.isChecked());
            SPUtils.putBoolean("auto_login", cbRememberPassword.isChecked());
            SPUtils.putBoolean("is_logged_in", true);

            ToastUtils.show(this, "登录成功");
            startActivity(new Intent(LoginActivity.this, MainActivity.class));
            finish();
        } else {
            ToastUtils.show(this, "账号或密码错误");
        }
    }

    private void handleRegister() {
        String username = etRegUsername.getText().toString().trim();
        String password = etRegPassword.getText().toString().trim();
        String passwordConfirm = etRegPasswordConfirm.getText().toString().trim();

        if (TextUtils.isEmpty(username)) {
            ToastUtils.show(this, "请输入账号");
            return;
        }

        if (TextUtils.isEmpty(password)) {
            ToastUtils.show(this, "请输入密码");
            return;
        }

        if (!password.equals(passwordConfirm)) {
            ToastUtils.show(this, "两次密码不一致");
            return;
        }

        SPUtils.putString("user_" + username, password);
        ToastUtils.show(this, "注册成功，请登录");

        registerLayout.setVisibility(View.GONE);
        loginLayout.setVisibility(View.VISIBLE);
        etLoginUsername.setText(username);
    }
}

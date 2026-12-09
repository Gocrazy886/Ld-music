package com.example.ldmusic;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.example.ldmusic.utils.ToastUtils;

public class AboutActivity extends AppCompatActivity {

    private ImageView btnBack;
    private LinearLayout layoutEmail;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_about);
        com.example.ldmusic.utils.SPUtils.init(this);
        com.example.ldmusic.utils.ThemeManager.apply(getWindow().getDecorView(),
                com.example.ldmusic.utils.SPUtils.getBoolean("dark_mode", false));

        setupEdgeToEdge();
        initViews();
        setupListeners();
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

    private void initViews() {
        btnBack = findViewById(R.id.btnBack);
        layoutEmail = findViewById(R.id.layoutEmail);
    }

    private void setupListeners() {
        btnBack.setOnClickListener(v -> finish());

        layoutEmail.setOnClickListener(v -> {
            sendEmail();
        });
    }

    private void sendEmail() {
        String emailAddress = "3387002517@qq.com";

        Intent intent = new Intent(Intent.ACTION_SENDTO);
        intent.setData(Uri.parse("mailto:" + emailAddress));
        intent.putExtra(Intent.EXTRA_SUBJECT, "LDmusic - 用户反馈");
        intent.putExtra(Intent.EXTRA_TEXT, "您好，我想反馈以下问题：\n\n");

        try {
            startActivity(intent);
        } catch (Exception e) {
            ToastUtils.show(this, "无法打开邮件应用");
        }
    }
}

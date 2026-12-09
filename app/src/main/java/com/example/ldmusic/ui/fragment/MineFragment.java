package com.example.ldmusic.ui.fragment;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.bumptech.glide.Glide;
import com.example.ldmusic.AboutActivity;
import com.example.ldmusic.LoginActivity;
import com.example.ldmusic.R;
import com.example.ldmusic.SettingsActivity;
import com.example.ldmusic.utils.SPUtils;
import com.example.ldmusic.utils.ToastUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

public class MineFragment extends Fragment {

    private static final int REQUEST_CODE_PICK_IMAGE = 1001;
    private static final int PERMISSION_REQUEST_CODE = 1002;
    private static final int NOTIFICATION_PERMISSION_CODE = 1003;
    private static final String AVATAR_FILE_NAME = "avatar.jpg";

    private ImageView ivAvatar;
    private TextView tvUsername;
    private LinearLayout layoutHistory, layoutSettings, layoutAbout;
    private Button btnLogout;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_mine, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        initViews(view);
        loadUserInfo();
        loadUserAvatar();
        setupListeners();
        checkNotificationPermission();
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        
        if (requestCode == REQUEST_CODE_PICK_IMAGE && resultCode == getActivity().RESULT_OK && data != null) {
            Uri imageUri = data.getData();
            if (imageUri != null) {
                try {
                    InputStream inputStream = getContext().getContentResolver().openInputStream(imageUri);
                    Bitmap originalBitmap = BitmapFactory.decodeStream(inputStream);
                    inputStream.close();
                    
                    Bitmap scaledBitmap = Bitmap.createScaledBitmap(originalBitmap, 300, 300, true);
                    originalBitmap.recycle();
                    
                    saveAvatarToFile(scaledBitmap);
                    
                    Glide.with(this)
                         .load(scaledBitmap)
                         .circleCrop()
                         .placeholder(R.drawable.ic_launcher_foreground)
                         .into(ivAvatar);
                    
                    scaledBitmap.recycle();
                    
                    ToastUtils.show(getContext(), "头像设置成功");
                } catch (Exception e) {
                    e.printStackTrace();
                    ToastUtils.showLong(getContext(), "设置头像失败: " + e.getMessage());
                }
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                openImagePicker();
            } else {
                ToastUtils.show(getContext(), "需要存储权限才能选择头像");
            }
        } else if (requestCode == NOTIFICATION_PERMISSION_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                ToastUtils.show(getContext(), "通知权限已授予");
            } else {
                ToastUtils.show(getContext(), "通知权限被拒绝，无法显示播放通知");
            }
        }
    }

    private void initViews(View view) {
        ivAvatar = view.findViewById(R.id.ivAvatar);
        tvUsername = view.findViewById(R.id.tvUsername);
        layoutHistory = view.findViewById(R.id.layoutHistory);
        layoutSettings = view.findViewById(R.id.layoutSettings);
        layoutAbout = view.findViewById(R.id.layoutAbout);
        btnLogout = view.findViewById(R.id.btnLogout);
    }

    private void loadUserInfo() {
        String username = SPUtils.getString("username", "未登录");
        tvUsername.setText(username);
    }

    private void loadUserAvatar() {
        File avatarFile = new File(getContext().getFilesDir(), AVATAR_FILE_NAME);
        if (avatarFile.exists()) {
            Glide.with(this)
                 .load(avatarFile)
                 .circleCrop()
                 .placeholder(R.drawable.ic_launcher_foreground)
                 .error(R.drawable.ic_launcher_foreground)
                 .into(ivAvatar);
        } else {
            ivAvatar.setImageResource(R.drawable.ic_launcher_foreground);
        }
    }

    private void saveAvatarToFile(Bitmap bitmap) {
        try {
            File file = new File(getContext().getFilesDir(), AVATAR_FILE_NAME);
            FileOutputStream fos = new FileOutputStream(file);
            bitmap.compress(Bitmap.CompressFormat.JPEG, 85, fos);
            fos.flush();
            fos.close();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void checkNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(getContext(), Manifest.permission.POST_NOTIFICATIONS) 
                != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 
                    NOTIFICATION_PERMISSION_CODE);
            }
        }
    }

    private void setupListeners() {
        ivAvatar.setOnClickListener(v -> {
            checkPermissionAndPickImage();
        });

        layoutHistory.setOnClickListener(v -> {
            ToastUtils.show(getContext(), "播放历史功能开发中");
        });

        layoutSettings.setOnClickListener(v -> {
            Intent intent = new Intent(getActivity(), SettingsActivity.class);
            startActivity(intent);
        });

        layoutAbout.setOnClickListener(v -> {
            Intent intent = new Intent(getActivity(), AboutActivity.class);
            startActivity(intent);
        });

        btnLogout.setOnClickListener(v -> {
            SPUtils.putBoolean("is_logged_in", false);
            SPUtils.putBoolean("auto_login", false);

            ToastUtils.show(getContext(), "已退出登录");

            if (getActivity() != null) {
                Intent intent = new Intent(getActivity(), LoginActivity.class);
                startActivity(intent);
                getActivity().finish();
            }
        });
    }

    private void checkPermissionAndPickImage() {
        String permission;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permission = Manifest.permission.READ_MEDIA_IMAGES;
        } else {
            permission = Manifest.permission.READ_EXTERNAL_STORAGE;
        }
        
        if (ContextCompat.checkSelfPermission(getContext(), permission) == PackageManager.PERMISSION_GRANTED) {
            openImagePicker();
        } else {
            requestPermissions(new String[]{permission}, PERMISSION_REQUEST_CODE);
        }
    }

    private void openImagePicker() {
        Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
        intent.setType("image/*");
        startActivityForResult(intent, REQUEST_CODE_PICK_IMAGE);
    }
}
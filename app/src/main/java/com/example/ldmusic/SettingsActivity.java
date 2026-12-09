package com.example.ldmusic;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Log;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.example.ldmusic.model.SongInfo;
import com.example.ldmusic.network.ApiClient;
import com.example.ldmusic.network.OnlineMusicSource;
import com.example.ldmusic.utils.SPUtils;
import com.example.ldmusic.utils.ToastUtils;
import com.example.ldmusic.utils.UpdateManager;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class SettingsActivity extends AppCompatActivity {

    private static final String TAG = "SettingsActivity";
    private static final int MAX_SEARCH = 10;

    private LinearLayout layoutImportMusic;
    private LinearLayout layoutCheckUpdate;
    private LinearLayout layoutCustomerService;
    private LinearLayout layoutMaterialMode;
    private LinearLayout layoutApiKeys;
    private TextView tvMaterialModeSummary;
    private TextView tvApiKeySummary;
    private ProgressBar progressBar;
    private TextView tvStatus;

    public static final int MATERIAL_GLASS = 0;
    public static final int MATERIAL_FROSTED = 1;
    public static final int MATERIAL_TRANSLUCENT = 2;
    private static final String[] MATERIAL_LABELS = {"液态玻璃", "磨砂", "半透明"};

    private TextRecognizer textRecognizer;
    private List<SongInfo> externalSongs = new ArrayList<>();

    private ActivityResultLauncher<Intent> imagePickerLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        com.example.ldmusic.utils.SPUtils.init(this);
        com.example.ldmusic.utils.ThemeManager.apply(getWindow().getDecorView(),
                com.example.ldmusic.utils.SPUtils.getBoolean("dark_mode", false));

        SPUtils.init(this);

        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }

        setupEdgeToEdge();
        initViews();
        setupLaunchers();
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
        ImageView btnBack = findViewById(R.id.btnBack);
        layoutImportMusic = findViewById(R.id.layoutImportMusic);
        layoutCheckUpdate = findViewById(R.id.layoutCheckUpdate);
        layoutCustomerService = findViewById(R.id.layoutCustomerService);
        layoutMaterialMode = findViewById(R.id.layoutMaterialMode);
        tvMaterialModeSummary = findViewById(R.id.tvMaterialModeSummary);
        progressBar = findViewById(R.id.progressBar);
        tvStatus = findViewById(R.id.tvStatus);
        layoutApiKeys = findViewById(R.id.layoutApiKeys);
        tvApiKeySummary = findViewById(R.id.tvApiKeySummary);

        // 更新行右侧直接显示当前版本号
        TextView tvAppVersion = findViewById(R.id.tvAppVersion);
        if (tvAppVersion != null) {
            tvAppVersion.setText("v" + BuildConfig.VERSION_NAME);
        }

        btnBack.setOnClickListener(v -> finish());

        textRecognizer = TextRecognition.getClient(new ChineseTextRecognizerOptions.Builder().build());
        updateMaterialSummary();
        updateApiKeySummary();
    }

    private void setupLaunchers() {
        imagePickerLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Uri imageUri = result.getData().getData();
                    if (imageUri != null) {
                        processImage(imageUri);
                    }
                }
            }
        );
    }

    private void setupListeners() {
        layoutImportMusic.setOnClickListener(v -> {
            String permission;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permission = android.Manifest.permission.READ_MEDIA_IMAGES;
            } else {
                permission = android.Manifest.permission.READ_EXTERNAL_STORAGE;
            }

            if (ContextCompat.checkSelfPermission(this, permission)
                    == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                openImagePicker();
            } else {
                requestPermissions(new String[]{permission}, 1001);
            }
        });

        layoutCheckUpdate.setOnClickListener(v -> UpdateManager.checkAndPrompt(this, true));

        layoutCustomerService.setOnClickListener(v -> {
            startActivity(new Intent(this, CustomerServiceActivity.class));
        });

        layoutMaterialMode.setOnClickListener(v -> showMaterialModeDialog());
        layoutApiKeys.setOnClickListener(v -> showApiKeyDialog());
    }

    /**
     * 接口密钥设置。
     *
     * 发布版安装包不内置任何密钥：用户在此填入自己的妖狐 AI key 和 AudD 令牌，
     * 额度消耗算在用户自己的账号上，不会再占用开发者的额度。
     */
    private void showApiKeyDialog() {
        int pad = (int) (getResources().getDisplayMetrics().density * 20);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, 0);

        EditText etAiKey = new EditText(this);
        etAiKey.setHint("妖狐 AI 密钥（ai.api.key）");
        etAiKey.setText(com.example.ldmusic.utils.ApiKeys.aiKey(this));
        etAiKey.setSingleLine(true);
        container.addView(etAiKey);

        EditText etAuddToken = new EditText(this);
        etAuddToken.setHint("AudD 令牌（audd.io）");
        etAuddToken.setText(com.example.ldmusic.utils.ApiKeys.auddToken(this));
        etAuddToken.setSingleLine(true);
        container.addView(etAuddToken);

        TextView tvHelp = new TextView(this);
        tvHelp.setText("留空表示不使用该功能。\n妖狐 key 用于 AI 客服与截图识歌，AudD 令牌用于听歌识曲，均需自行到对应平台申请。");
        tvHelp.setTextSize(12);
        tvHelp.setPadding(0, pad / 2, 0, 0);
        container.addView(tvHelp);

        new AlertDialog.Builder(this)
                .setTitle("接口密钥")
                .setView(container)
                .setPositiveButton("保存", (dialog, which) -> {
                    com.example.ldmusic.utils.ApiKeys.save(
                            this, etAiKey.getText().toString(), etAuddToken.getText().toString());
                    updateApiKeySummary();
                    ToastUtils.show(this, "已保存");
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void updateApiKeySummary() {
        boolean ai = com.example.ldmusic.utils.ApiKeys.isAiKeyConfigured(this);
        boolean audd = com.example.ldmusic.utils.ApiKeys.isAuddConfigured(this);
        if (ai && audd) {
            tvApiKeySummary.setText("已设置（AI 客服、识曲可用）");
        } else if (ai) {
            tvApiKeySummary.setText("仅设置 AI 密钥（识曲不可用）");
        } else if (audd) {
            tvApiKeySummary.setText("仅设置 AudD 令牌（AI 客服不可用）");
        } else {
            tvApiKeySummary.setText("未设置（AI 客服、识曲不可用）");
        }
    }

    private void showMaterialModeDialog() {
        int current = SPUtils.getInt("material_mode", MATERIAL_GLASS);
        new AlertDialog.Builder(this)
                .setTitle("底栏材质")
                .setSingleChoiceItems(MATERIAL_LABELS, current, (dialog, which) -> {
                    SPUtils.putInt("material_mode", which);
                    updateMaterialSummary();
                    dialog.dismiss();
                    String hint;
                    switch (which) {
                        case MATERIAL_FROSTED:
                            hint = "已切换为磨砂材质，返回首页生效";
                            break;
                        case MATERIAL_TRANSLUCENT:
                            hint = "已切换为半透明材质，低端机更省电";
                            break;
                        default:
                            hint = "已切换为液态玻璃材质";
                            break;
                    }
                    ToastUtils.show(this, hint);
                })
                .show();
    }

    private void updateMaterialSummary() {
        int mode = SPUtils.getInt("material_mode", MATERIAL_GLASS);
        if (mode < 0 || mode >= MATERIAL_LABELS.length) mode = MATERIAL_GLASS;
        tvMaterialModeSummary.setText(MATERIAL_LABELS[mode]);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 1001 && grantResults.length > 0
                && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            openImagePicker();
        } else if (requestCode == 1001) {
            ToastUtils.show(this, "需要权限才能选择截图");
        }
    }

    private void openImagePicker() {
        Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
        intent.setType("image/*");
        imagePickerLauncher.launch(intent);
    }

    private void processImage(Uri imageUri) {
        progressBar.setVisibility(View.VISIBLE);
        tvStatus.setText("正在识别图片中的文字...");
        externalSongs.clear();

        try {
            InputStream inputStream = getContentResolver().openInputStream(imageUri);
            Bitmap bitmap = BitmapFactory.decodeStream(inputStream);
            inputStream.close();

            if (bitmap.getWidth() > 2000 || bitmap.getHeight() > 2000) {
                float scale = Math.min(2000f / bitmap.getWidth(), 2000f / bitmap.getHeight());
                bitmap = Bitmap.createScaledBitmap(bitmap,
                    (int)(bitmap.getWidth() * scale), (int)(bitmap.getHeight() * scale), true);
            }

            InputImage image = InputImage.fromBitmap(bitmap, 0);

            textRecognizer.process(image)
                .addOnSuccessListener(visionText -> {
                    String fullText = visionText.getText();
                    Log.d(TAG, "OCR原始识别文字: " + fullText);

                    if (fullText.trim().isEmpty()) {
                        progressBar.setVisibility(View.GONE);
                        tvStatus.setText("未识别到文字，请换一张截图");
                        return;
                    }

                    tvStatus.setText("正在用AI提取歌曲名称...");
                    extractSongNamesByAI(fullText);
                })
                .addOnFailureListener(e -> {
                    progressBar.setVisibility(View.GONE);
                    tvStatus.setText("识别失败: " + e.getMessage());
                    Log.e(TAG, "OCR失败", e);
                });

        } catch (Exception e) {
            progressBar.setVisibility(View.GONE);
            tvStatus.setText("处理图片失败: " + e.getMessage());
            Log.e(TAG, "处理图片失败", e);
        }
    }

    private void extractSongNamesByAI(String ocrText) {
        String prompt = "以下是从音乐App截图中OCR识别出的文字内容，请帮我提取出所有的歌曲名称，"
            + "只返回歌曲名称，每行一首歌，不要返回序号、歌手名、专辑名等其他信息，"
            + "不要返回任何解释说明，不要返回UI文字（如播放全部、推荐、排行榜等按钮文字）。\n\n"
            + ocrText;

        Call<JsonObject> call = ApiClient.getApiService().chatWithAI(prompt, ApiClient.apiKey(this));

        call.enqueue(new Callback<JsonObject>() {
            @Override
            public void onResponse(Call<JsonObject> call, Response<JsonObject> response) {
                if (response.isSuccessful() && response.body() != null) {
                    try {
                        JsonObject result = response.body();
                        String aiReply = parseAIResponse(result);
                        Log.d(TAG, "AI返回的歌曲列表: " + aiReply);

                        if (aiReply == null || aiReply.trim().isEmpty()) {
                            progressBar.setVisibility(View.GONE);
                            tvStatus.setText("AI未能从截图中提取歌曲");
                            return;
                        }

                        List<String> songNames = parseAISongList(aiReply);
                        Log.d(TAG, "提取到的歌曲名: " + songNames);

                        if (songNames.isEmpty()) {
                            progressBar.setVisibility(View.GONE);
                            tvStatus.setText("未识别到歌曲名称，请换一张截图");
                            return;
                        }

                        tvStatus.setText("识别到 " + songNames.size() + " 首歌曲，开始搜索...");
                        searchSongsSequentially(songNames, 0);
                    } catch (Exception e) {
                        Log.e(TAG, "解析AI响应失败", e);
                        fallbackToLocalParse(ocrText);
                    }
                } else {
                    Log.e(TAG, "AI请求失败: " + response.code());
                    fallbackToLocalParse(ocrText);
                }
            }

            @Override
            public void onFailure(Call<JsonObject> call, Throwable t) {
                Log.e(TAG, "AI请求网络失败", t);
                fallbackToLocalParse(ocrText);
            }
        });
    }

    private String parseAIResponse(JsonObject result) {
        if (result.has("code") && result.get("code").getAsInt() == 200) {
            if (result.has("data")) {
                JsonElement data = result.get("data");
                if (data.isJsonObject()) {
                    JsonObject dataObj = data.getAsJsonObject();
                    if (dataObj.has("reply")) return dataObj.get("reply").getAsString();
                    if (dataObj.has("content")) return dataObj.get("content").getAsString();
                    if (dataObj.has("text")) return dataObj.get("text").getAsString();
                    if (dataObj.has("msg")) return dataObj.get("msg").getAsString();
                }
                if (data.isJsonPrimitive()) return data.getAsString();
            }
        }
        if (result.has("reply")) return result.get("reply").getAsString();
        if (result.has("content")) return result.get("content").getAsString();
        if (result.has("text")) return result.get("text").getAsString();
        if (result.has("msg")) return result.get("msg").getAsString();
        return result.toString();
    }

    private List<String> parseAISongList(String aiText) {
        List<String> names = new ArrayList<>();
        String[] lines = aiText.split("\n");

        for (String line : lines) {
            line = line.trim();
            line = line.replaceFirst("^\\d+[.、)）:：\\s]+", "").trim();
            line = line.replaceAll("^[\"'\u201c\u201d\u2018\u2019\u300c\u300a]+|[\"'\u201c\u201d\u2018\u2019\u300d\u300b]+$", "").trim();

            if (line.contains(" - ")) {
                line = line.substring(0, line.indexOf(" - ")).trim();
            }

            if (line.length() >= 2 && line.length() <= 30
                    && !line.matches("^[\\s\\p{Punct}]+$")
                    && !line.startsWith("没有") && !line.startsWith("未识别")
                    && !line.contains("歌曲") && !line.contains("以下")) {
                names.add(line);
            }

            if (names.size() >= MAX_SEARCH) break;
        }
        return names;
    }

    private void fallbackToLocalParse(String ocrText) {
        Log.d(TAG, "AI提取失败，回退到本地解析");
        tvStatus.setText("AI不可用，使用本地解析...");

        List<String> songNames = localParseSongNames(ocrText);
        Log.d(TAG, "本地解析的歌曲名: " + songNames);

        if (songNames.isEmpty()) {
            progressBar.setVisibility(View.GONE);
            tvStatus.setText("未识别到歌曲名称，请换一张截图");
            return;
        }

        tvStatus.setText("识别到 " + songNames.size() + " 首歌曲，开始搜索...");
        searchSongsSequentially(songNames, 0);
    }

    private List<String> localParseSongNames(String text) {
        List<String> names = new ArrayList<>();
        java.util.Set<String> nameSet = new java.util.HashSet<>();
        String[] lines = text.split("\n");

        java.util.Set<String> uiKeywords = new java.util.HashSet<>(java.util.Arrays.asList(
            "推荐", "排行榜", "歌单", "歌手", "电台", "直播", "视频",
            "播放全部", "最近播放", "我的音乐", "本地音乐", "下载管理",
            "我喜欢", "收藏", "下载", "分享", "评论", "更多",
            "搜索", "设置", "听歌识曲", "动态", "关注", "粉丝",
            "每日推荐", "新歌速递", "歌单广场", "分类", "热门",
            "我的", "发现", "首页", "个人中心", "会员",
            "精选", "为你推荐", "猜你喜欢",
            "SQ", "HQ", "MV", "VIP", "SVIP",
            "广告", "推广", "活动"
        ));

        for (String line : lines) {
            line = line.trim();
            if (line.length() < 2 || line.length() > 60) continue;

            line = line.replaceFirst("^\\d+[.、)）:：\\s]+", "").trim();
            line = line.replaceAll("\\s*(SQ|HQ|MV|VIP|SVIP|Hi-Res)\\s*", " ").trim();

            boolean isUI = false;
            for (String kw : uiKeywords) {
                if (line.equals(kw) || line.startsWith(kw)) { isUI = true; break; }
            }
            if (isUI) continue;
            if (line.matches("^[\\s\\p{Punct}♦★☆●▶▷☰⋮…]+$")) continue;
            if (line.matches("^\\d+$") || line.matches("^\\d+:\\d+$")) continue;

            if (line.contains(" - ")) {
                line = line.substring(0, line.indexOf(" - ")).trim();
            } else if (line.contains(" · ")) {
                line = line.substring(0, line.indexOf(" · ")).trim();
            }

            line = line.replaceAll("[（(]\\s*[^)）]*\\s*[)）]$", "").trim();

            if (line.length() >= 2 && line.length() <= 30 && !nameSet.contains(line)) {
                names.add(line);
                nameSet.add(line);
            }
            if (names.size() >= MAX_SEARCH) break;
        }
        return names;
    }

    private void searchSongsSequentially(List<String> songNames, int index) {
        if (index >= songNames.size()) {
            onAllSearchesDone();
            return;
        }

        String songName = songNames.get(index);
        tvStatus.setText("搜索中 (" + (index + 1) + "/" + songNames.size() + "): " + songName);

        OnlineMusicSource.search(songName, new Callback<JsonObject>() {
            @Override
            public void onResponse(Call<JsonObject> call, Response<JsonObject> response) {
                if (response.isSuccessful() && response.body() != null) {
                    parseSearchResult(response.body(), songName);
                } else {
                    Log.e(TAG, "搜索失败: " + songName + ", 响应码: " + response.code());
                }
                searchSongsSequentially(songNames, index + 1);
            }

            @Override
            public void onFailure(Call<JsonObject> call, Throwable t) {
                Log.e(TAG, "搜索失败: " + songName, t);
                searchSongsSequentially(songNames, index + 1);
            }
        });
    }

    private void parseSearchResult(JsonObject result, String queryName) {
        try {
            if (result.has("code") && result.get("code").getAsInt() == 200) {
                JsonObject data = result.getAsJsonObject("data");
                if (data.has("songs")) {
                    JsonArray songsArray = data.getAsJsonArray("songs");
                    if (songsArray.size() > 0) {
                        JsonObject songObj = songsArray.get(0).getAsJsonObject();

                        String name = songObj.has("name") ? songObj.get("name").getAsString() : queryName;
                        String singer = songObj.has("singer") ? songObj.get("singer").getAsString() : "未知歌手";
                        long n = songObj.has("n") ? songObj.get("n").getAsLong() : 1;

                        SongInfo song = new SongInfo(name, singer, String.valueOf(n), 0);
                            song.setOnlineId(n);

                        if (songObj.has("image") && !songObj.get("image").isJsonNull()) {
                            String image = songObj.get("image").getAsString();
                            if (image.startsWith("http://")) {
                                image = image.replaceFirst("http://", "https://");
                            }
                            song.setImageUrl(image);
                        }

                        externalSongs.add(song);
                        Log.d(TAG, "导入成功: " + name + " - " + singer);
                    }
                }
            } else {
                Log.d(TAG, "未找到歌曲: " + queryName);
            }
        } catch (Exception e) {
            Log.e(TAG, "解析搜索结果失败", e);
        }
    }

    private void onAllSearchesDone() {
        progressBar.setVisibility(View.GONE);

        if (externalSongs.isEmpty()) {
            tvStatus.setText("未搜索到任何歌曲");
            ToastUtils.show(this, "未搜索到任何歌曲，请换一张截图");
            return;
        }

        String existingJson = SPUtils.getString("external_songs_json", "[]");
        List<SongInfo> allSongs = new ArrayList<>();
        try {
            Gson gson = new Gson();
            SongInfo[] existing = gson.fromJson(existingJson, SongInfo[].class);
            if (existing != null) {
                for (SongInfo s : existing) {
                    allSongs.add(s);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "解析已有导入歌曲失败", e);
        }

        int addedCount = 0;
        for (SongInfo newSong : externalSongs) {
            boolean duplicate = false;
            for (SongInfo existSong : allSongs) {
                if (newSong.getTitle().equals(existSong.getTitle())
                        && newSong.getArtist().equals(existSong.getArtist())) {
                    duplicate = true;
                    break;
                }
            }
            if (!duplicate) {
                allSongs.add(newSong);
                addedCount++;
            }
        }

        Gson gson = new Gson();
        String json = gson.toJson(allSongs);
        SPUtils.putString("external_songs_json", json);

        String msg = "导入完成，新增 " + addedCount + " 首，共 " + allSongs.size() + " 首";
        tvStatus.setText(msg);
        ToastUtils.show(this, msg);
        Log.d(TAG, msg);

        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> finish(), 1500);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (textRecognizer != null) {
            textRecognizer.close();
        }
    }
}

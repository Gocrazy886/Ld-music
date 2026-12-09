package com.example.ldmusic;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.ldmusic.model.SongInfo;
import com.example.ldmusic.network.OnlineMusicSource;
import com.example.ldmusic.player.MusicPlayerManager;
import com.example.ldmusic.utils.LyricsHelper;
import com.example.ldmusic.utils.ToastUtils;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class OnlineMusicListActivity extends AppCompatActivity {

    private static final String TAG = "OnlineMusicListActivity";

    public static final String EXTRA_TITLE = "title";
    public static final String EXTRA_KEYWORD = "keyword";

    private RecyclerView recyclerView;
    private OnlineSongAdapter adapter;
    private List<SongInfo> onlineSongs;
    private String title;
    private String keyword;
    private MusicPlayerManager playerManager;

    private LinearLayout innerLayout;
    private TextView tvTitle, tvSearchKeyword, tvSongCount;
    private LinearLayout searchInfoCard, emptyView;
    private int skipGuard = 0;
    private ProgressBar loadingIndicator;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_online_music_list);
        com.example.ldmusic.utils.SPUtils.init(this);
        com.example.ldmusic.utils.ThemeManager.apply(getWindow().getDecorView(),
                com.example.ldmusic.utils.SPUtils.getBoolean("dark_mode", false));

        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }

        title = getIntent().getStringExtra(EXTRA_TITLE);
        keyword = getIntent().getStringExtra(EXTRA_KEYWORD);

        setupEdgeToEdge();
        initViews();

        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        playerManager = MusicPlayerManager.getInstance();

        loadOnlineMusic();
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

        innerLayout = findViewById(R.id.innerLayout);
        ViewCompat.setOnApplyWindowInsetsListener(innerLayout, (v, windowInsets) -> {
            Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(insets.left, insets.top, insets.right, insets.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    private void initViews() {
        ImageView btnBack = findViewById(R.id.btnBack);
        tvTitle = findViewById(R.id.tvTitle);
        searchInfoCard = findViewById(R.id.searchInfoCard);
        tvSearchKeyword = findViewById(R.id.tvSearchKeyword);
        tvSongCount = findViewById(R.id.tvSongCount);
        emptyView = findViewById(R.id.emptyView);
        loadingIndicator = findViewById(R.id.loadingIndicator);
        recyclerView = findViewById(R.id.recyclerView);

        btnBack.setOnClickListener(v -> finish());

        if (title != null && !title.isEmpty()) {
            tvTitle.setText(title);
        }

        if (keyword != null && !keyword.isEmpty()) {
            searchInfoCard.setVisibility(View.VISIBLE);
            tvSearchKeyword.setText("搜索: " + keyword);
        }
    }

    private void showLoading() {
        loadingIndicator.setVisibility(View.VISIBLE);
        recyclerView.setVisibility(View.GONE);
        emptyView.setVisibility(View.GONE);
    }

    private void hideLoading() {
        loadingIndicator.setVisibility(View.GONE);
        recyclerView.setVisibility(View.VISIBLE);
    }

    private void showEmpty() {
        loadingIndicator.setVisibility(View.GONE);
        recyclerView.setVisibility(View.GONE);
        emptyView.setVisibility(View.VISIBLE);
    }

    private void loadOnlineMusic() {
        showLoading();

        if (keyword == null || keyword.trim().isEmpty()) {
            Log.e(TAG, "关键词为空");
            ToastUtils.show(this, "搜索关键词不能为空");
            finish();
            return;
        }

        Log.d(TAG, "酷狗搜索: " + keyword);

        OnlineMusicSource.search(keyword.trim(), new Callback<JsonObject>() {
            @Override
            public void onResponse(Call<JsonObject> call, Response<JsonObject> response) {
                Log.d(TAG, "onResponse 被调用, 响应码: " + response.code());

                if (response.isSuccessful() && response.body() != null) {
                    JsonObject body = response.body();
                    Log.d(TAG, "响应数据: " + body.toString());
                    parseAndDisplaySongs(body);
                } else {
                    Log.e(TAG, "请求失败: " + response.code());
                    ToastUtils.show(OnlineMusicListActivity.this, "加载失败: " + response.code());
                    hideLoading();
                    showEmpty();
                }
            }

            @Override
            public void onFailure(Call<JsonObject> call, Throwable t) {
                Log.e(TAG, "onFailure 被调用", t);
                ToastUtils.show(OnlineMusicListActivity.this, "网络错误: " + t.getMessage());
                hideLoading();
                showEmpty();
            }
        });
    }

    private void parseAndDisplaySongs(JsonObject result) {
        onlineSongs = new ArrayList<>();

        try {
            if (result.has("code") && result.get("code").getAsInt() == 200) {
                JsonObject data = result.getAsJsonObject("data");

                if (data.has("songs")) {
                    JsonArray songsArray = data.getAsJsonArray("songs");
                    Log.d(TAG, "歌曲数量: " + songsArray.size());

                    for (int i = 0; i < songsArray.size(); i++) {
                        try {
                            JsonObject songObj = songsArray.get(i).getAsJsonObject();

                            String name = songObj.has("name") ? songObj.get("name").getAsString() : "未知歌曲";
                            String singer = songObj.has("singer") ? songObj.get("singer").getAsString() : "未知歌手";
                            long n = songObj.has("n") ? songObj.get("n").getAsLong() : (i + 1);

                            SongInfo song = new SongInfo(name, singer, String.valueOf(n), 0);
                            song.setOnlineId(n);

                            if (songObj.has("image") && !songObj.get("image").isJsonNull()) {
                                String image = songObj.get("image").getAsString();
                                if (image.startsWith("http://")) {
                                    image = image.replaceFirst("http://", "https://");
                                }
                                song.setImageUrl(image);
                            }

                            onlineSongs.add(song);
                        } catch (Exception e) {
                            Log.e(TAG, "解析第" + i + "首歌失败", e);
                        }
                    }

                    if (onlineSongs.isEmpty()) {
                        hideLoading();
                        showEmpty();
                    } else {
                        setupAdapter();
                        hideLoading();
                    }
                } else {
                    hideLoading();
                    showEmpty();
                }
            } else {
                hideLoading();
                showEmpty();
            }
        } catch (Exception e) {
            Log.e(TAG, "解析失败", e);
            ToastUtils.showLong(this, "解析失败: " + e.getMessage());
            hideLoading();
            showEmpty();
        }
    }

    private void setupAdapter() {
        Log.d(TAG, "设置适配器，歌曲数量: " + onlineSongs.size());

        runOnUiThread(() -> {
            tvSongCount.setVisibility(View.VISIBLE);
            tvSongCount.setText("共 " + onlineSongs.size() + " 首歌曲");

            adapter = new OnlineSongAdapter(onlineSongs);
            recyclerView.setAdapter(adapter);
            Log.d(TAG, "适配器已设置");
        });
    }

    private class OnlineSongAdapter extends RecyclerView.Adapter<OnlineSongAdapter.ViewHolder> {
        private List<SongInfo> songs;

        public OnlineSongAdapter(List<SongInfo> songs) {
            this.songs = songs;
        }

        @Override
        public ViewHolder onCreateViewHolder(android.view.ViewGroup parent, int viewType) {
            android.view.View view = android.view.LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_online_song, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(ViewHolder holder, int position) {
            SongInfo song = songs.get(position);
            Log.d(TAG, "绑定第" + position + "项: " + song.getTitle() + " - " + song.getArtist());

            holder.tvIndex.setText(String.valueOf(position + 1));
            holder.tvTitle.setText(song.getTitle());
            holder.tvArtist.setText(song.getArtist());

            holder.itemView.setOnClickListener(v -> playOnlineSong(song, position));
        }

        @Override
        public int getItemCount() {
            return songs.size();
        }

        class ViewHolder extends RecyclerView.ViewHolder {
            TextView tvIndex;
            TextView tvTitle;
            TextView tvArtist;

            ViewHolder(android.view.View itemView) {
                super(itemView);
                tvIndex = itemView.findViewById(R.id.tvSongIndex);
                tvTitle = itemView.findViewById(R.id.tvSongTitle);
                tvArtist = itemView.findViewById(R.id.tvArtist);
            }
        }
    }

    private void playOnlineSong(SongInfo song, int position) {
        ToastUtils.show(this, "正在获取播放链接: " + song.getTitle());

        long n;
        try {
            n = Long.parseLong(song.getPath());
        } catch (Exception e) {
            ToastUtils.show(this, "该歌曲暂无播放资源");
            return;
        }

        OnlineMusicSource.resolve(n, new Callback<JsonObject>() {
            @Override
            public void onResponse(Call<JsonObject> call, Response<JsonObject> response) {
                if (response.isSuccessful() && response.body() != null) {
                    try {
                        JsonObject result = response.body();
                        Log.d(TAG, "播放链接响应: " + result.toString());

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

                            if (data.has("cover") && !data.get("cover").isJsonNull()) {
                                String cover = data.get("cover").getAsString();
                                if (cover.startsWith("http://")) {
                                    cover = cover.replaceFirst("http://", "https://");
                                }
                                song.setImageUrl(cover);
                            }

                            if (data.has("hash") && data.get("hash").isJsonObject()) {
                                JsonObject hashObj = data.getAsJsonObject("hash");
                                if (hashObj.has("128") && !hashObj.get("128").isJsonNull()) {
                                    song.setHash(hashObj.get("128").getAsString());
                                }
                            }

                            if (playUrl != null && !playUrl.isEmpty()) {
                                song.setPath(playUrl);
                                startPlayWithLyrics(song);
                            } else {
                                Log.d(TAG, "playUrl为空，尝试使用url字段");
                                if (data.has("url") && !data.get("url").isJsonNull()) {
                                    String url = data.get("url").getAsString();
                                    if (!url.isEmpty() && url.startsWith("http")) {
                                        song.setPath(url);
                                        startPlayWithLyrics(song);
                                    } else {
                                        autoSkip(position, song);
                                    }
                                } else {
                                    autoSkip(position, song);
                                }
                            }
                        } else {
                            String msg = result.has("msg") ? result.get("msg").getAsString() : "获取失败";
                            Log.e(TAG, "API返回错误: " + msg);
                            autoSkip(position, song);
                        }
                    } catch (Exception e) {
                        Log.e(TAG, "解析播放链接失败", e);
                        ToastUtils.show(OnlineMusicListActivity.this, "解析失败: " + e.getMessage());
                    }
                } else {
                    ToastUtils.show(OnlineMusicListActivity.this, "获取播放链接失败: " + response.code());
                }
            }

            @Override
            public void onFailure(Call<JsonObject> call, Throwable t) {
                Log.e(TAG, "网络错误", t);
                ToastUtils.show(OnlineMusicListActivity.this, "网络错误: " + t.getMessage());
            }
        });
    }

    private void startPlayWithLyrics(SongInfo song) {
        LyricsHelper.preloadLyrics(song.getTitle(), song.getArtist(), song.getHash(), song.getOnlineId(), new LyricsHelper.LyricsCallback() {
            @Override
            public void onLyricsFound(String plainLyrics, String syncedLyrics) {
                song.setLyrics(plainLyrics);
                song.setSyncedLyrics(syncedLyrics);
                doPlayAndFinish(song);
            }

            @Override
            public void onLyricsNotFound() {
                doPlayAndFinish(song);
            }

            @Override
            public void onError(String message) {
                doPlayAndFinish(song);
            }
        });
    }

    /** 会员专享 / 无版权时顺延到列表下一首，最多连跳 5 首 */
    private void autoSkip(int position, SongInfo song) {
        if (skipGuard >= 5 || onlineSongs == null || onlineSongs.size() < 2) {
            skipGuard = 0;
            ToastUtils.show(this, "《" + song.getTitle() + "》需要会员或没有版权");
            return;
        }
        skipGuard++;
        int next = (position + 1) % onlineSongs.size();
        ToastUtils.show(this, "《" + song.getTitle() + "》暂时播放不了，已跳到下一首");
        playOnlineSong(onlineSongs.get(next), next);
    }

    private void doPlayAndFinish(SongInfo song) {
        skipGuard = 0;
        playerManager.playSong(song);
        ToastUtils.show(OnlineMusicListActivity.this, "开始播放: " + song.getTitle());
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            finish();
        }, 300);
    }

}

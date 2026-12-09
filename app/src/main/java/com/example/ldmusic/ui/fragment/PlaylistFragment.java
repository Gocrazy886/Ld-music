package com.example.ldmusic.ui.fragment;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.ldmusic.MainActivity;
import com.example.ldmusic.R;
import com.example.ldmusic.model.SongInfo;
import com.example.ldmusic.network.OnlineMusicSource;
import com.example.ldmusic.player.MusicPlayerManager;
import com.example.ldmusic.utils.FavoritesManager;
import com.example.ldmusic.utils.LyricsHelper;
import com.example.ldmusic.utils.SPUtils;
import com.example.ldmusic.utils.ToastUtils;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class PlaylistFragment extends Fragment {

    private static final int REQUEST_CODE_AUDIO = 1001;
    private static final int TAB_LOCAL = 0;
    private static final int TAB_FAVORITE = 1;
    private static final int TAB_EXTERNAL = 2;

    private TextView tabLocal, tabFavorite, tabExternal;
    private View tabPill;
    private RecyclerView recyclerView;
    private TextView tvEmpty;

    private int currentTab = TAB_LOCAL;

    private List<SongInfo> localSongList;
    private List<SongInfo> externalSongList = new ArrayList<>();
    private List<SongInfo> favoriteSongList = new ArrayList<>();
    private SongAdapter adapter;
    private MusicPlayerManager playerManager;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_playlist, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        initViews(view);
        initPlayer();
        loadExternalSongsFromStorage();
        checkPermissionAndLoadSongs();
    }

    @Override
    public void onResume() {
        super.onResume();
        loadExternalSongsFromStorage();
        favoriteSongList = FavoritesManager.getFavorites();
        updateList();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden) {
            loadExternalSongsFromStorage();
            favoriteSongList = FavoritesManager.getFavorites();
            updateList();
        }
    }

    private void initViews(View view) {
        tabLocal = view.findViewById(R.id.tabLocal);
        tabFavorite = view.findViewById(R.id.tabFavorite);
        tabExternal = view.findViewById(R.id.tabExternal);
        tabPill = view.findViewById(R.id.tabPill);
        recyclerView = view.findViewById(R.id.recyclerView);
        tvEmpty = view.findViewById(R.id.tvEmpty);

        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));

        tabLocal.setOnClickListener(v -> switchTab(TAB_LOCAL));
        tabFavorite.setOnClickListener(v -> switchTab(TAB_FAVORITE));
        tabExternal.setOnClickListener(v -> switchTab(TAB_EXTERNAL));

        tabLocal.post(() -> updatePillPosition(tabLocal, false));
    }

    private void switchTab(int tab) {
        if (currentTab == tab) return;

        TextView oldText = getTabView(currentTab);
        TextView newText = getTabView(tab);

        oldText.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.secondary_text_light));
        newText.setTextColor(0xFFFFFFFF);

        newText.animate()
                .scaleX(0.9f).scaleY(0.9f)
                .setDuration(80)
                .withEndAction(() -> {
                    newText.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
                })
                .start();

        currentTab = tab;
        updatePillPosition(newText, true);

        favoriteSongList = FavoritesManager.getFavorites();

        recyclerView.setAlpha(0f);
        recyclerView.animate().alpha(1f).setDuration(250).start();

        updateList();
    }

    private TextView getTabView(int tab) {
        switch (tab) {
            case TAB_LOCAL: return tabLocal;
            case TAB_FAVORITE: return tabFavorite;
            case TAB_EXTERNAL: return tabExternal;
            default: return tabLocal;
        }
    }

    private void updatePillPosition(View tabView, boolean animate) {
        tabPill.post(() -> {
            int targetX = tabView.getLeft();
            int targetWidth = tabView.getWidth();

            ViewGroup.LayoutParams params = tabPill.getLayoutParams();
            params.width = targetWidth;
            tabPill.setLayoutParams(params);

            if (animate) {
                tabPill.animate()
                        .translationX(targetX)
                        .setDuration(280)
                        .setInterpolator(new DecelerateInterpolator())
                        .start();
            } else {
                tabPill.setTranslationX(targetX);
            }
        });
    }

    private void initPlayer() {
        playerManager = MusicPlayerManager.getInstance();
        if (getActivity() != null) {
            playerManager.init(getActivity().getApplicationContext());
        }
    }

    private void loadExternalSongsFromStorage() {
        String json = SPUtils.getString("external_songs_json", null);
        if (json != null) {
            try {
                Gson gson = new Gson();
                externalSongList = gson.fromJson(json, new TypeToken<List<SongInfo>>(){}.getType());
                if (externalSongList == null) externalSongList = new ArrayList<>();
            } catch (Exception e) {
                externalSongList = new ArrayList<>();
            }
        }
    }

    private void checkPermissionAndLoadSongs() {
        if (getActivity() == null) return;
        String permission;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permission = Manifest.permission.READ_MEDIA_AUDIO;
        } else {
            permission = Manifest.permission.READ_EXTERNAL_STORAGE;
        }
        if (ContextCompat.checkSelfPermission(getContext(), permission) == PackageManager.PERMISSION_GRANTED) {
            loadLocalSongs();
        } else {
            requestPermissions(new String[]{permission}, REQUEST_CODE_AUDIO);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_CODE_AUDIO && grantResults.length > 0) {
            if (grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                loadLocalSongs();
            } else {
                ToastUtils.show(getContext(), "需要权限才能扫描音乐");
            }
        }
    }

    private void loadLocalSongs() {
        localSongList = new ArrayList<>();
        if (getActivity() == null) return;
        scanMusicFiles();
        updateList();
    }

    private void scanMusicFiles() {
        String ext = android.os.Environment.getExternalStorageDirectory().getAbsolutePath();
        String[] dirs = {ext + "/Download", ext + "/Music"};
        for (String dirPath : dirs) {
            java.io.File dir = new java.io.File(dirPath);
            if (dir.exists() && dir.isDirectory()) scanDirectory(dir, true);
        }
    }

    private void scanDirectory(java.io.File directory, boolean recursive) {
        if (directory == null || !directory.exists()) return;
        java.io.File[] files = directory.listFiles();
        if (files == null) return;
        for (java.io.File file : files) {
            if (file.isFile() && isMusicFile(file.getName())) {
                addSongFromFile(file);
            } else if (recursive && file.isDirectory() && !file.isHidden()) {
                scanDirectory(file, true);
            }
        }
    }

    private boolean isMusicFile(String fileName) {
        if (fileName == null) return false;
        String lower = fileName.toLowerCase();
        return lower.endsWith(".mp3") || lower.endsWith(".wav") || lower.endsWith(".flac") ||
               lower.endsWith(".aac") || lower.endsWith(".m4a") || lower.endsWith(".wma") || lower.endsWith(".ogg");
    }

    private void addSongFromFile(java.io.File file) {
        try {
            android.media.MediaMetadataRetriever retriever = new android.media.MediaMetadataRetriever();
            retriever.setDataSource(file.getAbsolutePath());
            String title = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE);
            String artist = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST);
            String durationStr = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (title == null || title.isEmpty()) title = file.getName().replaceFirst("\\.[^.]+$", "");
            if (artist == null || artist.isEmpty()) artist = "未知歌手";
            long duration = 0;
            if (durationStr != null) duration = Long.parseLong(durationStr);
            localSongList.add(new SongInfo(title, artist, file.getAbsolutePath(), duration));
            retriever.release();
        } catch (Exception e) {
            android.util.Log.e("PlaylistFragment", "解析文件失败: " + file.getAbsolutePath(), e);
        }
    }

    private void updateList() {
        List<SongInfo> currentList;
        String emptyMsg;
        switch (currentTab) {
            case TAB_FAVORITE:
                currentList = favoriteSongList;
                emptyMsg = "暂无收藏";
                break;
            case TAB_EXTERNAL:
                currentList = externalSongList;
                emptyMsg = "暂无外部音乐，请前往设置导入";
                break;
            default:
                currentList = localSongList;
                emptyMsg = "暂无本地音乐";
                break;
        }

        if (currentList == null || currentList.isEmpty()) {
            recyclerView.setVisibility(View.GONE);
            tvEmpty.setVisibility(View.VISIBLE);
            tvEmpty.setText(emptyMsg);
        } else {
            recyclerView.setVisibility(View.VISIBLE);
            tvEmpty.setVisibility(View.GONE);
            adapter = new SongAdapter(currentList);
            recyclerView.setAdapter(adapter);
        }
    }

    private class SongAdapter extends RecyclerView.Adapter<SongAdapter.ViewHolder> {
        private List<SongInfo> songs;

        public SongAdapter(List<SongInfo> songs) {
            this.songs = songs;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_song, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            SongInfo song = songs.get(position);
            holder.tvTitle.setText(song.getTitle());
            holder.tvArtist.setText(song.getArtist());

            if (currentTab == TAB_FAVORITE) {
                holder.btnFavorite.setVisibility(View.VISIBLE);
                holder.btnFavorite.setImageResource(R.drawable.ic_heart_filled);
                holder.btnFavorite.setOnClickListener(v -> {
                    FavoritesManager.removeFavorite(song);
                    favoriteSongList = FavoritesManager.getFavorites();
                    songs.remove(position);
                    notifyItemRemoved(position);
                    notifyItemRangeChanged(position, songs.size());
                    if (songs.isEmpty()) updateList();
                    ToastUtils.show(getContext(), "已取消收藏");
                });
            } else {
                holder.btnFavorite.setVisibility(View.GONE);
            }

            holder.itemView.setOnClickListener(v -> {
                if (currentTab == TAB_LOCAL) {
                    playerManager.setPlayList(songs);
                    playerManager.playSong(song);
                } else {
                    playExternalSong(song, position);
                }
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).updateMiniPlayer(
                        song.getTitle(), song.getArtist(), true);
                }
                ToastUtils.show(getContext(), "播放: " + song.getTitle());
            });
        }

        @Override
        public int getItemCount() {
            return songs.size();
        }

        class ViewHolder extends RecyclerView.ViewHolder {
            TextView tvTitle, tvArtist;
            ImageView btnFavorite;

            public ViewHolder(@NonNull View itemView) {
                super(itemView);
                tvTitle = itemView.findViewById(R.id.tvSongTitle);
                tvArtist = itemView.findViewById(R.id.tvArtist);
                btnFavorite = itemView.findViewById(R.id.btnFavorite);
            }
        }
    }

    private void playExternalSong(SongInfo song, int position) {
        ToastUtils.show(getContext(), "正在获取播放链接: " + song.getTitle());
        long n = song.getOnlineId();
        if (n <= 0) {
            try { n = Long.parseLong(song.getPath()); } catch (Exception ignored) {}
        }
        if (n <= 0) {
            ToastUtils.show(getContext(), "该歌曲暂无播放资源");
            return;
        }

        OnlineMusicSource.resolve(n, new Callback<JsonObject>() {
            @Override
            public void onResponse(Call<JsonObject> call, Response<JsonObject> response) {
                if (response.isSuccessful() && response.body() != null) {
                    try {
                        JsonObject result = response.body();
                        if (result.has("code") && result.get("code").getAsInt() == 200) {
                            JsonObject data = result.getAsJsonObject("data");
                            String playUrl = null;
                            if (data.has("url") && !data.get("url").isJsonNull())
                                playUrl = data.get("url").getAsString();

                            if (data.has("cover") && !data.get("cover").isJsonNull()) {
                                String cover = data.get("cover").getAsString();
                                if (cover.startsWith("http://")) cover = cover.replaceFirst("http://", "https://");
                                song.setImageUrl(cover);
                            }
                            if (data.has("hash") && data.get("hash").isJsonObject()) {
                                JsonObject hashObj = data.getAsJsonObject("hash");
                                if (hashObj.has("128") && !hashObj.get("128").isJsonNull())
                                    song.setHash(hashObj.get("128").getAsString());
                            }
                            if (playUrl != null && !playUrl.isEmpty()) {
                                song.setPath(playUrl);
                                loadLyricsThenPlay(song);
                            } else {
                                ToastUtils.show(getContext(), "该歌曲暂无播放资源");
                            }
                        } else {
                            ToastUtils.show(getContext(), "获取播放链接失败");
                        }
                    } catch (Exception e) {
                        ToastUtils.show(getContext(), "解析失败: " + e.getMessage());
                    }
                }
            }

            @Override
            public void onFailure(Call<JsonObject> call, Throwable t) {
                ToastUtils.show(getContext(), "网络错误: " + t.getMessage());
            }
        });
    }

    private void loadLyricsThenPlay(SongInfo song) {
        LyricsHelper.preloadLyrics(song.getTitle(), song.getArtist(), song.getHash(), song.getOnlineId(),
            new LyricsHelper.LyricsCallback() {
                @Override public void onLyricsFound(String p, String s) {
                    song.setLyrics(p); song.setSyncedLyrics(s); startPlaying(song);
                }
                @Override public void onLyricsNotFound() { startPlaying(song); }
                @Override public void onError(String m) { startPlaying(song); }
            });
    }

    private void startPlaying(SongInfo song) {
        playerManager.playSong(song);
        ToastUtils.show(getContext(), "开始播放: " + song.getTitle());
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).updateMiniPlayer(song.getTitle(), song.getArtist(), true);
        }
    }
}

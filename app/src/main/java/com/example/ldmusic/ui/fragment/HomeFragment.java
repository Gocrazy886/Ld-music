package com.example.ldmusic.ui.fragment;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.example.ldmusic.MainActivity;
import com.example.ldmusic.OnlineMusicListActivity;
import com.example.ldmusic.R;
import com.example.ldmusic.model.SongInfo;
import com.example.ldmusic.network.OnlineMusicSource;
import com.example.ldmusic.player.MusicPlayerManager;
import com.example.ldmusic.utils.LyricsHelper;
import com.example.ldmusic.utils.ToastUtils;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

import android.animation.ObjectAnimator;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class HomeFragment extends Fragment {

    private EditText etSearch;
    private LinearLayout cardGuessLike, cardDailyRecommend, cardRanking;
    private RecyclerView recyclerViewJayChou, recyclerViewLiRonghao;
    private SwipeRefreshLayout swipeRefreshLayout;
    
    private JayChouAdapter jayChouAdapter;
    private LiRonghaoAdapter liRonghaoAdapter;
    private List<SongInfo> jayChouSongs;
    private List<SongInfo> liRonghaoSongs;
    private MusicPlayerManager playerManager;

    private static List<SongInfo> cachedJayChouSongs;
    private static List<SongInfo> cachedLiRonghaoSongs;
    private static boolean isJayChouLoaded = false;
    private static boolean isLiRonghaoLoaded = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_home, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        
        initViews(view);
        initPlayer();
        setupPlaylistCards();
        setupSearch();
        setupSwipeRefresh();
        
        if (isJayChouLoaded && cachedJayChouSongs != null) {
            jayChouSongs = cachedJayChouSongs;
            jayChouAdapter = new JayChouAdapter(jayChouSongs);
            recyclerViewJayChou.setAdapter(jayChouAdapter);
        } else {
            loadJayChouSongs();
        }
        
        if (isLiRonghaoLoaded && cachedLiRonghaoSongs != null) {
            liRonghaoSongs = cachedLiRonghaoSongs;
            liRonghaoAdapter = new LiRonghaoAdapter(liRonghaoSongs);
            recyclerViewLiRonghao.setAdapter(liRonghaoAdapter);
        } else {
            view.postDelayed(() -> {
                loadLiRonghaoSongs();
            }, 300);
        }
    }

    private void initViews(View view) {
        etSearch = view.findViewById(R.id.etSearch);
        cardGuessLike = view.findViewById(R.id.cardGuessLike);
        cardDailyRecommend = view.findViewById(R.id.cardDailyRecommend);
        cardRanking = view.findViewById(R.id.cardRanking);
        recyclerViewJayChou = view.findViewById(R.id.recyclerViewJayChou);
        recyclerViewLiRonghao = view.findViewById(R.id.recyclerViewLiRonghao);
        swipeRefreshLayout = view.findViewById(R.id.swipeRefreshLayout);
        
        recyclerViewJayChou.setLayoutManager(new LinearLayoutManager(getContext()));
        recyclerViewLiRonghao.setLayoutManager(new LinearLayoutManager(getContext()));
    }

    private void initPlayer() {
        playerManager = MusicPlayerManager.getInstance();
        if (getActivity() != null) {
            playerManager.init(getActivity().getApplicationContext());
        }
    }

    private void setupPlaylistCards() {
        cardGuessLike.setOnClickListener(v -> {
            animateCardClick(cardGuessLike);
            Intent intent = new Intent(getActivity(), OnlineMusicListActivity.class);
            intent.putExtra(OnlineMusicListActivity.EXTRA_TITLE, "猜你喜欢");
            intent.putExtra(OnlineMusicListActivity.EXTRA_KEYWORD, "流行");
            startActivity(intent);
        });

        cardDailyRecommend.setOnClickListener(v -> {
            animateCardClick(cardDailyRecommend);
            Intent intent = new Intent(getActivity(), OnlineMusicListActivity.class);
            intent.putExtra(OnlineMusicListActivity.EXTRA_TITLE, "每日推荐");
            intent.putExtra(OnlineMusicListActivity.EXTRA_KEYWORD, "热门");
            startActivity(intent);
        });

        cardRanking.setOnClickListener(v -> {
            animateCardClick(cardRanking);
            Intent intent = new Intent(getActivity(), OnlineMusicListActivity.class);
            intent.putExtra(OnlineMusicListActivity.EXTRA_TITLE, "排行榜");
            intent.putExtra(OnlineMusicListActivity.EXTRA_KEYWORD, "排行榜");
            startActivity(intent);
        });

        setupCard(cardGuessLike, "猜你喜欢", "为你精选");
        setupCard(cardDailyRecommend, "每日推荐", "新鲜好歌");
        setupCard(cardRanking, "排行榜", "热门榜单");
        
        addCardHoverEffect(cardGuessLike);
        addCardHoverEffect(cardDailyRecommend);
        addCardHoverEffect(cardRanking);
    }

    private void animateCardClick(View card) {
        ObjectAnimator scaleX = ObjectAnimator.ofFloat(card, "scaleX", 1f, 0.95f, 1f);
        ObjectAnimator scaleY = ObjectAnimator.ofFloat(card, "scaleY", 1f, 0.95f, 1f);
        scaleX.setDuration(300);
        scaleY.setDuration(300);
        scaleX.start();
        scaleY.start();
    }

    private void addCardHoverEffect(View card) {
        card.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    v.animate().scaleX(1.05f).scaleY(1.05f).setDuration(200).start();
                    break;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(200).start();
                    break;
            }
            return false;
        });
    }

    private void setupCard(LinearLayout card, String title, String desc) {
        TextView tvTitle = card.findViewById(R.id.tvPlaylistTitle);
        TextView tvDesc = card.findViewById(R.id.tvPlaylistDesc);
        ImageView ivCover = card.findViewById(R.id.ivPlaylistCover);
        
        if (tvTitle != null) tvTitle.setText(title);
        if (tvDesc != null) tvDesc.setText(desc);
        
        if (ivCover != null) {
            if ("猜你喜欢".equals(title)) {
                ivCover.setImageResource(R.drawable.cover_guess_like);
            } else if ("每日推荐".equals(title)) {
                ivCover.setImageResource(R.drawable.cover_daily_recommend);
            } else if ("排行榜".equals(title)) {
                ivCover.setImageResource(R.drawable.cover_ranking);
            }
        }
    }

    private void setupSearch() {
        etSearch.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                v.animate().scaleX(1.02f).scaleY(1.02f).setDuration(200).start();
            } else {
                v.animate().scaleX(1f).scaleY(1f).setDuration(200).start();
            }
        });
        
        etSearch.setOnEditorActionListener((v, actionId, event) -> {
            String keyword = etSearch.getText().toString().trim();
            if (!keyword.isEmpty()) {
                Intent intent = new Intent(getActivity(), OnlineMusicListActivity.class);
                intent.putExtra(OnlineMusicListActivity.EXTRA_TITLE, "搜索: " + keyword);
                intent.putExtra(OnlineMusicListActivity.EXTRA_KEYWORD, keyword);
                startActivity(intent);
                etSearch.setText("");
            }
            return true;
        });
    }

    private void loadJayChouSongs() {
        OnlineMusicSource.search("周杰伦", new Callback<JsonObject>() {
            @Override
            public void onResponse(Call<JsonObject> call, Response<JsonObject> response) {
                if (response.isSuccessful() && response.body() != null) {
                    parseJayChouSongs(response.body());
                }
            }

            @Override
            public void onFailure(Call<JsonObject> call, Throwable t) {
                Log.e("HomeFragment", "加载周杰伦歌曲失败", t);
            }
        });
    }

    private void parseJayChouSongs(JsonObject result) {
        if (result.has("code") && result.get("code").getAsInt() == 200) {
            JsonObject data = result.getAsJsonObject("data");
            
            if (data.has("songs")) {
                JsonArray songsArray = data.getAsJsonArray("songs");
                jayChouSongs = new ArrayList<>();
                
                for (int i = 0; i < Math.min(songsArray.size(), 5); i++) {
                    try {
                        JsonObject songObj = songsArray.get(i).getAsJsonObject();
                        
                        String name = songObj.has("name") ? songObj.get("name").getAsString() : "未知歌曲";
                        String singer = songObj.has("singer") ? songObj.get("singer").getAsString() : "周杰伦";
                        long n = songObj.has("n") ? songObj.get("n").getAsLong() : (i + 1);
                        String image = "";
                        
                        if (songObj.has("image")) {
                            image = songObj.get("image").getAsString();
                        }
                        
                        SongInfo song = new SongInfo(name, singer, String.valueOf(n), 0);
                            song.setOnlineId(n);
                        song.setImageUrl(image);
                        jayChouSongs.add(song);
                    } catch (Exception e) {
                        Log.e("HomeFragment", "解析歌曲失败", e);
                    }
                }
                
                Log.d("HomeFragment", "周杰伦歌曲加载完成，共 " + jayChouSongs.size() + " 首");
                
                cachedJayChouSongs = jayChouSongs;
                isJayChouLoaded = true;
                
                if (getActivity() != null && !getActivity().isDestroyed()) {
                    getActivity().runOnUiThread(() -> {
                        if (jayChouAdapter == null) {
                            jayChouAdapter = new JayChouAdapter(jayChouSongs);
                            recyclerViewJayChou.setAdapter(jayChouAdapter);
                            Log.d("HomeFragment", "周杰伦适配器已设置");
                        } else {
                            jayChouAdapter.notifyDataSetChanged();
                        }
                        stopRefreshing();
                    });
                }
            }
        } else {
            Log.e("HomeFragment", "周杰伦歌曲加载失败，code: " + result.get("code").getAsInt());
            stopRefreshing();
        }
    }

    private void loadLiRonghaoSongs() {
        OnlineMusicSource.search("李荣浩", new Callback<JsonObject>() {
            @Override
            public void onResponse(Call<JsonObject> call, Response<JsonObject> response) {
                if (response.isSuccessful() && response.body() != null) {
                    parseLiRonghaoSongs(response.body());
                }
            }

            @Override
            public void onFailure(Call<JsonObject> call, Throwable t) {
                Log.e("HomeFragment", "加载李荣浩歌曲失败", t);
            }
        });
    }

    private void parseLiRonghaoSongs(JsonObject result) {
        if (result.has("code") && result.get("code").getAsInt() == 200) {
            JsonObject data = result.getAsJsonObject("data");
            
            if (data.has("songs")) {
                JsonArray songsArray = data.getAsJsonArray("songs");
                liRonghaoSongs = new ArrayList<>();
                
                for (int i = 0; i < Math.min(songsArray.size(), 5); i++) {
                    try {
                        JsonObject songObj = songsArray.get(i).getAsJsonObject();
                        
                        String name = songObj.has("name") ? songObj.get("name").getAsString() : "未知歌曲";
                        String singer = songObj.has("singer") ? songObj.get("singer").getAsString() : "李荣浩";
                        long n = songObj.has("n") ? songObj.get("n").getAsLong() : (i + 1);
                        String image = "";
                        
                        if (songObj.has("image")) {
                            image = songObj.get("image").getAsString();
                        }
                        
                        SongInfo song = new SongInfo(name, singer, String.valueOf(n), 0);
                            song.setOnlineId(n);
                        song.setImageUrl(image);
                        liRonghaoSongs.add(song);
                    } catch (Exception e) {
                        Log.e("HomeFragment", "解析歌曲失败", e);
                    }
                }
                
                Log.d("HomeFragment", "李荣浩歌曲加载完成，共 " + liRonghaoSongs.size() + " 首");
                
                cachedLiRonghaoSongs = liRonghaoSongs;
                isLiRonghaoLoaded = true;
                
                if (getActivity() != null && !getActivity().isDestroyed()) {
                    getActivity().runOnUiThread(() -> {
                        if (liRonghaoAdapter == null) {
                            liRonghaoAdapter = new LiRonghaoAdapter(liRonghaoSongs);
                            recyclerViewLiRonghao.setAdapter(liRonghaoAdapter);
                            Log.d("HomeFragment", "李荣浩适配器已设置");
                        } else {
                            liRonghaoAdapter.notifyDataSetChanged();
                        }
                        stopRefreshing();
                    });
                }
            }
        } else {
            Log.e("HomeFragment", "李荣浩歌曲加载失败，code: " + result.get("code").getAsInt());
            stopRefreshing();
        }
    }

    public void updatePlayButtonState() {
        if (jayChouAdapter != null) {
            jayChouAdapter.notifyDataSetChanged();
        }
    }

    private class JayChouAdapter extends RecyclerView.Adapter<JayChouAdapter.ViewHolder> {
        private List<SongInfo> songs;

        public JayChouAdapter(List<SongInfo> songs) {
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
            
            holder.itemView.setOnClickListener(v -> {
                playRecommendedSong(song);
            });
        }

        @Override
        public int getItemCount() {
            return songs.size();
        }

        class ViewHolder extends RecyclerView.ViewHolder {
            TextView tvTitle, tvArtist;

            public ViewHolder(@NonNull View itemView) {
                super(itemView);
                tvTitle = itemView.findViewById(R.id.tvSongTitle);
                tvArtist = itemView.findViewById(R.id.tvArtist);
            }
        }
    }

    /** 首页推荐列表（周杰伦/李荣浩）共用的播放入口 */
    private void playRecommendedSong(SongInfo song) {
        ToastUtils.show(getContext(), "正在获取播放链接: " + song.getTitle());
        long n;
        try {
            n = Long.parseLong(song.getPath());
        } catch (Exception e) {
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

                            String playUrl = data.has("url") && !data.get("url").isJsonNull()
                                    ? data.get("url").getAsString() : null;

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
                            ToastUtils.show(getContext(), "该歌曲暂无播放资源");
                        }
                    } catch (Exception e) {
                        Log.e("HomeFragment", "解析播放链接失败", e);
                    }
                }
            }

            @Override
            public void onFailure(Call<JsonObject> call, Throwable t) {
                Log.e("HomeFragment", "网络错误", t);
            }
        });
    }

    private void loadLyricsThenPlay(SongInfo song) {
        LyricsHelper.preloadLyrics(song.getTitle(), song.getArtist(), song.getHash(), song.getOnlineId(), new LyricsHelper.LyricsCallback() {
            @Override
            public void onLyricsFound(String p, String s) {
                song.setLyrics(p);
                song.setSyncedLyrics(s);
                startPlaying(song);
            }
            @Override
            public void onLyricsNotFound() {
                startPlaying(song);
            }
            @Override
            public void onError(String m) {
                startPlaying(song);
            }
        });
    }

    private void startPlaying(SongInfo song) {
        playerManager.playSong(song);
        ToastUtils.show(getContext(), "开始播放: " + song.getTitle());
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).updateMiniPlayer(
                song.getTitle(), song.getArtist(), true);
        }
    }

    private class LiRonghaoAdapter extends RecyclerView.Adapter<LiRonghaoAdapter.ViewHolder> {
        private List<SongInfo> songs;

        public LiRonghaoAdapter(List<SongInfo> songs) {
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
            
            holder.itemView.setOnClickListener(v -> {
                playRecommendedSong(song);
            });
        }

        @Override
        public int getItemCount() {
            return songs.size();
        }

        class ViewHolder extends RecyclerView.ViewHolder {
            TextView tvTitle, tvArtist;

            public ViewHolder(@NonNull View itemView) {
                super(itemView);
                tvTitle = itemView.findViewById(R.id.tvSongTitle);
                tvArtist = itemView.findViewById(R.id.tvArtist);
            }
        }
    }


    private void setupSwipeRefresh() {
        swipeRefreshLayout.setColorSchemeResources(
            android.R.color.holo_blue_bright,
            android.R.color.holo_green_light,
            android.R.color.holo_orange_light,
            android.R.color.holo_red_light
        );
        
        swipeRefreshLayout.setOnRefreshListener(() -> {
            refreshPlaylists();
        });
    }

    private void refreshPlaylists() {
        isJayChouLoaded = false;
        isLiRonghaoLoaded = false;
        cachedJayChouSongs = null;
        cachedLiRonghaoSongs = null;
        loadJayChouSongs();
        loadLiRonghaoSongs();
    }

    private void stopRefreshing() {
        if (swipeRefreshLayout != null && swipeRefreshLayout.isRefreshing()) {
            swipeRefreshLayout.setRefreshing(false);
        }
    }
}

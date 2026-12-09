package com.example.ldmusic.player;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;

import com.example.ldmusic.model.SongInfo;
import com.example.ldmusic.network.OnlineMusicSource;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

public class MusicPlayerManager {
    private static volatile MusicPlayerManager instance;
    private ExoPlayer player;
    private List<SongInfo> playList;
    private int currentPosition;
    private Context context;
    private List<OnPlayStateChangeListener> listeners;
    private Handler progressHandler;
    private Runnable progressRunnable;
    private boolean isProgressRunning = false;
    private SongInfo currentPlayingSong;
    // 在线切歌用的"同歌名搜索结果"缓存：keyword -> 该关键词的搜索结果
    private String onlineKeyword;
    private List<SongInfo> onlineResults;
    private boolean resolvingOnline;
    /** 连续自动跳过的次数，防止整页都是会员歌曲时无限跳 */
    private int autoSkipCount;
    private static final String POPULAR_KEYWORD = "流行";

    public interface OnPlayStateChangeListener {
        void onPlayStateChanged(boolean isPlaying);
        void onProgressChanged(int position, int duration);
        void onSongChanged(SongInfo song);
    }

    private MusicPlayerManager() {
    }

    public static MusicPlayerManager getInstance() {
        if (instance == null) {
            synchronized (MusicPlayerManager.class) {
                if (instance == null) {
                    instance = new MusicPlayerManager();
                }
            }
        }
        return instance;
    }

    public void init(Context context) {
        this.context = context.getApplicationContext();
        if (player == null) {
            player = new ExoPlayer.Builder(this.context).build();
            player.addListener(new Player.Listener() {
                @Override
                public void onIsPlayingChanged(boolean isPlaying) {
                    notifyPlayStateChanged(isPlaying);
                    if (isPlaying) {
                        startProgressUpdate();
                    } else {
                        stopProgressUpdate();
                    }
                }
            });
        }
        if (playList == null) {
            playList = new ArrayList<>();
        }
        if (listeners == null) {
            listeners = new ArrayList<>();
        }
        if (progressHandler == null) {
            progressHandler = new Handler(Looper.getMainLooper());
        }
        currentPosition = 0;
    }

    private void startProgressUpdate() {
        if (isProgressRunning) return;
        
        isProgressRunning = true;
        progressRunnable = new Runnable() {
            @Override
            public void run() {
                updateProgress();
                if (player != null && player.isPlaying()) {
                    progressHandler.postDelayed(this, 200);
                }
            }
        };
        progressHandler.post(progressRunnable);
    }

    private void stopProgressUpdate() {
        isProgressRunning = false;
        if (progressRunnable != null) {
            progressHandler.removeCallbacks(progressRunnable);
        }
    }

    public void setPlayList(List<SongInfo> songs) {
        this.playList = songs != null ? songs : new ArrayList<>();
    }

    public void playSong(SongInfo song) {
        if (song == null || song.getPath() == null) {
            Toast.makeText(context, "歌曲无效", Toast.LENGTH_SHORT).show();
            return;
        }

        // 在线歌曲（http 链接）标记为 online，切歌时走"同歌名搜索结果"逻辑
        if (song.getPath().startsWith("http")) {
            song.setOnline(true);
        }

        try {
            MediaItem mediaItem = MediaItem.fromUri(Uri.parse(song.getPath()));
            player.setMediaItem(mediaItem);
            player.prepare();
            player.play();
            
            currentPlayingSong = song;
            
            int index = playList.indexOf(song);
            if (index != -1) {
                currentPosition = index;
            } else {
                currentPosition = -1;
            }
            
            notifySongChanged(song);
            
            startForegroundService();
        } catch (Exception e) {
            Toast.makeText(context, "播放失败: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void startForegroundService() {
        if (context != null) {
            Intent serviceIntent = new Intent(context, com.example.ldmusic.player.MusicPlayerService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent);
            } else {
                context.startService(serviceIntent);
            }
        }
    }

    public void togglePlay() {
        if (player == null) return;
        
        if (player.isPlaying()) {
            player.pause();
        } else {
            player.play();
        }
    }

    public void previous() {
        skip(-1);
    }

    public void next() {
        skip(1);
    }

    /**
     * 切歌统一入口：
     * - 本地音乐：按本地列表顺序切；列表不足两首时自动搜索"流行"并顺序播放
     * - 在线音乐：按当前歌名重新搜索，播放结果里的上一首/下一首
     */
    private void skip(int step) {
        SongInfo current = currentPlayingSong;
        if (current != null && current.isOnline()) {
            skipOnline(current, step);
            return;
        }

        if (playList == null || playList.size() < 2) {
            loadPopularAndPlay(step);
            return;
        }

        currentPosition += step;
        if (currentPosition < 0) currentPosition = playList.size() - 1;
        if (currentPosition >= playList.size()) currentPosition = 0;
        playSong(playList.get(currentPosition));
    }

    /** 本地列表只有一首（或为空）时，拉取"流行"搜索结果顺序播放 */
    private void loadPopularAndPlay(final int step) {
        if (resolvingOnline) return;
        resolvingOnline = true;

        OnlineMusicSource.search(POPULAR_KEYWORD,
                new retrofit2.Callback<JsonObject>() {
                    @Override
                    public void onResponse(retrofit2.Call<JsonObject> call,
                                           retrofit2.Response<JsonObject> response) {
                        resolvingOnline = false;
                        List<SongInfo> songs = parseSearchResults(response.body());
                        if (songs.isEmpty()) {
                            Toast.makeText(context, "暂时没有找到可播放的歌曲", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        playList = songs;
                        currentPosition = step < 0 ? songs.size() - 1 : 0;
                        resolveAndPlay(songs.get(currentPosition));
                    }

                    @Override
                    public void onFailure(retrofit2.Call<JsonObject> call, Throwable t) {
                        resolvingOnline = false;
                        Toast.makeText(context, "加载流行歌曲失败: " + t.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                });
    }

    /** 在线歌曲切歌：用当前歌名搜索，取结果里的相邻一首 */
    private void skipOnline(SongInfo current, final int step) {
        if (resolvingOnline) return;
        resolvingOnline = true;

        OnlineMusicSource.search(current.getTitle(),
                new retrofit2.Callback<JsonObject>() {
                    @Override
                    public void onResponse(retrofit2.Call<JsonObject> call,
                                           retrofit2.Response<JsonObject> response) {
                        resolvingOnline = false;
                        List<SongInfo> songs = parseSearchResults(response.body());
                        if (songs.isEmpty()) {
                            Toast.makeText(context, "没有找到相关歌曲", Toast.LENGTH_SHORT).show();
                            return;
                        }

                        int index = -1;
                        for (int i = 0; i < songs.size(); i++) {
                            SongInfo candidate = songs.get(i);
                            if (candidate.getTitle().equalsIgnoreCase(current.getTitle())) {
                                index = i;
                                break;
                            }
                        }
                        if (index < 0) index = 0;

                        int target = index + step;
                        if (target < 0) target = songs.size() - 1;
                        if (target >= songs.size()) target = 0;

                        playList = songs;
                        currentPosition = target;
                        resolveAndPlay(songs.get(target));
                    }

                    @Override
                    public void onFailure(retrofit2.Call<JsonObject> call, Throwable t) {
                        resolvingOnline = false;
                        Toast.makeText(context, "搜索失败: " + t.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                });
    }

    /** 搜索结果里的 SongInfo 的 path 存的是网易云 songId，先换成真实直链再播放 */
    private void resolveAndPlay(final SongInfo song) {
        long id = song.getOnlineId();
        if (id <= 0) {
            try {
                id = Long.parseLong(song.getPath());
            } catch (Exception ignored) {
            }
        }

        if (id <= 0) {
            if (song.getPath() != null && song.getPath().startsWith("http")) {
                autoSkipCount = 0;
                playSong(song);
                return;
            }
            Toast.makeText(context, "该歌曲暂无播放资源", Toast.LENGTH_SHORT).show();
            return;
        }

        final long songId = id;
        OnlineMusicSource.resolve(songId, new retrofit2.Callback<JsonObject>() {
            @Override
            public void onResponse(retrofit2.Call<JsonObject> call,
                                   retrofit2.Response<JsonObject> response) {
                JsonObject body = response.body();
                if (body == null || !body.has("code") || body.get("code").getAsInt() != 200
                        || !body.has("data")) {
                    // 会员专享 / 无版权：自动顺延到列表里下一首，别让用户干等
                    onResolveFailed(song);
                    return;
                }

                JsonObject data = body.getAsJsonObject("data");
                String playUrl = null;
                if (data.has("url") && !data.get("url").isJsonNull()) {
                    playUrl = data.get("url").getAsString();
                }
                if (playUrl == null || playUrl.isEmpty()) {
                    onResolveFailed(song);
                    return;
                }

                autoSkipCount = 0;
                song.setOnlineId(songId);
                song.setPath(playUrl);
                song.setOnline(true);
                playSong(song);
            }

            @Override
            public void onFailure(retrofit2.Call<JsonObject> call, Throwable t) {
                Toast.makeText(context, "获取播放链接失败: " + t.getMessage(),
                        Toast.LENGTH_SHORT).show();
            }
        });
    }

    /** 一首歌取不到直链时，顺延播放列表里的下一首（最多连跳 5 首，避免死循环） */
    private void onResolveFailed(SongInfo song) {
        if (autoSkipCount >= 5 || playList == null || playList.size() < 2) {
            autoSkipCount = 0;
            Toast.makeText(context, "《" + song.getTitle() + "》需要会员或没有版权",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        autoSkipCount++;
        Toast.makeText(context, "《" + song.getTitle() + "》暂时播放不了，已跳到下一首",
                Toast.LENGTH_SHORT).show();

        int size = playList.size();
        int index = playList.indexOf(song);
        if (index < 0) index = currentPosition;
        int target = (index + 1) % size;
        currentPosition = target;
        resolveAndPlay(playList.get(target));
    }

    /** 解析搜索返回（统一成 {code,data:{songs:[...]}} 的兼容结构），path 存 songId */
    private List<SongInfo> parseSearchResults(JsonObject result) {
        List<SongInfo> songs = new ArrayList<>();
        if (result == null || !result.has("code") || result.get("code").getAsInt() != 200
                || !result.has("data")) {
            return songs;
        }
        JsonObject data = result.getAsJsonObject("data");
        if (!data.has("songs")) return songs;

        JsonArray array = data.getAsJsonArray("songs");
        for (int i = 0; i < array.size(); i++) {
            try {
                JsonObject obj = array.get(i).getAsJsonObject();
                String name = obj.has("name") ? obj.get("name").getAsString() : "未知歌曲";
                String singer = obj.has("singer") ? obj.get("singer").getAsString() : "未知歌手";
                long n = obj.has("n") ? obj.get("n").getAsLong() : (i + 1);

                SongInfo song = new SongInfo(name, singer, String.valueOf(n), 0);
                            song.setOnlineId(n);
                song.setOnline(true);
                if (obj.has("image") && !obj.get("image").isJsonNull()) {
                    String image = obj.get("image").getAsString();
                    if (image.startsWith("http://")) {
                        image = image.replaceFirst("http://", "https://");
                    }
                    song.setImageUrl(image);
                }
                if (obj.has("hash") && obj.get("hash").isJsonObject()) {
                    JsonObject hashObj = obj.getAsJsonObject("hash");
                    if (hashObj.has("128") && !hashObj.get("128").isJsonNull()) {
                        song.setHash(hashObj.get("128").getAsString());
                    }
                }
                songs.add(song);
            } catch (Exception ignored) {
            }
        }
        return songs;
    }

    public void seekTo(int position) {
        if (player != null) {
            player.seekTo(position);
        }
    }

    public boolean isPlaying() {
        return player != null && player.isPlaying();
    }

    public int getCurrentPosition() {
        return player != null ? (int) player.getCurrentPosition() : 0;
    }

    public int getDuration() {
        return player != null ? (int) player.getDuration() : 0;
    }

    public SongInfo getCurrentSong() {
        return currentPlayingSong;
    }

    public void addListener(OnPlayStateChangeListener listener) {
        if (listener == null || listeners.contains(listener)) {
            return;
        }
        listeners.add(listener);
    }

    public void removeListener(OnPlayStateChangeListener listener) {
        if (listener != null) {
            listeners.remove(listener);
        }
    }

    public void release() {
        stopProgressUpdate();
        if (player != null) {
            player.release();
            player = null;
        }
        if (listeners != null) {
            listeners.clear();
        }
    }

    private void updateProgress() {
        if (listeners == null) return;
        
        for (OnPlayStateChangeListener listener : listeners) {
            listener.onProgressChanged(getCurrentPosition(), getDuration());
        }
    }

    private void notifyPlayStateChanged(boolean isPlaying) {
        if (listeners == null) return;
        
        for (OnPlayStateChangeListener listener : listeners) {
            listener.onPlayStateChanged(isPlaying);
        }
    }

    private void notifySongChanged(SongInfo song) {
        if (listeners == null || song == null) return;
        
        for (OnPlayStateChangeListener listener : listeners) {
            listener.onSongChanged(song);
        }
    }
}

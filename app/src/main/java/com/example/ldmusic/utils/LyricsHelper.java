package com.example.ldmusic.utils;

import android.util.Base64;
import android.util.Log;

import com.example.ldmusic.network.ApiClient;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class LyricsHelper {

    private static final String TAG = "LyricsHelper";

    public interface LyricsCallback {
        void onLyricsFound(String plainLyrics, String syncedLyrics);
        void onLyricsNotFound();
        void onError(String message);
    }

    /** 本地歌曲（没有在线歌曲 id），直接走酷狗搜索 */
    public static void preloadLyrics(String title, String artist, String hash, LyricsCallback callback) {
        preloadLyrics(title, artist, hash, 0L, callback);
    }

    /**
     * 统一入口。
     *
     * onlineId > 0：先用网易云按 id 取词（与搜索、播放同源，能命中同一首歌，
     * 且走 https，不受 Android 明文 http 限制），取不到再回退酷狗搜索。
     * onlineId == 0：本地歌曲，直接用酷狗按歌名搜索。
     */
    public static void preloadLyrics(String title, String artist, String hash,
                                     long onlineId, LyricsCallback callback) {
        if (title == null || title.isEmpty()) {
            callback.onLyricsNotFound();
            return;
        }
        if (onlineId > 0) {
            fetchNetEaseById(onlineId, title, artist, hash, callback);
        } else {
            searchKugou(cleanTitle(title), hash, artist, true, callback);
        }
    }

    // ================= 网易云：按 id 取词 =================

    private static void fetchNetEaseById(long id, String title, String artist, String hash,
                                         LyricsCallback callback) {
        ApiClient.getNetEaseApi().getLyric(id, 1, 1, -1).enqueue(new Callback<JsonObject>() {
            @Override
            public void onResponse(Call<JsonObject> call, Response<JsonObject> response) {
                String lrc = extractLrc(response.isSuccessful() ? response.body() : null);
                if (lrc != null && !lrc.isEmpty()) {
                    Log.d(TAG, "网易云歌词命中 id=" + id + ", 长度=" + lrc.length());
                    emit(lrc, callback);
                } else {
                    Log.d(TAG, "网易云无歌词 id=" + id + "，回退酷狗");
                    searchKugou(cleanTitle(title), hash, artist, true, callback);
                }
            }

            @Override
            public void onFailure(Call<JsonObject> call, Throwable t) {
                Log.w(TAG, "网易云歌词请求失败，回退酷狗: " + t.getMessage());
                searchKugou(cleanTitle(title), hash, artist, true, callback);
            }
        });
    }

    private static String extractLrc(JsonObject body) {
        if (body == null) return null;
        for (String key : new String[]{"lrc", "klyric"}) {
            if (body.has(key) && body.get(key).isJsonObject()) {
                JsonObject obj = body.getAsJsonObject(key);
                if (obj.has("lyric") && !obj.get("lyric").isJsonNull()) {
                    String text = obj.get("lyric").getAsString();
                    if (text != null && !text.trim().isEmpty()) {
                        return text;
                    }
                }
            }
        }
        return null;
    }

    // ================= 酷狗：按歌名搜索 + 下载 =================

    private static void searchKugou(String keyword, String hash, String artist,
                                    boolean allowRetry, LyricsCallback callback) {
        if (keyword == null || keyword.isEmpty()) {
            callback.onLyricsNotFound();
            return;
        }
        Log.d(TAG, "酷狗搜索歌词: " + keyword + ", hash=" + hash);

        ApiClient.getLyricsApiService()
                .searchLyrics(1, "yes", "pc", keyword, 0, hash)
                .enqueue(new Callback<JsonObject>() {
                    @Override
                    public void onResponse(Call<JsonObject> call, Response<JsonObject> response) {
                        try {
                            JsonObject body = response.isSuccessful() ? response.body() : null;
                            int status = body != null && body.has("status")
                                    ? body.get("status").getAsInt() : -1;
                            JsonArray candidates = body != null && body.has("candidates")
                                    ? body.getAsJsonArray("candidates") : null;

                            if (status == 200 && candidates != null && candidates.size() > 0) {
                                JsonObject best = candidates.get(0).getAsJsonObject();
                                String id = best.get("id").getAsString();
                                String accesskey = best.get("accesskey").getAsString();
                                downloadLrc(id, accesskey, callback);
                                return;
                            }

                            // 只搜歌名没结果时，带上歌手名再试一次
                            if (allowRetry && artist != null && !artist.trim().isEmpty()
                                    && !keyword.contains(artist.trim())) {
                                String fallbackKeyword = keyword + " " + artist.trim();
                                Log.d(TAG, "酷狗无结果，改用「" + fallbackKeyword + "」重试");
                                searchKugou(fallbackKeyword, hash, artist, false, callback);
                                return;
                            }

                            Log.d(TAG, "未找到歌词候选: " + keyword);
                            callback.onLyricsNotFound();
                        } catch (Exception e) {
                            Log.e(TAG, "解析搜索结果失败", e);
                            callback.onLyricsNotFound();
                        }
                    }

                    @Override
                    public void onFailure(Call<JsonObject> call, Throwable t) {
                        Log.e(TAG, "搜索网络错误", t);
                        callback.onError(t.getMessage());
                    }
                });
    }

    private static void downloadLrc(String id, String accesskey, LyricsCallback callback) {
        Log.d(TAG, "下载歌词: id=" + id);

        ApiClient.getLyricsApiService()
                .downloadLyrics(1, "pc", id, accesskey, "lrc", "utf8")
                .enqueue(new Callback<JsonObject>() {
                    @Override
                    public void onResponse(Call<JsonObject> call, Response<JsonObject> response) {
                        try {
                            JsonObject body = response.isSuccessful() ? response.body() : null;
                            if (body != null && body.has("content") && !body.get("content").isJsonNull()) {
                                String base64Content = body.get("content").getAsString();
                                byte[] decodedBytes = Base64.decode(base64Content, Base64.DEFAULT);
                                String lrcText = new String(decodedBytes, "UTF-8");
                                Log.d(TAG, "歌词下载成功, 长度=" + lrcText.length());
                                emit(lrcText, callback);
                                return;
                            }
                            Log.d(TAG, "歌词内容为空");
                            callback.onLyricsNotFound();
                        } catch (Exception e) {
                            Log.e(TAG, "解析歌词失败", e);
                            callback.onLyricsNotFound();
                        }
                    }

                    @Override
                    public void onFailure(Call<JsonObject> call, Throwable t) {
                        Log.e(TAG, "下载网络错误", t);
                        callback.onError(t.getMessage());
                    }
                });
    }

    private static void emit(String lrcText, LyricsCallback callback) {
        String plain = stripMetadata(lrcText);
        if (plain == null || plain.isEmpty()) {
            callback.onLyricsNotFound();
            return;
        }
        callback.onLyricsFound(plain, lrcText);
    }

    private static String stripMetadata(String lrcText) {
        StringBuilder result = new StringBuilder();
        String normalized = lrcText.replace("\r\n", "\n").replace("\r", "\n");
        String[] lines = normalized.split("\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            if (trimmed.matches("^\\[(id|ar|ti|by|hash|al|sign|qq|total|offset):.*\\]")) continue;
            if (trimmed.matches("\\[\\d{2}:\\d{2}[.:]\\d{2,3}\\].*")) {
                String text = trimmed
                        .replaceAll("\\[\\d{2}:\\d{2}[.:]\\d{2,3}\\]", "")
                        .replaceAll("\\[\\d{1,2}:\\d{2}\\]", "")
                        .trim();
                if (!text.isEmpty()) {
                    result.append(trimmed).append("\n");
                }
            }
        }
        return result.toString().trim();
    }

    private static String cleanTitle(String title) {
        return title.replaceAll("[\\(（\\[【].*?[\\)）\\]】]", "").trim();
    }
}

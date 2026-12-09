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

    public static void preloadLyrics(String title, String artist, String hash, LyricsCallback callback) {
        if (title == null || title.isEmpty()) {
            callback.onLyricsNotFound();
            return;
        }
        String cleanTitle = cleanTitle(title);
        String cleanHash = hash != null ? hash : "";
        searchAndDownload(cleanTitle, cleanHash, callback);
    }

    private static void searchAndDownload(String keyword, String hash, LyricsCallback callback) {
        Log.d(TAG, "酷狗搜索歌词: " + keyword + ", hash=" + hash);

        Call<JsonObject> call = ApiClient.getLyricsApiService()
                .searchLyrics(1, "yes", "pc", keyword, 0, hash);

        call.enqueue(new Callback<JsonObject>() {
            @Override
            public void onResponse(Call<JsonObject> call, Response<JsonObject> response) {
                if (response.isSuccessful() && response.body() != null) {
                    try {
                        JsonObject body = response.body();
                        int status = body.has("status") ? body.get("status").getAsInt() : -1;
                        Log.d(TAG, "搜索结果 status=" + status);

                        if (status == 200 && body.has("candidates")) {
                            JsonArray candidates = body.getAsJsonArray("candidates");
                            if (candidates.size() > 0) {
                                JsonObject best = candidates.get(0).getAsJsonObject();
                                String id = best.get("id").getAsString();
                                String accesskey = best.get("accesskey").getAsString();
                                downloadLrc(id, accesskey, callback);
                                return;
                            }
                        }
                        Log.d(TAG, "未找到歌词候选");
                        callback.onLyricsNotFound();
                    } catch (Exception e) {
                        Log.e(TAG, "解析搜索结果失败", e);
                        callback.onLyricsNotFound();
                    }
                } else {
                    Log.d(TAG, "搜索请求失败: " + response.code());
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

        Call<JsonObject> call = ApiClient.getLyricsApiService()
                .downloadLyrics(1, "pc", id, accesskey, "lrc", "utf8");

        call.enqueue(new Callback<JsonObject>() {
            @Override
            public void onResponse(Call<JsonObject> call, Response<JsonObject> response) {
                if (response.isSuccessful() && response.body() != null) {
                    try {
                        JsonObject body = response.body();
                        if (body.has("content") && !body.get("content").isJsonNull()) {
                            String base64Content = body.get("content").getAsString();
                            byte[] decodedBytes = Base64.decode(base64Content, Base64.DEFAULT);
                            String lrcText = new String(decodedBytes, "UTF-8");
                            Log.d(TAG, "歌词下载成功, 长度=" + lrcText.length());

                            String synced = lrcText;
                            String plain = stripMetadata(lrcText);

                            if (plain != null && !plain.isEmpty()) {
                                callback.onLyricsFound(plain, synced);
                                return;
                            }
                        }
                        Log.d(TAG, "歌词内容为空");
                        callback.onLyricsNotFound();
                    } catch (Exception e) {
                        Log.e(TAG, "解析歌词失败", e);
                        callback.onLyricsNotFound();
                    }
                } else {
                    Log.d(TAG, "下载请求失败: " + response.code());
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

    private static String stripMetadata(String lrcText) {
        StringBuilder result = new StringBuilder();
        String normalized = lrcText.replace("\r\n", "\n").replace("\r", "\n");
        String[] lines = normalized.split("\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            if (trimmed.matches("^\\[(id|ar|ti|by|hash|al|sign|qq|total|offset):.*\\]")) continue;
            if (trimmed.matches("\\[\\d{2}:\\d{2}[.:]\\d{2,3}\\].*")) {
                String text = trimmed.replaceFirst("\\[\\d{2}:\\d{2}[.:]\\d{2,3}\\]", "").trim();
                if (!text.isEmpty()) {
                    result.append(trimmed).append("\n");
                }
            }
        }
        return result.toString().trim();
    }

    private static String cleanTitle(String title) {
        return title.replaceAll("[\\(（].*?[\\)）]", "").trim();
    }
}

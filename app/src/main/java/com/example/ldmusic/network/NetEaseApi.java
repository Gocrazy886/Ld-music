package com.example.ldmusic.network;

import com.google.gson.JsonObject;

import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Query;

/**
 * 网易云音乐歌词接口。
 * 与搜索/播放同源（music.163.com），按歌曲 id 取词能精确命中同一首，
 * 且走 https，不受 Android 明文 http 限制。
 */
public interface NetEaseApi {

    @GET("api/song/lyric")
    Call<JsonObject> getLyric(@Query("id") long id,
                              @Query("lv") int lv,
                              @Query("kv") int kv,
                              @Query("tv") int tv);

    @GET("api/search/get/web")
    Call<JsonObject> search(@Query("s") String keyword,
                            @Query("type") int type,
                            @Query("limit") int limit);
}

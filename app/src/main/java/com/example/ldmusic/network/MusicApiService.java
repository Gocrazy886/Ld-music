package com.example.ldmusic.network;

import com.google.gson.JsonObject;

import okhttp3.RequestBody;

import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.Query;
import retrofit2.http.Multipart;
import retrofit2.http.Part;

/**
 * 妖狐 AI 聊天 + AudD 听歌识曲。
 * 旧的酷狗搜索/取链（api/music/kg）和旧识曲（api/audio/recognize）已废弃：
 * 搜索/播放已迁移到 {@link OnlineMusicSource}，识曲改走 AudD，接口定义一并移除。
 */
public interface MusicApiService {

    @GET("api/v5/smartai")
    Call<JsonObject> chatWithAI(@Query("msg") String msg,
                                 @Query("key") String key);

    @Multipart
    @POST("https://api.audd.io/")
    Call<JsonObject> recognizeMusic(
            @Part okhttp3.MultipartBody.Part audio,
            @Part("api_token") RequestBody apiToken,
            @Part("return") RequestBody returnField
    );
}

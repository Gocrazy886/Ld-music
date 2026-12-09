package com.example.ldmusic.network;

import com.google.gson.JsonObject;

import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Query;

public interface LyricsApiService {

    @GET("search")
    Call<JsonObject> searchLyrics(@Query("ver") int ver,
                                   @Query("man") String man,
                                   @Query("client") String client,
                                   @Query("keyword") String keyword,
                                   @Query("duration") long duration,
                                   @Query("hash") String hash);

    @GET("download")
    Call<JsonObject> downloadLyrics(@Query("ver") int ver,
                                     @Query("client") String client,
                                     @Query("id") String id,
                                     @Query("accesskey") String accesskey,
                                     @Query("fmt") String fmt,
                                     @Query("charset") String charset);
}

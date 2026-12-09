package com.example.ldmusic.network;

import android.util.Log;

import java.security.cert.X509Certificate;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

import okhttp3.OkHttpClient;
import okhttp3.logging.HttpLoggingInterceptor;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public class ApiClient {
    private static final String BASE_URL = "https://api.yaohud.cn/";
    private static final String LYRICS_BASE_URL = "http://lyrics.kugou.com/";
    private static final String NETEASE_BASE_URL = "https://music.163.com/";
    /** 妖狐 AI 密钥：优先使用用户在设置页填写的，其次回退到打包注入值 */
    public static String apiKey(android.content.Context context) {
        return com.example.ldmusic.utils.ApiKeys.aiKey(context);
    }
    private static MusicApiService apiService;
    private static LyricsApiService lyricsApiService;
    private static NetEaseApi netEaseApi;

    public static MusicApiService getApiService() {
        if (apiService == null) {
            HttpLoggingInterceptor loggingInterceptor = new HttpLoggingInterceptor();
            // 不打印 BODY：AI key 在 URL、AudD token 在 multipart body，
            // BODY 级别会把密钥和整段音频 dump 到 Logcat
            loggingInterceptor.setLevel(HttpLoggingInterceptor.Level.NONE);

            OkHttpClient client = createUnsafeOkHttpClient()
                    .addInterceptor(loggingInterceptor)
                    .connectTimeout(30, TimeUnit.SECONDS)
                    .readTimeout(30, TimeUnit.SECONDS)
                    .writeTimeout(30, TimeUnit.SECONDS)
                    .build();

            Retrofit retrofit = new Retrofit.Builder()
                    .baseUrl(BASE_URL)
                    .client(client)
                    .addConverterFactory(GsonConverterFactory.create())
                    .build();

            apiService = retrofit.create(MusicApiService.class);
        }
        return apiService;
    }

    public static LyricsApiService getLyricsApiService() {
        if (lyricsApiService == null) {
            HttpLoggingInterceptor loggingInterceptor = new HttpLoggingInterceptor();
            // 不打印 BODY：AI key 在 URL、AudD token 在 multipart body，
            // BODY 级别会把密钥和整段音频 dump 到 Logcat
            loggingInterceptor.setLevel(HttpLoggingInterceptor.Level.NONE);

            OkHttpClient client = new OkHttpClient.Builder()
                    .addInterceptor(loggingInterceptor)
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(15, TimeUnit.SECONDS)
                    .build();

            Retrofit retrofit = new Retrofit.Builder()
                    .baseUrl(LYRICS_BASE_URL)
                    .client(client)
                    .addConverterFactory(GsonConverterFactory.create())
                    .build();

            lyricsApiService = retrofit.create(LyricsApiService.class);
        }
        return lyricsApiService;
    }

    /** 网易云歌词接口（https，与搜索同源） */
    public static NetEaseApi getNetEaseApi() {
        if (netEaseApi == null) {
            OkHttpClient client = new OkHttpClient.Builder()
                    .addInterceptor(chain -> chain.proceed(chain.request().newBuilder()
                            .header("Referer", "https://music.163.com/")
                            .header("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36")
                            .build()))
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(15, TimeUnit.SECONDS)
                    .build();

            Retrofit retrofit = new Retrofit.Builder()
                    .baseUrl(NETEASE_BASE_URL)
                    .client(client)
                    .addConverterFactory(GsonConverterFactory.create())
                    .build();

            netEaseApi = retrofit.create(NetEaseApi.class);
        }
        return netEaseApi;
    }

    private static OkHttpClient.Builder createUnsafeOkHttpClient() {
        try {
            final TrustManager[] trustAllCerts = new TrustManager[]{
                    new X509TrustManager() {
                        @Override
                        public void checkClientTrusted(X509Certificate[] chain, String authType) {
                        }

                        @Override
                        public void checkServerTrusted(X509Certificate[] chain, String authType) {
                        }

                        @Override
                        public X509Certificate[] getAcceptedIssuers() {
                            return new X509Certificate[0];
                        }
                    }
            };

            final SSLContext sslContext = SSLContext.getInstance("SSL");
            sslContext.init(null, trustAllCerts, new java.security.SecureRandom());
            final javax.net.ssl.SSLSocketFactory sslSocketFactory = sslContext.getSocketFactory();

            OkHttpClient.Builder builder = new OkHttpClient.Builder();
            builder.sslSocketFactory(sslSocketFactory, (X509TrustManager) trustAllCerts[0]);
            builder.hostnameVerifier((hostname, session) -> true);

            return builder;
        } catch (Exception e) {
            Log.e("ApiClient", "创建不安全客户端失败", e);
            return new OkHttpClient.Builder();
        }
    }
}

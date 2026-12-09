package com.example.ldmusic.network;

import android.os.Handler;
import android.os.Looper;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.ResponseBody;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * 在线音乐数据源。
 *
 * 搜索走网易云公开搜索接口（不需要 key，曲库全、返回稳定），
 * 播放地址由 Meting 接口解析成真实 mp3 直链（302 跳转，先跟随重定向拿到地址再交给播放器）。
 *
 * 对上层保持和原来一样的工作方式：仍然回调一个 {"code":200,"data":{...}} 结构的 JsonObject，
 * 所以各页面里已有的解析代码不需要改。歌曲的 n 字段直接放网易云 songId，
 * 取播放地址时再拿这个 id 去 Meting 换直链。
 */
public final class OnlineMusicSource {

    private static final String UA =
            "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36";

    private static final String SEARCH_URL = "https://music.163.com/api/search/get/web";
    private static final String DETAIL_URL = "https://music.163.com/api/song/detail/";
    private static final String METING_URL = "https://api.qijieya.cn/meting/?server=netease&type=url&id=";

    /** 关掉自动跟随重定向，才能读到 Meting 返回的 302 Location */
    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build();

    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private OnlineMusicSource() {
    }

    // ------------------------------------------------------------------ 搜索

    public static void search(final String keyword, final Callback<JsonObject> callback) {
        final String kw = keyword == null ? "" : keyword.trim();
        if (kw.isEmpty()) {
            MAIN.post(() -> callback.onResponse(null, Response.success(emptyResult(kw))));
            return;
        }
        POOL.execute(() -> {
            try {
                JsonObject compat = doSearch(kw);
                MAIN.post(() -> callback.onResponse(null, Response.success(compat)));
            } catch (Exception e) {
                MAIN.post(() -> callback.onFailure(null, e));
            }
        });
    }

    private static JsonObject doSearch(String keyword) throws IOException {
        String enc = URLEncoder.encode(keyword, "UTF-8");
        String url = SEARCH_URL + "?s=" + enc + "&type=1&limit=30&offset=0";

        JsonObject root = getJson(url);
        JsonObject result = root.has("result") ? root.getAsJsonObject("result") : null;
        if (result == null || !result.has("songs")) return emptyResult(keyword);

        JsonArray songs = result.getAsJsonArray("songs");
        JsonArray out = new JsonArray();
        List<String> ids = new ArrayList<>();

        for (int i = 0; i < songs.size(); i++) {
            JsonObject s = songs.get(i).getAsJsonObject();
            long id = s.has("id") ? s.get("id").getAsLong() : 0;
            if (id == 0) continue;

            JsonObject item = new JsonObject();
            item.addProperty("n", id);
            item.addProperty("name", optString(s, "name", "未知歌曲"));
            item.addProperty("singer", joinArtists(s));
            item.addProperty("album", s.has("album") && s.get("album").isJsonObject()
                    ? optString(s.getAsJsonObject("album"), "name", "") : "");
            item.addProperty("duration", s.has("duration") ? s.get("duration").getAsLong() : 0);
            out.add(item);
            ids.add(String.valueOf(id));
        }

        attachCovers(out, ids);

        JsonObject data = new JsonObject();
        data.addProperty("name", keyword);
        data.add("songs", out);

        JsonObject compat = new JsonObject();
        compat.addProperty("code", 200);
        compat.addProperty("msg", "请求成功");
        compat.add("data", data);
        return compat;
    }

    /** 批量补封面：一次请求拿整页封面，失败也不影响列表 */
    private static void attachCovers(JsonArray songs, List<String> ids) {
        if (ids.isEmpty()) return;
        try {
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < ids.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(ids.get(i));
            }
            sb.append(']');
            JsonObject detail = getJson(DETAIL_URL + "?ids="
                    + URLEncoder.encode(sb.toString(), "UTF-8"));
            if (!detail.has("songs")) return;
            JsonArray ds = detail.getAsJsonArray("songs");
            for (int i = 0; i < ds.size() && i < songs.size(); i++) {
                JsonObject d = ds.get(i).getAsJsonObject();
                JsonObject item = songs.get(i).getAsJsonObject();
                if (!d.has("album") || !d.get("album").isJsonObject()) continue;
                JsonObject album = d.getAsJsonObject("album");
                String pic = optString(album, "picUrl", "");
                if (!pic.isEmpty()) {
                    item.addProperty("image", pic.replaceFirst("^http://", "https://"));
                }
                if (d.has("duration")) {
                    item.addProperty("duration", d.get("duration").getAsLong());
                }
            }
        } catch (Exception ignored) {
        }
    }

    // -------------------------------------------------------------- 播放地址

    /**
     * 用 songId 换真实 mp3 直链。
     * Meting 对可播歌曲返回 302 + Location，对会员专享 / 无版权返回 200 空页，
     * 这里据此区分"能播"和"不能播"，避免把空页面丢给播放器。
     */
    public static void resolve(final long songId, final Callback<JsonObject> callback) {
        POOL.execute(() -> {
            try {
                Request req = new Request.Builder()
                        .url(METING_URL + songId)
                        .header("User-Agent", UA)
                        .get()
                        .build();

                String playUrl = null;
                try (okhttp3.Response resp = CLIENT.newCall(req).execute()) {
                    int code = resp.code();
                    String location = resp.header("Location");
                    if (code >= 300 && code < 400 && location != null) {
                        playUrl = location.replaceFirst("^http://", "https://");
                    }
                }

                if (playUrl == null) {
                    final JsonObject fail = new JsonObject();
                    fail.addProperty("code", 404);
                    fail.addProperty("msg", "该歌曲为会员专享或暂无版权");
                    MAIN.post(() -> callback.onResponse(null, Response.success(fail)));
                    return;
                }

                JsonObject data = new JsonObject();
                data.addProperty("url", playUrl);
                JsonObject ok = new JsonObject();
                ok.addProperty("code", 200);
                ok.addProperty("msg", "请求成功");
                ok.add("data", data);
                final JsonObject result = ok;
                MAIN.post(() -> callback.onResponse(null, Response.success(result)));
            } catch (Exception e) {
                MAIN.post(() -> callback.onFailure(null, e));
            }
        });
    }

    // ------------------------------------------------------------------ 工具

    private static JsonObject getJson(String url) throws IOException {
        Request req = new Request.Builder()
                .url(url)
                .header("User-Agent", UA)
                .header("Referer", "https://music.163.com/")
                .get()
                .build();
        try (okhttp3.Response resp = CLIENT.newCall(req).execute()) {
            ResponseBody body = resp.body();
            if (body == null || !resp.isSuccessful()) {
                throw new IOException("HTTP " + resp.code());
            }
            return JsonParser.parseString(body.string()).getAsJsonObject();
        }
    }

    private static String joinArtists(JsonObject song) {
        if (!song.has("artists")) return "未知歌手";
        JsonArray artists = song.getAsJsonArray("artists");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < artists.size(); i++) {
            if (i > 0) sb.append('/');
            sb.append(optString(artists.get(i).getAsJsonObject(), "name", ""));
        }
        return sb.length() == 0 ? "未知歌手" : sb.toString();
    }

    private static String optString(JsonObject obj, String key, String def) {
        try {
            if (obj.has(key) && !obj.get(key).isJsonNull()) {
                return obj.get(key).getAsString();
            }
        } catch (Exception ignored) {
        }
        return def;
    }

    private static JsonObject emptyResult(String keyword) {
        JsonObject data = new JsonObject();
        data.addProperty("name", keyword == null ? "" : keyword);
        data.add("songs", new JsonArray());
        JsonObject compat = new JsonObject();
        compat.addProperty("code", 200);
        compat.add("data", data);
        return compat;
    }
}

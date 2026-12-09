package com.example.ldmusic.utils;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.ldmusic.BuildConfig;

/**
 * 接口密钥的读取入口。
 *
 * 优先级：用户在「设置 - 接口密钥」里自己填的 > 打包时注入的 BuildConfig。
 * 公开发布的安装包不带密钥，用户在设置页填入自己的 key 即可使用对应在线功能。
 */
public class ApiKeys {

    public static final String PREF_AI_KEY = "user_ai_key";
    public static final String PREF_AUDD_TOKEN = "user_audd_token";

    private static final String PREF_NAME = "ldmusic_prefs";

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    /** 妖狐 AI（AI 客服、截图识歌）密钥 */
    public static String aiKey(Context context) {
        String userKey = prefs(context).getString(PREF_AI_KEY, "");
        if (userKey != null && !userKey.trim().isEmpty()) {
            return userKey.trim();
        }
        return BuildConfig.AI_API_KEY;
    }

    /** AudD 听歌识曲令牌 */
    public static String auddToken(Context context) {
        String userToken = prefs(context).getString(PREF_AUDD_TOKEN, "");
        if (userToken != null && !userToken.trim().isEmpty()) {
            return userToken.trim();
        }
        return BuildConfig.AUDD_TOKEN;
    }

    public static void save(Context context, String aiKey, String auddToken) {
        prefs(context).edit()
                .putString(PREF_AI_KEY, aiKey == null ? "" : aiKey.trim())
                .putString(PREF_AUDD_TOKEN, auddToken == null ? "" : auddToken.trim())
                .apply();
    }

    public static boolean isAiKeyConfigured(Context context) {
        return !aiKey(context).isEmpty();
    }

    public static boolean isAuddConfigured(Context context) {
        return !auddToken(context).isEmpty();
    }
}

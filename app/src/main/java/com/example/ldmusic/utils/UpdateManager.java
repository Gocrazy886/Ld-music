package com.example.ldmusic.utils;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;

import com.example.ldmusic.BuildConfig;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * 应用内更新。
 *
 * 主源：腾讯云 COS 上的 update/version.json（自己可控、国内速度快）；
 * 备源：GitHub Release（COS 拉不到时自动回退）。
 */
public final class UpdateManager {

    private static final String TAG = "UpdateManager";

    /** COS 版本清单地址，形如 https://桶名.cos.地域.myqcloud.com/update/version.json；留空则只走 GitHub */
    private static final String COS_VERSION_URL =
            "https://ldmusic-1555732381.cos.ap-beijing.myqcloud.com/update/version.json";

    private static final String GITHUB_LATEST_API =
            "https://api.github.com/repos/Gocrazy886/Ld-music/releases/latest";

    private static final String PREF_SKIP_VERSION = "skip_update_version";

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build();

    private UpdateManager() {
    }

    public static final class Release {
        public int versionCode;
        public String versionName;
        public String notes;
        public String apkUrl;
        public long size;
    }

    public static void checkAndPrompt(Activity activity, boolean manual) {
        if (!isAlive(activity)) return;
        SPUtils.init(activity);
        final AlertDialog loading = manual ? showLoading(activity) : null;
        if (COS_VERSION_URL == null || COS_VERSION_URL.isEmpty()) {
            checkGitHub(activity, manual, loading);
        } else {
            checkCos(activity, manual, loading);
        }
    }

    // ================= COS 主源 =================

    private static void checkCos(Activity activity, boolean manual, AlertDialog loading) {
        Request request = new Request.Builder()
                .url(COS_VERSION_URL)
                .header("User-Agent", "LDmusic-App")
                .build();

        CLIENT.newCall(request).enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(Call call, java.io.IOException e) {
                Log.w(TAG, "COS 版本清单读取失败，回退 GitHub", e);
                MAIN.post(() -> checkGitHub(activity, manual, loading));
            }

            @Override
            public void onResponse(Call call, Response response) {
                Release release = null;
                try {
                    if (response.isSuccessful() && response.body() != null) {
                        release = parseCosManifest(response.body().string());
                    }
                    response.close();
                } catch (Exception e) {
                    Log.w(TAG, "COS 版本清单解析失败", e);
                }

                final Release cosRelease = release;
                MAIN.post(() -> {
                    if (cosRelease == null || cosRelease.apkUrl == null) {
                        checkGitHub(activity, manual, loading);
                        return;
                    }
                    dismiss(loading);
                    handleRelease(activity, manual, cosRelease);
                });
            }
        });
    }

    private static Release parseCosManifest(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        Release release = new Release();
        release.versionCode = root.has("versionCode") ? root.get("versionCode").getAsInt() : 0;
        release.versionName = root.has("versionName") ? root.get("versionName").getAsString() : null;
        release.notes = root.has("notes") && !root.get("notes").isJsonNull()
                ? root.get("notes").getAsString().trim() : "";
        release.apkUrl = root.has("url") && !root.get("url").isJsonNull()
                ? root.get("url").getAsString() : null;
        release.size = root.has("size") ? root.get("size").getAsLong() : 0L;
        return release;
    }

    // ================= GitHub 备源 =================

    private static void checkGitHub(Activity activity, boolean manual, AlertDialog loadingDialog) {
        final AlertDialog loading = loadingDialog != null || !manual ? loadingDialog : showLoading(activity);

        Request request = new Request.Builder()
                .url(GITHUB_LATEST_API)
                .header("User-Agent", "LDmusic-App")
                .header("Accept", "application/vnd.github+json")
                .build();

        CLIENT.newCall(request).enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(Call call, java.io.IOException e) {
                Log.w(TAG, "检查更新失败", e);
                MAIN.post(() -> {
                    dismiss(loading);
                    if (manual) toast(activity, "检查更新失败，请检查网络");
                });
            }

            @Override
            public void onResponse(Call call, Response response) {
                Release release = null;
                try {
                    if (response.isSuccessful() && response.body() != null) {
                        release = parseGitHubRelease(response.body().string());
                    }
                    response.close();
                } catch (Exception e) {
                    Log.e(TAG, "解析 GitHub 版本信息失败", e);
                }
                final Release ghRelease = release;
                MAIN.post(() -> {
                    dismiss(loading);
                    handleRelease(activity, manual, ghRelease);
                });
            }
        });
    }

    private static Release parseGitHubRelease(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        if (root.has("message")) {
            Log.w(TAG, "GitHub: " + root.get("message").getAsString());
            return null;
        }
        Release release = new Release();
        String tag = root.has("tag_name") && !root.get("tag_name").isJsonNull()
                ? root.get("tag_name").getAsString() : "";
        release.versionName = tag.replaceFirst("^[vV]", "");
        release.versionCode = 0; // GitHub 侧用版本名比较
        release.notes = root.has("body") && !root.get("body").isJsonNull()
                ? root.get("body").getAsString().trim() : "";

        if (root.has("assets") && root.get("assets").isJsonArray()) {
            for (com.google.gson.JsonElement e : root.getAsJsonArray("assets")) {
                if (!e.isJsonObject()) continue;
                JsonObject asset = e.getAsJsonObject();
                String name = asset.has("name") ? asset.get("name").getAsString() : "";
                if (!name.toLowerCase().endsWith(".apk")) continue;
                release.apkUrl = asset.has("browser_download_url")
                        ? asset.get("browser_download_url").getAsString() : null;
                release.size = asset.has("size") ? asset.get("size").getAsLong() : 0L;
                break;
            }
        }
        return release;
    }

    // ================= 统一判断与弹窗 =================

    private static void handleRelease(Activity activity, boolean manual, Release release) {
        if (!isAlive(activity)) return;

        boolean valid = release != null && release.apkUrl != null
                && (release.versionCode > 0 || release.versionName != null);
        if (!valid) {
            if (manual) toast(activity, "暂无可用更新包");
            return;
        }

        boolean hasUpdate = release.versionCode > 0
                ? release.versionCode > BuildConfig.VERSION_CODE
                : compareVersion(release.versionName, BuildConfig.VERSION_NAME) > 0;

        if (!hasUpdate) {
            if (manual) toast(activity, "当前已是最新版本 v" + BuildConfig.VERSION_NAME);
            return;
        }

        String skipKey = release.versionCode > 0 ? String.valueOf(release.versionCode) : release.versionName;
        if (!manual && skipKey != null && skipKey.equals(SPUtils.getString(PREF_SKIP_VERSION, ""))) {
            return;
        }
        showUpdateDialog(activity, release, skipKey);
    }

    private static void showUpdateDialog(Activity activity, Release release, String skipKey) {
        String notes = release.notes == null ? "" : release.notes;
        if (notes.length() > 600) notes = notes.substring(0, 600) + "…";
        String sizeText = release.size > 0
                ? String.format("（%.1f MB）", release.size / 1024.0 / 1024.0) : "";

        String title = "发现新版本 " + (release.versionName != null ? release.versionName : "");
        new AlertDialog.Builder(activity)
                .setTitle(title)
                .setMessage((notes.isEmpty() ? "有新版本可以更新。" : notes) + "\n\n更新包大小" + sizeText)
                .setPositiveButton("立即更新", (d, w) -> startDownload(activity, release))
                .setNegativeButton("稍后", (d, w) -> SPUtils.putString(PREF_SKIP_VERSION, skipKey))
                .show();
    }

    // ================= 下载与安装 =================

    private static void startDownload(Activity activity, Release release) {
        if (!isAlive(activity)) return;

        File dir = activity.getExternalFilesDir("update");
        if (dir == null) dir = activity.getCacheDir();
        if (!dir.exists() && !dir.mkdirs()) {
            toast(activity, "无法创建下载目录");
            return;
        }
        String fileName = release.apkUrl.substring(release.apkUrl.lastIndexOf('/') + 1);
        if (!fileName.toLowerCase().endsWith(".apk")) {
            fileName = "LDmusic-update.apk";
        }
        final File target = new File(dir, fileName);
        if (target.exists() && release.size > 0 && target.length() == release.size) {
            install(activity, target);
            return;
        }

        int dp = (int) (activity.getResources().getDisplayMetrics().density * 24);
        ProgressBar bar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp, dp / 2, dp, 0);
        box.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final Call[] holder = new Call[1];
        final AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("正在下载 " + (release.versionName != null ? release.versionName : "更新"))
                .setView(box)
                .setCancelable(false)
                .setNegativeButton("取消", (d, w) -> {
                    if (holder[0] != null) holder[0].cancel();
                })
                .show();

        Request request = new Request.Builder()
                .url(release.apkUrl)
                .header("User-Agent", "LDmusic-App")
                .build();
        holder[0] = CLIENT.newCall(request);
        holder[0].enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(Call call, java.io.IOException e) {
                if (call.isCanceled()) {
                    if (target.exists()) target.delete();
                    return;
                }
                Log.w(TAG, "下载失败", e);
                MAIN.post(() -> {
                    dismiss(dialog);
                    if (isAlive(activity)) toast(activity, "下载失败，请检查网络后重试");
                });
            }

            @Override
            public void onResponse(Call call, Response response) {
                if (!response.isSuccessful() || response.body() == null) {
                    final int code = response.code();
                    response.close();
                    MAIN.post(() -> {
                        dismiss(dialog);
                        if (isAlive(activity)) toast(activity, "下载失败（HTTP " + code + "）");
                    });
                    return;
                }

                long total = response.body().contentLength();
                long written = 0;
                int lastPercent = -1;
                try (InputStream in = response.body().byteStream();
                     FileOutputStream out = new FileOutputStream(target)) {
                    byte[] buffer = new byte[8192];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                        written += read;
                        int percent = total > 0 ? (int) (written * 100 / total) : 0;
                        if (percent != lastPercent) {
                            lastPercent = percent;
                            final int p = percent;
                            MAIN.post(() -> bar.setProgress(p));
                        }
                    }
                    out.flush();
                } catch (Exception e) {
                    if (call.isCanceled()) {
                        if (target.exists()) target.delete();
                        return;
                    }
                    Log.e(TAG, "写入安装包失败", e);
                    MAIN.post(() -> {
                        dismiss(dialog);
                        if (isAlive(activity)) toast(activity, "下载失败：" + e.getMessage());
                    });
                    return;
                }

                if (release.size > 0 && target.length() != release.size) {
                    Log.w(TAG, "安装包大小不一致：期望 " + release.size + "，实际 " + target.length());
                    target.delete();
                    MAIN.post(() -> {
                        dismiss(dialog);
                        if (isAlive(activity)) toast(activity, "更新包校验失败，请稍后重试");
                    });
                    return;
                }

                MAIN.post(() -> {
                    dismiss(dialog);
                    if (!isAlive(activity)) return;
                    toast(activity, "下载完成，正在打开安装");
                    install(activity, target);
                });
            }
        });
    }

    private static void install(Activity activity, File apk) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !activity.getPackageManager().canRequestPackageInstalls()) {
            new AlertDialog.Builder(activity)
                    .setTitle("需要安装权限")
                    .setMessage("系统默认禁止本应用安装应用，请允许「安装未知应用」后重试。")
                    .setPositiveButton("去设置", (d, w) -> {
                        try {
                            activity.startActivity(new Intent(
                                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:" + activity.getPackageName())));
                        } catch (Exception e) {
                            toast(activity, "请到系统设置中允许本应用安装应用");
                        }
                    })
                    .setNegativeButton("取消", null)
                    .show();
            return;
        }

        try {
            Uri uri = FileProvider.getUriForFile(
                    activity, activity.getPackageName() + ".fileprovider", apk);
            Intent intent = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivity(intent);
        } catch (Exception e) {
            Log.e(TAG, "打开安装器失败", e);
            toast(activity, "无法打开系统安装器：" + e.getMessage());
        }
    }

    // ================= 工具方法 =================

    private static AlertDialog showLoading(Activity activity) {
        return new AlertDialog.Builder(activity)
                .setMessage("正在检查更新…")
                .setCancelable(false)
                .setNegativeButton("取消", null)
                .show();
    }

    private static int compareVersion(String remote, String current) {
        int[] a = splitVersion(remote);
        int[] b = splitVersion(current);
        int len = Math.max(a.length, b.length);
        for (int i = 0; i < len; i++) {
            int x = i < a.length ? a[i] : 0;
            int y = i < b.length ? b[i] : 0;
            if (x != y) return x - y;
        }
        return 0;
    }

    private static int[] splitVersion(String version) {
        if (version == null) return new int[]{0};
        String clean = version.replaceAll("[^0-9.]", "");
        if (clean.isEmpty()) return new int[]{0};
        String[] parts = clean.split("\\.");
        int[] result = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                result[i] = Integer.parseInt(parts[i]);
            } catch (NumberFormatException e) {
                result[i] = 0;
            }
        }
        return result;
    }

    private static boolean isAlive(Activity activity) {
        if (activity == null || activity.isFinishing()) return false;
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.JELLY_BEAN_MR1 || !activity.isDestroyed();
    }

    private static void dismiss(AlertDialog dialog) {
        if (dialog != null && dialog.isShowing()) {
            try {
                dialog.dismiss();
            } catch (Exception ignored) {
            }
        }
    }

    private static void toast(Activity activity, String message) {
        if (isAlive(activity)) {
            Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
        }
    }
}

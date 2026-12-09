package com.example.ldmusic.player;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.IBinder;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.bumptech.glide.Glide;
import com.example.ldmusic.FullPlayerActivity;
import com.example.ldmusic.R;

public class MusicPlayerService extends Service {

    private static final String CHANNEL_ID = "music_player_channel";
    private static final int NOTIFICATION_ID = 1;
    private static final int ACCENT_COLOR = 0xFF667EEA;

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            String action = intent.getAction();

            if ("PLAY_PAUSE".equals(action)) {
                MusicPlayerManager.getInstance().togglePlay();
            } else if ("NEXT".equals(action)) {
                MusicPlayerManager.getInstance().next();
            } else if ("PREVIOUS".equals(action)) {
                MusicPlayerManager.getInstance().previous();
            } else if ("STOP".equals(action)) {
                stopForeground(true);
                stopSelf();
                return START_NOT_STICKY;
            }
        }

        updateNotification();
        return START_STICKY;
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        stopForeground(true);
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "音乐播放控制",
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("显示当前播放的音乐信息和播放控制");
            channel.setShowBadge(false);
            channel.setLightColor(ACCENT_COLOR);
            channel.enableLights(false);
            channel.enableVibration(false);
            channel.setSound(null, null);

            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private void updateNotification() {
        MusicPlayerManager playerManager = MusicPlayerManager.getInstance();
        String songTitle = "未播放";
        String artist = "LDmusic";
        boolean isPlaying = false;
        String imageUrl = null;

        if (playerManager.getCurrentSong() != null) {
            songTitle = playerManager.getCurrentSong().getTitle();
            artist = playerManager.getCurrentSong().getArtist();
            isPlaying = playerManager.isPlaying();
            imageUrl = playerManager.getCurrentSong().getImageUrl();
        }

        Intent fullPlayerIntent = new Intent(this, FullPlayerActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, 0, fullPlayerIntent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT
        );

        PendingIntent playPausePendingIntent = createActionPendingIntent("PLAY_PAUSE", 1);
        PendingIntent nextPendingIntent = createActionPendingIntent("NEXT", 2);
        PendingIntent previousPendingIntent = createActionPendingIntent("PREVIOUS", 3);

        int playPauseIcon = isPlaying ? R.drawable.ic_notif_pause : R.drawable.ic_notif_play;
        String playPauseLabel = isPlaying ? "暂停" : "播放";

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(songTitle)
                .setContentText(artist)
                .setSubText("LDmusic")
                .setSmallIcon(R.drawable.ic_music_note)
                .setContentIntent(pendingIntent)
                .setColor(ACCENT_COLOR)
                .setColorized(false)
                .setShowWhen(false)
                .setOnlyAlertOnce(true)
                .setDeleteIntent(createActionPendingIntent("STOP", 4))
                .addAction(R.drawable.ic_notif_skip_previous, "上一曲", previousPendingIntent)
                .addAction(playPauseIcon, playPauseLabel, playPausePendingIntent)
                .addAction(R.drawable.ic_notif_skip_next, "下一曲", nextPendingIntent)
                .setStyle(new androidx.media.app.NotificationCompat.MediaStyle()
                        .setShowActionsInCompactView(0, 1, 2))
                .setOngoing(isPlaying)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC);

        startForeground(NOTIFICATION_ID, builder.build());

        if (imageUrl != null && !imageUrl.isEmpty()) {
            loadAlbumArtAndUpdate(imageUrl, builder, isPlaying);
        }
    }

    private void loadAlbumArtAndUpdate(String imageUrl, NotificationCompat.Builder builder, boolean isPlaying) {
        new Thread(() -> {
            try {
                Bitmap albumArt = Glide.with(getApplicationContext())
                        .asBitmap()
                        .load(imageUrl)
                        .centerCrop()
                        .submit(256, 256)
                        .get();

                if (albumArt != null) {
                    builder.setLargeIcon(albumArt);

                    NotificationManager manager = getSystemService(NotificationManager.class);
                    if (manager != null) {
                        manager.notify(NOTIFICATION_ID, builder.build());
                    }
                }
            } catch (Exception e) {
                // 加载失败不影响通知显示
            }
        }).start();
    }

    private PendingIntent createActionPendingIntent(String action, int requestCode) {
        Intent intent = new Intent(this, MusicPlayerService.class);
        intent.setAction(action);
        return PendingIntent.getService(
                this, requestCode, intent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT
        );
    }
}

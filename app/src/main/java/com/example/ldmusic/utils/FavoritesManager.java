package com.example.ldmusic.utils;

import com.example.ldmusic.model.SongInfo;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.util.ArrayList;
import java.util.List;

public class FavoritesManager {

    private static final String KEY = "favorite_songs_json";

    public static void addFavorite(SongInfo song) {
        if (song == null) return;
        List<SongInfo> favorites = getFavorites();
        for (SongInfo s : favorites) {
            if (s.getTitle().equals(song.getTitle()) && s.getArtist().equals(song.getArtist())) {
                return;
            }
        }
        favorites.add(0, song);
        save(favorites);
    }

    public static void removeFavorite(SongInfo song) {
        if (song == null) return;
        List<SongInfo> favorites = getFavorites();
        List<SongInfo> newList = new ArrayList<>();
        for (SongInfo s : favorites) {
            if (!(s.getTitle().equals(song.getTitle()) && s.getArtist().equals(song.getArtist()))) {
                newList.add(s);
            }
        }
        save(newList);
    }

    private static void save(List<SongInfo> favorites) {
        SPUtils.putString(KEY, new Gson().toJson(favorites));
    }

    public static List<SongInfo> getFavorites() {
        String json = SPUtils.getString(KEY, null);
        if (json != null) {
            try {
                List<SongInfo> list = new Gson().fromJson(json, new TypeToken<List<SongInfo>>(){}.getType());
                if (list != null) return list;
            } catch (Exception ignored) {}
        }
        return new ArrayList<>();
    }

    public static boolean isFavorite(SongInfo song) {
        if (song == null) return false;
        List<SongInfo> favorites = getFavorites();
        for (SongInfo s : favorites) {
            if (s.getTitle().equals(song.getTitle()) && s.getArtist().equals(song.getArtist())) {
                return true;
            }
        }
        return false;
    }

    public static boolean toggleFavorite(SongInfo song) {
        if (isFavorite(song)) {
            removeFavorite(song);
            return false;
        } else {
            addFavorite(song);
            return true;
        }
    }
}

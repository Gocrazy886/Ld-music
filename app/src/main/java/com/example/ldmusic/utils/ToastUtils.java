package com.example.ldmusic.utils;

import android.content.Context;
import android.view.Gravity;
import android.widget.TextView;
import android.widget.Toast;

public class ToastUtils {

    public static void show(Context context, String message) {
        show(context, message, Toast.LENGTH_SHORT);
    }

    public static void showLong(Context context, String message) {
        show(context, message, Toast.LENGTH_LONG);
    }

    public static void show(Context context, String message, int duration) {
        Toast toast = new Toast(context);
        toast.setDuration(duration);

        TextView textView = new TextView(context);
        textView.setText(message);
        textView.setTextSize(14);
        textView.setTextColor(0xFFFFFFFF);
        textView.setBackgroundColor(0xCC000000);
        textView.setPadding(48, 24, 48, 24);
        textView.setGravity(Gravity.CENTER);

        toast.setView(textView);
        toast.setGravity(Gravity.CENTER, 0, 0);
        toast.show();
    }
}

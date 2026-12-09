package com.example.ldmusic;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.ldmusic.network.ApiClient;
import com.example.ldmusic.utils.SPUtils;
import com.example.ldmusic.utils.ToastUtils;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class CustomerServiceActivity extends AppCompatActivity {

    private static final String TAG = "CustomerService";

    private RecyclerView recyclerChat;
    private EditText etMessage;
    private ImageView btnSend;
    private ChatAdapter adapter;
    private List<ChatAdapter.ChatMessage> messages = new ArrayList<>();
    private boolean isWaitingReply = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_customer_service);
        com.example.ldmusic.utils.SPUtils.init(this);
        com.example.ldmusic.utils.ThemeManager.apply(getWindow().getDecorView(),
                com.example.ldmusic.utils.SPUtils.getBoolean("dark_mode", false));

        SPUtils.init(this);
        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }

        setupEdgeToEdge();
        initViews();
        addWelcomeMessage();
    }

    private void setupEdgeToEdge() {
        View rootView = findViewById(android.R.id.content).getRootView();
        int currentNightMode = com.example.ldmusic.utils.SPUtils.getBoolean("dark_mode", false)
            ? android.content.res.Configuration.UI_MODE_NIGHT_YES
            : android.content.res.Configuration.UI_MODE_NIGHT_NO;
        boolean isDarkMode = currentNightMode == android.content.res.Configuration.UI_MODE_NIGHT_YES;

        WindowInsetsControllerCompat controller = ViewCompat.getWindowInsetsController(rootView);
        if (controller != null) {
            controller.setAppearanceLightStatusBars(!isDarkMode);
        }

        View innerLayout = findViewById(R.id.innerLayout);
        ViewCompat.setOnApplyWindowInsetsListener(innerLayout, (v, windowInsets) -> {
            Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(insets.left, insets.top, insets.right, insets.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    private void initViews() {
        ImageView btnBack = findViewById(R.id.btnBack);
        recyclerChat = findViewById(R.id.recyclerChat);
        etMessage = findViewById(R.id.etMessage);
        btnSend = findViewById(R.id.btnSend);

        btnBack.setOnClickListener(v -> finish());

        adapter = new ChatAdapter(messages);
        LinearLayoutManager layoutManager = new LinearLayoutManager(this);
        layoutManager.setStackFromEnd(true);
        recyclerChat.setLayoutManager(layoutManager);
        recyclerChat.setAdapter(adapter);

        btnSend.setOnClickListener(v -> sendMessage());
    }

    private void addWelcomeMessage() {
        addMessage("您好！我是LDmusic客服小助手，请问有什么可以帮助您的？", false);
    }

    private void sendMessage() {
        String text = etMessage.getText().toString().trim();
        if (text.isEmpty()) return;
        if (isWaitingReply) {
            ToastUtils.show(this, "正在回复中，请稍候...");
            return;
        }

        addMessage(text, true);
        etMessage.setText("");
        isWaitingReply = true;
        btnSend.setAlpha(0.5f);

        addMessage("正在思考中...", false);
        int loadingIndex = messages.size() - 1;

        Call<JsonObject> call = ApiClient.getApiService().chatWithAI(text, ApiClient.apiKey(this));
        call.enqueue(new Callback<JsonObject>() {
            @Override
            public void onResponse(Call<JsonObject> call, Response<JsonObject> response) {
                isWaitingReply = false;
                btnSend.setAlpha(1f);

                String reply = "抱歉，暂时无法回复，请稍后再试。";

                if (response.isSuccessful() && response.body() != null) {
                    JsonObject body = response.body();
                    Log.d(TAG, "AI响应内容: " + body.toString());
                    reply = parseReply(body);
                } else {
                    Log.e(TAG, "AI请求失败，HTTP状态码: " + response.code());
                    if (response.code() == 405) {
                        reply = "API 请求方式错误，请联系开发者修复。";
                    } else {
                        reply = "服务暂时不可用，请稍后再试。";
                    }
                }

                removeLoadingMessage(loadingIndex);
                addMessage(reply, false);
            }

            @Override
            public void onFailure(Call<JsonObject> call, Throwable t) {
                isWaitingReply = false;
                btnSend.setAlpha(1f);
                Log.e(TAG, "AI网络请求失败: " + t.getMessage(), t);
                removeLoadingMessage(loadingIndex);
                addMessage("网络连接失败，请检查网络后重试。", false);
            }
        });
    }

    private String parseReply(JsonObject body) {
        try {
            if (body.has("code")) {
                JsonElement codeEl = body.get("code");
                int code = codeEl.isJsonPrimitive() ? codeEl.getAsInt() : -1;
                if (code != 200 && code != 1 && code != 0) {
                    Log.e(TAG, "AI返回错误code: " + code);
                    return body.has("msg") ? body.get("msg").getAsString() : "服务返回异常，请稍后再试。";
                }
            }

            if (body.has("data")) {
                JsonElement dataEl = body.get("data");
                if (dataEl.isJsonObject()) {
                    JsonObject dataObj = dataEl.getAsJsonObject();
                    if (dataObj.has("fromtext")) {
                        return dataObj.get("fromtext").getAsString();
                    }
                    if (dataObj.has("text")) return dataObj.get("text").getAsString();
                    if (dataObj.has("msg")) return dataObj.get("msg").getAsString();
                    if (dataObj.has("reply")) return dataObj.get("reply").getAsString();
                    if (dataObj.has("content")) return dataObj.get("content").getAsString();
                } else if (dataEl.isJsonPrimitive()) {
                    return dataEl.getAsString();
                }
            }
            if (body.has("msg")) return body.get("msg").getAsString();
            if (body.has("text")) return body.get("text").getAsString();
            if (body.has("reply")) return body.get("reply").getAsString();

        } catch (Exception e) {
            Log.e(TAG, "解析AI响应失败: " + e.getMessage());
        }
        return "抱歉，暂时无法解析回复内容。";
    }

    private void removeLoadingMessage(int index) {
        if (index >= 0 && index < messages.size()) {
            messages.remove(index);
            adapter.notifyItemRemoved(index);
        }
    }

    private void addMessage(String content, boolean isUser) {
        messages.add(new ChatAdapter.ChatMessage(content, isUser));
        adapter.notifyItemInserted(messages.size() - 1);
        recyclerChat.smoothScrollToPosition(messages.size() - 1);
    }
}

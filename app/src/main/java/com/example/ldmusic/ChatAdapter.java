package com.example.ldmusic;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class ChatAdapter extends RecyclerView.Adapter<ChatAdapter.ChatViewHolder> {

    public static final int TYPE_USER = 0;
    public static final int TYPE_AI = 1;

    private final List<ChatMessage> messages;

    public ChatAdapter(List<ChatMessage> messages) {
        this.messages = messages;
    }

    @NonNull
    @Override
    public ChatViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_chat_message, parent, false);
        return new ChatViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ChatViewHolder holder, int position) {
        ChatMessage msg = messages.get(position);
        if (msg.isUser()) {
            holder.tvMessageUser.setVisibility(View.VISIBLE);
            holder.tvMessageAI.setVisibility(View.GONE);
            holder.spacerRight.setVisibility(View.GONE);
            holder.spacerLeft.setVisibility(View.VISIBLE);
            holder.tvMessageUser.setText(msg.getContent());
        } else {
            holder.tvMessageAI.setVisibility(View.VISIBLE);
            holder.tvMessageUser.setVisibility(View.GONE);
            holder.spacerLeft.setVisibility(View.GONE);
            holder.spacerRight.setVisibility(View.VISIBLE);
            holder.tvMessageAI.setText(msg.getContent());
        }
    }

    @Override
    public int getItemCount() {
        return messages.size();
    }

    @Override
    public int getItemViewType(int position) {
        return messages.get(position).isUser() ? TYPE_USER : TYPE_AI;
    }

    static class ChatViewHolder extends RecyclerView.ViewHolder {
        TextView tvMessageUser, tvMessageAI;
        View spacerLeft, spacerRight;

        ChatViewHolder(@NonNull View itemView) {
            super(itemView);
            tvMessageUser = itemView.findViewById(R.id.tvMessageUser);
            tvMessageAI = itemView.findViewById(R.id.tvMessageAI);
            spacerLeft = itemView.findViewById(R.id.spacerLeft);
            spacerRight = itemView.findViewById(R.id.spacerRight);
        }
    }

    public static class ChatMessage {
        private final String content;
        private final boolean user;

        public ChatMessage(String content, boolean user) {
            this.content = content;
            this.user = user;
        }

        public String getContent() { return content; }
        public boolean isUser() { return user; }
    }
}

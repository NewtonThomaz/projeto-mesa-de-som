package com.mesadesom.app.ui;

import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.mesadesom.app.R;

import java.util.ArrayList;
import java.util.List;

public class BatchFileAdapter extends RecyclerView.Adapter<BatchFileAdapter.BatchFileViewHolder> {

    public static class QueuedAudioFile {
        public final Uri uri;
        public final String title;
        public final String fileName;

        public QueuedAudioFile(Uri uri, String title, String fileName) {
            this.uri = uri;
            this.title = title;
            this.fileName = fileName;
        }
    }

    public interface OnRemoveListener {
        void onRemoveClick(int position);
    }

    private final List<QueuedAudioFile> items = new ArrayList<>();
    private final OnRemoveListener removeListener;
    private boolean removingEnabled = true;

    public BatchFileAdapter(OnRemoveListener removeListener) {
        this.removeListener = removeListener;
    }

    public void setItems(List<QueuedAudioFile> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    public void setRemovingEnabled(boolean enabled) {
        this.removingEnabled = enabled;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public BatchFileViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_batch_file, parent, false);
        return new BatchFileViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull BatchFileViewHolder holder, int position) {
        QueuedAudioFile item = items.get(position);
        holder.bind(item, removingEnabled, removeListener);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class BatchFileViewHolder extends RecyclerView.ViewHolder {
        private final TextView textTitle;
        private final TextView textFileName;
        private final ImageButton btnRemove;

        BatchFileViewHolder(@NonNull View itemView) {
            super(itemView);
            textTitle = itemView.findViewById(R.id.textBatchItemTitle);
            textFileName = itemView.findViewById(R.id.textBatchItemFileName);
            btnRemove = itemView.findViewById(R.id.btnBatchRemoveItem);
        }

        void bind(QueuedAudioFile item, boolean removingEnabled, OnRemoveListener listener) {
            textTitle.setText(item.title);
            textFileName.setText(item.fileName);
            btnRemove.setEnabled(removingEnabled);
            btnRemove.setAlpha(removingEnabled ? 1.0f : 0.4f);
            btnRemove.setOnClickListener(v -> {
                int pos = getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION && listener != null) {
                    listener.onRemoveClick(pos);
                }
            });
        }
    }
}

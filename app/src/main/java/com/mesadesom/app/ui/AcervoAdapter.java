package com.mesadesom.app.ui;

import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.mesadesom.app.R;
import com.mesadesom.app.data.AcervoManager;
import com.mesadesom.app.model.SoundPad;
import com.mesadesom.app.util.TextSearchNormalizer;
import com.mesadesom.app.util.TimeFormatter;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class AcervoAdapter extends RecyclerView.Adapter<AcervoAdapter.AcervoViewHolder> {

    public interface OnAcervoInteractionListener {
        void onPreviewClick(AcervoManager.AcervoItem item);

        void onUseItemClick(AcervoManager.AcervoItem item);
    }

    private final List<AcervoManager.AcervoItem> items = new ArrayList<>();
    private final Set<String> existingNormalizedTitles = new HashSet<>();
    private final OnAcervoInteractionListener listener;
    private String previewingId = null;

    public AcervoAdapter(OnAcervoInteractionListener listener) {
        this.listener = listener;
    }

    public void setExistingTitles(Set<String> normalizedTitles) {
        existingNormalizedTitles.clear();
        if (normalizedTitles != null) {
            existingNormalizedTitles.addAll(normalizedTitles);
        }
        notifyDataSetChanged();
    }

    public void setItems(List<AcervoManager.AcervoItem> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    public void setPreviewingId(String id) {
        String old = this.previewingId;
        this.previewingId = id;
        if (old != null) {
            int pos = findPositionById(old);
            if (pos >= 0) {
                notifyItemChanged(pos);
            }
        }
        if (id != null && !id.equals(old)) {
            int pos = findPositionById(id);
            if (pos >= 0) {
                notifyItemChanged(pos);
            }
        }
    }

    private int findPositionById(String id) {
        for (int i = 0; i < items.size(); i++) {
            if (id.equals(items.get(i).id)) {
                return i;
            }
        }
        return -1;
    }

    @NonNull
    @Override
    public AcervoViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_acervo_sound, parent, false);
        return new AcervoViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull AcervoViewHolder holder, int position) {
        AcervoManager.AcervoItem item = items.get(position);
        boolean isPlaying = item.id.equals(previewingId);
        boolean alreadyAdded = existingNormalizedTitles.contains(TextSearchNormalizer.normalize(item.title));
        holder.bind(item, isPlaying, alreadyAdded, listener);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class AcervoViewHolder extends RecyclerView.ViewHolder {
        private final MaterialCardView cardAcervoItem;
        private final View viewAcervoStrip;
        private final ImageButton btnAcervoPreview;
        private final TextView textAcervoTitle;
        private final TextView textAcervoMeta;
        private final TextView textAcervoAddedBadge;
        private final MaterialButton btnAcervoUse;

        AcervoViewHolder(@NonNull View itemView) {
            super(itemView);
            cardAcervoItem = itemView.findViewById(R.id.cardAcervoItem);
            viewAcervoStrip = itemView.findViewById(R.id.viewAcervoStrip);
            btnAcervoPreview = itemView.findViewById(R.id.btnAcervoPreview);
            textAcervoTitle = itemView.findViewById(R.id.textAcervoTitle);
            textAcervoMeta = itemView.findViewById(R.id.textAcervoMeta);
            textAcervoAddedBadge = itemView.findViewById(R.id.textAcervoAddedBadge);
            btnAcervoUse = itemView.findViewById(R.id.btnAcervoUse);
        }

        void bind(AcervoManager.AcervoItem item, boolean isPlaying, boolean alreadyAdded,
                  OnAcervoInteractionListener listener) {
            int emerald = ContextCompat.getColor(itemView.getContext(), R.color.accent_emerald);
            int amber = ContextCompat.getColor(itemView.getContext(), R.color.accent_amber);
            int accent = SoundPad.CATEGORY_CORNETA.equals(item.category) ? amber : emerald;

            viewAcervoStrip.setBackgroundColor(accent);
            textAcervoTitle.setText(item.title);
            textAcervoMeta.setText(item.category + " • " + TimeFormatter.formatDuration(item.durationMs));
            textAcervoAddedBadge.setVisibility(alreadyAdded ? View.VISIBLE : View.GONE);

            btnAcervoPreview.setImageResource(isPlaying ? R.drawable.ic_stop : R.drawable.ic_play);
            btnAcervoPreview.setImageTintList(ColorStateList.valueOf(accent));
            btnAcervoPreview.setBackgroundTintList(ColorStateList.valueOf(ColorUtils.setAlphaComponent(accent, 42)));

            btnAcervoUse.setBackgroundTintList(ColorStateList.valueOf(accent));
            int darkText = SoundPad.CATEGORY_CORNETA.equals(item.category) ? 0xFF451A03 : 0xFF052E16;
            btnAcervoUse.setTextColor(darkText);

            cardAcervoItem.setStrokeColor(isPlaying ? accent : ContextCompat.getColor(itemView.getContext(), R.color.stroke_subtle));

            btnAcervoPreview.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onPreviewClick(item);
                }
            });
            btnAcervoUse.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onUseItemClick(item);
                }
            });
            cardAcervoItem.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onUseItemClick(item);
                }
            });
        }
    }
}

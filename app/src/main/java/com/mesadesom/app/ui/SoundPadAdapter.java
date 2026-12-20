package com.mesadesom.app.ui;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.Drawable;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.mesadesom.app.R;
import com.mesadesom.app.audio.PlaybackState;
import com.mesadesom.app.model.SoundPad;
import com.mesadesom.app.util.TimeFormatter;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class SoundPadAdapter extends RecyclerView.Adapter<SoundPadAdapter.PadViewHolder> {
    public static final String PAYLOAD_PROGRESS = "payload_progress";

    public interface OnPadInteractionListener {
        void onPadClick(SoundPad pad);

        void onPadLongClick(SoundPad pad);

        void onPadTrimClick(SoundPad pad);

        void onPadOptionsClick(SoundPad pad);
    }

    private final List<SoundPad> pads = new ArrayList<>();
    private final Set<Long> selectedIds = new HashSet<>();
    private final OnPadInteractionListener listener;

    private boolean selectionMode = false;
    private long activePadId = -1L;
    private PlaybackState playbackState = PlaybackState.IDLE;
    private int activePositionMs = 0;
    private int activeDurationMs = 0;

    public SoundPadAdapter(OnPadInteractionListener listener) {
        this.listener = listener;
        setHasStableIds(true);
    }

    @Override
    public long getItemId(int position) {
        return pads.get(position).getId();
    }

    public void setPads(List<SoundPad> newPads) {
        pads.clear();
        if (newPads != null) {
            pads.addAll(newPads);
        }
        notifyDataSetChanged();
    }

    public void setSelectionState(boolean selectionMode, Set<Long> selectedIds) {
        this.selectionMode = selectionMode;
        this.selectedIds.clear();
        if (selectedIds != null) {
            this.selectedIds.addAll(selectedIds);
        }
        notifyDataSetChanged();
    }

    public SoundPad findPadById(long padId) {
        for (SoundPad pad : pads) {
            if (pad.getId() == padId) {
                return pad;
            }
        }
        return null;
    }

    public int findPositionById(long padId) {
        for (int i = 0; i < pads.size(); i++) {
            if (pads.get(i).getId() == padId) {
                return i;
            }
        }
        return -1;
    }

    public void updatePlaybackState(long newActivePadId, PlaybackState newState, int positionMs, int durationMs) {
        long previousActivePadId = this.activePadId;
        this.activePadId = newActivePadId;
        this.playbackState = (newState != null) ? newState : PlaybackState.IDLE;
        this.activePositionMs = Math.max(0, positionMs);
        this.activeDurationMs = Math.max(0, durationMs);

        if (previousActivePadId != -1L && previousActivePadId != newActivePadId) {
            int prevPos = findPositionById(previousActivePadId);
            if (prevPos >= 0) {
                notifyItemChanged(prevPos);
            }
        }
        if (newActivePadId != -1L) {
            int newPos = findPositionById(newActivePadId);
            if (newPos >= 0) {
                notifyItemChanged(newPos);
            }
        }
    }

    public void updatePlaybackProgress(long padId, int positionMs, int durationMs) {
        if (padId != this.activePadId) {
            return;
        }
        this.activePositionMs = Math.max(0, positionMs);
        this.activeDurationMs = Math.max(0, durationMs);
        int pos = findPositionById(padId);
        if (pos >= 0) {
            notifyItemChanged(pos, PAYLOAD_PROGRESS);
        }
    }

    @NonNull
    @Override
    public PadViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_sound_pad, parent, false);
        return new PadViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull PadViewHolder holder, int position) {
        SoundPad pad = pads.get(position);
        boolean isActive = (pad.getId() == activePadId) && (playbackState != PlaybackState.IDLE);
        boolean isSelected = selectionMode && selectedIds.contains(pad.getId());
        holder.bindFull(pad, isActive, isActive ? playbackState : PlaybackState.IDLE,
                activePositionMs, activeDurationMs, selectionMode, isSelected, listener);
    }

    @Override
    public void onBindViewHolder(@NonNull PadViewHolder holder, int position, @NonNull List<Object> payloads) {
        if (payloads.contains(PAYLOAD_PROGRESS)) {
            SoundPad pad = pads.get(position);
            boolean isActive = (pad.getId() == activePadId) && (playbackState != PlaybackState.IDLE);
            holder.bindProgressOnly(pad, isActive, activePositionMs, activeDurationMs);
            return;
        }
        onBindViewHolder(holder, position);
    }

    @Override
    public int getItemCount() {
        return pads.size();
    }

    static class PadViewHolder extends RecyclerView.ViewHolder {
        private final MaterialCardView cardPad;
        private final View viewColorStrip;
        private final TextView textPadStatus;
        private final ImageView iconPadLoop;
        private final ImageView iconPadSelection;
        private final ImageButton btnPadTrim;
        private final ImageButton btnPadOptions;
        private final TextView textPadTitle;
        private final ImageView iconPadState;
        private final TextView textPadTime;
        private final ProgressBar progressPad;

        PadViewHolder(@NonNull View itemView) {
            super(itemView);
            cardPad = itemView.findViewById(R.id.cardPad);
            viewColorStrip = itemView.findViewById(R.id.viewColorStrip);
            textPadStatus = itemView.findViewById(R.id.textPadStatus);
            iconPadLoop = itemView.findViewById(R.id.iconPadLoop);
            iconPadSelection = itemView.findViewById(R.id.iconPadSelection);
            btnPadTrim = itemView.findViewById(R.id.btnPadTrim);
            btnPadOptions = itemView.findViewById(R.id.btnPadOptions);
            textPadTitle = itemView.findViewById(R.id.textPadTitle);
            iconPadState = itemView.findViewById(R.id.iconPadState);
            textPadTime = itemView.findViewById(R.id.textPadTime);
            progressPad = itemView.findViewById(R.id.progressPad);
        }

        void bindFull(SoundPad pad, boolean isActive, PlaybackState state,
                      int positionMs, int durationMs, boolean selectionMode,
                      boolean isSelected, OnPadInteractionListener listener) {
            int padColor = pad.getColorHex();
            int baseSurface = ContextCompat.getColor(itemView.getContext(), R.color.bg_surface);
            int subtleStroke = ContextCompat.getColor(itemView.getContext(), R.color.stroke_subtle);
            int secondaryText = ContextCompat.getColor(itemView.getContext(), R.color.text_secondary);
            int amberColor = ContextCompat.getColor(itemView.getContext(), R.color.accent_amber);
            int dangerColor = ContextCompat.getColor(itemView.getContext(), R.color.accent_danger);

            viewColorStrip.setBackgroundColor(padColor);
            textPadTitle.setText(pad.getTitle());
            iconPadLoop.setVisibility(pad.isLoop() ? View.VISIBLE : View.GONE);
            iconPadLoop.setImageTintList(ColorStateList.valueOf(pad.isLoop() ? padColor : secondaryText));
            btnPadTrim.setImageTintList(ColorStateList.valueOf(pad.hasCustomTrim() ? padColor : secondaryText));

            int densityPx = Math.round(itemView.getResources().getDisplayMetrics().density);

            if (selectionMode) {
                btnPadTrim.setVisibility(View.GONE);
                btnPadOptions.setVisibility(View.GONE);
                iconPadSelection.setVisibility(View.VISIBLE);

                if (isSelected) {
                    cardPad.setAlpha(1.0f);
                    int tintedBg = ColorUtils.blendARGB(baseSurface, dangerColor, 0.18f);
                    cardPad.setCardBackgroundColor(tintedBg);
                    cardPad.setStrokeColor(dangerColor);
                    cardPad.setStrokeWidth(3 * densityPx);

                    textPadStatus.setText(R.string.status_selected);
                    textPadStatus.setTextColor(dangerColor);
                    textPadStatus.setBackgroundTintList(ColorStateList.valueOf(ColorUtils.setAlphaComponent(dangerColor, 48)));

                    iconPadSelection.setImageResource(R.drawable.ic_check_circle);
                    iconPadSelection.setImageTintList(ColorStateList.valueOf(dangerColor));
                } else {
                    cardPad.setAlpha(0.78f);
                    cardPad.setCardBackgroundColor(baseSurface);
                    cardPad.setStrokeColor(subtleStroke);
                    cardPad.setStrokeWidth(Math.max(1, densityPx));

                    textPadStatus.setText(R.string.status_ready);
                    textPadStatus.setTextColor(secondaryText);
                    textPadStatus.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#334155")));

                    iconPadSelection.setImageResource(R.drawable.ic_circle_outline);
                    iconPadSelection.setImageTintList(ColorStateList.valueOf(secondaryText));
                }

                iconPadState.setImageResource(isActive && state == PlaybackState.PLAYING ? R.drawable.ic_pause : R.drawable.ic_play);
                iconPadState.setImageTintList(ColorStateList.valueOf(secondaryText));
                setProgressBarColor(isSelected ? dangerColor : padColor);
            } else {
                cardPad.setAlpha(1.0f);
                iconPadSelection.setVisibility(View.GONE);
                btnPadTrim.setVisibility(View.VISIBLE);
                btnPadOptions.setVisibility(View.VISIBLE);

                if (isActive && state == PlaybackState.PLAYING) {
                    int tintedBg = ColorUtils.blendARGB(baseSurface, padColor, 0.22f);
                    cardPad.setCardBackgroundColor(tintedBg);
                    cardPad.setStrokeColor(padColor);
                    cardPad.setStrokeWidth(3 * densityPx);

                    textPadStatus.setText(R.string.status_playing);
                    textPadStatus.setTextColor(padColor);
                    textPadStatus.setBackgroundTintList(ColorStateList.valueOf(ColorUtils.setAlphaComponent(padColor, 48)));

                    iconPadState.setImageResource(R.drawable.ic_pause);
                    iconPadState.setImageTintList(ColorStateList.valueOf(padColor));
                    setProgressBarColor(padColor);
                } else if (isActive && state == PlaybackState.PAUSED) {
                    int tintedBg = ColorUtils.blendARGB(baseSurface, amberColor, 0.14f);
                    cardPad.setCardBackgroundColor(tintedBg);
                    cardPad.setStrokeColor(amberColor);
                    cardPad.setStrokeWidth(3 * densityPx);

                    textPadStatus.setText(R.string.status_paused);
                    textPadStatus.setTextColor(amberColor);
                    textPadStatus.setBackgroundTintList(ColorStateList.valueOf(ColorUtils.setAlphaComponent(amberColor, 48)));

                    iconPadState.setImageResource(R.drawable.ic_play);
                    iconPadState.setImageTintList(ColorStateList.valueOf(amberColor));
                    setProgressBarColor(amberColor);
                } else {
                    cardPad.setCardBackgroundColor(baseSurface);
                    cardPad.setStrokeColor(ColorUtils.blendARGB(subtleStroke, padColor, 0.35f));
                    cardPad.setStrokeWidth(Math.max(1, densityPx));

                    textPadStatus.setText(R.string.status_ready);
                    textPadStatus.setTextColor(secondaryText);
                    textPadStatus.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#334155")));

                    iconPadState.setImageResource(R.drawable.ic_play);
                    iconPadState.setImageTintList(ColorStateList.valueOf(secondaryText));
                    setProgressBarColor(padColor);
                }
            }

            bindProgressOnly(pad, isActive, positionMs, durationMs);

            cardPad.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onPadClick(pad);
                }
            });
            cardPad.setOnLongClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                if (listener != null) {
                    listener.onPadLongClick(pad);
                    return true;
                }
                return false;
            });
            btnPadTrim.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onPadTrimClick(pad);
                }
            });
            btnPadOptions.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onPadOptionsClick(pad);
                }
            });
        }

        void bindProgressOnly(SoundPad pad, boolean isActive, int positionMs, int durationMs) {
            long effectiveDuration = pad.getEffectiveDurationMs();
            long totalMs = isActive && durationMs > 0 ? durationMs : effectiveDuration;
            if (isActive && totalMs > 0) {
                int progress = (int) Math.min(1000L, Math.max(0L, (positionMs * 1000L) / totalMs));
                progressPad.setProgress(progress);
                String text = TimeFormatter.formatDuration(positionMs) + " / " + TimeFormatter.formatDuration(totalMs);
                textPadTime.setText(text);
            } else if (isActive) {
                progressPad.setProgress(0);
                textPadTime.setText(TimeFormatter.formatDuration(positionMs));
            } else {
                progressPad.setProgress(0);
                String cat = pad.getCategory();
                textPadTime.setText(TimeFormatter.formatDuration(effectiveDuration) + " • " + cat);
            }
        }

        private void setProgressBarColor(int color) {
            Drawable drawable = progressPad.getProgressDrawable();
            if (drawable instanceof LayerDrawable) {
                LayerDrawable layerDrawable = (LayerDrawable) drawable;
                Drawable progressLayer = layerDrawable.findDrawableByLayerId(android.R.id.progress);
                if (progressLayer != null) {
                    progressLayer.setTint(color);
                }
            }
        }
    }
}

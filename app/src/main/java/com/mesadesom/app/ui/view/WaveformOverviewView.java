package com.mesadesom.app.ui.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;

public class WaveformOverviewView extends View {
    public interface OnOverviewSeekListener {
        void onOverviewCenterSelected(long centerMs);
    }

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint unselectedBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint waveSelectedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint waveUnselectedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centerLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint viewportPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint viewportBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trimLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint playheadPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path wavePath = new Path();

    private float[] peaks = new float[0];
    private long totalDurationMs = 1L;
    private long trimStartMs = 0L;
    private long trimEndMs = 1L;
    private long playheadMs = 0L;
    private long viewportStartMs = 0L;
    private long viewportEndMs = 1L;
    private float zoomFactor = 1.0f;

    private OnOverviewSeekListener seekListener;
    private float density;

    public WaveformOverviewView(Context context) {
        super(context);
        init(context);
    }

    public WaveformOverviewView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public WaveformOverviewView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        density = context.getResources().getDisplayMetrics().density;

        bgPaint.setColor(Color.parseColor("#253349"));
        bgPaint.setStyle(Paint.Style.FILL);

        unselectedBgPaint.setColor(Color.parseColor("#111C30"));
        unselectedBgPaint.setStyle(Paint.Style.FILL);

        borderPaint.setColor(Color.parseColor("#475569"));
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(1.5f * density);

        waveSelectedPaint.setColor(Color.parseColor("#10B981"));
        waveSelectedPaint.setStyle(Paint.Style.FILL);

        waveUnselectedPaint.setColor(Color.parseColor("#1B433F"));
        waveUnselectedPaint.setStyle(Paint.Style.FILL);

        centerLinePaint.setColor(Color.parseColor("#34D399"));
        centerLinePaint.setStrokeWidth(1.0f * density);

        viewportPaint.setColor(Color.parseColor("#22F8FAFC"));
        viewportPaint.setStyle(Paint.Style.FILL);

        viewportBorderPaint.setColor(Color.parseColor("#99CBD5E1"));
        viewportBorderPaint.setStyle(Paint.Style.STROKE);
        viewportBorderPaint.setStrokeWidth(1.0f * density);

        trimLinePaint.setColor(Color.parseColor("#F8FAFC"));
        trimLinePaint.setStrokeWidth(1.5f * density);

        playheadPaint.setColor(Color.parseColor("#F59E0B"));
        playheadPaint.setStrokeWidth(1.5f * density);
    }

    public void setOnOverviewSeekListener(OnOverviewSeekListener listener) {
        this.seekListener = listener;
    }

    public void setWaveformData(float[] peaks, long totalDurationMs) {
        this.peaks = (peaks != null) ? peaks : new float[0];
        this.totalDurationMs = Math.max(1L, totalDurationMs);
        invalidate();
    }

    public void updateState(long trimStartMs, long trimEndMs, long playheadMs,
                            long viewportStartMs, long viewportEndMs, float zoomFactor) {
        this.trimStartMs = Math.max(0L, Math.min(totalDurationMs, trimStartMs));
        this.trimEndMs = Math.max(this.trimStartMs, Math.min(totalDurationMs, trimEndMs));
        this.playheadMs = Math.max(0L, Math.min(totalDurationMs, playheadMs));
        this.viewportStartMs = Math.max(0L, Math.min(totalDurationMs, viewportStartMs));
        this.viewportEndMs = Math.max(this.viewportStartMs, Math.min(totalDurationMs, viewportEndMs));
        this.zoomFactor = Math.max(1.0f, zoomFactor);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) {
            return;
        }

        float inset = borderPaint.getStrokeWidth() * 0.5f;
        float left = inset;
        float right = w - inset;
        float top = inset;
        float bottom = h - inset;
        float innerW = Math.max(1f, right - left);
        float innerH = Math.max(1f, bottom - top);
        float centerY = top + innerH * 0.5f;

        // Fundo escurecido fora da seleção
        canvas.drawRect(left, top, right, bottom, unselectedBgPaint);

        float selStartX = left + (trimStartMs / (float) totalDurationMs) * innerW;
        float selEndX = left + (trimEndMs / (float) totalDurationMs) * innerW;
        canvas.drawRect(selStartX, top, selEndX, bottom, bgPaint);

        // Onda simétrica completa
        if (peaks.length > 1) {
            buildFullWaveformPath(left, innerW, centerY, innerH * 0.46f);

            // Fora da seleção (roxo escuro)
            canvas.save();
            canvas.clipRect(left, top, right, bottom);
            canvas.drawPath(wavePath, waveUnselectedPaint);
            canvas.restore();

            // Dentro da seleção (roxo claro vibrante)
            canvas.save();
            canvas.clipRect(selStartX, top, selEndX, bottom);
            canvas.drawPath(wavePath, waveSelectedPaint);
            canvas.restore();
        }

        canvas.drawLine(left, centerY, right, centerY, centerLinePaint);

        // Janela visível do zoom
        if (zoomFactor > 1.02f) {
            float vpStartX = left + (viewportStartMs / (float) totalDurationMs) * innerW;
            float vpEndX = left + (viewportEndMs / (float) totalDurationMs) * innerW;
            canvas.drawRect(vpStartX, top, vpEndX, bottom, viewportPaint);
            canvas.drawRect(vpStartX, top, vpEndX, bottom, viewportBorderPaint);
        }

        // Linhas finas de início/fim
        canvas.drawLine(selStartX, top, selStartX, bottom, trimLinePaint);
        canvas.drawLine(selEndX, top, selEndX, bottom, trimLinePaint);

        // Playhead discreto
        float phX = left + (playheadMs / (float) totalDurationMs) * innerW;
        canvas.drawLine(phX, top, phX, bottom, playheadPaint);

        // Borda branca da caixa
        canvas.drawRect(left, top, right, bottom, borderPaint);
    }

    private void buildFullWaveformPath(float left, float innerW, float centerY, float maxAmp) {
        wavePath.reset();
        int n = peaks.length;
        int steps = Math.max(2, Math.min(n, Math.round(innerW)));

        wavePath.moveTo(left, centerY);
        for (int i = 0; i <= steps; i++) {
            float ratio = (float) i / steps;
            int idx = Math.min(n - 1, Math.round(ratio * (n - 1)));
            float x = left + ratio * innerW;
            float y = centerY - peaks[idx] * maxAmp;
            wavePath.lineTo(x, y);
        }
        for (int i = steps; i >= 0; i--) {
            float ratio = (float) i / steps;
            int idx = Math.min(n - 1, Math.round(ratio * (n - 1)));
            float x = left + ratio * innerW;
            float y = centerY + peaks[idx] * maxAmp;
            wavePath.lineTo(x, y);
        }
        wavePath.close();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (totalDurationMs <= 1L || getWidth() <= 0) {
            return false;
        }
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
            float ratio = Math.max(0f, Math.min(1f, event.getX() / getWidth()));
            long centerMs = Math.round(ratio * totalDurationMs);
            if (seekListener != null) {
                seekListener.onOverviewCenterSelected(centerMs);
            }
            return true;
        }
        return super.onTouchEvent(event);
    }
}

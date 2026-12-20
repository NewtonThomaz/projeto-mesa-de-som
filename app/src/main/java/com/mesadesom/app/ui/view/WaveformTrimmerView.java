package com.mesadesom.app.ui.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.annotation.Nullable;

import com.mesadesom.app.model.SoundPad;
import com.mesadesom.app.util.TimeFormatter;

public class WaveformTrimmerView extends View {
    public static final float MIN_ZOOM = 1.0f;
    public static final float MAX_ZOOM = 32.0f;

    private static final int DRAG_NONE = 0;
    private static final int DRAG_START = 1;
    private static final int DRAG_END = 2;
    private static final int DRAG_PAN = 3;

    public interface OnTrimChangeListener {
        void onTrimChanged(long trimStartMs, long trimEndMs, boolean fromStartHandle);

        void onPlayheadScrubbed(long playheadMs);

        void onViewportChanged(long viewportStartMs, long viewportEndMs, float zoomFactor);
    }

    private final Paint outerBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint selectedBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridLineDarkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridLineLightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint waveSelectedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint waveUnselectedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centerLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint markerLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handleFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handleChevronPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rulerTickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rulerTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint playheadPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path wavePath = new Path();
    private final Path chevronPath = new Path();
    private final RectF handleRect = new RectF();

    private float[] peaks = new float[0];
    private long totalDurationMs = 1L;
    private long trimStartMs = 0L;
    private long trimEndMs = 1L;
    private long playheadMs = 0L;
    private float zoomFactor = 1.0f;
    private long viewportStartMs = 0L;

    private float density;
    private float sideGutterPx;
    private float handleWidthPx;
    private float handleHalfHeightPx;
    private float handleTouchRadiusPx;
    private float touchSlopPx;

    private int dragMode = DRAG_NONE;
    private float downX = 0f;
    private float lastTouchX = 0f;
    private boolean movedEnough = false;

    private final ScaleGestureDetector scaleDetector;
    private OnTrimChangeListener listener;

    private final Runnable autoScrollRunnable = new Runnable() {
        @Override
        public void run() {
            if ((dragMode != DRAG_START && dragMode != DRAG_END) || zoomFactor <= 1.01f) {
                return;
            }
            float plotLeft = sideGutterPx;
            float plotRight = getWidth() - sideGutterPx;
            float edgeZone = 28f * density;
            long visibleMs = getVisibleDurationMs();
            long scrollDeltaMs = 0L;

            if (lastTouchX < plotLeft + edgeZone) {
                float factor = Math.min(1f, (plotLeft + edgeZone - lastTouchX) / edgeZone);
                scrollDeltaMs = -Math.max(10L, Math.round(visibleMs * 0.03f * factor));
            } else if (lastTouchX > plotRight - edgeZone) {
                float factor = Math.min(1f, (lastTouchX - (plotRight - edgeZone)) / edgeZone);
                scrollDeltaMs = Math.max(10L, Math.round(visibleMs * 0.03f * factor));
            }

            if (scrollDeltaMs != 0L) {
                long oldStart = viewportStartMs;
                setViewportStartMs(viewportStartMs + scrollDeltaMs);
                if (viewportStartMs != oldStart) {
                    applyHandleDragAtX(lastTouchX);
                    postDelayed(this, 24L);
                }
            }
        }
    };

    public WaveformTrimmerView(Context context) {
        this(context, null);
    }

    public WaveformTrimmerView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public WaveformTrimmerView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        density = context.getResources().getDisplayMetrics().density;
        sideGutterPx = 30f * density;
        handleWidthPx = 28f * density;
        handleHalfHeightPx = 24f * density;
        handleTouchRadiusPx = 30f * density;
        touchSlopPx = ViewConfiguration.get(context).getScaledTouchSlop();

        outerBgPaint.setColor(Color.parseColor("#0F172A"));
        outerBgPaint.setStyle(Paint.Style.FILL);

        gridBgPaint.setColor(Color.parseColor("#111C30"));
        gridBgPaint.setStyle(Paint.Style.FILL);

        selectedBgPaint.setColor(Color.parseColor("#1E293B"));
        selectedBgPaint.setStyle(Paint.Style.FILL);

        gridLineDarkPaint.setColor(Color.parseColor("#1E293B"));
        gridLineDarkPaint.setStrokeWidth(1.0f * density);

        gridLineLightPaint.setColor(Color.parseColor("#334155"));
        gridLineLightPaint.setStrokeWidth(1.0f * density);

        waveSelectedPaint.setColor(Color.parseColor("#10B981"));
        waveSelectedPaint.setStyle(Paint.Style.FILL);

        waveUnselectedPaint.setColor(Color.parseColor("#173A37"));
        waveUnselectedPaint.setStyle(Paint.Style.FILL);

        centerLinePaint.setColor(Color.parseColor("#34D399"));
        centerLinePaint.setStrokeWidth(1.0f * density);

        markerLinePaint.setColor(Color.parseColor("#F8FAFC"));
        markerLinePaint.setStrokeWidth(2.4f * density);

        handleFillPaint.setColor(Color.parseColor("#F8FAFC"));
        handleFillPaint.setStyle(Paint.Style.FILL);

        handleChevronPaint.setColor(Color.parseColor("#0F172A"));
        handleChevronPaint.setStyle(Paint.Style.STROKE);
        handleChevronPaint.setStrokeWidth(2.2f * density);
        handleChevronPaint.setStrokeCap(Paint.Cap.ROUND);
        handleChevronPaint.setStrokeJoin(Paint.Join.ROUND);

        rulerTickPaint.setColor(Color.parseColor("#94A3B8"));
        rulerTickPaint.setStrokeWidth(1.2f * density);

        rulerTextPaint.setColor(Color.parseColor("#F8FAFC"));
        rulerTextPaint.setTextSize(11.5f * density);
        rulerTextPaint.setTextAlign(Paint.Align.CENTER);

        playheadPaint.setColor(Color.parseColor("#F59E0B"));
        playheadPaint.setStrokeWidth(2.0f * density);

        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                float factor = detector.getScaleFactor();
                float focusRatio = getPlotRatioForX(detector.getFocusX());
                applyZoom(zoomFactor * factor, focusRatio);
                return true;
            }
        });
    }

    public void setOnTrimChangeListener(OnTrimChangeListener listener) {
        this.listener = listener;
    }

    public void setWaveformData(float[] peaks, long totalDurationMs) {
        this.peaks = (peaks != null) ? peaks : new float[0];
        this.totalDurationMs = Math.max(1L, totalDurationMs);
        this.trimStartMs = Math.max(0L, Math.min(this.totalDurationMs, this.trimStartMs));
        if (this.trimEndMs <= this.trimStartMs || this.trimEndMs > this.totalDurationMs) {
            this.trimEndMs = this.totalDurationMs;
        }
        clampViewport();
        invalidate();
        notifyViewportChanged();
    }

    public void setTrimBounds(long startMs, long endMs) {
        long minSeg = Math.min(SoundPad.MIN_TRIM_SEGMENT_MS, totalDurationMs);
        this.trimStartMs = Math.max(0L, Math.min(totalDurationMs - minSeg, startMs));
        this.trimEndMs = Math.max(this.trimStartMs + minSeg, Math.min(totalDurationMs, endMs));
        invalidate();
    }

    public void setPlayheadMs(long playheadMs) {
        this.playheadMs = Math.max(0L, Math.min(totalDurationMs, playheadMs));
        invalidate();
    }

    public long getTrimStartMs() {
        return trimStartMs;
    }

    public long getTrimEndMs() {
        return trimEndMs;
    }

    public long getViewportStartMs() {
        return viewportStartMs;
    }

    public long getViewportEndMs() {
        return Math.min(totalDurationMs, viewportStartMs + getVisibleDurationMs());
    }

    public long getVisibleDurationMs() {
        return Math.max(1L, Math.round(totalDurationMs / zoomFactor));
    }

    public float getZoomFactor() {
        return zoomFactor;
    }

    public void zoomIn() {
        long centerMs = getCurrentFocusCenterMs();
        float targetZoom = Math.min(MAX_ZOOM, zoomFactor * 1.8f);
        applyZoomAroundTimestamp(targetZoom, centerMs);
    }

    public void zoomOut() {
        long centerMs = getCurrentFocusCenterMs();
        float targetZoom = Math.max(MIN_ZOOM, zoomFactor / 1.8f);
        applyZoomAroundTimestamp(targetZoom, centerMs);
    }

    public void centerOnTimestamp(long targetMs) {
        long visibleMs = getVisibleDurationMs();
        setViewportStartMs(targetMs - visibleMs / 2L);
        invalidate();
        notifyViewportChanged();
    }

    public void ensureTimestampVisible(long targetMs) {
        long visibleMs = getVisibleDurationMs();
        long vpEnd = viewportStartMs + visibleMs;
        long margin = Math.round(visibleMs * 0.12f);
        if (targetMs < viewportStartMs + margin) {
            setViewportStartMs(targetMs - margin);
            invalidate();
            notifyViewportChanged();
        } else if (targetMs > vpEnd - margin) {
            setViewportStartMs(targetMs - visibleMs + margin);
            invalidate();
            notifyViewportChanged();
        }
    }

    public void resetZoom() {
        zoomFactor = MIN_ZOOM;
        viewportStartMs = 0L;
        invalidate();
        notifyViewportChanged();
    }

    private long getCurrentFocusCenterMs() {
        long vpEnd = getViewportEndMs();
        if (playheadMs >= viewportStartMs && playheadMs <= vpEnd) {
            return playheadMs;
        }
        return (viewportStartMs + vpEnd) / 2L;
    }

    private void applyZoomAroundTimestamp(float newZoom, long anchorMs) {
        float clampedZoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, newZoom));
        if (Math.abs(clampedZoom - zoomFactor) < 0.001f) {
            return;
        }
        zoomFactor = clampedZoom;
        long newVisibleMs = getVisibleDurationMs();
        setViewportStartMs(anchorMs - newVisibleMs / 2L);
        invalidate();
        notifyViewportChanged();
    }

    private void applyZoom(float newZoom, float focusRatio) {
        float clampedZoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, newZoom));
        if (Math.abs(clampedZoom - zoomFactor) < 0.001f) {
            return;
        }
        long oldVisibleMs = getVisibleDurationMs();
        long focusMs = viewportStartMs + Math.round(focusRatio * oldVisibleMs);
        zoomFactor = clampedZoom;
        long newVisibleMs = getVisibleDurationMs();
        setViewportStartMs(focusMs - Math.round(focusRatio * newVisibleMs));
        invalidate();
        notifyViewportChanged();
    }

    private void setViewportStartMs(long newStartMs) {
        viewportStartMs = newStartMs;
        clampViewport();
    }

    private void clampViewport() {
        long visibleMs = getVisibleDurationMs();
        long maxStart = Math.max(0L, totalDurationMs - visibleMs);
        viewportStartMs = Math.max(0L, Math.min(maxStart, viewportStartMs));
    }

    private float getPlotLeft() {
        return sideGutterPx;
    }

    private float getPlotRight() {
        return Math.max(sideGutterPx + 1f, getWidth() - sideGutterPx);
    }

    private float getPlotWidth() {
        return Math.max(1f, getPlotRight() - getPlotLeft());
    }

    private float getPlotRatioForX(float x) {
        return Math.max(0f, Math.min(1f, (x - getPlotLeft()) / getPlotWidth()));
    }

    private float msToX(long ms) {
        long visibleMs = getVisibleDurationMs();
        float ratio = (ms - viewportStartMs) / (float) visibleMs;
        return getPlotLeft() + ratio * getPlotWidth();
    }

    private long xToMs(float x) {
        float ratio = getPlotRatioForX(x);
        long visibleMs = getVisibleDurationMs();
        return Math.max(0L, Math.min(totalDurationMs, viewportStartMs + Math.round(ratio * visibleMs)));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) {
            return;
        }

        float plotLeft = getPlotLeft();
        float plotRight = getPlotRight();
        float plotW = plotRight - plotLeft;
        float top = 0f;
        float bottom = h;
        float centerY = h * 0.5f;

        // Fundo externo e área da grade
        canvas.drawRect(0f, 0f, w, h, outerBgPaint);
        canvas.drawRect(plotLeft, top, plotRight, bottom, gridBgPaint);

        long visibleMs = getVisibleDurationMs();
        long vpEndMs = Math.min(totalDurationMs, viewportStartMs + visibleMs);

        float rawStartX = msToX(trimStartMs);
        float rawEndX = msToX(trimEndMs);
        float clampedSelLeft = Math.max(plotLeft, Math.min(plotRight, rawStartX));
        float clampedSelRight = Math.max(plotLeft, Math.min(plotRight, rawEndX));

        // Destaque cinza da região selecionada
        if (clampedSelRight > clampedSelLeft) {
            canvas.drawRect(clampedSelLeft, top, clampedSelRight, bottom, selectedBgPaint);
        }

        // Grade sutil (horizontais + verticais alinhadas à régua)
        long stepMs = chooseGridStepMs(visibleMs);
        drawGridLines(canvas, plotLeft, plotRight, top, bottom, stepMs, vpEndMs, clampedSelLeft, clampedSelRight);

        // Onda simétrica roxa (mais vibrante dentro da seleção, escura fora)
        if (peaks.length > 1) {
            buildVisibleWaveformPath(plotLeft, plotW, centerY, h * 0.485f, visibleMs, vpEndMs);

            canvas.save();
            canvas.clipRect(plotLeft, top, plotRight, bottom);
            canvas.drawPath(wavePath, waveUnselectedPaint);
            canvas.restore();

            if (clampedSelRight > clampedSelLeft) {
                canvas.save();
                canvas.clipRect(clampedSelLeft, top, clampedSelRight, bottom);
                canvas.drawPath(wavePath, waveSelectedPaint);
                canvas.restore();
            }
        }

        // Linha central sutil
        canvas.drawLine(plotLeft, centerY, plotRight, centerY, centerLinePaint);

        // Régua de tempo superior (como na imagem: 0:02, 0:04...)
        drawTimeRuler(canvas, plotLeft, plotRight, top, stepMs, vpEndMs);

        // Playhead amarelo suave quando visível
        float phX = msToX(playheadMs);
        if (phX >= plotLeft && phX <= plotRight) {
            canvas.drawLine(phX, top, phX, bottom, playheadPaint);
        }

        // Linhas brancas verticais e abas < e >
        if (rawStartX >= plotLeft - 2f && rawStartX <= plotRight + 2f) {
            float sx = Math.max(plotLeft, Math.min(plotRight, rawStartX));
            canvas.drawLine(sx, top, sx, bottom, markerLinePaint);
            drawHandleTab(canvas, sx, centerY, true);
        }

        if (rawEndX >= plotLeft - 2f && rawEndX <= plotRight + 2f) {
            float ex = Math.max(plotLeft, Math.min(plotRight, rawEndX));
            canvas.drawLine(ex, top, ex, bottom, markerLinePaint);
            drawHandleTab(canvas, ex, centerY, false);
        }
    }

    private void drawGridLines(Canvas canvas, float plotLeft, float plotRight, float top, float bottom,
                               long stepMs, long vpEndMs, float selLeft, float selRight) {
        int rows = 10;
        float rowHeight = (bottom - top) / rows;
        for (int r = 1; r < rows; r++) {
            float y = top + r * rowHeight;
            canvas.drawLine(plotLeft, y, plotRight, y, gridLineDarkPaint);
            if (selRight > selLeft) {
                canvas.drawLine(selLeft, y, selRight, y, gridLineLightPaint);
            }
        }

        long firstTick = (viewportStartMs / stepMs) * stepMs;
        if (firstTick < viewportStartMs) {
            firstTick += stepMs;
        }
        for (long t = firstTick; t <= vpEndMs; t += stepMs) {
            float x = msToX(t);
            if (x < plotLeft || x > plotRight) {
                continue;
            }
            boolean inside = (x >= selLeft && x <= selRight);
            canvas.drawLine(x, top, x, bottom, inside ? gridLineLightPaint : gridLineDarkPaint);
        }
    }

    private void drawTimeRuler(Canvas canvas, float plotLeft, float plotRight, float top, long stepMs, long vpEndMs) {
        long labelStepMs = stepMs;
        float pixelsPerStep = (labelStepMs / (float) getVisibleDurationMs()) * getPlotWidth();
        while (pixelsPerStep < 58f * density && labelStepMs < totalDurationMs) {
            labelStepMs *= 2L;
            pixelsPerStep = (labelStepMs / (float) getVisibleDurationMs()) * getPlotWidth();
        }
        boolean showTenths = (labelStepMs < 1000L);
        float tickHeight = 8f * density;
        float textBaseline = top + tickHeight + 13f * density;

        long firstLabel = (viewportStartMs / labelStepMs) * labelStepMs;
        if (firstLabel < viewportStartMs) {
            firstLabel += labelStepMs;
        }

        for (long t = firstLabel; t <= vpEndMs; t += labelStepMs) {
            float x = msToX(t);
            if (x < plotLeft + 18f * density || x > plotRight - 18f * density) {
                continue;
            }
            canvas.drawLine(x, top, x, top + tickHeight, rulerTickPaint);
            canvas.drawText(TimeFormatter.formatRulerLabel(t, showTenths), x, textBaseline, rulerTextPaint);
        }
    }

    private void drawHandleTab(Canvas canvas, float lineX, float centerY, boolean isStartHandle) {
        float corner = 4f * density;
        if (isStartHandle) {
            handleRect.set(lineX - handleWidthPx, centerY - handleHalfHeightPx,
                    lineX, centerY + handleHalfHeightPx);
        } else {
            handleRect.set(lineX, centerY - handleHalfHeightPx,
                    lineX + handleWidthPx, centerY + handleHalfHeightPx);
        }
        canvas.drawRoundRect(handleRect, corner, corner, handleFillPaint);

        // Desenha o chevron < ou > centralizado na aba branca
        float cx = handleRect.centerX();
        float cy = handleRect.centerY();
        float dx = 4.2f * density;
        float dy = 6.5f * density;
        chevronPath.reset();
        if (isStartHandle) {
            chevronPath.moveTo(cx + dx * 0.6f, cy - dy);
            chevronPath.lineTo(cx - dx, cy);
            chevronPath.lineTo(cx + dx * 0.6f, cy + dy);
        } else {
            chevronPath.moveTo(cx - dx * 0.6f, cy - dy);
            chevronPath.lineTo(cx + dx, cy);
            chevronPath.lineTo(cx - dx * 0.6f, cy + dy);
        }
        canvas.drawPath(chevronPath, handleChevronPaint);
    }

    private void buildVisibleWaveformPath(float plotLeft, float plotW, float centerY,
                                          float maxAmp, long visibleMs, long vpEndMs) {
        wavePath.reset();
        int n = peaks.length;
        int pixelSteps = Math.max(2, Math.min(900, Math.round(plotW * 0.65f)));

        wavePath.moveTo(plotLeft, centerY);
        for (int i = 0; i <= pixelSteps; i++) {
            float ratio = (float) i / pixelSteps;
            long ms = viewportStartMs + Math.round(ratio * visibleMs);
            float peak = samplePeakAtMs(ms, n);
            float x = plotLeft + ratio * plotW;
            float y = centerY - peak * maxAmp;
            wavePath.lineTo(x, y);
        }
        for (int i = pixelSteps; i >= 0; i--) {
            float ratio = (float) i / pixelSteps;
            long ms = viewportStartMs + Math.round(ratio * visibleMs);
            float peak = samplePeakAtMs(ms, n);
            float x = plotLeft + ratio * plotW;
            float y = centerY + peak * maxAmp;
            wavePath.lineTo(x, y);
        }
        wavePath.close();
    }

    private float samplePeakAtMs(long ms, int count) {
        if (count <= 0 || totalDurationMs <= 0L) {
            return 0f;
        }
        float norm = Math.max(0f, Math.min(1f, ms / (float) totalDurationMs));
        float exactIdx = norm * (count - 1);
        int i0 = (int) Math.floor(exactIdx);
        int i1 = Math.min(count - 1, i0 + 1);
        float frac = exactIdx - i0;
        return peaks[i0] + (peaks[i1] - peaks[i0]) * frac;
    }

    private long chooseGridStepMs(long visibleMs) {
        long[] candidates = new long[]{
                500L, 1_000L, 2_000L, 5_000L, 10_000L, 15_000L,
                30_000L, 60_000L, 120_000L, 300_000L
        };
        float plotW = getPlotWidth();
        for (long step : candidates) {
            float px = (step / (float) visibleMs) * plotW;
            if (px >= 34f * density) {
                return step;
            }
        }
        return 300_000L;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        scaleDetector.onTouchEvent(event);
        if (scaleDetector.isInProgress()) {
            removeCallbacks(autoScrollRunnable);
            dragMode = DRAG_NONE;
            return true;
        }

        int action = event.getActionMasked();
        float x = event.getX();

        switch (action) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                downX = x;
                lastTouchX = x;
                movedEnough = false;
                dragMode = detectHandleHit(x);
                if (dragMode == DRAG_NONE) {
                    dragMode = DRAG_PAN;
                }
                return true;

            case MotionEvent.ACTION_MOVE:
                if (Math.abs(x - downX) > touchSlopPx) {
                    movedEnough = true;
                }
                float dx = x - lastTouchX;
                lastTouchX = x;

                if (dragMode == DRAG_START || dragMode == DRAG_END) {
                    applyHandleDragAtX(x);
                    removeCallbacks(autoScrollRunnable);
                    postDelayed(autoScrollRunnable, 24L);
                } else if (dragMode == DRAG_PAN && zoomFactor > 1.01f && movedEnough) {
                    long deltaMs = -Math.round((dx / getPlotWidth()) * getVisibleDurationMs());
                    setViewportStartMs(viewportStartMs + deltaMs);
                    invalidate();
                    notifyViewportChanged();
                }
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(autoScrollRunnable);
                if (!movedEnough && (dragMode == DRAG_PAN)) {
                    // Toque simples posiciona o playhead
                    long tappedMs = xToMs(x);
                    playheadMs = tappedMs;
                    invalidate();
                    if (listener != null) {
                        listener.onPlayheadScrubbed(tappedMs);
                    }
                }
                dragMode = DRAG_NONE;
                getParent().requestDisallowInterceptTouchEvent(false);
                return true;

            default:
                return super.onTouchEvent(event);
        }
    }

    private int detectHandleHit(float touchX) {
        float startX = msToX(trimStartMs);
        float endX = msToX(trimEndMs);
        float plotLeft = getPlotLeft();
        float plotRight = getPlotRight();

        boolean startVisible = startX >= plotLeft - 4f && startX <= plotRight + 4f;
        boolean endVisible = endX >= plotLeft - 4f && endX <= plotRight + 4f;

        // Considera tanto a linha quanto a aba externa (< à esquerda, > à direita)
        float startCenter = startX - handleWidthPx * 0.45f;
        float endCenter = endX + handleWidthPx * 0.45f;

        float distStart = startVisible ? Math.min(Math.abs(touchX - startX), Math.abs(touchX - startCenter)) : Float.MAX_VALUE;
        float distEnd = endVisible ? Math.min(Math.abs(touchX - endX), Math.abs(touchX - endCenter)) : Float.MAX_VALUE;

        boolean hitStart = distStart <= handleTouchRadiusPx;
        boolean hitEnd = distEnd <= handleTouchRadiusPx;

        if (hitStart && hitEnd) {
            return (distStart <= distEnd) ? DRAG_START : DRAG_END;
        }
        if (hitStart) {
            return DRAG_START;
        }
        if (hitEnd) {
            return DRAG_END;
        }
        return DRAG_NONE;
    }

    private void applyHandleDragAtX(float x) {
        long ms = xToMs(x);
        long minSeg = Math.min(SoundPad.MIN_TRIM_SEGMENT_MS, totalDurationMs);
        if (dragMode == DRAG_START) {
            long clamped = Math.max(0L, Math.min(trimEndMs - minSeg, ms));
            if (clamped != trimStartMs) {
                trimStartMs = clamped;
                invalidate();
                if (listener != null) {
                    listener.onTrimChanged(trimStartMs, trimEndMs, true);
                }
            }
        } else if (dragMode == DRAG_END) {
            long clamped = Math.min(totalDurationMs, Math.max(trimStartMs + minSeg, ms));
            if (clamped != trimEndMs) {
                trimEndMs = clamped;
                invalidate();
                if (listener != null) {
                    listener.onTrimChanged(trimStartMs, trimEndMs, false);
                }
            }
        }
    }

    private void notifyViewportChanged() {
        if (listener != null) {
            listener.onViewportChanged(viewportStartMs, getViewportEndMs(), zoomFactor);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(autoScrollRunnable);
        super.onDetachedFromWindow();
    }
}

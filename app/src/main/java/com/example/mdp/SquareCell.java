package com.example.mdp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

public class SquareCell extends View {
    private ArenaView arenaView;

    private boolean isSelected = false;
    private boolean isObstacle = false;
    private Face targetFace = Face.NONE;
    private Paint facePaint;
    private float startX, startY;
    private boolean isDragging = false;
    private boolean longPressFired = false;
    private float downX, downY;

    private int obstacleNumber = -1; //not assigned
    private Paint numberPaint;
    private int gridX, gridY;
    private String faceDirection = "NONE"; // default
    private int targetID = -1;  // -1 means no target assigned
    private Paint targetPaint;

    private final int touchSlop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
    private final int longPressTimeout = ViewConfiguration.getLongPressTimeout();
    private final Runnable longPressRunnable = new Runnable() {
        @Override public void run() {
            if (isObstacle && !arenaView.isEditMode()) {
                longPressFired = true;
                // start drag on long press
                startDragAndDrop(null, new DragShadowBuilder(SquareCell.this), SquareCell.this, 0);
            }
        }
    };

    public void setGridPosition(int x, int y) {
        gridX = x;
        gridY = y;
    }

    public int getGridX() {
        return gridX;
    }

    public int getGridY() {
        return gridY;
    }

    public int getObstacleID() {
        return obstacleNumber;
    }

    public void setObstacleID(int id) {
        this.obstacleNumber = id;
    }

    public void setFaceDirection(String dir) {
        faceDirection = dir;
    }

    public String getFaceDirection() {
        return faceDirection;
    }


    public enum Face {
        TOP, BOTTOM, LEFT, RIGHT, NONE
    }

    public SquareCell(Context context, ArenaView arenaView) {
        super(context);
        this.arenaView = arenaView;
        init();
    }

    public SquareCell(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public SquareCell(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    private void init() {
        facePaint = new Paint();
        facePaint.setColor(Color.RED);
        facePaint.setStrokeWidth(10f);
        numberPaint = new Paint();
        numberPaint.setColor(Color.WHITE);
        numberPaint.setTextSize(15f); // small font
        numberPaint.setTextAlign(Paint.Align.LEFT);
        numberPaint.setFakeBoldText(true);
        targetPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        targetPaint.setColor(Color.GREEN);
        targetPaint.setTextSize(20f); // bigger font
        targetPaint.setTextAlign(Paint.Align.CENTER);
        targetPaint.setFakeBoldText(true);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int size = Math.min(MeasureSpec.getSize(widthMeasureSpec),
                MeasureSpec.getSize(heightMeasureSpec));
        setMeasuredDimension(size, size);
    }

    public void setSelectedCell(boolean selected) {
        this.isSelected = selected;
        updateVisual();
    }
    public boolean isSelectedCell() { return isSelected; }

    public void setObstacle(boolean obstacle) {
        this.isObstacle = obstacle;
        if (!obstacle) obstacleNumber = -1; // clear number when removed
        updateVisual();
        invalidate(); // triggers onDraw to redraw the number
    }

    public void removeObstacle(boolean obstacle) {
        this.isObstacle = false;
        this.isSelected = false; // obstacle overrides selection
        this.targetFace = Face.NONE; //reset highlighted face
        this.obstacleNumber = -1;
        updateVisual();
        invalidate();
    }

    public boolean isObstacle() {
        return isObstacle;
    }

    public void setTargetFace(Face face) {
        this.targetFace = face;
        invalidate();
    }

    private void updateVisual() {
        if (isObstacle) {
            setBackgroundResource(isSelected
                    ? R.drawable.bg_obstacle_selected
                    : R.drawable.bg_obstacle);
        } else {
            setBackgroundResource(isSelected
                    ? R.drawable.bg_cell_selected
                    : R.drawable.bg_cell_normal);
        }
    }

    public void setObstacleNumber(int number) {
        this.obstacleNumber = number;
        invalidate();
    }

    public int getObstacleNumber() {
        return obstacleNumber;
    }

    public void setTargetID(int targetID) {
        this.targetID = targetID;
        invalidate(); // redraw
    }

    public int getTargetID() {
        return targetID;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        // Draw obstacle number in top-left if targetID not set
        if (isObstacle && targetID == -1 && obstacleNumber >= 0) {
            float paddingLeft = 3f;
            float paddingTop = 15f;
            canvas.drawText(String.valueOf(obstacleNumber), paddingLeft, paddingTop, numberPaint);
        }

        // Draw target ID in center if assigned
        if (isObstacle && targetID >= 0) {
            float centerX = getWidth() / 2f;
            float centerY = getHeight() / 2f - ((targetPaint.descent() + targetPaint.ascent()) / 2);
            canvas.drawText(String.valueOf(targetID), centerX, centerY, targetPaint);
        }

        // Draw highlighted face if any
        if (isObstacle && targetFace != Face.NONE) {
            switch (targetFace) {
                case TOP:
                    canvas.drawLine(0, 0, getWidth(), 0, facePaint);
                    setFaceDirection("UP");
                    break;
                case BOTTOM:
                    canvas.drawLine(0, getHeight(), getWidth(), getHeight(), facePaint);
                    setFaceDirection("DOWN");
                    break;
                case LEFT:
                    canvas.drawLine(0, 0, 0, getHeight(), facePaint);
                    setFaceDirection("LEFT");
                    break;
                case RIGHT:
                    canvas.drawLine(getWidth(), 0, getWidth(), getHeight(), facePaint);
                    setFaceDirection("RIGHT");
                    break;
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        // Only custom-handle when it's an obstacle and edit mode is OFF (dragging allowed)
        // Otherwise, fall back to default so normal empty-cell taps work.
        if (!(isObstacle && !arenaView.isEditMode())) {
            return super.onTouchEvent(event);
        }

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                longPressFired = false;
                downX = event.getX();
                downY = event.getY();

                // schedule long-press to start dragging
                postDelayed(longPressRunnable, longPressTimeout);
                // returning true so we receive MOVE/UP and can decide tap vs drag
                return true;
            }

            case MotionEvent.ACTION_MOVE: {
                // If user moves far before long-press fires, treat as drag intent:
                float dx = Math.abs(event.getX() - downX);
                float dy = Math.abs(event.getY() - downY);
                if (!longPressFired && (dx > touchSlop || dy > touchSlop)) {
                    // Begin drag immediately on significant move
                    removeCallbacks(longPressRunnable);
                    longPressFired = true;
                    startDragAndDrop(null, new DragShadowBuilder(this), this, 0);
                }
                return true;
            }

            case MotionEvent.ACTION_UP: {
                // tap ended; if we didn’t long-press (no drag), treat as a click (selection)
                removeCallbacks(longPressRunnable);
                if (!longPressFired) {
                    // This triggers the OnClickListener set in ArenaView (which selects the cell)
                    performClick();
                }
                return true;
            }

            case MotionEvent.ACTION_CANCEL: {
                removeCallbacks(longPressRunnable);
                return true;
            }
        }
        return super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }


}
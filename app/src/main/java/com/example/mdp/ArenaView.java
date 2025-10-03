package com.example.mdp;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.content.Context;
import android.graphics.Color;
import android.util.AttributeSet;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONObject;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.List;

import androidx.annotation.Nullable;

public class ArenaView extends LinearLayout {

    private static final int GRID_SIZE = 20;
    private GridLayout arenaGrid;
    private LinearLayout xLabels;
    private LinearLayout yLabels;
    private ImageView carView;
    private int carX = 2, carY = 2;
    private String carDirection = "UP";
    private int cellSize;
    private float cellSizeF;
    private SquareCell selectedCell = null;
    private boolean isEditMode = false;
    private int directionValue = 0;
    private View highlightView;

    // Listener for obstacle clicks
    public interface OnObstacleClickListener {
        void onObstacleClick(SquareCell obstacleCell, int obstacleNumber);
    }
    private OnObstacleClickListener obstacleClickListener;

    public void setOnObstacleClickListener(OnObstacleClickListener listener) {
        this.obstacleClickListener = listener;
    }

    // Optional getter if needed
    public OnObstacleClickListener getOnObstacleClickListener() {
        return obstacleClickListener;
    }

    public ArenaView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public int getCarX() {
        return carX;
    }

    public int getCarY() {
        return carY;
    }

    public double getCarTheta() {
        switch (directionValue) {
            case 0: return 0.0;   // UP
            case 1: return 90.0;  // RIGHT
            case 2: return 180.0; // DOWN
            case 3: return 270.0; // LEFT
            default: return 0.0;
        }
    }

    private void init(Context context) {
        inflate(context, R.layout.arena_view, this);

        xLabels = findViewById(R.id.xLabels);
        yLabels = findViewById(R.id.yLabels);
        arenaGrid = findViewById(R.id.arenaGrid);

        arenaGrid.setRowCount(GRID_SIZE);
        arenaGrid.setColumnCount(GRID_SIZE);

        for (int row = 0; row < GRID_SIZE; row++) {
            for (int col = 0; col < GRID_SIZE; col++) {
                SquareCell cell = new SquareCell(context, this);

                GridLayout.LayoutParams params = new GridLayout.LayoutParams();
                params.rowSpec = GridLayout.spec(row, 1f);
                params.columnSpec = GridLayout.spec(col, 1f);
                params.width = 0;
                params.height = 0;

                cell.setLayoutParams(params);
                cell.setBackgroundResource(R.drawable.cell_border);
                cell.setGridPosition(col + 1, GRID_SIZE - row);

                // Click listener
                cell.setOnClickListener(v -> {

                    if (cell.isObstacle()) {
                        // Notify listener to show modal
                        if (obstacleClickListener != null) {
                            obstacleClickListener.onObstacleClick(cell, cell.getObstacleNumber());
                        }
                        return;
                    }

                    if (selectedCell != null && selectedCell != cell) {
                        selectedCell.setSelectedCell(false);
                    }
                    selectedCell = cell;
                    selectedCell.setSelectedCell(true);
                });

                // Drag listener for obstacles
                cell.setOnDragListener((v, event) -> handleDragEvent(v, event));
                arenaGrid.addView(cell);
            }
        }

        this.setOnDragListener((v, event) -> handleOutsideDrag(event));

        arenaGrid.post(() -> {
            int gridWidth = arenaGrid.getWidth();
            arenaGrid.getLayoutParams().height = gridWidth;
            arenaGrid.requestLayout();

            setupXAxisLabels(gridWidth);
            setupYAxisLabels(gridWidth);

            View firstCell = arenaGrid.getChildAt(0);
            cellSize = firstCell.getWidth();
            cellSizeF = (float) cellSize;

            int carSizePx = 3 * cellSize;

            carView = findViewById(R.id.carView);
            FrameLayout.LayoutParams carParams = (FrameLayout.LayoutParams) carView.getLayoutParams();
            carParams.width = carSizePx;
            carParams.height = carSizePx;
            carView.setLayoutParams(carParams);

            highlightView = findViewById(R.id.highlightView);
            FrameLayout.LayoutParams hlParams = (FrameLayout.LayoutParams) highlightView.getLayoutParams();
            hlParams.width = carSizePx;
            hlParams.height = carSizePx;
            highlightView.setLayoutParams(hlParams);
            highlightView.setVisibility(VISIBLE);

            updateCarPosition(false);
        });
    }

    private boolean handleDragEvent(View v, DragEvent event) {
        // if (isEditMode) return false;

        SquareCell targetCell = (SquareCell) v;
        SquareCell draggedCell = (SquareCell) event.getLocalState();

        // Only allow dragging for obstacles in non-edit mode
        if (draggedCell != null && draggedCell.isObstacle() && !isEditMode) {
            switch (event.getAction()) {
                case DragEvent.ACTION_DRAG_ENTERED:
                    if (!targetCell.isObstacle()) targetCell.setBackgroundResource(R.drawable.cell_border_red);
                    break;
                case DragEvent.ACTION_DRAG_EXITED:
                    if (!targetCell.isObstacle()) targetCell.setBackgroundResource(R.drawable.cell_border);
                    break;
                case DragEvent.ACTION_DROP:
                    if (!targetCell.isObstacle()) {
                        draggedCell.removeObstacle(false);
                        targetCell.setObstacle(true);
                        updateObstacleNumbers();
                    } else {
                        Toast.makeText(getContext(), "Move to a non-obstacle!", Toast.LENGTH_SHORT).show();
                        draggedCell.animate().translationX(0).translationY(0).setDuration(150).start();
                    }
                    break;
                case DragEvent.ACTION_DRAG_ENDED:
                    if (!targetCell.isObstacle()) targetCell.setBackgroundResource(R.drawable.cell_border);
                    break;
            }
        }

        return true;
    }

    private boolean handleOutsideDrag(DragEvent event) {
        if (isEditMode) return false;
        if (event.getAction() == DragEvent.ACTION_DROP) {
            float x = event.getX();
            float y = event.getY();
            if (x < arenaGrid.getLeft() || y < arenaGrid.getTop() || x > arenaGrid.getRight() || y > arenaGrid.getBottom()) {
                SquareCell draggedCell = (SquareCell) event.getLocalState();
                if (draggedCell != null && draggedCell.isObstacle()) {
                    draggedCell.removeObstacle(true);
                    updateObstacleNumbers();
                    Toast.makeText(getContext(), "Obstacle removed!", Toast.LENGTH_SHORT).show();
                }
            }
        }
        return true;
    }

    private void setupXAxisLabels(int gridWidth) {
        xLabels.removeAllViews();
        for (int i = 1; i <= GRID_SIZE; i++) {
            TextView label = new TextView(getContext());
            label.setText(String.valueOf(i));
            label.setTextSize(10);
            label.setTextColor(getResources().getColor(android.R.color.black));
            label.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
            label.setLayoutParams(params);
            xLabels.addView(label);
        }
    }

    private void setupYAxisLabels(int gridHeight) {
        yLabels.removeAllViews();
        for (int i = GRID_SIZE; i >= 1; i--) {
            TextView label = new TextView(getContext());
            label.setText(String.valueOf(i));
            label.setTextSize(10);
            label.setTextColor(getResources().getColor(android.R.color.black));
            label.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, 0, 1f);
            label.setLayoutParams(params);
            yLabels.addView(label);
        }
    }

    public void moveCar(String direction) {
        switch (direction) {
            case "UP":
                if (directionValue == 0 && carY < GRID_SIZE - 1) carY++; // move up
                else if (directionValue == 1 && carX < GRID_SIZE - 1) carX++; // move right
                else if (directionValue == 2 && carY > 2) carY--; // move down
                else if (directionValue == 3 && carX > 2) carX--; // move left
                break;
            case "DOWN":
                if (directionValue == 0 && carY > 2) carY--; // move down
                else if (directionValue == 1 && carX > 2) carX--; // move left
                else if (directionValue == 2 && carY < GRID_SIZE - 1) carY++; // move up
                else if (directionValue == 3 && carX < GRID_SIZE - 1) carX++; // move right
                break;
            case "LEFT":
                // if (carX > 1) carX--;
                //carDirection = "LEFT";
                if (directionValue == 0){
                    directionValue = 3;
                }
                else{
                    directionValue --;
                    directionValue = directionValue % 4;
                }
                break;
            case "RIGHT":
                // if (carX < GRID_SIZE) carX++;
                //carDirection = "RIGHT";
                directionValue ++;
                directionValue = directionValue % 4;

                break;
        }
        updateCarPosition(true);
    }

    public void setSelectedCell(SquareCell cell) {
        // Deselect previous
        if (selectedCell != null && selectedCell != cell) {
            selectedCell.setSelectedCell(false);
        }
        selectedCell = cell;
        selectedCell.setSelectedCell(true);
        if (selectedCell.isObstacle()){
            Toast.makeText(getContext(), "Obstacle selected!", Toast.LENGTH_SHORT).show();
        }
    }

    public int[] addObstacle(){
        if (selectedCell != null) { //check if cell is selected currently
            if (selectedCell.isObstacle()){
                Toast.makeText(getContext(), "Already an obstacle!", Toast.LENGTH_SHORT).show();
            }
            selectedCell.setObstacle(true); //mark that cell as obstacle

            int x = selectedCell.getGridX();
            int y = selectedCell.getGridY();

            selectedCell = null; // clear selection after marking as obstacle
            updateObstacleNumbers();

            return new int[]{x, y}; // return coordinates
        }
        return null;
    }

    private void updateObstacleNumbers() {
        int number = 1;
        for (int i = 0; i < arenaGrid.getChildCount(); i++) {
            SquareCell cell = (SquareCell) arenaGrid.getChildAt(i);
            if (cell.isObstacle()) {
                cell.setObstacleNumber(number++);
            } else {
                cell.setObstacleNumber(-1);
            }
        }
    }


    public void removeObstacle(){
        if (selectedCell!=null){
            if (!selectedCell.isObstacle()){
                Toast.makeText(getContext(), "Not an obstacle!", Toast.LENGTH_SHORT).show();
            }
            selectedCell.removeObstacle(true);
            selectedCell = null;
            updateObstacleNumbers();
        }
    }

    public void setEditMode(boolean editMode) {
        this.isEditMode = editMode;

        // Deselect any selected cell
        if (selectedCell != null) {
            selectedCell.setSelectedCell(false);
            selectedCell = null;
        }
        // Visual cue for edit mpde
        if (editMode) {
            Toast.makeText(getContext(), "Edit mode enabled: obstacles locked", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(getContext(), "Edit mode disabled", Toast.LENGTH_SHORT).show();
        }
    }

    // Collect all obstacle cells for JSON export
    public List<SquareCell> getAllObstacleCells() {
        List<SquareCell> obstacles = new ArrayList<>();
        for (int i = 0; i < arenaGrid.getChildCount(); i++) {
            SquareCell cell = (SquareCell) arenaGrid.getChildAt(i);
            if (cell.isObstacle()) {
                obstacles.add(cell);
            }
        }
        return obstacles;
    }

    public boolean isEditMode() {
        return isEditMode;
    }

    public void clearArena(){
        carX = 2;
        carY = 2;
        directionValue = 0;
        //remove all obstacles and selection
        for (int i = 0; i < arenaGrid.getChildCount(); i++) {
            SquareCell cell = (SquareCell) arenaGrid.getChildAt(i);
            cell.removeObstacle(false);
            cell.setObstacleNumber(-1);
        }
        updateCarPosition(false);
        Toast.makeText(getContext(), "Arena has been reset!", Toast.LENGTH_SHORT).show();
    }

    public interface OnCarMoveListener {
        void onCarMove(int x, int y);
    }

    private OnCarMoveListener carMoveListener;

    public void setOnCarMoveListener(OnCarMoveListener listener) {
        this.carMoveListener = listener;
    }

    private void updateCarPosition(boolean animate) {

        // Clamp so the 3x3 car never leaves the arena
        carX = Math.max(2, Math.min(GRID_SIZE - 1, carX));
        carY = Math.max(2, Math.min(GRID_SIZE - 1, carY));

        // Convert center (carX, carY) to top-left pixel position
        float targetX = (carX - 2) * cellSize;
        float targetY = (GRID_SIZE - carY - 1) * cellSize;

        float currentRotation = carView.getRotation();
        float targetRotation = 0f;
        switch (directionValue) {
            case 0: targetRotation = 0f; break; //up
            case 1: targetRotation = 90f; break; //right
            case 2: targetRotation = 180f; break; //down
            case 3: targetRotation = 270f; break; //left
        }

        currentRotation = (currentRotation % 360 + 360) % 360;
        targetRotation = (targetRotation % 360 + 360) % 360;

        // Smooth rotation by finding closest path
        float diff = targetRotation - currentRotation;
        if (diff > 180) diff -= 360;
        else if (diff < -180) diff += 360;

        targetRotation = currentRotation + diff;

        if (animate) {
            AnimatorSet set = new AnimatorSet();
            set.playTogether(
                    ObjectAnimator.ofFloat(carView, "translationX", carView.getTranslationX(), targetX),
                    ObjectAnimator.ofFloat(carView, "translationY", carView.getTranslationY(), targetY),
                    ObjectAnimator.ofFloat(carView, "rotation", currentRotation, targetRotation),
                    ObjectAnimator.ofFloat(highlightView, "translationX", highlightView.getTranslationX(), targetX),
                    ObjectAnimator.ofFloat(highlightView, "translationY", highlightView.getTranslationY(), targetY)
            );
            set.setDuration(300);
            set.start();
        } else {
            carView.setTranslationX(targetX);
            carView.setTranslationY(targetY);
            carView.setRotation(targetRotation);

            highlightView.setTranslationX(targetX);
            highlightView.setTranslationY(targetY);
        }


        //  Notify listener about new position
        if (carMoveListener != null) {
            carMoveListener.onCarMove(carX, carY);
        }
    }

    public String getArenaDataString() {
        StringBuilder sb = new StringBuilder();

        // Convert directionValue → direction string
        switch (directionValue) {
            case 0:
                carDirection = "UP";
                break;
            case 1:
                carDirection = "RIGHT";
                break;
            case 2:
                carDirection = "DOWN";
                break;
            case 3:
                carDirection = "LEFT";
                break;
            default:
                carDirection = "UP"; // fallback
                break;
        }
        // Robot info
        sb.append("ROBOT ")
                .append(carX).append(" ")
                .append(carY).append(" ")
                .append(carDirection)
                .append("\n");

        // Obstacle info
        int obstacleNumber = 1;
        for (int i = 0; i < arenaGrid.getChildCount(); i++) {
            SquareCell cell = (SquareCell) arenaGrid.getChildAt(i);
            if (cell.isObstacle()) {
                sb.append("OBS")
                        .append(obstacleNumber).append(" ")
                        .append(cell.getGridX()).append(" ")
                        .append(cell.getGridY()).append(" ")
                        .append(cell.getFaceDirection())
                        .append("\n");
                obstacleNumber++;
            }
        }

        return sb.toString();
    }

    // Update targetID based on obstacleID
    public void updateTargetID(int obstacleNumber, int targetID) {
        for (int i = 0; i < arenaGrid.getChildCount(); i++) {
            SquareCell cell = (SquareCell) arenaGrid.getChildAt(i);
            if (cell.isObstacle() && cell.getObstacleNumber() == obstacleNumber) {
                cell.setTargetID(targetID);
                break;
            }
        }
    }

    public interface OnTargetReceivedListener {
        void onTargetReceived(int obstacle_id, int target_id);
    }

    private OnTargetReceivedListener targetListener;

    public void setOnTargetReceivedListener(OnTargetReceivedListener listener) {
        this.targetListener = listener;
    }

    public void handleTargetMessage(String message) {

        message = message.trim();

        // JSON format
        try {
            if (message.startsWith("{")) {
                JSONObject obj = new JSONObject(message);
                if (obj.has("type") && obj.getString("type").equals("TARGET")) {
                    int obstacle_id = obj.getInt("obstacle_id");
                    int target_id = obj.getInt("target_id");

                    updateTargetID(obstacle_id, target_id);

                    if (targetListener != null) {
                        targetListener.onTargetReceived(obstacle_id, target_id);
                    }
                    return;
                }
            }
        } catch (JSONException e) {
            e.printStackTrace();
        }

        /* No longer used, but kept for reference
        Accept "TARGET x y ID" or "TARGET,x,y,ID"
        String[] parts = message.trim().split("[,\\s]+");

        if (parts.length == 4 && parts[0].equals("TARGET")) {
            try {
                int x = Integer.parseInt(parts[1].trim());
                int y = Integer.parseInt(parts[2].trim());
                int targetID = Integer.parseInt(parts[3].trim());
                updateTargetIDByCoords(x, y, targetID);

                if (targetListener != null) {
                    targetListener.onTargetReceived(x, y, targetID);
                }
            } catch (NumberFormatException e) {
                e.printStackTrace();
            }
        }
        */
    }

}




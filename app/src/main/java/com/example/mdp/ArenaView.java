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

import androidx.annotation.Nullable;

public class ArenaView extends LinearLayout {

    private static final int GRID_SIZE = 20;
    private GridLayout arenaGrid;
    private LinearLayout xLabels;
    private LinearLayout yLabels;
    private ImageView carView;
    private int carX = 1, carY = 3;
    private String carDirection = "UP";
    private int cellSize;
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

    public ArenaView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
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
                SquareCell cell = new SquareCell(context,this);

                GridLayout.LayoutParams params = new GridLayout.LayoutParams();
                params.rowSpec = GridLayout.spec(row, 1f);
                params.columnSpec = GridLayout.spec(col, 1f);
                params.width = 0;
                params.height = 0;

                cell.setLayoutParams(params);
                cell.setBackgroundResource(R.drawable.cell_border);
                cell.setGridPosition(col + 1, GRID_SIZE - row);

                // Handle clicks
                cell.setOnClickListener(v -> {
                    if (isEditMode) return;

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

                arenaGrid.addView(cell);

                //  Handle drag drop (moving obstacles)
                cell.setOnDragListener((v, event) -> {
                    // Only allow drag if not in edit mode
                    if (isEditMode) return false;
                    SquareCell targetCell = (SquareCell) v;
                    SquareCell draggedCell = (SquareCell) event.getLocalState();

                    switch (event.getAction()) {
                        case DragEvent.ACTION_DRAG_ENTERED:
                            if (!targetCell.isObstacle()) {
                                targetCell.setBackgroundResource(R.drawable.cell_border_red);
                            }
                            break;

                        case DragEvent.ACTION_DRAG_EXITED:
                            if (!targetCell.isObstacle()) {
                                targetCell.setBackgroundResource(R.drawable.cell_border);
                            }
                            break;

                        case DragEvent.ACTION_DROP:
                            if (draggedCell != null && draggedCell.isObstacle()) {
                                if (!targetCell.isObstacle()) {
                                    // Move obstacle to new cell
                                    draggedCell.removeObstacle(false);
                                    targetCell.setObstacle(true);
                                    updateObstacleNumbers();
                                } else {
                                    // Snap back (dropped on another obstacle)
                                    Toast.makeText(getContext(), "Move to a non-obstacle!", Toast.LENGTH_SHORT).show();
                                    draggedCell.animate()
                                            .translationX(0)
                                            .translationY(0)
                                            .setDuration(150)
                                            .start();
                                }
                            }
                            break;

                        case DragEvent.ACTION_DRAG_ENDED:
                            if (!targetCell.isObstacle()) {
                                targetCell.setBackgroundResource(R.drawable.cell_border);
                            }
                            break;
                    }
                    return true;
                });
            }
        }

        this.setOnDragListener((v, event) -> {
            // Only allow drag if not in edit mode
            if (isEditMode) return false;
            switch (event.getAction()) {
                case DragEvent.ACTION_DROP:
                    float x = event.getX();
                    float y = event.getY();

                    // if dropped outside the arena grid
                    if (x < arenaGrid.getLeft() || y < arenaGrid.getTop()
                            || x > arenaGrid.getRight() || y > arenaGrid.getBottom()) {
                        SquareCell draggedCell = (SquareCell) event.getLocalState();
                        if (draggedCell != null && draggedCell.isObstacle()) {
                            draggedCell.removeObstacle(true);
                            updateObstacleNumbers();
                            Toast.makeText(getContext(), "Obstacle removed!", Toast.LENGTH_SHORT).show();
                        }
                    }
                    break;
            }
            return true;
        });


        arenaGrid.post(() -> {
            int gridWidth = arenaGrid.getWidth();

            // Use minimum to ensure square cells
            cellSize = gridWidth / GRID_SIZE;


            float scaleFactor = 1.0f;
           int adjustedGridLength = (int) (gridWidth * scaleFactor);
            arenaGrid.getLayoutParams().height = adjustedGridLength;
            arenaGrid.requestLayout();

            setupXAxisLabels(adjustedGridLength);
            setupYAxisLabels(adjustedGridLength);

            // Set car size = 1 cell
            carView = findViewById(R.id.carView);
            FrameLayout.LayoutParams carParams = (FrameLayout.LayoutParams) carView.getLayoutParams();
            carParams.width = 3*cellSize;
            carParams.height = 3*cellSize;
            carView.setLayoutParams(carParams);

            highlightView = findViewById(R.id.highlightView);
            FrameLayout.LayoutParams hlParams = (FrameLayout.LayoutParams) highlightView.getLayoutParams();
            hlParams.width = 3 * cellSize;
            hlParams.height = 3 * cellSize;
            highlightView.setLayoutParams(hlParams);
            highlightView.setVisibility(VISIBLE);

            updateCarPosition(false); // place initially at (1,1)
        });


    }

    private void setupXAxisLabels(int gridWidth) {
        xLabels.removeAllViews();

        for (int i = 1; i <= GRID_SIZE; i++) {
            TextView label = new TextView(getContext());
            label.setText(String.valueOf(i));
            label.setTextSize(10);
            label.setTextColor(getResources().getColor(android.R.color.black));
            label.setGravity(Gravity.CENTER);

            // use weight instead of fixed width
            LinearLayout.LayoutParams params =
                    new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
            label.setLayoutParams(params);

            xLabels.addView(label);
        }
    }


    private void setupYAxisLabels(int gridHeight) {
        yLabels.removeAllViews();

        for (int i = GRID_SIZE;i>=1;i--) {
            TextView label = new TextView(getContext());
            label.setText(String.valueOf(i));
            label.setTextSize(10);
            label.setTextColor(getResources().getColor(android.R.color.black));
            label.setGravity(Gravity.CENTER);

            // evenly distribute labels down the column
            LinearLayout.LayoutParams params =
                    new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, 0, 1f);
            label.setLayoutParams(params);

            yLabels.addView(label);
        }
    }

    public void moveCar(String direction) {
        switch (direction) {
            case "UP":
                if (directionValue == 0 || directionValue == 2) {
                    if (carY < GRID_SIZE) carY++;
                }
                else{
                    if (carY < GRID_SIZE) carX++;
                }
                // carDirection = "UP";
                break;
            case "DOWN":
                if (directionValue == 0 || directionValue == 2) {
                    if (carY > 1) carY--;
                }
                else{
                    if (carY > 1) carX--;
                }
                // if (carY > 1) carY--;
                // carDirection = "UP";
                break;
            case "LEFT":
                // if (carX > 1) carX--;
                //carDirection = "LEFT";
                if (directionValue == 0){
                    directionValue =3;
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

    public boolean isEditMode() {
        return isEditMode;
    }

    public void clearArena(){
        carX = 1;
        carY = 3;
        directionValue =0;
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
        float targetX = (carX - 1) * cellSize;
        float targetY = (GRID_SIZE - carY) * cellSize;
        float viewtarget = targetY;

        // Shift so car is centered in its cell
        //  targetY += 8;

        float currentRotation = carView.getRotation();
        float targetRotation = 0f;
        switch (directionValue) {
            case 0: targetRotation = 0f; break; //up
            case 1: targetRotation = 90f; break; //right
            case 2: targetRotation = 180f; break; //down
            case 3: targetRotation = 270f; break; //left
        }

        // Smooth rotation by finding closest path
        float diff = targetRotation - currentRotation;
        if (diff > 180) targetRotation -= 360;
        else if (diff < -180) targetRotation += 360;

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
            highlightView.setTranslationY(viewtarget);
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
        void onTargetReceived(int obstacleNumber, int targetID);
    }

    private OnTargetReceivedListener targetListener;

    public void setOnTargetReceivedListener(OnTargetReceivedListener listener) {
        this.targetListener = listener;
    }

    public void handleTargetMessage(String message) {
        // Accept "TARGET 1 4" or "TARGET,1,4"
        String[] parts = message.trim().split("[,\\s]+");

        if (parts.length == 3) {
            try {
                int obstacleNum = Integer.parseInt(parts[1].trim());
                int targetID = Integer.parseInt(parts[2].trim());
                updateTargetID(obstacleNum, targetID);

                if (targetListener != null) {
                    targetListener.onTargetReceived(obstacleNum, targetID);
                }
            } catch (NumberFormatException e) {
                e.printStackTrace();
            }
        }
    }

}




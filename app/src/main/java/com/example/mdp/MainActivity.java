// app/src/main/java/com/example/mdp/MainActivity.java
package com.example.mdp;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Gravity;
import android.view.animation.AnimationUtils;
import android.graphics.drawable.ColorDrawable;

import java.nio.charset.Charset;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.example.mdp.ui.bluetooth.BluetoothConnectionService;
import com.example.mdp.ui.bluetooth.BluetoothModal;

public class MainActivity extends AppCompatActivity implements ArenaView.ArenaListener {

    private static final int GRID_SIZE = 15; // 15x15 grid
    private static final int REQUEST_BLUETOOTH_PERMISSIONS = 1;

    private ArenaView arenaView;
    private TextView positionText;

    private ScrollView messageScroll;
    private TextView messageOutput;
    private TextView statusText;
    private TextView timerText;
    private TextView modeText;
    private Handler timerHandler = new Handler();
    private long startTime = 0;
    private boolean timeRunning = false;
    private BroadcastReceiver incomingMessageReceiver;
    private EditText messageInput;
    private ImageButton sendBtn;
    private ImageButton bluetoothBtn;
    private SoundEffects sfx;
    // Keep track of all arena and task buttons for easy toggle
    private Button[] arenaButtons;
    private Button[] taskButtons;
    private ImageButton[] moveButtons;
    private boolean taskRunning = false;
    private Button task1Btn, task2Btn;
    private Button clearBtn, addBtn, editBtn, removeBtn, saveBtn;
    private ImageButton upBtn, downBtn, leftBtn, rightBtn;
    private enum Task {NONE, TASK1, TASK2}
    private Task currentTask = Task.NONE;
    private long lastAddClick = 0L;
    private static final long DOUBLE_TAP_MS = 500;

    private void setButtonsEnabled(boolean enabled) {
        // Arena & task buttons disabled when task runs
        for (Button b : arenaButtons) {
            b.setEnabled(enabled);
            b.setAlpha(enabled ? 1f : 0.5f); // dim when disabled
        }
        for (Button b : taskButtons) {
            b.setEnabled(enabled);
            b.setAlpha(enabled ? 1f : 0.5f);
        }
    }

    private void setMoveButtonsEnabled(boolean enabled) {
        for (ImageButton b : moveButtons) {
            b.setEnabled(enabled);
            b.setAlpha(enabled ? 1f : 0.8f);
        }
    }


    private void updateBluetoothUI(boolean connected) {
        int color = connected ? Color.parseColor("#2ECC71") : Color.parseColor("#E74C3C"); // green / red
        if (Build.VERSION.SDK_INT >= 21) {
            bluetoothBtn.setImageTintList(android.content.res.ColorStateList.valueOf(color));
        } else {
            bluetoothBtn.setColorFilter(color);
        }
    }

    private void sendBluetoothCommand(String command) {
        if (BluetoothConnectionService.isConnected()) {
            BluetoothConnectionService.write(command.getBytes(Charset.defaultCharset()));
            appendMessage("Sent: " + command);
        } else {
            Toast.makeText(this, "Bluetooth not connected!", Toast.LENGTH_SHORT).show();
        }
    }

    private void addTooltip(View btn, String text) {
        btn.setOnLongClickListener(v -> { showTooltip(v, text); return true; });
    }

    private void showTooltip(View anchorView, String message) {
        LayoutInflater inflater = LayoutInflater.from(this);
        View tooltip = inflater.inflate(R.layout.custom_tooltip, null);
        TextView text = tooltip.findViewById(R.id.tooltip_text);
        text.setText(message);

        final PopupWindow popup = new PopupWindow(
                tooltip,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                false
        );

        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setOutsideTouchable(true);
        popup.setElevation(12f);

        // Calculate position relative to button and screen
        int[] loc = new int[2];
        anchorView.getLocationOnScreen(loc);

        tooltip.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int tooltipHeight = tooltip.getMeasuredHeight();
        int tooltipWidth = tooltip.getMeasuredWidth();

        int screenHeight = getResources().getDisplayMetrics().heightPixels;
        int screenWidth = getResources().getDisplayMetrics().widthPixels;

        int x = loc[0] + anchorView.getWidth() / 2 - tooltipWidth / 2;
        int y;

        // If there's not enough space above, show below instead
        if (loc[1] - tooltipHeight - 20 < 0) {
            y = loc[1] + anchorView.getHeight() + 10;
        } else {
            y = loc[1] - tooltipHeight - 10;
        }

        // Clamp x so it doesn't go off screen
        x = Math.max(10, Math.min(x, screenWidth - tooltipWidth - 10));

        popup.showAtLocation(anchorView, Gravity.NO_GRAVITY, x, y);
        tooltip.startAnimation(AnimationUtils.loadAnimation(this, R.anim.fade_in));

        // Auto dismiss with fade out
        new Handler().postDelayed(() -> {
            tooltip.startAnimation(AnimationUtils.loadAnimation(this, R.anim.fade_out));
            new Handler().postDelayed(popup::dismiss, 200);
        }, 2000);
    }


    private final Runnable timerRunnable = new Runnable() {
        @Override
        public void run() {
            long millis = System.currentTimeMillis() - startTime;
            int seconds = (int) (millis / 1000);
            int minutes = seconds / 60;
            seconds = seconds % 60;

            timerText.setText(String.format("%02d:%02d", minutes, seconds));

            // Re-run every 1 second
            timerHandler.postDelayed(this, 1000);
        }
    };

    private void stopTimer() {
        timeRunning = false;
        timerHandler.removeCallbacks(timerRunnable);
    }

    public void onClearRequested() {
        stopTimer();
        timerText.setText("00:00");
    }

    private final BroadcastReceiver btStateReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            boolean connected = i.getBooleanExtra("connected", false);
            updateBluetoothUI(connected);
        }
    };

    private void showManualAddDialog() {
        ManualAddDialog dlg = new ManualAddDialog();
        dlg.setOnConfirmListener((x, y, chosenFace) -> {
            // Your snippet goes here:
            int result = arenaView.addObstacleAt(x, y, chosenFace);
            if (result >= 0) {
                appendMessage("Added obstacle #" + result + " at (" + x + "," + y + "), side " + chosenFace);
            } else if (result == -1) {
                Toast.makeText(this, "Coordinates must be 1–20.", Toast.LENGTH_SHORT).show();
            } else if (result == -2) {
                Toast.makeText(this, "That cell already has an obstacle.", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Could not add obstacle there.", Toast.LENGTH_SHORT).show();
            }
        });
        dlg.show(getSupportFragmentManager(), "ManualAddDialog");
    }


    private void startTask(Button activeBtn, String command, Task task) {
        if (!BluetoothConnectionService.isConnected()) {
            Toast.makeText(this, "Bluetooth not connected!", Toast.LENGTH_SHORT).show();
            return;
        }

        // Send start command
        BluetoothConnectionService.write(command.getBytes(Charset.defaultCharset()));
        appendMessage("Sent JSON: " + command);

        // Update UI state
        taskRunning = true;
        currentTask = task;
        activeBtn.setText("Stop");

        // Disable all except movement + bluetooth + activeBtn
        setButtonsEnabled(false);
        activeBtn.setEnabled(true);
        activeBtn.setAlpha(1f);
        setMoveButtonsEnabled(true);
        bluetoothBtn.setEnabled(true);
        bluetoothBtn.setAlpha(1f);

        // Status and Mode text
        if (task == Task.TASK1) {
            statusText.setText("Running Task 1");
            if (modeText != null) modeText.setText("Task 1");
        } else if (task == Task.TASK2) {
            statusText.setText("Running Task 2");
            if (modeText != null) modeText.setText("Task 2");
        }

        // Start timer
        startTime = System.currentTimeMillis();
        timeRunning = true;
        timerHandler.post(timerRunnable);

        // prevent editing during task
        arenaView.setEditMode(false);
    }

    private void stopTask(Button activeBtn) {
        stopTimer();
        taskRunning = false;

        // Status text based on last running task
        if (currentTask == Task.TASK1) statusText.setText("End Task 1");
        else if (currentTask == Task.TASK2) statusText.setText("End Task 2");

        // mode is no longer in task
        if (modeText != null) modeText.setText("None");
        currentTask = Task.NONE;

        // Restore button labels
        task1Btn.setText("Task 1");
        task2Btn.setText("Task 2");

        // Re-enable all
        setButtonsEnabled(true);
        setMoveButtonsEnabled(true);

        Toast.makeText(this, "Task stopped", Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        sfx = new SoundEffects(this);

        registerReceiver(btStateReceiver,
                new IntentFilter(BluetoothConnectionService.ACTION_CONNECTION_STATE));

        statusText = findViewById(R.id.statusText);
        arenaView   = findViewById(R.id.arenaView);
        positionText = findViewById(R.id.positionText);
        timerText = findViewById(R.id.timerText);
        modeText = findViewById(R.id.modeText);

        arenaView.setArenaListener(this);

        // --- Ask for required Bluetooth permissions & start service when granted ---
        requestBluetoothPermissions(); // Will call startBluetoothService() if already granted

        arenaView.setOnObstacleClickListener((cell, obstacleNumber) -> {
            final SquareCell selectedCell = cell;
            ObstacleModal modal = ObstacleModal.newInstance(obstacleNumber);
            modal.setOnSideSelectedListener((obsNum, side) -> {
                switch (side) {
                    case "TOP":    selectedCell.setTargetFace(SquareCell.Face.TOP); break;
                    case "BOTTOM": selectedCell.setTargetFace(SquareCell.Face.BOTTOM); break;
                    case "LEFT":   selectedCell.setTargetFace(SquareCell.Face.LEFT); break;
                    case "RIGHT":  selectedCell.setTargetFace(SquareCell.Face.RIGHT); break;
                }
            });
            modal.show(getSupportFragmentManager(), "ObstacleModal");
        });

        arenaView.setOnCarMoveListener((x, y) -> positionText.setText(x + "," + y));

        // Controls
        upBtn = findViewById(R.id.upBtn);
        downBtn = findViewById(R.id.downBtn);
        leftBtn = findViewById(R.id.leftBtn);
        rightBtn = findViewById(R.id.rightBtn);

        upBtn.setOnClickListener(v -> { arenaView.moveCar("UP");
            sendBluetoothCommand("forward");
            sfx.play(SoundEffects.Sfx.FORWARD);
        });
        downBtn.setOnClickListener(v -> { arenaView.moveCar("DOWN");
            sendBluetoothCommand("reverse");
            sfx.play(SoundEffects.Sfx.REVERSE);
        });
        leftBtn.setOnClickListener(v -> { arenaView.moveCar("LEFT");
            sendBluetoothCommand("rotate left");
            sfx.play(SoundEffects.Sfx.TURN);
        });
        rightBtn.setOnClickListener(v -> { arenaView.moveCar("RIGHT");
            sendBluetoothCommand("rotate right");
            sfx.play(SoundEffects.Sfx.TURN);
        });

        // Arena buttons
        clearBtn = findViewById(R.id.clearBtn);
        clearBtn.setOnClickListener(v -> {
            arenaView.clearArena();
            statusText.setText("Idle");
            if (modeText != null) modeText.setText("None");
            currentTask = Task.NONE;
            taskRunning = false;
            timerHandler.removeCallbacks(timerRunnable);
            timerText.setText("00:00");
        });

        addBtn = findViewById(R.id.addBtn);
        addBtn.setOnClickListener(v -> {
            long now = System.currentTimeMillis();
            if (now - lastAddClick <= DOUBLE_TAP_MS) {
                // double press for manual dialog
                showManualAddDialog();
                lastAddClick = 0L;
                return;
            }
            lastAddClick = now;

            // single press for current behavior (select a cell then press Add)
            int[] coords = arenaView.addObstacle();
            if (coords != null) {
                int x = coords[0];
                int y = coords[1];
                String msg = "Added obstacle on " + x + " " + y;
                appendMessage(msg);
                Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
            }
        });

        removeBtn = findViewById(R.id.removeBtn);
        removeBtn.setOnClickListener(v -> arenaView.removeObstacle());

        editBtn = findViewById(R.id.editBtn);
        editBtn.setOnClickListener(v -> arenaView.setEditMode(!arenaView.isEditMode()));

        saveBtn = findViewById(R.id.saveBtn);
        saveBtn.setOnClickListener(v -> {
            if (!BluetoothConnectionService.isConnected()) {
                Toast.makeText(MainActivity.this, "Bluetooth not connected!", Toast.LENGTH_SHORT).show();
                return;
            }
            String jsonMsg = buildArenaJson();
            BluetoothConnectionService.write(jsonMsg.getBytes(Charset.defaultCharset()));
            Toast.makeText(MainActivity.this, "Arena JSON sent!", Toast.LENGTH_SHORT).show();
            appendMessage("Sent JSON: " + jsonMsg);
        });

        task1Btn = findViewById(R.id.task_1);
        task1Btn.setOnClickListener(v -> {
            if (taskRunning) {
                stopTask(task1Btn);
            } else {
                startTask(task1Btn, "START TASK1", Task.TASK1);
            }
        });

        task2Btn = findViewById(R.id.task_2);
        task2Btn.setOnClickListener(v -> {
            if (taskRunning) {
                stopTask(task2Btn);
            } else {
                startTask(task2Btn, "START TASK2", Task.TASK2);
            }
        });

        messageOutput = findViewById(R.id.messageOutput);
        messageScroll = findViewById(R.id.messageScroll);

        messageInput = findViewById(R.id.messageInput);
        sendBtn = findViewById(R.id.sendBtn);

        sendBtn.setOnClickListener(v -> sendMessage());
        messageInput.setOnEditorActionListener((v, actionId, event) -> { sendMessage(); return true; });

        // Incoming messages
        incomingMessageReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                String msg = intent.getStringExtra("receivedMessage");
                if (msg == null) return;

                if (msg.startsWith("STATUS") && msg.endsWith("END")) {
                    String statusValue = msg.replace("STATUS","").replace("END","").trim();
                    updateStatus(statusValue);
                } else if (msg.trim().startsWith("{")) {
                    arenaView.handleTargetMessage(msg);
                    appendMessage("Received JSON: " + msg);
                } else if (msg.equals("REQUEST_ARENA")) {
                    if (!BluetoothConnectionService.isConnected()) {
                        Toast.makeText(MainActivity.this, "Bluetooth not connected!", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String jsonMsg = buildArenaJson();
                    BluetoothConnectionService.write(jsonMsg.getBytes(Charset.defaultCharset()));
                    Toast.makeText(MainActivity.this, "Arena JSON sent!", Toast.LENGTH_SHORT).show();
                    appendMessage("Sent JSON: " + jsonMsg);
                } else {
                    appendMessage("Received: " + msg.trim());
                }
            }
        };
        registerReceiver(incomingMessageReceiver, new IntentFilter("incomingMessage"));

        bluetoothBtn = findViewById(R.id.bluetoothBtn);

        // initial paint
        updateBluetoothUI(BluetoothConnectionService.isConnected());

        bluetoothBtn.setOnClickListener(v -> {
            BluetoothModal dialog = new BluetoothModal();
            dialog.show(getSupportFragmentManager(), "BluetoothDialog");
        });

        // Tooltip bindings
        addTooltip(upBtn, "Move robot forward by one space");
        addTooltip(downBtn, "Move robot backward by one space");
        addTooltip(leftBtn, "Rotate robot left");
        addTooltip(rightBtn, "Rotate robot right");
        addTooltip(clearBtn, "Clears the arena of obstacles");
        addTooltip(addBtn, "Add obstacle to arena\n Double-press to type coordinates");
        addTooltip(editBtn, "Toggle editing mode for obstacle side selection");
        addTooltip(removeBtn, "Remove obstacle from arena");
        addTooltip(saveBtn, "Save current arena configuration");
        addTooltip(task1Btn, "Starts Task 1\n Pressing it again stops the timer");
        addTooltip(task2Btn, "Starts Task 2\n Pressing it again stops the timer");
        addTooltip(bluetoothBtn, "Opens bluetooth settings");

        arenaButtons = new Button[] {clearBtn, addBtn, editBtn, removeBtn, saveBtn};
        taskButtons = new Button[] {task1Btn, task2Btn};
        moveButtons = new ImageButton[] {upBtn, downBtn, leftBtn, rightBtn};

    }

    // === Permissions (merged & centralized) ===
    private void requestBluetoothPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            String[] perms = new String[] {
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_ADVERTISE // declared in your manifest
            };
            if (!hasAll(perms)) {
                ActivityCompat.requestPermissions(this, perms, REQUEST_BLUETOOTH_PERMISSIONS);
            } else {
                startBluetoothService();
            }
        } else {
            // Pre-Android 12: location needed for discovery/scanning
            String[] perms = new String[] {
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
            };
            if (!hasAll(perms)) {
                ActivityCompat.requestPermissions(this, perms, REQUEST_BLUETOOTH_PERMISSIONS);
            } else {
                startBluetoothService();
            }
        }
    }

    private boolean hasAll(String[] permissions) {
        for (String p : permissions) {
            if (ContextCompat.checkSelfPermission(this, p) != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_BLUETOOTH_PERMISSIONS) {
            boolean allGranted = true;
            for (int r : grantResults) {
                if (r != PackageManager.PERMISSION_GRANTED) { allGranted = false; break; }
            }
            if (allGranted) {
                startBluetoothService();
            } else {
                Toast.makeText(this, "Bluetooth permissions are required", Toast.LENGTH_SHORT).show();
            }
        }
    }

    // === Bluetooth service bootstrap ===
    private void startBluetoothService() {
        new BluetoothConnectionService(this);
    }

    // === UI helpers ===
    private void updateStatus(String newStatus) {
        runOnUiThread(() -> statusText.setText(newStatus));
    }

    private void sendMessage() {
        String msg = messageInput.getText().toString().trim();
        if (msg.isEmpty()) return;

        if (BluetoothConnectionService.isConnected()) {
            BluetoothConnectionService.write(msg.getBytes(Charset.defaultCharset()));
            appendMessage("Sent: " + msg);
            messageInput.setText("");
        } else {
            Toast.makeText(this, "Bluetooth not connected!", Toast.LENGTH_SHORT).show();
        }
    }

    private void appendMessage(String msg) {
        String ts = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
        String full = "[" + ts + "] " + msg;
        int color = msg.startsWith("Sent:") ? Color.BLUE : Color.GRAY;
        SpannableString span = new SpannableString(full + "\n");
        span.setSpan(new ForegroundColorSpan(color), 0, full.length(), 0);
        messageOutput.append(span);
        messageScroll.post(() -> messageScroll.fullScroll(ScrollView.FOCUS_DOWN));
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        unregisterReceiver(incomingMessageReceiver);
        unregisterReceiver(btStateReceiver);
        if (sfx != null) sfx.release();
    }

    // === JSON builder for arena ===
    private String mapFaceToSide(String faceDirection) {
        switch (faceDirection) {
            case "UP": return "N";
            case "DOWN": return "S";
            case "LEFT": return "W";
            case "RIGHT": return "E";
            default: return "N";
        }
    }

    private String buildArenaJson() {
        try {
            JSONObject root = new JSONObject();

            JSONObject start = new JSONObject();
            start.put("x", arenaView.getCarX() * 10);
            start.put("y", arenaView.getCarY() * 10);
            start.put("theta", arenaView.getCarTheta());
            root.put("start", start);

            JSONArray obstaclesArr = new JSONArray();
            for (SquareCell cell : arenaView.getAllObstacleCells()) {
                JSONObject obs = new JSONObject();
                obs.put("obstacle_id", cell.getObstacleNumber());
                obs.put("x", cell.getGridX() * 10);
                obs.put("y", cell.getGridY() * 10);
                obs.put("image_side", mapFaceToSide(cell.getFaceDirection()));
                obstaclesArr.put(obs);
            }
            root.put("obstacles", obstaclesArr);

            return root.toString();
        } catch (JSONException e) {
            e.printStackTrace();
            return "{}";
        }
    }
}

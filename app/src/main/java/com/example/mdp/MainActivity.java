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
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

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

public class MainActivity extends AppCompatActivity {

    private static final int GRID_SIZE = 15; // 15x15 grid
    private static final int REQUEST_BLUETOOTH_PERMISSIONS = 1;

    private ArenaView arenaView;
    private TextView positionText;

    private ScrollView messageScroll;
    private TextView messageOutput;
    private TextView statusText;
    private BroadcastReceiver incomingMessageReceiver;
    private EditText messageInput;
    private Button sendBtn;

    private void sendBluetoothCommand(String command) {
        if (BluetoothConnectionService.isConnected()) {
            BluetoothConnectionService.write(command.getBytes(Charset.defaultCharset()));
            appendMessage("Sent: " + command);
        } else {
            Toast.makeText(this, "Bluetooth not connected!", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        statusText = findViewById(R.id.statusText);
        arenaView   = findViewById(R.id.arenaView);
        positionText = findViewById(R.id.positionText);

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
        ImageButton upBtn = findViewById(R.id.upBtn);
        ImageButton downBtn = findViewById(R.id.downBtn);
        ImageButton leftBtn = findViewById(R.id.leftBtn);
        ImageButton rightBtn = findViewById(R.id.rightBtn);

        upBtn.setOnClickListener(v -> { arenaView.moveCar("UP");   sendBluetoothCommand("forward"); });
        downBtn.setOnClickListener(v -> { arenaView.moveCar("DOWN"); sendBluetoothCommand("reverse"); });
        leftBtn.setOnClickListener(v -> { arenaView.moveCar("LEFT"); sendBluetoothCommand("rotate left"); });
        rightBtn.setOnClickListener(v -> { arenaView.moveCar("RIGHT"); sendBluetoothCommand("rotate right"); });

        // Arena buttons
        Button clearBtn = findViewById(R.id.clearBtn);
        clearBtn.setOnClickListener(v -> arenaView.clearArena());

        Button addBtn = findViewById(R.id.addBtn);
        addBtn.setOnClickListener(v -> {
            int[] coords = arenaView.addObstacle();
            if (coords != null) {
                int x = coords[0];
                int y = coords[1];
                String msg = "Added obstacle on " + x + " " + y;
                appendMessage(msg);
                Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
            }
        });

        Button removeBtn = findViewById(R.id.removeBtn);
        removeBtn.setOnClickListener(v -> arenaView.removeObstacle());

        Button editBtn = findViewById(R.id.editBtn);
        editBtn.setOnClickListener(v -> arenaView.setEditMode(!arenaView.isEditMode()));

        Button saveBtn = findViewById(R.id.saveBtn);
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

        Button sendBtn = findViewById(R.id.task_1);
        sendBtn.setOnClickListener(v -> {
            if (!BluetoothConnectionService.isConnected()) {
                Toast.makeText(MainActivity.this, "Bluetooth not connected!", Toast.LENGTH_SHORT).show();return;}
            String jsonMsg = "START TASK1";
            BluetoothConnectionService.write(jsonMsg.getBytes(Charset.defaultCharset()));
            Toast.makeText(MainActivity.this, "Loading Task 1!", Toast.LENGTH_SHORT).show();
            appendMessage("Sent JSON: " + jsonMsg);
        });

        Button task2Btn = findViewById(R.id.task_2);
        task2Btn.setOnClickListener(v -> {
            if (!BluetoothConnectionService.isConnected()) {
                Toast.makeText(MainActivity.this, "Bluetooth not connected!", Toast.LENGTH_SHORT).show();
                return;
            }
            String jsonMsg = "START TASK2";
            BluetoothConnectionService.write(jsonMsg.getBytes(Charset.defaultCharset()));
            Toast.makeText(MainActivity.this, "Loading Task 2!", Toast.LENGTH_SHORT).show();
            appendMessage("Sent JSON: " + jsonMsg);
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

        ImageButton bluetoothBtn = findViewById(R.id.bluetoothBtn);
        bluetoothBtn.setOnClickListener(v -> {
            BluetoothModal dialog = new BluetoothModal();
            dialog.show(getSupportFragmentManager(), "BluetoothDialog");
        });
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

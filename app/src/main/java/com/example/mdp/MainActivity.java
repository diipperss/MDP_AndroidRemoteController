package com.example.mdp;

import android.Manifest;
import android.annotation.SuppressLint;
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
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ScrollView;

import java.nio.charset.Charset;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import androidx.appcompat.app.AppCompatActivity;

import com.example.mdp.ui.bluetooth.BluetoothConnectionService;
import com.example.mdp.ui.bluetooth.BluetoothModal;

public class MainActivity extends AppCompatActivity {

    private static final int GRID_SIZE = 15; // 15x15 grid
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
        arenaView = findViewById(R.id.arenaView);
        positionText = findViewById(R.id.positionText);

        arenaView.setOnObstacleClickListener((cell, obstacleNumber) -> {
            // Make the clicked cell final so we can reference it inside the modal listener
            final SquareCell selectedCell = cell;

            // Create the modal instance with the obstacle number
            ObstacleModal modal = ObstacleModal.newInstance(obstacleNumber);

            // Set the listener to handle side selection
            modal.setOnSideSelectedListener((obsNum, side) -> {
                // Update the selected cell’s face direction based on the side chosen
                switch (side) {
                    case "TOP":
                        selectedCell.setTargetFace(SquareCell.Face.TOP);
                        break;
                    case "BOTTOM":
                        selectedCell.setTargetFace(SquareCell.Face.BOTTOM);
                        break;
                    case "LEFT":
                        selectedCell.setTargetFace(SquareCell.Face.LEFT);
                        break;
                    case "RIGHT":
                        selectedCell.setTargetFace(SquareCell.Face.RIGHT);
                        break;
                }
            });

            // Show the modal only once after setting the listener
            modal.show(getSupportFragmentManager(), "ObstacleModal");
        });

        arenaView.setOnCarMoveListener((x, y) -> {
            positionText.setText(x + "," + y);
        });

        // Controls
        ImageButton upBtn = findViewById(R.id.upBtn);
        ImageButton downBtn = findViewById(R.id.downBtn);
        ImageButton leftBtn = findViewById(R.id.leftBtn);
        ImageButton rightBtn = findViewById(R.id.rightBtn);

        upBtn.setOnClickListener(v -> {
            arenaView.moveCar("UP");
            sendBluetoothCommand("forward");
        });
        downBtn.setOnClickListener(v -> {
            arenaView.moveCar("DOWN");
            sendBluetoothCommand("reverse");
        });
        leftBtn.setOnClickListener(v -> {
            arenaView.moveCar("LEFT");
            sendBluetoothCommand("rotate left");
        });
        rightBtn.setOnClickListener(v -> {
            arenaView.moveCar("RIGHT");
            sendBluetoothCommand("rotate right");
        });

        //arena buttons
        Button clearBtn = findViewById(R.id.clearBtn);
        clearBtn.setOnClickListener(v -> arenaView.clearArena());

        Button addBtn = findViewById(R.id.addBtn);
        addBtn.setOnClickListener(v -> {
            int[] coords = arenaView.addObstacle();
            if (coords != null) {
                int x = coords[0];
                int y = coords[1];
                String msg = "Added obstacle on " + x + " " + y;

                // Only show locally
                appendMessage(msg);
                Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();

                /*
                if (BluetoothConnectionService.isConnected()) {
                    BluetoothConnectionService.write(msg.getBytes(Charset.defaultCharset()));
                    appendMessage("Sent: " + msg);
                } else {
                    Toast.makeText(MainActivity.this, "Bluetooth not connected!", Toast.LENGTH_SHORT).show();
                }
                */
            }
        });

        Button removeBtn = findViewById(R.id.removeBtn);
        removeBtn.setOnClickListener(v -> arenaView.removeObstacle());

        Button editBtn = findViewById(R.id.editBtn);
        editBtn.setOnClickListener(v -> {
            arenaView.setEditMode(!arenaView.isEditMode());
        });

        Button saveBtn = findViewById(R.id.saveBtn);
        saveBtn.setOnClickListener(v -> {
            if (!BluetoothConnectionService.isConnected()) {
                Toast.makeText(MainActivity.this, "Bluetooth not connected!", Toast.LENGTH_SHORT).show();
                return;
            }

            String jsonMsg = buildArenaJson(); // Convert to string
            BluetoothConnectionService.write(jsonMsg.getBytes(Charset.defaultCharset()));
            Toast.makeText(MainActivity.this, "Arena JSON sent!", Toast.LENGTH_SHORT).show();
            appendMessage("Sent JSON: " + jsonMsg);
        });

        messageOutput = findViewById(R.id.messageOutput);
        messageScroll = findViewById(R.id.messageScroll);

        messageInput = findViewById(R.id.messageInput);
        sendBtn = findViewById(R.id.sendBtn);

        sendBtn.setOnClickListener(v -> sendMessage());
        messageInput.setOnEditorActionListener((v, actionId, event) -> {
            sendMessage();
            return true;
        });

        // Register BroadcastReceiver for incoming messages
        incomingMessageReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String msg = intent.getStringExtra("receivedMessage");
                if (msg != null) {
                    if (msg.startsWith("STATUS") && msg.endsWith("END")) {
                        String statusValue = msg.replace("STATUS", "")
                                .replace("END", "")
                                .trim();
                        updateStatus(statusValue);
                    } else if (msg.startsWith("TARGET")) {
                        arenaView.handleTargetMessage(msg);
                        appendMessage(msg);
                    } else if (msg.equals("REQUEST_ARENA")) { //need to check with rpi
                        if (!BluetoothConnectionService.isConnected()) {
                            Toast.makeText(MainActivity.this, "Bluetooth not connected!", Toast.LENGTH_SHORT).show();
                            return;
                        }

                        String arenaData = arenaView.getArenaDataString();
                        BluetoothConnectionService.write(arenaData.getBytes(Charset.defaultCharset()));
                        Toast.makeText(MainActivity.this, "Arena data sent!", Toast.LENGTH_SHORT).show();
                        //arenaView.handleTargetMessage(msg);
                        appendMessage(msg);
                    } else {
                        appendMessage("Received: " + msg.trim());
                    }
                }
            }
        };
        IntentFilter filter = new IntentFilter("incomingMessage");
        registerReceiver(incomingMessageReceiver, filter);

        // Start Bluetooth service if permission is granted
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) { // Android 12+
            boolean connectGranted = checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
            boolean scanGranted = checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED;

            if (!connectGranted || !scanGranted) {
                // Request both permissions at once
                requestPermissions(
                        new String[]{Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN},
                        1
                );
            } else {
                // Permissions granted, start service
                startBluetoothService();
            }
        } else {
            // Android <12, no runtime permission needed
            startBluetoothService();
        }

        ImageButton bluetoothBtn = findViewById(R.id.bluetoothBtn);
        bluetoothBtn.setOnClickListener(v -> {
            //show the bluetooth modal
            BluetoothModal dialog = new BluetoothModal();
            dialog.show(getSupportFragmentManager(), "BluetoothDialog");
        });
    }

    // To update status
    private void updateStatus(String newStatus) {
        runOnUiThread(() -> {
            statusText.setText(newStatus);
        });
    }

    // Method to send message over Bluetooth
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

    private void startBluetoothService() {
        new BluetoothConnectionService(this);
    }

    private void appendMessage(String msg) {
        String timestamp = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
        String fullMessage = "[" + timestamp + "] " + msg;

        // Determine color based on message type
        int color = msg.startsWith("Sent:") ? Color.BLUE : Color.GRAY;

        // Create a colored SpannableString
        SpannableString spannable = new SpannableString(fullMessage + "\n");
        spannable.setSpan(new ForegroundColorSpan(color), 0, fullMessage.length(), 0);

        // Append to TextView
        messageOutput.append(spannable);

        // Scroll to bottom
        messageScroll.post(() -> messageScroll.fullScroll(View.FOCUS_DOWN));
    }


    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 1) {
            boolean granted = true;
            for (int result : grantResults) {
                if (result != PackageManager.PERMISSION_GRANTED) {
                    granted = false;
                    break;
                }
            }
            if (granted) {
                startBluetoothService();
            } else {
                Toast.makeText(this, "Bluetooth permissions are required", Toast.LENGTH_SHORT).show();
            }
        }
    }


    @Override
    protected void onDestroy() {
        super.onDestroy();
        unregisterReceiver(incomingMessageReceiver);
    }

    private String mapFaceToSide(String faceDirection) {
        switch (faceDirection) {
            case "UP": return "N";
            case "DOWN": return "S";
            case "LEFT": return "W";
            case "RIGHT": return "E";
            default: return "N"; // fallback
        }
    }

    private String buildArenaJson() {
        try {
            JSONObject root = new JSONObject();

            // Robot start position (convert grid to cm: x*10, y*10)
            JSONObject start = new JSONObject();
            start.put("x", arenaView.getCarX() * 10);
            start.put("y", arenaView.getCarY() * 10);
            start.put("theta", arenaView.getCarTheta());
            root.put("start", start);

            // Obstacles
            JSONArray obstaclesArr = new JSONArray();
            for (SquareCell cell : arenaView.getAllObstacleCells()) {
                JSONObject obs = new JSONObject();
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

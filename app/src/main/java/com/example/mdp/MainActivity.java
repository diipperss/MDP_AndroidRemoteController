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
import android.view.Gravity;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.nio.charset.Charset;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import androidx.appcompat.app.AppCompatActivity;

import com.example.mdp.ui.bluetooth.BluetoothConnectionService;
import com.example.mdp.ui.bluetooth.BluetoothModal;

public class MainActivity extends AppCompatActivity {

    private static final int GRID_SIZE = 15; // 15x15 grid
    private ArenaView arenaView;
    private TextView positionText;

    private TextView messageOutput;
    private BroadcastReceiver incomingMessageReceiver;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        arenaView = findViewById(R.id.arenaView);
        positionText = findViewById(R.id.positionText);

        arenaView.setOnCarMoveListener((x, y) -> {
            positionText.setText(x + "," + y);
        });

        // Controls
        ImageButton upBtn = findViewById(R.id.upBtn);
        ImageButton downBtn = findViewById(R.id.downBtn);
        ImageButton leftBtn = findViewById(R.id.leftBtn);
        ImageButton rightBtn = findViewById(R.id.rightBtn);

        upBtn.setOnClickListener(v -> arenaView.moveCar("UP"));
        downBtn.setOnClickListener(v -> arenaView.moveCar("DOWN"));
        leftBtn.setOnClickListener(v -> arenaView.moveCar("LEFT"));
        rightBtn.setOnClickListener(v -> arenaView.moveCar("RIGHT"));

        //arena buttons
        Button clearBtn = findViewById(R.id.clearBtn);
        clearBtn.setOnClickListener(v -> arenaView.clearArena());

        Button addBtn = findViewById(R.id.addBtn);
        addBtn.setOnClickListener(v -> arenaView.addObstacle());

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

            String arenaData = arenaView.getArenaDataString();
            BluetoothConnectionService.write(arenaData.getBytes(Charset.defaultCharset()));
            Toast.makeText(MainActivity.this, "Arena data sent!", Toast.LENGTH_SHORT).show();
        });



        messageOutput = findViewById(R.id.messageOutput);

        // Register BroadcastReceiver for incoming messages
        incomingMessageReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String msg = intent.getStringExtra("receivedMessage");
                if (msg != null) {
                    if (msg.startsWith("TARGET")) {
                        arenaView.handleTargetMessage(msg); // instantly updates the obstacle
                        appendMessage(msg);
                    } else {
                        appendMessage(msg);
                    }
                }
            }
        };
        IntentFilter filter = new IntentFilter("incomingMessage");
        registerReceiver(incomingMessageReceiver, filter);

        // Start Bluetooth service if permission is granted
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) { // Android 12+
            if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, 1);
            } else {
                // Permission granted, start service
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

    private void startBluetoothService() {
        new BluetoothConnectionService(this);
    }

    private void appendMessage(String msg) {
        String timestamp = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
        String previous = messageOutput.getText().toString();
        messageOutput.setText(previous + "\n[" + timestamp + "] " + msg);

        // Scroll to bottom
        messageOutput.post(() -> {
            final int scrollAmount = messageOutput.getLayout().getLineTop(messageOutput.getLineCount()) - messageOutput.getHeight();
            if (scrollAmount > 0)
                messageOutput.scrollTo(0, scrollAmount);
            else
                messageOutput.scrollTo(0, 0);
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 1 && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startBluetoothService();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        unregisterReceiver(incomingMessageReceiver);
    }


}

package com.example.mdp.ui.bluetooth;

import android.Manifest;
import android.app.Dialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresPermission;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;

import com.example.mdp.R;

import java.util.ArrayList;

public class BluetoothModal extends DialogFragment {

    private static final String TAG = "Debugging Tag";

    private int selectedPosition = -1;
    private BluetoothAdapter bluetoothAdapter;
    private ArrayAdapter<String> deviceAdapter;
    private ArrayList<String> deviceList;
    private BroadcastReceiver discoveryReceiver;
    private BroadcastReceiver statusReceiver;

    private BluetoothDevice selectedDevice;
    private TextView statusText;
    private Button connectBtn;      // single button: Connect OR Disconnect
    private Button searchBtn;

    // Live state updates from the service (internal app broadcast)
    private final BroadcastReceiver stateReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            boolean connected = i.getBooleanExtra("connected", false);
            updateUiForState(connected, /*connecting*/ false);
        }
    };

    @Override public void onStart() {
        super.onStart();
        IntentFilter f = new IntentFilter(BluetoothConnectionService.ACTION_CONNECTION_STATE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requireContext().registerReceiver(stateReceiver, f, Context.RECEIVER_NOT_EXPORTED);
        } else {
            requireContext().registerReceiver(stateReceiver, f);
        }
    }

    @Override public void onStop() {
        super.onStop();
        try { requireContext().unregisterReceiver(stateReceiver); } catch (IllegalArgumentException ignored) {}
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_SCAN)
    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        View view = LayoutInflater.from(requireContext()).inflate(R.layout.bluetooth_modal, null);

        ListView recentDevicesList = view.findViewById(R.id.recent_devices_list);
        searchBtn  = view.findViewById(R.id.btn_search);
        connectBtn = view.findViewById(R.id.btn_connect);
        statusText = view.findViewById(R.id.statusTextView);

        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
        deviceList = new ArrayList<>();

        // Highlight selected device
        deviceAdapter = new ArrayAdapter<String>(requireContext(),
                android.R.layout.simple_list_item_1, deviceList) {
            @NonNull @Override
            public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
                View row = super.getView(position, convertView, parent);
                row.setBackgroundColor(position == selectedPosition ? 0xFFB0B0B0 : 0x00000000);
                return row;
            }
        };
        recentDevicesList.setAdapter(deviceAdapter);

        recentDevicesList.setOnItemClickListener((parent, v1, position, id) -> {
            selectedPosition = position;
            deviceAdapter.notifyDataSetChanged();
            String info = deviceList.get(position);               // "Name (MAC)"
            String mac  = info.substring(info.indexOf('(')+1, info.indexOf(')'));
            selectedDevice = bluetoothAdapter.getRemoteDevice(mac);
        });

        // Discovered devices
        discoveryReceiver = new BroadcastReceiver() {
            @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
            @Override public void onReceive(Context context, Intent intent) {
                if (BluetoothDevice.ACTION_FOUND.equals(intent.getAction())) {
                    BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                    if (device != null) {
                        String name = device.getName() != null ? device.getName() : "Unknown";
                        String deviceInfo = name + " (" + device.getAddress() + ")";
                        if (!deviceList.contains(deviceInfo)) {
                            deviceList.add(deviceInfo);
                            deviceAdapter.notifyDataSetChanged();
                        }
                    }
                }
            }
        };

        // Status (your existing app-local broadcast)
        statusReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                String status = intent.getStringExtra("Status");
                Log.d(TAG, "ConnectionStatus: " + status);
                switch (status) {
                    case "searching":
                        setStatus("Searching...", "#D45769");
                        break;
                    case "connecting":
                        setStatus("Connecting...", "#E69D45");
                        updateUiForState(false, /*connecting*/ true);
                        break;
                    case "connected":
                        String name = intent.getStringExtra("DeviceName");
                        setStatus("Connected to " + name, "#5D6E1E");
                        updateUiForState(true, /*connecting*/ false);
                        break;
                    case "failed":
                        setStatus("Failed to connect", "#FF0000");
                        updateUiForState(false, /*connecting*/ false);
                        break;
                    case "disconnected":
                        setStatus("Disconnected", "#FF0000");
                        updateUiForState(false, /*connecting*/ false);
                        break;
                }
            }
        };
        IntentFilter statusFilter = new IntentFilter("ConnectionStatus");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requireContext().registerReceiver(statusReceiver, statusFilter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            requireContext().registerReceiver(statusReceiver, statusFilter);
        }

        // Initial paint: honor existing connection when modal opens
        updateUiForState(BluetoothConnectionService.isConnected(), /*connecting*/ false);

        // Make device discoverable
        makeDiscoverable();

        // Search
        searchBtn.setOnClickListener(v -> startDiscovery(statusText));

        // Single button behavior: Connect OR Disconnect
        connectBtn.setOnClickListener(v -> {
            if (BluetoothConnectionService.isConnected()) {
                // DISCONNECT
                BluetoothConnectionService.disconnect();
                Toast.makeText(requireContext(), "Disconnected", Toast.LENGTH_SHORT).show();
                // keep the modal open, button stays as "Connect"
            } else {
                // CONNECT
                if (selectedDevice == null) {
                    Toast.makeText(requireContext(), "Select a device first!", Toast.LENGTH_SHORT).show();
                    return;
                }
                setStatus("Connecting...", "#E69D45");
                updateUiForState(false, /*connecting*/ true);

                // let MainActivity/service handle state + broadcasts
                BluetoothConnectionService service = new BluetoothConnectionService(requireContext());

                Intent connectingIntent = new Intent("ConnectionStatus");
                connectingIntent.putExtra("Status", "connecting");
                connectingIntent.setPackage(requireContext().getPackageName());
                requireContext().sendBroadcast(connectingIntent);

                service.connectToDevice(selectedDevice);
            }
        });

        return new AlertDialog.Builder(requireContext())
                .setView(view)
                .setCancelable(true)
                .create();
    }

    // --- Helpers ---
    private void setStatus(String text, String colorHex) {
        statusText.setText(text);
        statusText.setTextColor(Color.parseColor(colorHex));
    }

    private void updateUiForState(boolean connected, boolean connecting) {
        // Button text/enable
        if (connecting) {
            connectBtn.setText("Connecting…");
            connectBtn.setEnabled(false);
        } else {
            connectBtn.setText(connected ? "Disconnect" : "Connect");
            connectBtn.setEnabled(true);
        }

        // Status text (if not in the middle of a "Connecting…" message)
        if (!connecting) {
            String name = BluetoothConnectionService.getConnectedDeviceName();
            if (connected) {
                setStatus("Connected to " + (name != null ? name : "device"), "#5D6E1E");
            } else {
                setStatus("Disconnected", "#FF0000");
            }
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_SCAN)
    private void makeDiscoverable() {
        if (bluetoothAdapter.getScanMode() != BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE) {
            Intent discoverable = new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);
            discoverable.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 0);
            startActivity(discoverable);
        }
    }

    private void startDiscovery(TextView statusText) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (requireContext().checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED ||
                    requireContext().checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED ||
                    requireContext().checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[] {
                        Manifest.permission.BLUETOOTH_SCAN,
                        Manifest.permission.BLUETOOTH_CONNECT,
                        Manifest.permission.ACCESS_FINE_LOCATION
                }, 100);
                return;
            }
        }

        if (!bluetoothAdapter.isEnabled()) bluetoothAdapter.enable();
        if (bluetoothAdapter.isDiscovering()) bluetoothAdapter.cancelDiscovery();

        deviceList.clear();
        deviceAdapter.notifyDataSetChanged();

        setStatus("Searching...", "#D45769");

        IntentFilter found = new IntentFilter(BluetoothDevice.ACTION_FOUND);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requireContext().registerReceiver(discoveryReceiver, found, Context.RECEIVER_EXPORTED);
        } else {
            requireContext().registerReceiver(discoveryReceiver, found);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                requireContext().checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
            Log.e(TAG, "Missing BLUETOOTH_SCAN permission, cannot start discovery");
            return;
        }
        bluetoothAdapter.startDiscovery();
    }

    @Override public void onDestroy() {
        super.onDestroy();
        try { requireContext().unregisterReceiver(discoveryReceiver); } catch (Exception ignored) {}
        try { requireContext().unregisterReceiver(statusReceiver); } catch (Exception ignored) {}
    }
}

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
import java.util.UUID;

public class BluetoothModal extends DialogFragment {

    private static final String TAG = "Debugging Tag";
    private int selectedPosition = -1; // -1 means no device selected
    private BluetoothAdapter bluetoothAdapter;
    private ArrayAdapter<String> deviceAdapter;
    private ArrayList<String> deviceList;
    private BroadcastReceiver discoveryReceiver;
    private BroadcastReceiver statusReceiver;
    private BluetoothDevice selectedDevice;

    @RequiresPermission(Manifest.permission.BLUETOOTH_SCAN)
    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        LayoutInflater inflater = requireActivity().getLayoutInflater();
        View view = inflater.inflate(R.layout.bluetooth_modal, null);

        ListView recentDevicesList = view.findViewById(R.id.recent_devices_list);
        Button searchBtn = view.findViewById(R.id.btn_search);
        Button connectBtn = view.findViewById(R.id.btn_connect);
        TextView statusText = view.findViewById(R.id.statusTextView);

        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
        deviceList = new ArrayList<>();

        //highlight selected device in grey
        deviceAdapter = new ArrayAdapter<String>(requireContext(),
                android.R.layout.simple_list_item_1, deviceList) {
            @NonNull
            @Override
            public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
                View view = super.getView(position, convertView, parent);
                if (position == selectedPosition) {
                    view.setBackgroundColor(0xFFB0B0B0); // grey
                } else {
                    view.setBackgroundColor(0x00000000); // transparent
                }
                return view;
            }
        };
        recentDevicesList.setAdapter(deviceAdapter);

        recentDevicesList.setOnItemClickListener((parent, view1, position, id) -> {
            selectedPosition = position; // highlight selected
            deviceAdapter.notifyDataSetChanged();

            // Extract the device info string
            String info = deviceList.get(position); // "DeviceName (MAC)"
            String mac = info.substring(info.indexOf('(') + 1, info.indexOf(')'));

            // Find the BluetoothDevice by MAC address
            selectedDevice = bluetoothAdapter.getRemoteDevice(mac);
        });


        // BroadcastReceiver for discovered devices
        discoveryReceiver = new BroadcastReceiver() {
            @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
            @Override
            public void onReceive(Context context, Intent intent) {
                String action = intent.getAction();
                if (BluetoothDevice.ACTION_FOUND.equals(action)) {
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

        // Status Receiver
        statusReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String status = intent.getStringExtra("Status");
                Log.e(TAG, "statustextreceived " + status);
                switch (status) {
                    case "searching":
                        statusText.setText("Searching...");
                        statusText.setTextColor(Color.parseColor("#D45769"));
                        break;
                    case "connected":
                        String deviceName = intent.getStringExtra("DeviceName");
                        statusText.setText("Connected to " + deviceName);
                        statusText.setTextColor(Color.parseColor("#5D6E1E"));
                        break;
                    case "connecting":
                        statusText.setText("Connecting...");
                        statusText.setTextColor(Color.parseColor("#E69D45"));
                        break;
                    case "failed":
                        statusText.setText("Failed to connect");
                        statusText.setTextColor(Color.RED);
                        break;
                    case "disconnected":   // treat both as red
                        statusText.setText("Disconnected");
                        statusText.setTextColor(Color.RED);
                        break;
                }
            }
        };

        IntentFilter statusFilter = new IntentFilter("ConnectionStatus");
        requireContext().registerReceiver(statusReceiver, statusFilter);

        // Show current connection status
        if (BluetoothConnectionService.isConnected()) {
            String deviceName = BluetoothConnectionService.getConnectedDeviceName();
            if (deviceName != null) {
                statusText.setText("Connected to " + deviceName);
            } else {
                statusText.setText("Connected");
            }
            statusText.setTextColor(Color.parseColor("#5D6E1E"));
        } else {
            statusText.setText("Disconnected");
            statusText.setTextColor(Color.RED);
        }

        // Make device discoverable
        makeDiscoverable();

        // Button handlers

        // Search Button
        searchBtn.setOnClickListener(v -> startDiscovery(statusText));

        //connect button
        connectBtn.setOnClickListener(v -> {
            if (selectedDevice == null) {
                Toast.makeText(requireContext(), "Select a device first!", Toast.LENGTH_SHORT).show();
                return;
            }

            // Update status
            statusText.setText("Connecting...");
            statusText.setTextColor(Color.parseColor("#E69D45"));


            // Start connection
            BluetoothConnectionService service = new BluetoothConnectionService(requireContext());

            // Broadcast connecting before starting
            Intent connectingIntent = new Intent("ConnectionStatus");
            connectingIntent.putExtra("Status", "connecting");
            connectingIntent.setPackage(requireContext().getPackageName());
            requireContext().sendBroadcast(connectingIntent);

            //service.startClientThread(selectedDevice, UUID.fromString("00001101-0000-1000-8000-00805F9B34FB"));

            // Start client connection to the selected Pi device
            service.connectToDevice(selectedDevice);
        });


        // Build dialog
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
        builder.setView(view);
        builder.setCancelable(true);

        return builder.create();
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_SCAN)
    private void makeDiscoverable() {
        if (bluetoothAdapter.getScanMode() != BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE) {
            Intent discoverableIntent = new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);
            discoverableIntent.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 0); // always discoverable
            startActivity(discoverableIntent);
        }
    }
    private void startDiscovery(TextView statusText) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (requireContext().checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED ||
                    requireContext().checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED ||
                    requireContext().checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{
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

        statusText.setText("Searching...");
        statusText.setTextColor(Color.parseColor("#D45769"));


        requireContext().registerReceiver(discoveryReceiver, new IntentFilter(BluetoothDevice.ACTION_FOUND));

        // Add permission guard right before starting discovery
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                requireContext().checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
            Log.e(TAG, "Missing BLUETOOTH_SCAN permission, cannot start discovery");
            return;
        }

        bluetoothAdapter.startDiscovery();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        try { requireContext().unregisterReceiver(discoveryReceiver); } catch (IllegalArgumentException ignored) {}
        try { requireContext().unregisterReceiver(statusReceiver); } catch (IllegalArgumentException ignored) {}
    }
}

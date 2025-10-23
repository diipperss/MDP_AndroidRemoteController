package com.example.mdp.ui.bluetooth;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.ProgressDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothServerSocket;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.util.Log;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.UUID;

public class BluetoothConnectionService {
    private static final String TAG = "BluetoothService";
    private static final String APP_NAME = "mdp";
    private static final UUID MY_UUID =
            UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    // ---- Public state/broadcast ----
    public static final String ACTION_CONNECTION_STATE = "bt-connection-state";
    public static boolean BluetoothConnectionStatus = false;

    // ---- Contexts ----
    private final Context mContext;             // instance context
    private static Context appContext;          // application context for static methods

    // ---- BT ----
    private final BluetoothAdapter mBluetoothAdapter;
    private AcceptThread mInsecureAcceptThread;
    private ConnectThread mConnectThread;
    private static ConnectedThread mConnectedThread;
    private static BluetoothDevice mmDevice;
    private UUID deviceUUID;
    private ProgressDialog mProgressDialog;

    // ---------------- Lifecycle ----------------
    public BluetoothConnectionService(Context context) {
        this.mContext = context;
        appContext = context.getApplicationContext();
        mBluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
    }

    public void connectToDevice(BluetoothDevice device) {
        if (device == null) return;
        startClientThread(device, MY_UUID);
    }

    public synchronized void startAcceptThread() {
        if (mConnectThread != null) {
            mConnectThread.cancel();
            mConnectThread = null;
        }
        if (mInsecureAcceptThread == null) {
            mInsecureAcceptThread = new AcceptThread();
            mInsecureAcceptThread.start();
        }
    }

    public void startClientThread(BluetoothDevice device, UUID uuid) {
        mProgressDialog = ProgressDialog.show(mContext,
                "Connecting Bluetooth", "Please Wait...", true);
        mConnectThread = new ConnectThread(device, uuid);
        mConnectThread.start();
    }

    public static void disconnect() {
        try {
            if (mConnectedThread != null) {
                mConnectedThread.cancel();  // closes socket
                mConnectedThread = null;
            }
        } catch (SecurityException ignored) {}
        BluetoothConnectionStatus = false;
        broadcastState(false);
    }

    public static boolean isConnected() {
        return BluetoothConnectionStatus && mConnectedThread != null;
    }

    public static void write(byte[] out) {
        if (mConnectedThread != null) mConnectedThread.write(out);
    }

    public static String getConnectedDeviceName() {
        if (mmDevice == null) return null;
        return safeDeviceNameStatic(mmDevice);
    }

    // ---------------- Permission helpers ----------------
    private boolean hasBluetoothConnectPermission() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            return mContext.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    private static boolean hasBluetoothConnectPermissionStatic() {
        if (appContext == null) return false;
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            return appContext.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    private String safeDeviceName(BluetoothDevice d) {
        if (d == null) return null;
        if (!hasBluetoothConnectPermission()) {
            return d.getAddress(); // fallback
        }
        try { return d.getName(); } catch (SecurityException e) { return d.getAddress(); }
    }

    private static String safeDeviceNameStatic(BluetoothDevice d) {
        if (d == null) return null;
        if (!hasBluetoothConnectPermissionStatic()) {
            return d.getAddress();
        }
        try { return d.getName(); } catch (SecurityException e) { return d.getAddress(); }
    }

    private static void broadcastState(boolean isConnected) {
        if (appContext == null) return;
        Intent i = new Intent(ACTION_CONNECTION_STATE);
        i.putExtra("connected", isConnected);
        appContext.sendBroadcast(i);
    }

    // ---------------- Accept (server) ----------------
    private class AcceptThread extends Thread {
        private final BluetoothServerSocket serverSocket;

        @SuppressLint("MissingPermission")
        public AcceptThread() {
            BluetoothServerSocket tmp = null;
            if (!hasBluetoothConnectPermission()) {
                Log.e(TAG, "No BLUETOOTH_CONNECT permission!");
                serverSocket = null;
                return;
            }
            try {
                tmp = mBluetoothAdapter
                        .listenUsingInsecureRfcommWithServiceRecord(APP_NAME, MY_UUID);
                Log.d(TAG, "Accept Thread: Server started with UUID: " + MY_UUID);
            } catch (IOException e) {
                Log.e(TAG, "Accept Thread: IOException: " + e.getMessage());
            }
            serverSocket = tmp;
        }

        @SuppressLint("MissingPermission")
        public void run() {
            if (serverSocket == null) return;
            BluetoothSocket socket = null;
            try {
                Log.d(TAG, "AcceptThread: waiting for connection...");
                socket = serverSocket.accept();
            } catch (IOException | SecurityException e) {
                Log.e(TAG, "AcceptThread: Exception: " + e.getMessage());
            }
            if (socket != null) {
                connected(socket, socket.getRemoteDevice());
            }
            Log.d(TAG, "AcceptThread ended.");
        }

        public void cancel() {
            try { if (serverSocket != null) serverSocket.close(); }
            catch (IOException e) { Log.e(TAG, "AcceptThread: close failed: " + e.getMessage()); }
        }
    }

    // ---------------- Connect (client) ----------------
    private class ConnectThread extends Thread {
        private BluetoothSocket mmSocket;

        public ConnectThread(BluetoothDevice device, UUID uuid) {
            mmDevice = device;
            deviceUUID = uuid;
        }

        @SuppressLint("MissingPermission")
        public void run() {
            if (!hasBluetoothConnectPermission()) {
                Log.e(TAG, "No BLUETOOTH_CONNECT permission!");
                return;
            }
            BluetoothSocket tmp = null;
            try {
                tmp = mmDevice.createRfcommSocketToServiceRecord(deviceUUID);
            } catch (IOException | SecurityException e) {
                Log.e(TAG, "ConnectThread: Cannot create socket: " + e.getMessage());
            }
            mmSocket = tmp;

            try {
                if (mmSocket != null) {
                    mmSocket.connect();
                    connected(mmSocket, mmDevice);

                    Intent connectionStatus = new Intent("ConnectionStatus");
                    connectionStatus.putExtra("Status", "connected");
                    connectionStatus.setPackage(mContext.getPackageName());
                    mContext.sendBroadcast(connectionStatus);
                }
            } catch (IOException | SecurityException e) {
                Log.e(TAG, "ConnectThread: connection failed: " + e.getMessage());
                try { if (mmSocket != null) mmSocket.close(); } catch (IOException ignored) {}

                Intent connectionStatus = new Intent("ConnectionStatus");
                connectionStatus.putExtra("Status", "failed");
                connectionStatus.setPackage(mContext.getPackageName());
                mContext.sendBroadcast(connectionStatus);

                BluetoothConnectionStatus = false;
                broadcastState(false);
            }

            if (mProgressDialog != null) {
                try { mProgressDialog.dismiss(); } catch (Exception ignored) {}
            }
        }

        public void cancel() {
            try { if (mmSocket != null) mmSocket.close(); }
            catch (IOException e) { Log.e(TAG, "ConnectThread: close failed: " + e.getMessage()); }
        }
    }

    // ---------------- Connected data thread ----------------
    private class ConnectedThread extends Thread {
        private final BluetoothSocket mSocket;
        private final InputStream inStream;
        private final OutputStream outStream;

        public ConnectedThread(BluetoothSocket socket) {
            mSocket = socket;
            InputStream tmpIn = null;
            OutputStream tmpOut = null;
            try {
                tmpIn = socket.getInputStream();
                tmpOut = socket.getOutputStream();
            } catch (IOException | SecurityException e) {
                Log.e(TAG, "ConnectedThread: get streams: " + e.getMessage());
            }
            inStream = tmpIn;
            outStream = tmpOut;
        }

        public void run() {
            byte[] buffer = new byte[1024];
            int bytes;
            while (true) {
                try {
                    if (inStream != null) {
                        bytes = inStream.read(buffer);
                        String incomingMessage = new String(buffer, 0, bytes);
                        Log.d(TAG, "InputStream: " + incomingMessage);

                        Intent incoming = new Intent("incomingMessage");
                        incoming.putExtra("receivedMessage", incomingMessage);
                        incoming.setPackage(mContext.getPackageName());
                        mContext.sendBroadcast(incoming);
                    }
                } catch (IOException | SecurityException e) {
                    Log.e(TAG, "ConnectedThread: read failed: " + e.getMessage());

                    Intent fail = new Intent("ConnectionStatus");
                    fail.putExtra("Status", "failed");
                    if (mmDevice != null) fail.putExtra("DeviceName", safeDeviceName(mmDevice));
                    fail.setPackage(mContext.getPackageName());
                    mContext.sendBroadcast(fail);

                    BluetoothConnectionStatus = false;
                    broadcastState(false);

                    startAcceptThread(); // optional auto-reconnect
                    break;
                }
            }
        }

        public void write(byte[] bytes) {
            try { if (outStream != null) outStream.write(bytes); }
            catch (IOException | SecurityException e) {
                Log.e(TAG, "ConnectedThread: write failed: " + e.getMessage());
            }
        }

        public void cancel() {
            try { if (mSocket != null) mSocket.close(); }
            catch (IOException e) { Log.e(TAG, "ConnectedThread: cancel failed: " + e.getMessage()); }
        }
    }

    // ---------------- Connection established ----------------
    @SuppressLint("MissingPermission")
    private void connected(BluetoothSocket socket, BluetoothDevice device) {
        mmDevice = device;

        if (mInsecureAcceptThread != null) {
            mInsecureAcceptThread.cancel();
            mInsecureAcceptThread = null;
        }

        mConnectedThread = new ConnectedThread(socket);
        mConnectedThread.start();

        BluetoothConnectionStatus = true;
        broadcastState(true);

        Intent connectionStatus = new Intent("ConnectionStatus");
        connectionStatus.putExtra("Status", "connected");
        connectionStatus.putExtra("DeviceName", safeDeviceName(mmDevice));
        connectionStatus.setPackage(mContext.getPackageName());
        mContext.sendBroadcast(connectionStatus);

        Log.d(TAG, "ConnectedThread started and broadcast sent.");
    }
}

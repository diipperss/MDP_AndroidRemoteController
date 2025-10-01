package com.example.mdp.ui.bluetooth;

import android.Manifest;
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
import java.nio.charset.Charset;
import java.util.UUID;

public class BluetoothConnectionService {
    private static final String TAG = "BluetoothService";
    private static final String APP_NAME = "mdp";
    private static final UUID MY_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    private final BluetoothAdapter mBluetoothAdapter;
    private final Context mContext;

    private AcceptThread mInsecureAcceptThread;
    private ConnectThread mConnectThread;
    private static BluetoothDevice mmDevice;
    private UUID deviceUUID;
    private ProgressDialog mProgressDialog;
    private static ConnectedThread mConnectedThread;

    public static boolean BluetoothConnectionStatus = false;

    public BluetoothConnectionService(Context context) {
        this.mBluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
        this.mContext = context;
        //startAcceptThread();

    }
    public void connectToDevice(BluetoothDevice device) {
        if (device == null) return;
        startClientThread(device, UUID.fromString("00001101-0000-1000-8000-00805F9B34FB"));
    }


    // ===================== Permission Check =====================
    private boolean hasBluetoothConnectPermission() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            return mContext.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true; // pre-Android 12, automatically granted
    }

    private boolean hasBluetoothScanPermission() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            return mContext.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true; // pre-Android 12, automatically granted
    }

    // ===================== Accept Thread (Server) =====================
    private class AcceptThread extends Thread {
        private final BluetoothServerSocket serverSocket;

        public AcceptThread() {
            BluetoothServerSocket tmp = null;
            if (!hasBluetoothConnectPermission()) {
                Log.e(TAG, "No BLUETOOTH_CONNECT permission!");
                serverSocket = null;
                return;
            }
            try {
                tmp = mBluetoothAdapter.listenUsingInsecureRfcommWithServiceRecord(APP_NAME, MY_UUID);
                Log.d(TAG, "Accept Thread: Server started with UUID: " + MY_UUID);
            } catch (IOException e) {
                Log.e(TAG, "Accept Thread: IOException: " + e.getMessage());
            }
            serverSocket = tmp;
        }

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
            try {
                if (serverSocket != null) serverSocket.close();
            } catch (IOException e) {
                Log.e(TAG, "AcceptThread: failed to close server socket: " + e.getMessage());
            }
        }
    }

    // ===================== Connect Thread (Client) =====================
    private class ConnectThread extends Thread {
        private BluetoothSocket mmSocket;

        public ConnectThread(BluetoothDevice device, UUID uuid) {
            mmDevice = device;
            deviceUUID = uuid;
        }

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
                try {
                    if (mmSocket != null) mmSocket.close();
                } catch (IOException ignored) {}

                Intent connectionStatus = new Intent("ConnectionStatus");
                connectionStatus.putExtra("Status", "failed");
                connectionStatus.setPackage(mContext.getPackageName());
                mContext.sendBroadcast(connectionStatus);
            }

            if (mProgressDialog != null) {
                try { mProgressDialog.dismiss(); } catch (Exception ignored) {}
            }
        }

        public void cancel() {
            try {
                if (mmSocket != null) mmSocket.close();
            } catch (IOException e) {
                Log.e(TAG, "ConnectThread: Failed to close socket: " + e.getMessage());
            }
        }
    }

    // ===================== Connected Thread =====================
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
                Log.e(TAG, "ConnectedThread: Error getting streams: " + e.getMessage());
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

                        Intent incomingMessageIntent = new Intent("incomingMessage");
                        incomingMessageIntent.putExtra("receivedMessage", incomingMessage);
                        incomingMessageIntent.setPackage(mContext.getPackageName());
                        mContext.sendBroadcast(incomingMessageIntent);
                    }
                } catch (IOException | SecurityException e) {
                    Log.e(TAG, "ConnectedThread: Read failed: " + e.getMessage());

                    Intent failIntent = new Intent("ConnectionStatus");
                    failIntent.putExtra("Status", "failed");
                    if (mmDevice != null) failIntent.putExtra("DeviceName", mmDevice.getName());
                    failIntent.setPackage(mContext.getPackageName());
                    mContext.sendBroadcast(failIntent);

                    BluetoothConnectionStatus = false;

                    // Try to auto-reconnect
                    startAcceptThread();
                    break;
                }
            }
        }

        public void write(byte[] bytes) {
            try {
                if (outStream != null) outStream.write(bytes);
            } catch (IOException | SecurityException e) {
                Log.e(TAG, "ConnectedThread: Write failed: " + e.getMessage());
            }
        }

        public void cancel() {
            try {
                if (mSocket != null) mSocket.close();
            } catch (IOException e) {
                Log.e(TAG, "ConnectedThread: Cancel failed: " + e.getMessage());
            }
        }
    }

    // ===================== Service Methods =====================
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
        mProgressDialog = ProgressDialog.show(mContext, "Connecting Bluetooth", "Please Wait...", true);
        mConnectThread = new ConnectThread(device, uuid);
        mConnectThread.start();
    }

    private void connected(BluetoothSocket socket, BluetoothDevice device) {
        mmDevice = device;

        if (mInsecureAcceptThread != null) {
            mInsecureAcceptThread.cancel();
            mInsecureAcceptThread = null;
        }

        mConnectedThread = new ConnectedThread(socket);
        mConnectedThread.start();

        BluetoothConnectionStatus = true;

        Intent connectionStatus = new Intent("ConnectionStatus");
        connectionStatus.putExtra("Status", "connected");
        connectionStatus.putExtra("DeviceName", mmDevice.getName());
        connectionStatus.setPackage(mContext.getPackageName());
        mContext.sendBroadcast(connectionStatus);

        Log.d(TAG, "ConnectedThread started and broadcast sent.");
    }

    public static void write(byte[] out) {
        if (mConnectedThread != null) mConnectedThread.write(out);
    }

    public static boolean isConnected() {
        return BluetoothConnectionStatus && mConnectedThread != null;
    }

    public static String getConnectedDeviceName() {
        if (mConnectedThread != null && mmDevice != null) {
            return mmDevice.getName() != null ? mmDevice.getName() : mmDevice.getAddress();
        }
        return null;
    }
}

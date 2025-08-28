package com.example.mdp.ui.bluetooth;

import android.Manifest;
import android.app.ProgressDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothServerSocket;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.util.Log;
import android.widget.TextView;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.UUID;

import android.annotation.SuppressLint;

import androidx.annotation.RequiresPermission;

public class BluetoothConnectionService {
    private static final String TAG = "Debugging Tag";
    private static final String appName = "mdp";
    private static final UUID MY_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    private final BluetoothAdapter mBluetoothAdapter;
    Context mContext;

    private AcceptThread mInsecureAcceptThread;

    private ConnectThread mConnectThread;
    private static BluetoothDevice mmDevice;
    private UUID deviceUUID;
    ProgressDialog mProgressDialog;
    Intent connectionStatus;

    public static boolean BluetoothConnectionStatus = false;
    private static ConnectedThread mConnectedThread;

    public BluetoothConnectionService(Context context) {
        this.mBluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
        this.mContext = context;
        startAcceptThread();
    }


    //This thread will be running while listening for an incoming connection. Behaves like a
    //server-side client. Runs until connection is accepted or cancelled.
    private class AcceptThread extends Thread {
        private final BluetoothServerSocket ServerSocket;

        @SuppressLint("MissingPermission")
        public AcceptThread() {
            BluetoothServerSocket tmp = null;

            try {
                tmp = mBluetoothAdapter.listenUsingInsecureRfcommWithServiceRecord(appName, MY_UUID);
                Log.d(TAG, "Accept Thread: Setting up Server using: " + MY_UUID);
            } catch (IOException e) {
                Log.e(TAG, "Accept Thread: IOException: " + e.getMessage());
            }
            ServerSocket = tmp;
        }

        @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
        public void run() {
            Log.d(TAG, "run: AcceptThread Running. ");
            BluetoothSocket socket = null;
            try {
                Log.d(TAG, "run: RFCOM server socket start here...");
                socket = ServerSocket.accept();
            } catch (IOException e) {
                Log.e(TAG, "run: IOException: " + e.getMessage());
            }
            if (socket != null) {
                connected(socket, socket.getRemoteDevice());
            }
            Log.i(TAG, "AcceptThread ended");
        }

        public void cancel() {
            Log.d(TAG, "cancel: Cancelling AcceptThread");
            try {
                ServerSocket.close();
            } catch (IOException e) {
                Log.e(TAG, "AcceptThread: failed to close server socket " + e.getMessage());
            }
        }
    }

    // Client-side thread: initiates connection
    private class ConnectThread extends Thread {
        private BluetoothSocket mmSocket;

        public ConnectThread(BluetoothDevice device, UUID uuid) {
            Log.d(TAG, "ConnectThread: started.");
            mmDevice = device;
            deviceUUID = uuid;
        }

        @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
        public void run() {
            BluetoothSocket tmp = null;
            Log.d(TAG, "RUN: mConnectThread");
            try {
                Log.d(TAG, "ConnectThread: Trying to create InsecureRfcommSocket using UUID: " + MY_UUID);
                tmp = mmDevice.createRfcommSocketToServiceRecord(deviceUUID);
            } catch (IOException e) {
                Log.e(TAG, "ConnectThread: Could not create InsecureRfcommSocket " + e.getMessage());
            }
            mmSocket = tmp;

            try {
                mmSocket.connect();
                Log.d(TAG, "RUN: ConnectThread connected.");
                connected(mmSocket, mmDevice);
                // Broadcast success
                Intent connectionStatus = new Intent("ConnectionStatus");
                connectionStatus.putExtra("Status", "connected");
                connectionStatus.setPackage(mContext.getPackageName());
                mContext.sendBroadcast(connectionStatus);

            } catch (IOException e) {
                Log.e(TAG, "ConnectThread: connection failed " + e.getMessage());

                try {
                    mmSocket.close();
                } catch (IOException ignored) {
                    //notify ui of failure
                }

                // Broadcast failed connection
                Intent connectionStatus = new Intent("ConnectionStatus");
                connectionStatus.putExtra("Status", "failed");
                connectionStatus.setPackage(mContext.getPackageName());
                mContext.sendBroadcast(connectionStatus);
                Log.d(TAG, "sent failed msg");
            }

            try {
                if (mProgressDialog != null) mProgressDialog.dismiss();
            } catch (Exception ignored) {
            }
        }

        public void cancel() {
            Log.d(TAG, "cancel: Closing Client Socket");
            try {
                mmSocket.close();
            } catch (IOException e) {
                Log.e(TAG, "cancel: Failed to close ConnectThread mSocket " + e.getMessage());
            }
        }
    }

    public synchronized void startAcceptThread() {
        Log.d(TAG, "start");

        //Cancel any thread attempting to make a connection
        if (mConnectThread != null) {
            mConnectThread.cancel();
            mConnectThread = null;
        }

        //If accept thread is null we want to start a new one
        if (mInsecureAcceptThread == null) {
            mInsecureAcceptThread = new AcceptThread();
            mInsecureAcceptThread.start();
        }
    }

    public void startClientThread(BluetoothDevice device, UUID uuid) {
        Log.d(TAG, "startClient: Started.");
        try {
            mProgressDialog = ProgressDialog.show(mContext, "Connecting Bluetooth", "Please Wait...", true);
        } catch (Exception e) {
            Log.d(TAG, "StartClientThread Dialog show failure");
        }
        mConnectThread = new ConnectThread(device, uuid);
        mConnectThread.start();
    }

    private class ConnectedThread extends Thread {
        private final BluetoothSocket mSocket;
        private final InputStream inStream;
        private final OutputStream outStream;

        @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
        public ConnectedThread(BluetoothSocket socket) {
            Log.d(TAG, "ConnectedThread: Starting.");
            this.mSocket = socket;

            InputStream tmpIn = null;
            OutputStream tmpOut = null;

            try {
                tmpIn = mSocket.getInputStream();
                tmpOut = mSocket.getOutputStream();
            } catch (IOException e) {
                Log.e(TAG, "ConnectedThread: error getting streams " + e.getMessage());
            }

            inStream = tmpIn;
            outStream = tmpOut;
        }

        // Logic is a bit wonky - good to fix if possible (sometimes messages are sent 1 char at a time)
        @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
        public void run() {
            byte[] buffer = new byte[1024];
            int bytes;

            while (true) {
                try {
                    bytes = inStream.read(buffer);
                    String incomingMessage = new String(buffer, 0, bytes);
                    Log.d(TAG, "InputStream: " + incomingMessage);

                    Intent incomingMessageIntent = new Intent("incomingMessage");
                    incomingMessageIntent.putExtra("receivedMessage", incomingMessage);
                    incomingMessageIntent.setPackage(mContext.getPackageName());
                    mContext.sendBroadcast(incomingMessageIntent);
                    ;
                } catch (IOException e) {
                    Log.e(TAG, "Error reading input stream. " + e.getMessage());
                    // Broadcast failed connection
                    Intent failIntent = new Intent("ConnectionStatus");
                    failIntent.putExtra("Status", "failed");
                    failIntent.putExtra("DeviceName", mmDevice.getName());
                    failIntent.setPackage(mContext.getPackageName());
                    mContext.sendBroadcast(failIntent);

                    BluetoothConnectionStatus = false;

                    break;
                }
            }
        }

        public void write(byte[] bytes) {
            String text = new String(bytes, Charset.defaultCharset());
            Log.d(TAG, "write: Writing to output stream: " + text);
            try {
                outStream.write(bytes);
            } catch (IOException e) {
                Log.e(TAG, "Error writing to output stream. " + e.getMessage());
            }
        }


        public void cancel() {
            Log.d(TAG, "cancel: Closing Client Socket");
            try {
                mSocket.close();
            } catch (IOException e) {
                Log.e(TAG, "cancel: Failed to close ConnectThread mSocket " + e.getMessage());
            }
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    private void connected(BluetoothSocket mSocket, BluetoothDevice device) {
        Log.d(TAG, "connected: Starting.");
        mmDevice = device;
        // Stop AcceptThread if running
        if (mInsecureAcceptThread != null) {
            mInsecureAcceptThread.cancel();
            mInsecureAcceptThread = null;
        }
        // start connectedthread
        mConnectedThread = new ConnectedThread(mSocket);
        mConnectedThread.start();

        // Broadcast that we are connected
        Intent connectionStatus = new Intent("ConnectionStatus");
        connectionStatus.putExtra("Status", "connected");
        connectionStatus.putExtra("DeviceName", mmDevice.getName());
        connectionStatus.setPackage(mContext.getPackageName());
        mContext.sendBroadcast(connectionStatus);

        // Update the static connection flag
        BluetoothConnectionStatus = true;

        Log.d(TAG, "ConnectedThread started and broadcast sent.");

    }

    public static void write(byte[] out) {
        Log.d(TAG, "write: Write is called.");
        if (mConnectedThread != null) {
            mConnectedThread.write(out);
        }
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

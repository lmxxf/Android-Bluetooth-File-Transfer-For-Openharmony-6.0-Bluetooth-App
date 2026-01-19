package com.example.android_bluetooth_file_transfer_for_openharmony_60_bluetooth_app

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

/**
 * 蓝牙 SPP 服务
 * 负责连接、发送和接收文件
 */
class BluetoothService(context: Context) {

    companion object {
        private const val TAG = "BluetoothService"
        // SPP 标准 UUID
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb")
    }

    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager

    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter

    private var socket: BluetoothSocket? = null
    private var receiveLoopRunning = false

    // 状态流
    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _connectionStatus = MutableStateFlow("未连接")
    val connectionStatus: StateFlow<String> = _connectionStatus.asStateFlow()

    // 回调
    var onFileReceived: ((String, ByteArray) -> Unit)? = null
    var onError: ((String) -> Unit)? = null

    val isBluetoothSupported: Boolean
        get() = bluetoothAdapter != null

    val isBluetoothEnabled: Boolean
        get() = bluetoothAdapter?.isEnabled == true

    /**
     * 获取已配对设备列表
     */
    @SuppressLint("MissingPermission")
    fun getPairedDevices(): List<BluetoothDevice> {
        return bluetoothAdapter?.bondedDevices?.toList() ?: emptyList()
    }

    /**
     * 连接到设备
     */
    @SuppressLint("MissingPermission")
    suspend fun connect(device: BluetoothDevice): Boolean = withContext(Dispatchers.IO) {
        try {
            // 先断开现有连接
            disconnect()

            Log.d(TAG, "Connecting to ${device.name} (${device.address})")
            _connectionStatus.value = "正在连接..."

            // 创建 SPP Socket
            socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
            socket?.connect()

            Log.d(TAG, "Connected successfully")
            _isConnected.value = true
            _connectionStatus.value = "已连接: ${device.name}"

            // 启动接收循环
            startReceiveLoop()

            true
        } catch (e: IOException) {
            Log.e(TAG, "Connection failed", e)
            _connectionStatus.value = "连接失败: ${e.message}"
            onError?.invoke("连接失败: ${e.message}")
            _isConnected.value = false
            socket = null
            false
        }
    }

    /**
     * 断开连接
     */
    fun disconnect() {
        receiveLoopRunning = false
        try {
            socket?.close()
        } catch (e: IOException) {
            Log.e(TAG, "Error closing socket", e)
        }
        socket = null
        _isConnected.value = false
        _connectionStatus.value = "未连接"
    }

    /**
     * 发送文件
     */
    suspend fun sendFile(fileName: String, data: ByteArray): Boolean = withContext(Dispatchers.IO) {
        val outputStream = socket?.outputStream
        if (outputStream == null) {
            onError?.invoke("未连接")
            return@withContext false
        }

        try {
            Log.d(TAG, "Sending file: $fileName (${data.size} bytes)")

            FileTransferProtocol.sendFile(outputStream, fileName, data)

            Log.d(TAG, "File sent successfully")
            true
        } catch (e: IOException) {
            Log.e(TAG, "Send failed", e)
            onError?.invoke("发送失败: ${e.message}")
            false
        }
    }

    /**
     * 启动接收循环
     */
    private suspend fun startReceiveLoop() = withContext(Dispatchers.IO) {
        val inputStream = socket?.inputStream ?: return@withContext
        receiveLoopRunning = true

        try {
            while (receiveLoopRunning && socket?.isConnected == true) {
                Log.d(TAG, "Waiting for file...")

                val result = FileTransferProtocol.receiveFile(inputStream)

                if (result != null) {
                    val (fileName, fileData) = result
                    Log.d(TAG, "File received: $fileName (${fileData.size} bytes)")
                    withContext(Dispatchers.Main) {
                        onFileReceived?.invoke(fileName, fileData)
                    }
                } else {
                    // 连接断开或协议错误
                    break
                }
            }
        } catch (e: IOException) {
            if (receiveLoopRunning) {
                Log.e(TAG, "Receive loop error", e)
            }
        }

        if (receiveLoopRunning) {
            _isConnected.value = false
            _connectionStatus.value = "连接断开"
        }
    }
}

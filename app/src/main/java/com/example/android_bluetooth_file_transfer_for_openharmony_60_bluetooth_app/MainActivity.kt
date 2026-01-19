package com.example.android_bluetooth_file_transfer_for_openharmony_60_bluetooth_app

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.android_bluetooth_file_transfer_for_openharmony_60_bluetooth_app.ui.theme.AndroidBluetoothFileTransferForOpenharmony60BluetoothAppTheme
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {

    private lateinit var bluetoothService: BluetoothService
    private val logMessages = mutableStateListOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        bluetoothService = BluetoothService(this)

        bluetoothService.onFileReceived = { fileName, data ->
            addLog("收到文件: $fileName (${data.size} 字节)")
            saveReceivedFile(fileName, data)
        }

        bluetoothService.onError = { error ->
            addLog("错误: $error")
        }

        enableEdgeToEdge()
        setContent {
            AndroidBluetoothFileTransferForOpenharmony60BluetoothAppTheme {
                MainScreen(
                    bluetoothService = bluetoothService,
                    logMessages = logMessages,
                    onLog = { addLog(it) },
                    onSendFile = { uri -> sendFile(uri) }
                )
            }
        }
    }

    private fun addLog(message: String) {
        val timestamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        logMessages.add("[$timestamp] $message")
    }

    private fun sendFile(uri: Uri) {
        lifecycleScope.launch {
            try {
                val fileName = getFileName(uri)
                val data = contentResolver.openInputStream(uri)?.readBytes()

                if (data == null) {
                    addLog("无法读取文件")
                    return@launch
                }

                addLog("发送中: $fileName (${data.size} 字节)...")
                val success = bluetoothService.sendFile(fileName, data)

                if (success) {
                    addLog("发送成功: $fileName")
                    Toast.makeText(this@MainActivity, "文件已发送", Toast.LENGTH_SHORT).show()
                } else {
                    addLog("发送失败")
                    Toast.makeText(this@MainActivity, "发送失败", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                addLog("错误: ${e.message}")
            }
        }
    }

    private fun getFileName(uri: Uri): String {
        var name = "file"
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (nameIndex >= 0 && cursor.moveToFirst()) {
                name = cursor.getString(nameIndex)
            }
        }
        return name
    }

    private fun saveReceivedFile(fileName: String, data: ByteArray) {
        try {
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val file = File(downloadsDir, fileName)
            file.writeBytes(data)
            addLog("已保存: ${file.absolutePath}")
            Toast.makeText(this, "文件已保存: $fileName", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            addLog("保存失败: ${e.message}")
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        bluetoothService.disconnect()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    bluetoothService: BluetoothService,
    logMessages: List<String>,
    onLog: (String) -> Unit,
    onSendFile: (Uri) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val isConnected by bluetoothService.isConnected.collectAsState()
    val connectionStatus by bluetoothService.connectionStatus.collectAsState()

    var pairedDevices by remember { mutableStateOf<List<BluetoothDevice>>(emptyList()) }
    var hasPermission by remember { mutableStateOf(false) }

    // 权限请求
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        hasPermission = permissions.values.all { it }
        if (hasPermission) {
            onLog("权限已授予")
            pairedDevices = bluetoothService.getPairedDevices()
        } else {
            onLog("权限被拒绝")
        }
    }

    // 文件选择
    val filePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let { onSendFile(it) }
    }

    // 检查权限
    LaunchedEffect(Unit) {
        val permissions = mutableListOf<String>()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.BLUETOOTH_CONNECT)
            }
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN)
                != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.BLUETOOTH_SCAN)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES)
                != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.READ_MEDIA_IMAGES)
            }
        } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }

        if (permissions.isNotEmpty()) {
            permissionLauncher.launch(permissions.toTypedArray())
        } else {
            hasPermission = true
            pairedDevices = bluetoothService.getPairedDevices()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("蓝牙文件传输") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            // 连接状态
            ConnectionStatusCard(
                isConnected = isConnected,
                statusText = connectionStatus,
                onDisconnect = { bluetoothService.disconnect() }
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 已配对设备列表
            if (!isConnected) {
                Text(
                    "已配对设备",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = {
                            if (hasPermission) {
                                pairedDevices = bluetoothService.getPairedDevices()
                                onLog("刷新设备列表: ${pairedDevices.size} 个设备")
                            }
                        }
                    ) {
                        Text("刷新")
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    items(pairedDevices) { device ->
                        DeviceItem(
                            device = device,
                            onConnect = {
                                scope.launch {
                                    onLog("正在连接 ${getDeviceName(device)}...")
                                    bluetoothService.connect(device)
                                }
                            }
                        )
                    }
                }
            } else {
                // 文件传输按钮
                Button(
                    onClick = { filePickerLauncher.launch("*/*") },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("选择文件发送")
                }

                Spacer(modifier = Modifier.height(16.dp))
            }

            // 日志区域
            Text(
                "日志",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(8.dp))

            Card(
                modifier = Modifier
                    .weight(if (isConnected) 1f else 0.4f)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    logMessages.forEach { log ->
                        Text(
                            log,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ConnectionStatusCard(
    isConnected: Boolean,
    statusText: String,
    onDisconnect: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 状态指示灯
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(if (isConnected) Color(0xFF4CAF50) else Color(0xFFF44336))
            )

            Spacer(modifier = Modifier.width(12.dp))

            Text(
                statusText,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge
            )

            if (isConnected) {
                Button(onClick = onDisconnect) {
                    Text("断开")
                }
            }
        }
    }
}

@SuppressLint("MissingPermission")
@Composable
fun DeviceItem(
    device: BluetoothDevice,
    onConnect: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    getDeviceName(device),
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    device.address,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Button(onClick = onConnect) {
                Text("连接")
            }
        }
    }
}

@SuppressLint("MissingPermission")
private fun getDeviceName(device: BluetoothDevice): String {
    return try {
        device.name ?: "未知设备"
    } catch (e: SecurityException) {
        "未知设备"
    }
}

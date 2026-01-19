# Android Bluetooth File Transfer for OpenHarmony 6.0

Android 端蓝牙文件传输应用，用于与 OpenHarmony 6.0 设备之间通过蓝牙 SPP 协议传输文件。

## 功能

- 显示已配对的蓝牙设备列表
- 通过 SPP (Serial Port Profile) 连接 OpenHarmony 设备
- 发送任意文件到 OpenHarmony 设备
- 接收来自 OpenHarmony 设备的文件
- 实时日志显示

## 传输协议

与 OpenHarmony 端使用相同的自定义协议：

```
文件头 (12 + N 字节):
  [0-3]   Magic: "FILE" (0x46 0x49 0x4C 0x45)
  [4-7]   文件名长度 (uint32, little-endian)
  [8-11]  文件大小 (uint32, little-endian)
  [12-N]  文件名 (UTF-8)

文件数据:
  分块发送，每块 990 字节
```

## 使用方法

1. 在 Android 设备和 OpenHarmony 设备上完成蓝牙配对
2. 打开本应用，授予蓝牙权限
3. 从设备列表中选择 OpenHarmony 设备并连接
4. 连接成功后，点击"选择文件发送"发送文件
5. 接收的文件保存在 Downloads 目录

## 技术栈

- Kotlin
- Jetpack Compose
- Bluetooth SPP (UUID: 00001101-0000-1000-8000-00805f9b34fb)
- Coroutines + Flow

## 权限

- `BLUETOOTH_CONNECT` - 连接蓝牙设备
- `BLUETOOTH_SCAN` - 扫描蓝牙设备
- `READ_EXTERNAL_STORAGE` / `READ_MEDIA_*` - 读取文件

## 相关项目

- [OpenHarmony 6.0 蓝牙文件传输应用](https://github.com/lmxxf/Openharmony-6.0-Bluetooth-File-Transfer-App) - OpenHarmony 端配套应用

## License

MIT

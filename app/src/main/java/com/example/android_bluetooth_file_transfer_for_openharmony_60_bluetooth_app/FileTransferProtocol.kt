package com.example.android_bluetooth_file_transfer_for_openharmony_60_bluetooth_app

import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 文件传输协议
 *
 * 协议格式（与 OpenHarmony 端一致）：
 * 文件头 (12 + N 字节):
 *   [0-3]   Magic: "FILE" (0x46 0x49 0x4C 0x45)
 *   [4-7]   文件名长度 (uint32, little-endian)
 *   [8-11]  文件大小 (uint32, little-endian)
 *   [12-N]  文件名 (UTF-8)
 *
 * 文件数据:
 *   分块发送，每块 CHUNK_SIZE 字节
 */
object FileTransferProtocol {

    private val MAGIC = byteArrayOf(0x46, 0x49, 0x4C, 0x45) // "FILE"
    const val CHUNK_SIZE = 990
    private const val HEADER_SIZE = 12

    data class FileHeader(
        val fileName: String,
        val fileSize: Int
    )

    /**
     * 编码文件头
     */
    fun encodeHeader(fileName: String, fileSize: Int): ByteArray {
        val nameBytes = fileName.toByteArray(Charsets.UTF_8)
        val buffer = ByteBuffer.allocate(HEADER_SIZE + nameBytes.size)
            .order(ByteOrder.LITTLE_ENDIAN)
            .put(MAGIC)
            .putInt(nameBytes.size)
            .putInt(fileSize)
            .put(nameBytes)
        return buffer.array()
    }

    /**
     * 从输入流读取文件头
     * @return 文件头信息，如果读取失败返回 null
     */
    fun readHeader(inputStream: InputStream): FileHeader? {
        // 读取固定长度的头部
        val headerBytes = ByteArray(HEADER_SIZE)
        var read = 0
        while (read < HEADER_SIZE) {
            val n = inputStream.read(headerBytes, read, HEADER_SIZE - read)
            if (n == -1) return null
            read += n
        }

        // 验证 Magic
        for (i in 0..3) {
            if (headerBytes[i] != MAGIC[i]) {
                return null
            }
        }

        val buffer = ByteBuffer.wrap(headerBytes).order(ByteOrder.LITTLE_ENDIAN)
        buffer.position(4)
        val nameLen = buffer.int
        val fileSize = buffer.int

        // 读取文件名
        val nameBytes = ByteArray(nameLen)
        read = 0
        while (read < nameLen) {
            val n = inputStream.read(nameBytes, read, nameLen - read)
            if (n == -1) return null
            read += n
        }

        val fileName = String(nameBytes, Charsets.UTF_8)
        return FileHeader(fileName, fileSize)
    }

    /**
     * 发送文件
     * @param outputStream 输出流
     * @param fileName 文件名
     * @param data 文件数据
     * @param onProgress 进度回调 (0.0 - 1.0)
     */
    fun sendFile(
        outputStream: OutputStream,
        fileName: String,
        data: ByteArray,
        onProgress: ((Float) -> Unit)? = null
    ) {
        // 发送文件头
        val header = encodeHeader(fileName, data.size)
        outputStream.write(header)
        outputStream.flush()

        // 分块发送数据
        var offset = 0
        while (offset < data.size) {
            val end = minOf(offset + CHUNK_SIZE, data.size)
            outputStream.write(data, offset, end - offset)
            offset = end
            onProgress?.invoke(offset.toFloat() / data.size)
        }
        outputStream.flush()
    }

    /**
     * 接收文件
     * @param inputStream 输入流
     * @param onProgress 进度回调 (0.0 - 1.0)
     * @return (文件名, 文件数据)，如果接收失败返回 null
     */
    fun receiveFile(
        inputStream: InputStream,
        onProgress: ((Float) -> Unit)? = null
    ): Pair<String, ByteArray>? {
        val header = readHeader(inputStream) ?: return null

        val fileData = ByteArray(header.fileSize)
        var received = 0
        while (received < header.fileSize) {
            val n = inputStream.read(fileData, received, header.fileSize - received)
            if (n == -1) return null
            received += n
            onProgress?.invoke(received.toFloat() / header.fileSize)
        }

        return Pair(header.fileName, fileData)
    }
}

package com.example.aio

import android.app.Activity
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Intent
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.WindowManager
import android.webkit.MimeTypeMap
import android.widget.*
import com.chaquo.python.Python
import java.io.File
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var input: EditText
    private lateinit var status: TextView
    private lateinit var button: Button

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val pad = (20 * resources.displayMetrics.density).toInt()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
        }
        box.addView(TextView(this).apply { text = "Tải All In One"; textSize = 26f })
        input = EditText(this).apply { hint = "Dán link video hoặc ảnh"; maxLines = 4 }
        box.addView(input)
        box.addView(Button(this).apply {
            text = "Dán"
            setOnClickListener {
                val clip = getSystemService(ClipboardManager::class.java).primaryClip
                input.setText(clip?.getItemAt(0)?.coerceToText(context) ?: "")
            }
        })
        button = Button(this).apply { text = "Tải xuống"; setOnClickListener { start() } }
        box.addView(button)
        status = TextView(this).apply { textSize = 16f }
        box.addView(status)
        setContentView(ScrollView(this).apply { addView(box) })
        handleShare(intent)
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); handleShare(i) }

    private fun handleShare(i: Intent) {
        i.getStringExtra(Intent.EXTRA_TEXT)?.let { input.setText(it) }
    }

    private fun start() {
        val url = Regex("https?://\\S+").find(input.text.toString())?.value
        if (url == null) { status.text = "Không thấy link hợp lệ"; return }
        button.isEnabled = false
        status.text = "Đang tải, vui lòng giữ app mở..."
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        thread {
            val dir = File(cacheDir, "job").apply { deleteRecursively(); mkdirs() }
            val message = try {
                Python.getInstance().getModule("downloader").callAttr("download", url, dir.path)
                val files = dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".part") }.orEmpty()
                if (files.isEmpty()) error("Không tìm thấy video hoặc ảnh")
                files.forEach { save(it) }
                "Xong! Đã lưu ${files.size} file vào Download/TaiAllInOne"
            } catch (e: Exception) {
                "Lỗi: ${e.message}"
            }
            dir.deleteRecursively()
            runOnUiThread {
                status.text = message
                button.isEnabled = true
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    private fun save(file: File) {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, file.name)
            put(MediaStore.Downloads.MIME_TYPE,
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase())
                    ?: "application/octet-stream")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/TaiAllInOne")
        }
        val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("Không lưu được file")
        contentResolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
    }
}

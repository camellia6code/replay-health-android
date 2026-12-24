package com.hill2play.replayhealth.core.designsystem

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.hill2play.replayhealth.core.designsystem.R
import com.hill2play.replayhealth.core.model.Postcard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 웹앱 `lib/export-postcard.ts`와 같은 크기·색·글자 크기로 1080px PNG를 만든다. */
object PostcardRenderer {
    private const val WIDTH = 1080
    private const val TEXT_WIDTH = 936f

    fun render(context: Context, card: Postcard): Bitmap {
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#193b37"); textSize = 32f; typeface = Typeface.SANS_SERIF
        }
        fun lines(text: String): List<String> {
            val out = mutableListOf<String>()
            for (paragraph in text.split("\n")) {
                var line = ""
                for (ch in paragraph) {
                    if (body.measureText(line + ch) > TEXT_WIDTH) { out += line; line = "" }
                    line += ch
                }
                out += line
            }
            return out
        }
        val summaryLines = lines(card.summary)
        val memoryLines = if (card.memory.isNotEmpty()) lines(card.memory) else emptyList()
        val height = maxOf(
            1500,
            770 + summaryLines.size * 48 + (if (memoryLines.isNotEmpty()) 90 + memoryLines.size * 48 else 0) + 150,
        )
        val bitmap = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)
        c.drawColor(Color.parseColor("#f0ebd9"))

        val serif = Paint(body).apply { textSize = 64f; typeface = Typeface.SERIF }
        c.drawText("A day worth keeping.", 72f, 120f, serif)

        ContextCompat.getDrawable(context, R.drawable.ic_landscape)?.apply {
            setBounds(72, 175, 72 + 936, 175 + 434)
            draw(c)
        }
        c.drawText(card.date, 72f, 688f, body)
        var y = 770f
        summaryLines.forEach { c.drawText(it, 72f, y, body); y += 48 }
        if (memoryLines.isNotEmpty()) {
            y += 28
            c.drawText("지금의 내가 더한 기억", 72f, y, Paint(body).apply { textSize = 26f })
            y += 48
            memoryLines.forEach { c.drawText(it, 72f, y, body); y += 48 }
        }
        val footer = Paint(body).apply { textSize = 24f; color = Color.parseColor("#62746c") }
        c.drawText("REPLAY HEALTH / 기록에서 꺼낸 하루", 72f, height - 80f, footer)
        return bitmap
    }
}

object PostcardExporter {
    /** 갤러리 `Pictures/ReplayHealth`에 저장. Android 10+는 저장소 권한이 필요 없다. */
    suspend fun saveToGallery(context: Context, card: Postcard): Uri = withContext(Dispatchers.IO) {
        val bitmap = PostcardRenderer.render(context, card)
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "replay-health-${card.date}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/ReplayHealth")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("이미지를 만들지 못했어요.")
        resolver.openOutputStream(uri).use { out ->
            requireNotNull(out) { "이미지를 만들지 못했어요." }
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        uri
    }

    fun share(context: Context, uri: Uri) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "엽서 공유").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

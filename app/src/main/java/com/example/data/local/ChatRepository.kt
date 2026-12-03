package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.example.domain.EducationBoard
import com.example.domain.StudyMedium
import com.example.domain.StudyProfile
import com.example.domain.SubjectOption
import com.example.domain.WebSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

private const val TAG = "ChatRepository"

class ChatRepository(
    private val context: Context,
    private val chatDao: ChatDao
) {
    fun observeSessions(): Flow<List<ChatSessionEntity>> = chatDao.observeAllSessions()

    fun observeMessages(sessionId: String): Flow<List<ChatMessageEntity>> =
        chatDao.observeMessagesForSession(sessionId)

    suspend fun getMessages(sessionId: String): List<ChatMessageEntity> =
        chatDao.getMessagesForSession(sessionId)

    suspend fun getSession(sessionId: String): ChatSessionEntity? =
        chatDao.getSessionById(sessionId)

    suspend fun createOrGetSession(
        sessionId: String,
        profile: StudyProfile,
        initialTitle: String = "New Chat"
    ): ChatSessionEntity {
        val existing = chatDao.getSessionById(sessionId)
        if (existing != null) return existing
        val now = System.currentTimeMillis()
        val session = ChatSessionEntity(
            id = sessionId,
            title = initialTitle,
            classLevel = profile.classLevel,
            board = profile.board.name,
            medium = profile.medium.name,
            subject = profile.subject.name,
            createdAt = now,
            updatedAt = now
        )
        chatDao.upsertSession(session)
        return session
    }

    suspend fun updateSessionTitle(sessionId: String, title: String) {
        chatDao.updateSessionTitle(
            sessionId = sessionId,
            title = title.take(60).ifBlank { "New Chat" },
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun updateSessionProfile(sessionId: String, profile: StudyProfile) {
        chatDao.updateSessionProfile(
            sessionId = sessionId,
            classLevel = profile.classLevel,
            board = profile.board.name,
            medium = profile.medium.name,
            subject = profile.subject.name,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun saveMessage(message: ChatMessageEntity) {
        chatDao.upsertMessage(message)
        val session = chatDao.getSessionById(message.sessionId)
        if (session != null) {
            chatDao.upsertSession(session.copy(updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun deleteMessage(messageId: String) {
        chatDao.deleteMessageById(messageId)
    }

    suspend fun deleteSession(sessionId: String) {
        chatDao.deleteSessionById(sessionId)
    }

    suspend fun clearAllHistory() {
        chatDao.deleteAllSessions()
    }

    fun profileFromSession(session: ChatSessionEntity): StudyProfile {
        return StudyProfile(
            classLevel = session.classLevel.coerceIn(1, 12),
            board = EducationBoard.entries.firstOrNull { it.name == session.board }
                ?: EducationBoard.CBSE,
            medium = StudyMedium.entries.firstOrNull { it.name == session.medium }
                ?: StudyMedium.BILINGUAL,
            subject = SubjectOption.entries.firstOrNull { it.name == session.subject }
                ?: SubjectOption.GENERAL
        )
    }

    fun encodeSources(sources: List<WebSource>): String? {
        if (sources.isEmpty()) return null
        val arr = JSONArray()
        sources.forEach { source ->
            arr.put(
                JSONObject().apply {
                    put("title", source.title)
                    put("url", source.url)
                    put("snippet", source.snippet)
                    put("sourceName", source.sourceName)
                }
            )
        }
        return arr.toString()
    }

    fun decodeSources(json: String?): List<WebSource> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val url = obj.optString("url")
                val title = obj.optString("title")
                if (url.isBlank() || title.isBlank()) return@mapNotNull null
                WebSource(
                    title = title,
                    url = url,
                    snippet = obj.optString("snippet"),
                    sourceName = obj.optString("sourceName", "Web")
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to decode web sources JSON", e)
            emptyList()
        }
    }

    fun createCameraTempUri(): Uri {
        val dir = File(context.cacheDir, "camera_images").apply { mkdirs() }
        val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    suspend fun persistCompressedImage(sourceUri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val bitmap = decodeScaledBitmap(sourceUri, maxDimension = 1280) ?: return@withContext null
            val dir = File(context.filesDir, "chat_images").apply { mkdirs() }
            val outFile = File(dir, "img_${UUID.randomUUID()}.jpg")
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, fos)
            }
            bitmap.recycle()
            outFile.absolutePath
        } catch (e: Exception) {
            Log.e(TAG, "Failed to persist attached image", e)
            null
        }
    }

    suspend fun loadBitmapForAi(imagePath: String?): Bitmap? = withContext(Dispatchers.IO) {
        if (imagePath.isNullOrBlank()) return@withContext null
        try {
            val file = File(imagePath)
            if (!file.exists()) return@withContext null
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            val maxDim = maxOf(opts.outWidth, opts.outHeight)
            val sampleSize = if (maxDim > 1280) {
                var s = 1
                while (maxDim / s > 1280) s *= 2
                s
            } else 1
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load bitmap for AI", e)
            null
        }
    }

    private fun decodeScaledBitmap(uri: Uri, maxDimension: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val w = boundsOpts.outWidth
        val h = boundsOpts.outHeight
        if (w <= 0 || h <= 0) return null

        var sampleSize = 1
        while (maxOf(w, h) / sampleSize > maxDimension * 2) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val currentMax = maxOf(decoded.width, decoded.height)
        if (currentMax <= maxDimension) return decoded

        val scale = maxDimension.toFloat() / currentMax.toFloat()
        val matrix = Matrix().apply { postScale(scale, scale) }
        val scaled = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (scaled != decoded) decoded.recycle()
        return scaled
    }
}

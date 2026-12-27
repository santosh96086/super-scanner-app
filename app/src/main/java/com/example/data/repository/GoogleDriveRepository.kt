package com.example.data.repository

import android.app.PendingIntent
import android.content.Context
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class DriveFileItem(
    val id: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val modifiedTime: String
) {
    val isFolder: Boolean get() = mimeType == "application/vnd.google-apps.folder"
}

sealed interface DriveAuthResult {
    data class Authorized(val accessToken: String) : DriveAuthResult
    data class NeedsConsent(val pendingIntent: PendingIntent) : DriveAuthResult
    data class Failed(val message: String) : DriveAuthResult
}

class GoogleDriveRepository(private val context: Context) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val driveScope = Scope("https://www.googleapis.com/auth/drive.file")

    suspend fun authorizeDrive(): DriveAuthResult = try {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(driveScope))
            .build()
        val result = Identity.getAuthorizationClient(context)
            .authorize(request)
            .await()
        if (result.hasResolution() && result.pendingIntent != null) {
            DriveAuthResult.NeedsConsent(result.pendingIntent!!)
        } else {
            val token = result.accessToken
            if (!token.isNullOrBlank()) DriveAuthResult.Authorized(token)
            else DriveAuthResult.Failed("Google Drive access token unavailable. Enable Drive API in Google Cloud Console.")
        }
    } catch (e: Exception) {
        DriveAuthResult.Failed(e.localizedMessage ?: "Unable to connect Google Drive")
    }

    suspend fun listFiles(token: String, parentFolderId: String? = null): Result<List<DriveFileItem>> =
        withContext(Dispatchers.IO) {
            try {
                val query = if (!parentFolderId.isNullOrBlank()) {
                    "'$parentFolderId' in parents and trashed = false"
                } else {
                    "trashed = false"
                }
                val encodedQ = URLEncoder.encode(query, "UTF-8")
                val url = "https://www.googleapis.com/drive/v3/files?q=$encodedQ" +
                    "&fields=files(id,name,mimeType,size,modifiedTime)&orderBy=folder,modifiedTime desc&pageSize=100"
                val req = Request.Builder()
                    .url(url)
                    .addHeader("Authorization", "Bearer $token")
                    .get()
                    .build()
                client.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("Drive API ${res.code}: ${body.take(180)}"))
                    }
                    val filesJson = JSONObject(body).optJSONArray("files")
                    val list = mutableListOf<DriveFileItem>()
                    if (filesJson != null) {
                        for (i in 0 until filesJson.length()) {
                            val obj = filesJson.getJSONObject(i)
                            list += DriveFileItem(
                                id = obj.optString("id"),
                                name = obj.optString("name"),
                                mimeType = obj.optString("mimeType"),
                                sizeBytes = obj.optString("size").toLongOrNull() ?: 0L,
                                modifiedTime = obj.optString("modifiedTime")
                            )
                        }
                    }
                    Result.success(list)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun createFolder(token: String, name: String, parentId: String? = null): Result<DriveFileItem> =
        withContext(Dispatchers.IO) {
            try {
                val json = JSONObject().apply {
                    put("name", name.trim())
                    put("mimeType", "application/vnd.google-apps.folder")
                    if (!parentId.isNullOrBlank()) {
                        put("parents", org.json.JSONArray().put(parentId))
                    }
                }
                val req = Request.Builder()
                    .url("https://www.googleapis.com/drive/v3/files?fields=id,name,mimeType")
                    .addHeader("Authorization", "Bearer $token")
                    .post(json.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                client.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) return@withContext Result.failure(IllegalStateException("Create folder failed (${res.code})"))
                    val obj = JSONObject(body)
                    Result.success(
                        DriveFileItem(
                            id = obj.optString("id"),
                            name = obj.optString("name"),
                            mimeType = obj.optString("mimeType"),
                            sizeBytes = 0L,
                            modifiedTime = ""
                        )
                    )
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun uploadFile(
        token: String,
        file: File,
        mimeType: String,
        parentId: String? = null,
        onProgress: (Float) -> Unit = {}
    ): Result<DriveFileItem> = withContext(Dispatchers.IO) {
        try {
            onProgress(0.15f)
            val meta = JSONObject().apply {
                put("name", file.name)
                if (!parentId.isNullOrBlank()) {
                    put("parents", org.json.JSONArray().put(parentId))
                }
            }
            val body = MultipartBody.Builder()
                .setType("multipart/related".toMediaType())
                .addPart(meta.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .addPart(file.asRequestBody(mimeType.toMediaType()))
                .build()
            onProgress(0.4f)
            val req = Request.Builder()
                .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,mimeType,size,modifiedTime")
                .addHeader("Authorization", "Bearer $token")
                .post(body)
                .build()
            client.newCall(req).execute().use { res ->
                val respBody = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Upload failed (${res.code}): ${respBody.take(150)}"))
                }
                onProgress(1f)
                val obj = JSONObject(respBody)
                Result.success(
                    DriveFileItem(
                        id = obj.optString("id"),
                        name = obj.optString("name"),
                        mimeType = obj.optString("mimeType"),
                        sizeBytes = obj.optString("size").toLongOrNull() ?: file.length(),
                        modifiedTime = obj.optString("modifiedTime")
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadFile(token: String, fileId: String, destFile: File): Result<File> =
        withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder()
                    .url("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
                    .addHeader("Authorization", "Bearer $token")
                    .get()
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@withContext Result.failure(IllegalStateException("Download failed (${res.code})"))
                    res.body?.byteStream()?.use { input ->
                        FileOutputStream(destFile).use { output -> input.copyTo(output) }
                    } ?: return@withContext Result.failure(IllegalStateException("Empty Drive response"))
                    Result.success(destFile)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun renameFile(token: String, fileId: String, newName: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val json = JSONObject().put("name", newName.trim())
                val req = Request.Builder()
                    .url("https://www.googleapis.com/drive/v3/files/$fileId")
                    .addHeader("Authorization", "Bearer $token")
                    .patch(json.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@withContext Result.failure(IllegalStateException("Rename failed (${res.code})"))
                    Result.success(Unit)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun deleteFile(token: String, fileId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder()
                    .url("https://www.googleapis.com/drive/v3/files/$fileId")
                    .addHeader("Authorization", "Bearer $token")
                    .delete()
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful && res.code != 204) {
                        return@withContext Result.failure(IllegalStateException("Delete failed (${res.code})"))
                    }
                    Result.success(Unit)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}

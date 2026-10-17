package com.localsend.tv.data.network

import com.localsend.tv.data.model.DeviceInfo
import com.localsend.tv.data.model.PrepareUploadRequest
import com.localsend.tv.data.model.PrepareUploadResponse
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.*

interface LocalSendApi {

    @GET("/api/localsend/v2/info")
    suspend fun getDeviceInfo(): Response<DeviceInfo>

    @POST("/api/localsend/v2/register")
    suspend fun register(@Body info: DeviceInfo): Response<DeviceInfo>

    @POST("/api/localsend/v2/prepare-upload")
    suspend fun prepareUpload(@Body request: PrepareUploadRequest): Response<PrepareUploadResponse>

    @POST("/api/localsend/v2/upload")
    @Streaming
    suspend fun upload(
        @Query("sessionId") sessionId: String,
        @Query("fileId") fileId: String,
        @Query("token") token: String,
        @Body body: RequestBody
    ): Response<ResponseBody>

    @POST("/api/localsend/v2/cancel")
    suspend fun cancel(@Query("sessionId") sessionId: String): Response<Unit>

    // Receiving side - called by LocalSend sender to upload TO us
    // These are handled by our embedded HTTP server (LocalSendServerService)
}

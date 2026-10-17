package com.localsend.tv.di

import android.content.Context
import androidx.room.Room
import com.localsend.tv.data.db.LocalSendDatabase
import com.localsend.tv.data.network.EmbeddedHttpServer
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideMoshi(): Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)    // No timeout for streaming
        .writeTimeout(30, TimeUnit.SECONDS)
        // Trust all certs - needed for LocalSend self-signed TLS
        .hostnameVerifier { _, _ -> true }
        .build()

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): LocalSendDatabase =
        Room.databaseBuilder(context, LocalSendDatabase::class.java, "localsend-tv.db")
            .fallbackToDestructiveMigration()
            .build()

    @Provides
    @Singleton
    fun provideEmbeddedServer(moshi: Moshi): EmbeddedHttpServer = EmbeddedHttpServer(moshi)
}

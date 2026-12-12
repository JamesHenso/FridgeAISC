package com.fridgewise.app.di

import com.fridgewise.app.BuildConfig
import com.fridgewise.app.data.remote.AuthSessionProvider
import com.fridgewise.app.data.remote.FridgeApiService
import com.fridgewise.app.data.remote.ScanApiService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class OcrHttpClient

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides
    @Singleton
    fun provideJson(): Json =
        Json {
            ignoreUnknownKeys = true
            explicitNulls = true
        }

    @Provides
    @Singleton
    fun provideOkHttpClient(authSessionProvider: AuthSessionProvider): OkHttpClient =
        buildBaseOkHttpClient(
            authSessionProvider = authSessionProvider,
            readTimeoutSeconds = 20L,
            writeTimeoutSeconds = 20L,
        )

    @Provides
    @Singleton
    @OcrHttpClient
    fun provideOcrOkHttpClient(authSessionProvider: AuthSessionProvider): OkHttpClient =
        buildBaseOkHttpClient(
            authSessionProvider = authSessionProvider,
            readTimeoutSeconds = 120L,
            writeTimeoutSeconds = 45L,
        )

    @Provides
    @Singleton
    fun provideRetrofit(
        okHttpClient: OkHttpClient,
        json: Json,
    ): Retrofit = buildRetrofit(okHttpClient, json)

    @Provides
    @Singleton
    fun provideFridgeApiService(retrofit: Retrofit): FridgeApiService = retrofit.create(FridgeApiService::class.java)

    @Provides
    @Singleton
    fun provideScanApiService(
        @OcrHttpClient ocrOkHttpClient: OkHttpClient,
        json: Json,
    ): ScanApiService = buildRetrofit(ocrOkHttpClient, json).create(ScanApiService::class.java)

    private fun buildBaseOkHttpClient(
        authSessionProvider: AuthSessionProvider,
        readTimeoutSeconds: Long,
        writeTimeoutSeconds: Long,
    ): OkHttpClient =
        OkHttpClient
            .Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(readTimeoutSeconds, TimeUnit.SECONDS)
            .writeTimeout(writeTimeoutSeconds, TimeUnit.SECONDS)
            .addInterceptor(authHeadersInterceptor(authSessionProvider))
            .build()

    private fun authHeadersInterceptor(authSessionProvider: AuthSessionProvider): Interceptor =
        Interceptor { chain ->
            val builder =
                chain
                    .request()
                    .newBuilder()
                    .header("x-request-id", UUID.randomUUID().toString())
                    .header("Accept", "application/json")
            authSessionProvider.currentAccessToken()?.let { token ->
                builder.header("Authorization", "Bearer $token")
            }
            chain.proceed(builder.build())
        }

    private fun buildRetrofit(
        okHttpClient: OkHttpClient,
        json: Json,
    ): Retrofit {
        val baseUrl =
            BuildConfig.API_BASE_URL.let { url ->
                if (url.endsWith('/')) url else "$url/"
            }
        return Retrofit
            .Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
    }
}

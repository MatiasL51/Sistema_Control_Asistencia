package com.example.proyectoasistencia

import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object RetrofitClient {

    // Reemplaza esta URL con la dirección HTTPS exacta que te entrega ngrok en tu terminal
    // IMPORTANTE: Debe terminar siempre con una barra inclinada (/)
    private const val BASE_URL = "https://capped-stoneware-chatter.ngrok-free.dev/"

    // Cliente OkHttp configurado con el header para evitar la advertencia HTML de ngrok
    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor { chain ->
                val originalRequest = chain.request()
                val newRequest = originalRequest.newBuilder()
                    .addHeader("ngrok-skip-browser-warning", "true")
                    .addHeader("Accept", "application/json")
                    .build()
                chain.proceed(newRequest)
            }
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    // Instancia principal de Retrofit conectada al cliente seguro
    val apiService: ApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)
    }
}
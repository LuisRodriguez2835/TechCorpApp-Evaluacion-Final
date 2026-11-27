package com.example.techcorpapp.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class ApiResult<out T>(
    val isSuccess: Boolean,
    val data: T? = null,
    val statusCode: Int? = null,
    val errorMessage: String = ""
)

object ApiErrorMapper {
    fun mensajePorCodigoHttp(code: Int, detalleServidor: String = ""): String {
        val base = when (code) {
            400 -> "Error 400 (Bad Request): La solicitud enviada al servicio tiene datos inválidos."
            401 -> "Error 401 (Unauthorized): Credenciales o token de acceso no autorizados."
            402 -> "Error 402 (Payment Required): Cuota o facturación requerida para continuar con esta operación."
            403 -> "Error 403 (Forbidden): Acceso denegado por políticas o permisos de seguridad."
            404 -> "Error 404 (Not Found): El recurso solicitado no existe en el servidor."
            405 -> "Error 405 (Method Not Allowed): Método HTTP no permitido para este endpoint."
            409 -> "Error 409 (Conflict): Conflicto con el estado actual del recurso."
            429 -> "Error 429 (Too Many Requests): Demasiadas peticiones en poco tiempo; intenta nuevamente."
            in 500..599 -> "Error $code (Server Error): El servidor remoto presentó un fallo temporal."
            else -> "Error HTTP $code: No se pudo completar la operación remota."
        }
        return if (detalleServidor.isNotBlank()) "$base ($detalleServidor)" else base
    }
}

class TechCorpRemoteDataSource {

    suspend fun obtenerTasaUsdDesdePen(): ApiResult<Double> = withContext(Dispatchers.IO) {
        val endpoint = "https://open.er-api.com/v6/latest/PEN"
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/json")
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val rawBody = stream?.let { BufferedReader(InputStreamReader(it)).use { r -> r.readText() } }.orEmpty()

            if (code !in 200..299) {
                return@withContext ApiResult(
                    isSuccess = false,
                    statusCode = code,
                    errorMessage = ApiErrorMapper.mensajePorCodigoHttp(code)
                )
            }

            val json = JSONObject(rawBody)
            if (json.optString("result", "") != "success") {
                val errType = json.optString("error-type", "respuesta inválida")
                val mappedCode = if (errType.contains("quota", ignoreCase = true)) 402 else code
                return@withContext ApiResult(
                    isSuccess = false,
                    statusCode = mappedCode,
                    errorMessage = ApiErrorMapper.mensajePorCodigoHttp(mappedCode, errType)
                )
            }

            val usdRate = json.optJSONObject("rates")?.optDouble("USD", -1.0) ?: -1.0
            if (usdRate <= 0.0) {
                return@withContext ApiResult(
                    isSuccess = false,
                    statusCode = 404,
                    errorMessage = ApiErrorMapper.mensajePorCodigoHttp(404, "Tasa USD no disponible")
                )
            }

            ApiResult(isSuccess = true, data = usdRate, statusCode = code)
        } catch (e: Exception) {
            ApiResult(
                isSuccess = false,
                statusCode = 503,
                errorMessage = ApiErrorMapper.mensajePorCodigoHttp(
                    503,
                    e.localizedMessage ?: "Sin conexión o tiempo de espera agotado"
                )
            )
        } finally {
            connection?.disconnect()
        }
    }
}
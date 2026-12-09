package com.example.techcorpapp.data

import android.location.Location
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class ApiResult<out T>(
    val isSuccess: Boolean,
    val data: T? = null,
    val statusCode: Int? = null,
    val errorMessage: String = ""
)

data class ResultadoUbicacionCliente(
    val direccionFormateada: String,
    val latitud: Double,
    val longitud: Double,
    val distanciaDesdeBrenaKm: Double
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

    companion object {
        // Sede principal en Breña, Lima, Perú
        private const val SEDE_BRENA_LAT = -12.0665
        private const val SEDE_BRENA_LNG = -77.0485
    }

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

    suspend fun calcularFechaEntregaDiasHabilesPeru(semanas: Int): ApiResult<String> =
        withContext(Dispatchers.IO) {
            val diasHabilesSolicitados = (semanas.coerceAtLeast(1)) * 5
            val calendario = Calendar.getInstance()
            val anio = calendario.get(Calendar.YEAR)
            val feriadosSet = mutableSetOf<String>()

            var connection: HttpURLConnection? = null
            try {
                connection = (URL("https://date.nager.at/api/v3/PublicHolidays/$anio/PE").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 7000
                    readTimeout = 7000
                    setRequestProperty("Accept", "application/json")
                }
                val code = connection.responseCode
                if (code in 200..299) {
                    val body = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
                    val arr = JSONArray(body)
                    for (i in 0 until arr.length()) {
                        val fecha = arr.optJSONObject(i)?.optString("date").orEmpty()
                        if (fecha.isNotBlank()) feriadosSet.add(fecha)
                    }
                }
            } catch (_: Exception) {
                // Si el servicio de feriados no responde, continúa calculando fines de semana
            } finally {
                connection?.disconnect()
            }

            val formatoIso = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val formatoSalida = SimpleDateFormat("dd/MM/yyyy", Locale("es", "PE"))
            var agregados = 0

            while (agregados < diasHabilesSolicitados) {
                calendario.add(Calendar.DAY_OF_YEAR, 1)
                val diaSemana = calendario.get(Calendar.DAY_OF_WEEK)
                val esFinDeSemana = diaSemana == Calendar.SATURDAY || diaSemana == Calendar.SUNDAY
                val esFeriado = formatoIso.format(calendario.time) in feriadosSet
                if (!esFinDeSemana && !esFeriado) {
                    agregados++
                }
            }

            ApiResult(isSuccess = true, data = formatoSalida.format(calendario.time), statusCode = 200)
        }

    suspend fun geocodificarDireccionYDistancia(direccion: String): ApiResult<ResultadoUbicacionCliente> =
        withContext(Dispatchers.IO) {
            val consulta = direccion.trim()
            if (consulta.length < 4) {
                return@withContext ApiResult(
                    isSuccess = false,
                    statusCode = 400,
                    errorMessage = ApiErrorMapper.mensajePorCodigoHttp(400, "Dirección muy corta")
                )
            }

            var connection: HttpURLConnection? = null
            try {
                val queryEncoded = URLEncoder.encode("$consulta, Lima, Perú", "UTF-8")
                val endpoint = "https://nominatim.openstreetmap.org/search?q=$queryEncoded&format=json&limit=1"
                connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("User-Agent", "TechCorpApp/1.0 (contacto@techcorp.pe)")
                    setRequestProperty("Accept", "application/json")
                }

                val code = connection.responseCode
                if (code !in 200..299) {
                    return@withContext ApiResult(
                        isSuccess = false,
                        statusCode = code,
                        errorMessage = ApiErrorMapper.mensajePorCodigoHttp(code, "Geocodificación no disponible")
                    )
                }

                val body = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
                val arr = JSONArray(body)
                if (arr.length() == 0) {
                    return@withContext ApiResult(
                        isSuccess = false,
                        statusCode = 404,
                        errorMessage = ApiErrorMapper.mensajePorCodigoHttp(404, "Dirección no encontrada")
                    )
                }

                val obj = arr.getJSONObject(0)
                val lat = obj.optDouble("lat", SEDE_BRENA_LAT)
                val lon = obj.optDouble("lon", SEDE_BRENA_LNG)
                val displayName = obj.optString("display_name", consulta)

                val resultadosDist = FloatArray(1)
                Location.distanceBetween(SEDE_BRENA_LAT, SEDE_BRENA_LNG, lat, lon, resultadosDist)
                val distanciaKm = (resultadosDist[0] / 1000.0).toDouble()

                ApiResult(
                    isSuccess = true,
                    statusCode = code,
                    data = ResultadoUbicacionCliente(
                        direccionFormateada = displayName,
                        latitud = lat,
                        longitud = lon,
                        distanciaDesdeBrenaKm = distanciaKm
                    )
                )
            } catch (e: Exception) {
                ApiResult(
                    isSuccess = false,
                    statusCode = 503,
                    errorMessage = ApiErrorMapper.mensajePorCodigoHttp(
                        503,
                        e.localizedMessage ?: "Error de red en geocodificación"
                    )
                )
            } finally {
                connection?.disconnect()
            }
        }
}
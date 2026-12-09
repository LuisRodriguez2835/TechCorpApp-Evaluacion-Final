package com.example.techcorpapp.data

import com.example.techcorpapp.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class ResultadoConsultaDocumento(
    val nombreORazonSocial: String,
    val direccion: String? = null,
    val estadoContribuyente: String? = null,
    val condicionContribuyente: String? = null
)

sealed class EstadoConsultaSunat {
    data object Inactivo : EstadoConsultaSunat()
    data object Cargando : EstadoConsultaSunat()
    data class Exito(val datos: ResultadoConsultaDocumento) : EstadoConsultaSunat()
    data class Error(val mensaje: String) : EstadoConsultaSunat()
}

object SunatConsultaService {

    private const val TIMEOUT_MS = 9000

    private fun peticionGetJson(endpoint: String, token: String): Pair<Int, String?> {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(endpoint)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                if (token.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.use { s ->
                BufferedReader(InputStreamReader(s)).readText()
            }
            code to body
        } catch (_: Exception) {
            -1 to null
        } finally {
            conn?.disconnect()
        }
    }

    private fun buscarValorPorClaves(obj: JSONObject?, claves: List<String>): String? {
        if (obj == null) return null
        for (k in claves) {
            val v = obj.optString(k, "").trim()
            if (v.isNotBlank() && !v.equals("null", ignoreCase = true) && v != "-") {
                return v
            }
        }
        val keys = obj.keys()
        while (keys.hasNext()) {
            val subKey = keys.next()
            val subObj = obj.optJSONObject(subKey)
            if (subObj != null) {
                val encontrado = buscarValorPorClaves(subObj, claves)
                if (!encontrado.isNullOrBlank()) return encontrado
            }
        }
        return null
    }

    private fun extraerDireccion(obj: JSONObject, root: JSONObject): String? {
        val clavesDireccion = listOf(
            "direccion",
            "domicilio_fiscal",
            "domicilioFiscal",
            "domicilio",
            "direccion_domicilio",
            "direccionDomicilio",
            "direccionCompleta",
            "direccion_completa",
            "direccion_reniec",
            "address"
        )
        val directa = buscarValorPorClaves(obj, clavesDireccion)
            ?: buscarValorPorClaves(root, clavesDireccion)
        if (!directa.isNullOrBlank()) return directa

        val partesUbigeo = listOf(
            buscarValorPorClaves(obj, listOf("via", "calle", "urbanizacion")),
            buscarValorPorClaves(obj, listOf("distrito")),
            buscarValorPorClaves(obj, listOf("provincia")),
            buscarValorPorClaves(obj, listOf("departamento", "region"))
        ).filterNotNull().distinct()

        return if (partesUbigeo.isNotEmpty()) partesUbigeo.joinToString(", ") else null
    }

    private fun parsearRucJson(rawJson: String): ResultadoConsultaDocumento? {
        return try {
            val root = JSONObject(rawJson)
            val obj = root.optJSONObject("data") ?: root

            val clavesRazon = listOf(
                "razonSocial",
                "razon_social",
                "nombre_o_razon_social",
                "nombreComercial",
                "nombre_comercial",
                "nombre"
            )
            val razon = buscarValorPorClaves(obj, clavesRazon)
                ?: buscarValorPorClaves(root, clavesRazon)
                ?: return null

            val dir = extraerDireccion(obj, root)
            val estado = buscarValorPorClaves(obj, listOf("estado", "estado_contribuyente"))
            val condicion = buscarValorPorClaves(obj, listOf("condicion", "condicion_contribuyente"))

            ResultadoConsultaDocumento(
                nombreORazonSocial = razon,
                direccion = dir,
                estadoContribuyente = estado,
                condicionContribuyente = condicion
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parsearDniJson(rawJson: String): ResultadoConsultaDocumento? {
        return try {
            val root = JSONObject(rawJson)
            val obj = root.optJSONObject("data") ?: root
            val dir = extraerDireccion(obj, root)

            val clavesDirecto = listOf("nombre_completo", "nombreCompleto", "full_name")
            val nombreCompletoDirecto = buscarValorPorClaves(obj, clavesDirecto)
                ?: buscarValorPorClaves(root, clavesDirecto)

            if (!nombreCompletoDirecto.isNullOrBlank()) {
                return ResultadoConsultaDocumento(
                    nombreORazonSocial = nombreCompletoDirecto,
                    direccion = dir
                )
            }

            val nombres = buscarValorPorClaves(obj, listOf("nombres", "first_name")).orEmpty()
            val apePat = buscarValorPorClaves(obj, listOf("apellidoPaterno", "apellido_paterno", "apPaterno")).orEmpty()
            val apeMat = buscarValorPorClaves(obj, listOf("apellidoMaterno", "apellido_materno", "apMaterno")).orEmpty()

            val armado = listOf(nombres, apePat, apeMat)
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .trim()

            if (armado.isNotBlank()) {
                ResultadoConsultaDocumento(
                    nombreORazonSocial = armado,
                    direccion = dir
                )
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun consultarRuc(ruc: String): Result<ResultadoConsultaDocumento> = withContext(Dispatchers.IO) {
        val limpio = ruc.trim()
        if (limpio.length != 11 || !limpio.all { it.isDigit() }) {
            return@withContext Result.failure(IllegalArgumentException("RUC inválido"))
        }

        val token = BuildConfig.SUNAT_API_TOKEN.trim()
        if (token.isBlank() || token == "TU_TOKEN_AQUI") {
            return@withContext Result.failure(IllegalStateException("Configura SUNAT_API_TOKEN en build.gradle.kts"))
        }

        val endpoints = listOf(
            "https://api.decolecta.com/v1/sunat/ruc?numero=$limpio",
            "https://dniruc.apisperu.com/api/v1/ruc/$limpio?token=$token"
        )

        var ultimoError = "No se pudo consultar el RUC en SUNAT."
        for (ep in endpoints) {
            val (code, body) = peticionGetJson(ep, token)
            if (code in 200..299 && !body.isNullOrBlank()) {
                val parsed = parsearRucJson(body)
                if (parsed != null) {
                    return@withContext Result.success(parsed)
                }
            } else if (code == 401 || code == 403) {
                ultimoError = "Token de API inválido o sin permisos ($code)."
            } else if (code == 404) {
                ultimoError = "RUC $limpio no encontrado."
            } else if (code == -1) {
                ultimoError = "Sin respuesta de red al consultar RUC."
            }
        }
        Result.failure(Exception(ultimoError))
    }

    suspend fun consultarDni(dni: String): Result<ResultadoConsultaDocumento> = withContext(Dispatchers.IO) {
        val limpio = dni.trim()
        if (limpio.length != 8 || !limpio.all { it.isDigit() }) {
            return@withContext Result.failure(IllegalArgumentException("DNI inválido"))
        }

        val token = BuildConfig.SUNAT_API_TOKEN.trim()
        if (token.isBlank() || token == "TU_TOKEN_AQUI") {
            return@withContext Result.failure(IllegalStateException("Configura SUNAT_API_TOKEN en build.gradle.kts"))
        }

        val endpoints = listOf(
            "https://api.decolecta.com/v1/reniec/dni?numero=$limpio",
            "https://dniruc.apisperu.com/api/v1/dni/$limpio?token=$token"
        )

        var ultimoError = "No se pudo consultar el DNI."
        for (ep in endpoints) {
            val (code, body) = peticionGetJson(ep, token)
            if (code in 200..299 && !body.isNullOrBlank()) {
                val parsed = parsearDniJson(body)
                if (parsed != null) {
                    return@withContext Result.success(parsed)
                }
            } else if (code == 401 || code == 403) {
                ultimoError = "Token de API inválido o sin permisos ($code)."
            } else if (code == 404) {
                ultimoError = "DNI $limpio no encontrado."
            } else if (code == -1) {
                ultimoError = "Sin respuesta de red al consultar DNI."
            }
        }
        Result.failure(Exception(ultimoError))
    }
}
package com.example.techcorpapp

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.CancelPresentation
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.HourglassBottom
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.core.net.toUri
import com.example.techcorpapp.ui.theme.ParrafoStyle
import com.example.techcorpapp.ui.theme.TituloStyle
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val PREFS_SERVICIOS = "techcorp_servicios_activos_prefs"
private const val KEY_SERVICIOS_JSON = "servicios_activos_json"
private const val KEY_VALORACIONES_JSON = "valoraciones_app_json"
private const val WHATSAPP_DEV_E164 = "51924577773"
private const val WHATSAPP_DEV_FORMATO = "+51 924 577 773"
private const val VENTANA_REVISION_MS = 60L * 60L * 1000L
private const val EXPIRACION_ANULADOS_MS = 10L * 24L * 60L * 60L * 1000L

data class ServicioActivoItem(
    val id: String,
    val uid: String,
    val tipoComprobante: String,
    val documentoFiscal: String,
    val cliente: String,
    val correo: String = "",
    val direccion: String = "",
    val servicio: String,
    val totalPen: Double,
    val inicioMillis: Long,
    val finMillis: Long,
    val finVentanaEdicionMillis: Long = inicioMillis + VENTANA_REVISION_MS,
    val anulado: Boolean = false,
    val anuladoEnMillis: Long = 0L,
    val motivoAnulacion: String = "",
    val rutaPdf: String? = null,
    val alertaVencidaMostrada: Boolean = false
) {
    fun estadoActual(ahoraMillis: Long): String {
        return when {
            anulado -> "ANULADO"
            ahoraMillis < finVentanaEdicionMillis -> "EN REVISIÓN"
            else -> "APROBADO / EN PRODUCCIÓN"
        }
    }

    fun puedeModificarOAnular(ahoraMillis: Long): Boolean {
        return !anulado && ahoraMillis < finVentanaEdicionMillis
    }
}

data class ValoracionAppItem(
    val id: String,
    val uid: String,
    val autor: String,
    val estrellas: Int,
    val comentario: String,
    val fechaTexto: String
)

object ServiciosActivosManager {

    private fun esUidSincronizable(uid: String): Boolean {
        return uid.isNotBlank() &&
                !uid.startsWith("offline_") &&
                uid != "invitado" &&
                uid != "anonimo"
    }

    private fun sincronizarServicioEnFirestore(item: ServicioActivoItem) {
        if (!esUidSincronizable(item.uid)) return
        val doc = mapOf(
            "id" to item.id,
            "uid" to item.uid,
            "tipoComprobante" to item.tipoComprobante,
            "documentoFiscal" to item.documentoFiscal,
            "cliente" to item.cliente,
            "correo" to item.correo,
            "direccion" to item.direccion,
            "servicio" to item.servicio,
            "totalPen" to item.totalPen,
            "inicioMillis" to item.inicioMillis,
            "finMillis" to item.finMillis,
            "finVentanaEdicionMillis" to item.finVentanaEdicionMillis,
            "anulado" to item.anulado,
            "anuladoEnMillis" to item.anuladoEnMillis,
            "motivoAnulacion" to item.motivoAnulacion,
            "rutaPdf" to item.rutaPdf.orEmpty(),
            "alertaVencidaMostrada" to item.alertaVencidaMostrada,
            "actualizadoEn" to Timestamp.now()
        )
        try {
            FirebaseFirestore.getInstance()
                .collection("usuarios").document(item.uid)
                .collection("servicios").document(item.id)
                .set(doc)
        } catch (_: Exception) {
        }
    }

    private fun eliminarServicioEnFirestore(uid: String, servicioId: String) {
        if (!esUidSincronizable(uid) || servicioId.isBlank()) return
        try {
            FirebaseFirestore.getInstance()
                .collection("usuarios").document(uid)
                .collection("servicios").document(servicioId)
                .delete()
        } catch (_: Exception) {
        }
    }

    fun observarServiciosUsuarioEnNube(
        context: Context,
        uid: String,
        onCambio: (List<ServicioActivoItem>) -> Unit
    ): ListenerRegistration? {
        if (!esUidSincronizable(uid)) return null

        return FirebaseFirestore.getInstance()
            .collection("usuarios").document(uid)
            .collection("servicios")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    onCambio(cargarTodos(context))
                    return@addSnapshotListener
                }

                val ahora = System.currentTimeMillis()
                val remotosVigentes = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id")?.ifBlank { null } ?: doc.id
                    val inicio = doc.getLong("inicioMillis") ?: 0L
                    if (inicio <= 0L) return@mapNotNull null
                    val anulado = doc.getBoolean("anulado") ?: false
                    val anuladoEn = doc.getLong("anuladoEnMillis") ?: 0L

                    if (anulado) {
                        val baseAnulacion = if (anuladoEn > 0L) anuladoEn else inicio
                        if ((ahora - baseAnulacion) >= EXPIRACION_ANULADOS_MS) {
                            eliminarServicioEnFirestore(uid, id)
                            return@mapNotNull null
                        }
                    }

                    ServicioActivoItem(
                        id = id,
                        uid = doc.getString("uid") ?: uid,
                        tipoComprobante = doc.getString("tipoComprobante") ?: "Boleta",
                        documentoFiscal = doc.getString("documentoFiscal") ?: "",
                        cliente = doc.getString("cliente") ?: "",
                        correo = doc.getString("correo") ?: "",
                        direccion = doc.getString("direccion") ?: "",
                        servicio = doc.getString("servicio") ?: "",
                        totalPen = doc.getDouble("totalPen") ?: 0.0,
                        inicioMillis = inicio,
                        finMillis = doc.getLong("finMillis") ?: (inicio + TimeUnit.DAYS.toMillis(1)),
                        finVentanaEdicionMillis = doc.getLong("finVentanaEdicionMillis")
                            ?: (inicio + VENTANA_REVISION_MS),
                        anulado = anulado,
                        anuladoEnMillis = anuladoEn,
                        motivoAnulacion = doc.getString("motivoAnulacion") ?: "",
                        rutaPdf = doc.getString("rutaPdf")?.takeIf { it.isNotBlank() },
                        alertaVencidaMostrada = doc.getBoolean("alertaVencidaMostrada") ?: false
                    )
                }

                val localesDeOtros = cargarTodosSinPurgar(context).filter { it.uid != uid }
                val combinados = (remotosVigentes + localesDeOtros).sortedByDescending { it.inicioMillis }
                reemplazarListaYPurgar(context, combinados)
                onCambio(cargarTodos(context))
            }
    }

    fun observarValoracionesEnNube(
        context: Context,
        onCambio: (List<ValoracionAppItem>) -> Unit
    ): ListenerRegistration {
        return FirebaseFirestore.getInstance()
            .collection("valoraciones_app")
            .orderBy("timestampMillis", Query.Direction.DESCENDING)
            .limit(30)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    onCambio(cargarValoraciones(context))
                    return@addSnapshotListener
                }
                val remotos = snapshot.documents.map { doc ->
                    ValoracionAppItem(
                        id = doc.getString("id")?.ifBlank { null } ?: doc.id,
                        uid = doc.getString("uid") ?: "",
                        autor = doc.getString("autor") ?: "Cliente TechCorp",
                        estrellas = (doc.getLong("estrellas") ?: 5L).toInt().coerceIn(1, 5),
                        comentario = doc.getString("comentario") ?: "",
                        fechaTexto = doc.getString("fechaTexto") ?: ""
                    )
                }
                if (remotos.isNotEmpty()) {
                    reemplazarValoraciones(context, remotos)
                }
                onCambio(cargarValoraciones(context))
            }
    }

    fun reemplazarListaYPurgar(
        context: Context,
        lista: List<ServicioActivoItem>,
        ahoraMillis: Long = System.currentTimeMillis()
    ) {
        val vigentes = lista.filter { item ->
            if (!item.anulado) {
                true
            } else {
                val baseAnulacion = if (item.anuladoEnMillis > 0L) item.anuladoEnMillis else item.inicioMillis
                (ahoraMillis - baseAnulacion) < EXPIRACION_ANULADOS_MS
            }
        }
        guardarTodos(context, vigentes)
    }

    fun reemplazarValoraciones(context: Context, lista: List<ValoracionAppItem>) {
        val arr = JSONArray()
        lista.forEach { v ->
            arr.put(
                JSONObject().apply {
                    put("id", v.id)
                    put("uid", v.uid)
                    put("autor", v.autor)
                    put("estrellas", v.estrellas)
                    put("comentario", v.comentario)
                    put("fechaTexto", v.fechaTexto)
                }
            )
        }
        context.getSharedPreferences(PREFS_SERVICIOS, Context.MODE_PRIVATE).edit {
            putString(KEY_VALORACIONES_JSON, arr.toString())
        }
    }

    fun duracionMillisPorServicio(servicio: String, semanas: Int): Long {
        val lower = servicio.lowercase()
        return when {
            "startup" in lower -> TimeUnit.DAYS.toMillis(1)
            "business" in lower -> TimeUnit.DAYS.toMillis(2)
            "enterprise" in lower -> TimeUnit.DAYS.toMillis(3)
            semanas > 0 -> TimeUnit.DAYS.toMillis((semanas.coerceAtMost(8) * 2L))
            else -> TimeUnit.DAYS.toMillis(1)
        }
    }

    fun limpiarAnuladosExpirados(
        context: Context,
        ahoraMillis: Long = System.currentTimeMillis()
    ): List<ServicioActivoItem> {
        val todos = cargarTodosSinPurgar(context)
        val vigentes = todos.filter { item ->
            if (!item.anulado) {
                true
            } else {
                val baseAnulacion = if (item.anuladoEnMillis > 0L) item.anuladoEnMillis else item.inicioMillis
                (ahoraMillis - baseAnulacion) < EXPIRACION_ANULADOS_MS
            }
        }
        if (vigentes.size != todos.size) {
            guardarTodos(context, vigentes)
        }
        return vigentes
    }

    private fun cargarTodosSinPurgar(context: Context): List<ServicioActivoItem> {
        val prefs = context.getSharedPreferences(PREFS_SERVICIOS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SERVICIOS_JSON, "[]").orEmpty()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val inicio = obj.optLong("inicioMillis", 0L)
                    add(
                        ServicioActivoItem(
                            id = obj.optString("id"),
                            uid = obj.optString("uid"),
                            tipoComprobante = obj.optString("tipoComprobante", "Boleta"),
                            documentoFiscal = obj.optString("documentoFiscal"),
                            cliente = obj.optString("cliente"),
                            correo = obj.optString("correo", ""),
                            direccion = obj.optString("direccion", ""),
                            servicio = obj.optString("servicio"),
                            totalPen = obj.optDouble("totalPen", 0.0),
                            inicioMillis = inicio,
                            finMillis = obj.optLong("finMillis", inicio + TimeUnit.DAYS.toMillis(1)),
                            finVentanaEdicionMillis = obj.optLong(
                                "finVentanaEdicionMillis",
                                inicio + VENTANA_REVISION_MS
                            ),
                            anulado = obj.optBoolean("anulado", false),
                            anuladoEnMillis = obj.optLong("anuladoEnMillis", 0L),
                            motivoAnulacion = obj.optString("motivoAnulacion", ""),
                            rutaPdf = obj.optString("rutaPdf").takeIf { it.isNotBlank() },
                            alertaVencidaMostrada = obj.optBoolean("alertaVencidaMostrada", false)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun cargarTodos(context: Context): List<ServicioActivoItem> {
        return limpiarAnuladosExpirados(context, System.currentTimeMillis())
    }

    private fun guardarTodos(context: Context, lista: List<ServicioActivoItem>) {
        val arr = JSONArray()
        lista.forEach { item ->
            val obj = JSONObject().apply {
                put("id", item.id)
                put("uid", item.uid)
                put("tipoComprobante", item.tipoComprobante)
                put("documentoFiscal", item.documentoFiscal)
                put("cliente", item.cliente)
                put("correo", item.correo)
                put("direccion", item.direccion)
                put("servicio", item.servicio)
                put("totalPen", item.totalPen)
                put("inicioMillis", item.inicioMillis)
                put("finMillis", item.finMillis)
                put("finVentanaEdicionMillis", item.finVentanaEdicionMillis)
                put("anulado", item.anulado)
                put("anuladoEnMillis", item.anuladoEnMillis)
                put("motivoAnulacion", item.motivoAnulacion)
                put("rutaPdf", item.rutaPdf.orEmpty())
                put("alertaVencidaMostrada", item.alertaVencidaMostrada)
            }
            arr.put(obj)
        }
        context.getSharedPreferences(PREFS_SERVICIOS, Context.MODE_PRIVATE).edit {
            putString(KEY_SERVICIOS_JSON, arr.toString())
        }
    }

    fun registrarServicioEmitido(
        context: Context,
        uid: String,
        tipoComprobante: String,
        documentoFiscal: String,
        cliente: String,
        servicio: String,
        totalPen: Double,
        semanas: Int,
        rutaPdf: String?,
        correo: String = "",
        direccion: String = ""
    ): ServicioActivoItem {
        val ahora = System.currentTimeMillis()
        val duracion = duracionMillisPorServicio(servicio, semanas)
        val nuevo = ServicioActivoItem(
            id = "srv_${ahora}_${(100..999).random()}",
            uid = uid,
            tipoComprobante = tipoComprobante,
            documentoFiscal = documentoFiscal,
            cliente = cliente,
            correo = correo,
            direccion = direccion,
            servicio = servicio,
            totalPen = totalPen,
            inicioMillis = ahora,
            finMillis = ahora + duracion,
            finVentanaEdicionMillis = ahora + VENTANA_REVISION_MS,
            anulado = false,
            anuladoEnMillis = 0L,
            motivoAnulacion = "",
            rutaPdf = rutaPdf,
            alertaVencidaMostrada = false
        )
        val actual = cargarTodos(context).toMutableList()
        actual.add(0, nuevo)
        guardarTodos(context, actual)
        sincronizarServicioEnFirestore(nuevo)
        return nuevo
    }

    fun editarServicioSiEnVentana(
        context: Context,
        id: String,
        nuevoServicio: String,
        nuevaDireccion: String
    ): Pair<Boolean, String> {
        val ahora = System.currentTimeMillis()
        var ok = false
        var msg = "No se pudo editar el servicio."
        var editado: ServicioActivoItem? = null
        val actualizada = cargarTodos(context).map { item ->
            if (item.id == id) {
                if (item.anulado) {
                    msg = "El servicio ya está anulado."
                    item
                } else if (ahora >= item.finVentanaEdicionMillis) {
                    msg = "La ventana de 1 hora concluyó: el servicio ya está APROBADO / EN PRODUCCIÓN."
                    item
                } else {
                    ok = true
                    msg = "Servicio actualizado dentro del plazo de 1 hora."
                    val actualizado = item.copy(
                        servicio = nuevoServicio.trim().ifBlank { item.servicio },
                        direccion = nuevaDireccion.trim().ifBlank { item.direccion }
                    )
                    editado = actualizado
                    actualizado
                }
            } else {
                item
            }
        }
        if (ok) {
            guardarTodos(context, actualizada)
            editado?.let { sincronizarServicioEnFirestore(it) }
        }
        return ok to msg
    }

    fun anularServicioSiEnVentana(
        context: Context,
        id: String,
        motivo: String = "Anulado dentro de la ventana de 1 hora"
    ): Pair<Boolean, String> {
        val ahora = System.currentTimeMillis()
        var ok = false
        var msg = "No se pudo anular el servicio."
        var anuladoItem: ServicioActivoItem? = null
        val actualizada = cargarTodos(context).map { item ->
            if (item.id == id) {
                if (item.anulado) {
                    msg = "El servicio ya figura como ANULADO."
                    item
                } else if (ahora >= item.finVentanaEdicionMillis) {
                    msg = "Plazo vencido (1 hora): el servicio ya pasó a APROBADO / EN PRODUCCIÓN y no puede anularse."
                    item
                } else {
                    ok = true
                    msg = "Servicio anulado y movido a Servicios Anulados (expira en 10 días)."
                    val actualizado = item.copy(
                        anulado = true,
                        anuladoEnMillis = ahora,
                        motivoAnulacion = motivo.trim()
                    )
                    anuladoItem = actualizado
                    actualizado
                }
            } else {
                item
            }
        }
        if (ok) {
            guardarTodos(context, actualizada)
            anuladoItem?.let { sincronizarServicioEnFirestore(it) }
        }
        return ok to msg
    }

    fun marcarAlertaMostrada(context: Context, id: String) {
        var modificado: ServicioActivoItem? = null
        val actual = cargarTodos(context).map {
            if (it.id == id) {
                val upd = it.copy(alertaVencidaMostrada = true)
                modificado = upd
                upd
            } else {
                it
            }
        }
        guardarTodos(context, actual)
        modificado?.let { sincronizarServicioEnFirestore(it) }
    }

    fun renovarServicio(context: Context, id: String, extraMillis: Long = TimeUnit.DAYS.toMillis(1)) {
        val ahora = System.currentTimeMillis()
        var renovado: ServicioActivoItem? = null
        val actual = cargarTodos(context).map {
            if (it.id == id) {
                val base = maxOf(it.finMillis, ahora)
                val upd = it.copy(finMillis = base + extraMillis, alertaVencidaMostrada = false)
                renovado = upd
                upd
            } else {
                it
            }
        }
        guardarTodos(context, actual)
        renovado?.let { sincronizarServicioEnFirestore(it) }
    }

    fun cargarValoraciones(context: Context): List<ValoracionAppItem> {
        val prefs = context.getSharedPreferences(PREFS_SERVICIOS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_VALORACIONES_JSON, "[]").orEmpty()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        ValoracionAppItem(
                            id = obj.optString("id"),
                            uid = obj.optString("uid"),
                            autor = obj.optString("autor", "Usuario TechCorp"),
                            estrellas = obj.optInt("estrellas", 5).coerceIn(1, 5),
                            comentario = obj.optString("comentario", ""),
                            fechaTexto = obj.optString("fechaTexto", "")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun guardarValoracion(
        context: Context,
        uid: String,
        autor: String,
        estrellas: Int,
        comentario: String
    ): ValoracionAppItem {
        val limpioEstrellas = estrellas.coerceIn(1, 5)
        val limpioComentario = comentario.trim()
        val fecha = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
        val autorLimpio = autor.trim().ifBlank { "Usuario TechCorp" }
        val item = ValoracionAppItem(
            id = "val_${System.currentTimeMillis()}_${(100..999).random()}",
            uid = uid,
            autor = autorLimpio,
            estrellas = limpioEstrellas,
            comentario = limpioComentario,
            fechaTexto = fecha
        )

        val actual = cargarValoraciones(context).toMutableList()
        actual.add(0, item)
        reemplazarValoraciones(context, actual)

        if (esUidSincronizable(uid)) {
            try {
                FirebaseFirestore.getInstance()
                    .collection("valoraciones_app")
                    .document(item.id)
                    .set(
                        mapOf(
                            "id" to item.id,
                            "uid" to item.uid,
                            "autor" to item.autor,
                            "estrellas" to item.estrellas,
                            "comentario" to item.comentario,
                            "fechaTexto" to item.fechaTexto,
                            "timestampMillis" to System.currentTimeMillis()
                        )
                    )
            } catch (_: Exception) {
            }
        }

        return item
    }
}

fun formatearHoraGeneracion(millis: Long): String {
    if (millis <= 0L) return "--:--"
    return SimpleDateFormat("dd/MM/yyyy • HH:mm:ss", Locale.getDefault()).format(Date(millis))
}

fun formatearTiempoDetallado(restanteMs: Long): String {
    val totalSeg = (restanteMs / 1000L).coerceAtLeast(0L)
    val dias = totalSeg / 86400L
    val horas = (totalSeg % 86400L) / 3600L
    val minutos = (totalSeg % 3600L) / 60L
    val segundos = totalSeg % 60L
    return if (dias > 0L) {
        "${dias}d ${"%02d".format(horas)}h ${"%02d".format(minutos)}m ${"%02d".format(segundos)}s"
    } else {
        "${"%02d".format(horas)}h ${"%02d".format(minutos)}m ${"%02d".format(segundos)}s"
    }
}

fun abrirPdfComprobante(context: Context, rutaPdf: String) {
    try {
        val archivo = File(rutaPdf)
        if (!archivo.exists()) return
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            archivo
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Abrir comprobante PDF"))
    } catch (_: Exception) {
    }
}

fun imprimirComprobantePdf(context: Context, rutaPdf: String, tituloDoc: String) {
    try {
        val archivo = File(rutaPdf)
        if (!archivo.exists()) return
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            archivo
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, tituloDoc)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Imprimir o compartir PDF"))
    } catch (_: Exception) {
    }
}

fun abrirWhatsAppProgramador(context: Context, servicio: ServicioActivoItem) {
    val texto = if (servicio.anulado) {
        Uri.encode(
            "Hola, deseo retomar el servicio '${servicio.servicio}' (${servicio.tipoComprobante} - ${servicio.cliente}) que había sido anulado. ¿Me ayudas a activarlo nuevamente?"
        )
    } else {
        Uri.encode(
            "Hola, el tiempo de mi servicio activo '${servicio.servicio}' (${servicio.tipoComprobante} - ${servicio.cliente}) finalizó. ¿Me ayudas con la renovación o seguimiento?"
        )
    }
    try {
        val intent = Intent(Intent.ACTION_VIEW, "https://wa.me/$WHATSAPP_DEV_E164?text=$texto".toUri())
        context.startActivity(intent)
    } catch (_: Exception) {
    }
}

@Composable
fun ModalServicioFinalizadoTechCorp(
    servicio: ServicioActivoItem,
    onDismiss: () -> Unit,
    onRenovar24h: () -> Unit
) {
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TechSurfaceDark,
        titleContentColor = Color.White,
        textContentColor = TechTextLight,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.border(
            BorderStroke(
                1.8.dp,
                Brush.linearGradient(listOf(TechCyanAccent, TechPurpleGlow))
            ),
            RoundedCornerShape(18.dp)
        ),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(TechPurplePrimary.copy(alpha = 0.35f))
                        .border(BorderStroke(1.2.dp, TechCyanAccent), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.HourglassBottom,
                        contentDescription = null,
                        tint = TechCyanAccent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (servicio.anulado) "Servicio Anulado" else "Tiempo Finalizado",
                    style = TituloStyle.copy(fontSize = 20.sp, lineHeight = 25.sp),
                    color = Color.White
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = TechCardDark,
                    border = BorderStroke(1.dp, TechPurpleGlow.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = servicio.servicio,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "${servicio.tipoComprobante} • ${servicio.cliente}",
                            fontSize = 12.sp,
                            color = TechCyanAccent
                        )
                        Text(
                            text = "Monto: S/. ${"%.2f".format(servicio.totalPen)}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TechSuccessGreen
                        )
                    }
                }

                Text(
                    text = if (servicio.anulado) {
                        "Este servicio figura como ANULADO. Si deseas retomarlo, comunícate por WhatsApp con el programador."
                    } else {
                        "El ciclo programado para este servicio ha concluido. Si deseas continuar o solicitar asistencia directa, contacta al programador."
                    },
                    style = ParrafoStyle.copy(fontSize = 14.sp, lineHeight = 20.sp),
                    color = TechTextLight
                )

                Button(
                    onClick = { abrirWhatsAppProgramador(context, servicio) },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TechPurplePrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Chat,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (servicio.anulado) {
                                "WhatsApp para Retomar ($WHATSAPP_DEV_FORMATO)"
                            } else {
                                "WhatsApp Dev ($WHATSAPP_DEV_FORMATO)"
                            },
                            fontSize = 12.5.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!servicio.anulado) {
                    OutlinedButton(
                        onClick = onRenovar24h,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.2.dp, TechCyanAccent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Extender +24h ciclo",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = TechCyanAccent
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Entendido", color = TechTextMuted, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
fun VistaServiciosActivos(
    usuarioActualUid: String,
    nombreUsuario: String,
    onIrAAnulados: () -> Unit = {}
) {
    val context = LocalContext.current
    var servicios by remember { mutableStateOf(ServiciosActivosManager.cargarTodos(context)) }
    var ahoraMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var servicioModalAbierto by remember { mutableStateOf<ServicioActivoItem?>(null) }
    var servicioParaEditar by remember { mutableStateOf<ServicioActivoItem?>(null) }
    var editServicioTexto by remember { mutableStateOf("") }
    var editDireccionTexto by remember { mutableStateOf("") }
    var mensajeReglaPopUp by remember { mutableStateOf<String?>(null) }

    DisposableEffect(usuarioActualUid) {
        servicios = ServiciosActivosManager.cargarTodos(context)
        val reg = ServiciosActivosManager.observarServiciosUsuarioEnNube(context, usuarioActualUid) { actualizados ->
            servicios = actualizados
        }
        onDispose { reg?.remove() }
    }

    LaunchedEffect(Unit) {
        while (true) {
            ahoraMillis = System.currentTimeMillis()
            val listaActual = ServiciosActivosManager.cargarTodos(context)
            servicios = listaActual

            val recienVencido = listaActual.firstOrNull { item ->
                val perteneceUsuario = usuarioActualUid.isBlank() || item.uid == usuarioActualUid
                perteneceUsuario && !item.anulado && ahoraMillis >= item.finMillis && !item.alertaVencidaMostrada
            }
            if (recienVencido != null && servicioModalAbierto == null) {
                ServiciosActivosManager.marcarAlertaMostrada(context, recienVencido.id)
                servicios = ServiciosActivosManager.cargarTodos(context)
                servicioModalAbierto = recienVencido
            }
            delay(1000L)
        }
    }

    val serviciosActivosUsuario = remember(servicios, usuarioActualUid) {
        servicios.filter { item ->
            !item.anulado && (usuarioActualUid.isBlank() || item.uid == usuarioActualUid)
        }
    }

    if (mensajeReglaPopUp != null) {
        AlertDialog(
            onDismissRequest = { mensajeReglaPopUp = null },
            containerColor = TechSurfaceDark,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.border(BorderStroke(1.5.dp, TechAmberWarn), RoundedCornerShape(16.dp)),
            title = {
                Text("Ventana de 1 Hora", style = TituloStyle.copy(fontSize = 18.sp), color = TechAmberWarn)
            },
            text = {
                Text(
                    text = mensajeReglaPopUp!!,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = TechTextLight
                )
            },
            confirmButton = {
                Button(
                    onClick = { mensajeReglaPopUp = null },
                    colors = ButtonDefaults.buttonColors(containerColor = TechPurplePrimary)
                ) {
                    Text("Entendido", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (servicioParaEditar != null) {
        val target = servicioParaEditar!!
        AlertDialog(
            onDismissRequest = { servicioParaEditar = null },
            containerColor = TechSurfaceDark,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.border(BorderStroke(1.5.dp, TechCyanAccent), RoundedCornerShape(16.dp)),
            title = {
                Text("Editar Servicio (Plazo 1h)", style = TituloStyle.copy(fontSize = 18.sp), color = TechCyanAccent)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Solo se permite modificar mientras el cronómetro de 1 hora esté en EN REVISIÓN.",
                        fontSize = 12.sp,
                        color = TechAmberWarn
                    )
                    CampoMaterialTech(
                        valor = editServicioTexto,
                        onValorChange = { editServicioTexto = it },
                        etiqueta = "Servicio / Detalle *",
                        icono = Icons.Outlined.Description
                    )
                    CampoMaterialTech(
                        valor = editDireccionTexto,
                        onValorChange = { editDireccionTexto = it },
                        etiqueta = "Dirección de entrega *",
                        icono = Icons.Outlined.LocationOn
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val (ok, msg) = ServiciosActivosManager.editarServicioSiEnVentana(
                            context = context,
                            id = target.id,
                            nuevoServicio = editServicioTexto,
                            nuevaDireccion = editDireccionTexto
                        )
                        servicios = ServiciosActivosManager.cargarTodos(context)
                        servicioParaEditar = null
                        mensajeReglaPopUp = msg
                        if (!ok) {
                            ahoraMillis = System.currentTimeMillis()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TechPurplePrimary)
                ) {
                    Text("Guardar Cambios", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { servicioParaEditar = null }) {
                    Text("Cancelar", color = TechTextMuted)
                }
            }
        )
    }

    if (servicioModalAbierto != null) {
        val srvModal = servicioModalAbierto!!
        ModalServicioFinalizadoTechCorp(
            servicio = srvModal,
            onDismiss = { servicioModalAbierto = null },
            onRenovar24h = {
                ServiciosActivosManager.renovarServicio(context, srvModal.id)
                servicios = ServiciosActivosManager.cargarTodos(context)
                servicioModalAbierto = null
            }
        )
    }

    ContenedorSeccionEstilizado(
        titulo = "Servicios Activos",
        subtitulo = "ESTADOS POR TIEMPO & VENTANA 1H // TECHCORP"
    ) {
        OutlinedButton(
            onClick = onIrAAnulados,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, TechErrorRed.copy(alpha = 0.7f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
        ) {
            Icon(Icons.Outlined.CancelPresentation, contentDescription = null, tint = TechErrorRed, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Ver Servicios Anulados (10 días)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TechErrorRed)
        }

        if (serviciosActivosUsuario.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = TechSurfaceDark,
                border = BorderStroke(1.dp, TechPurpleGlow.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = TechCyanAccent,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Aún no tienes servicios activos emitidos${if (nombreUsuario.isNotBlank()) " para $nombreUsuario" else ""}.",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Al emitir una Boleta o Factura aparecerá aquí con su hora de generación y cronómetro según el servicio.",
                        fontSize = 13.sp,
                        color = TechTextMuted,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            serviciosActivosUsuario.forEach { srv ->
                val estadoActual = srv.estadoActual(ahoraMillis)
                val enRevision1h = srv.puedeModificarOAnular(ahoraMillis)
                val restanteVentana1hMs = (srv.finVentanaEdicionMillis - ahoraMillis).coerceAtLeast(0L)
                val restanteCicloMs = (srv.finMillis - ahoraMillis).coerceAtLeast(0L)

                val badgeColor = if (enRevision1h) TechAmberWarn else TechSuccessGreen
                val cronometroTexto = if (enRevision1h) {
                    formatearTiempoDetallado(restanteVentana1hMs)
                } else {
                    formatearTiempoDetallado(restanteCicloMs)
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = TechSurfaceDark,
                    border = BorderStroke(1.3.dp, badgeColor.copy(alpha = 0.75f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = srv.servicio,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "${srv.tipoComprobante} • ${srv.documentoFiscal} • S/. ${"%.2f".format(srv.totalPen)}",
                                    fontSize = 12.sp,
                                    color = TechTextMuted
                                )
                                Text(
                                    text = "Generado: ${formatearHoraGeneracion(srv.inicioMillis)}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TechCyanAccent
                                )
                                if (srv.direccion.isNotBlank()) {
                                    Text(
                                        text = "Dir: ${srv.direccion}",
                                        fontSize = 11.sp,
                                        color = TechTextLight.copy(alpha = 0.85f)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = TechCardDark,
                                border = BorderStroke(1.dp, badgeColor)
                            ) {
                                Text(
                                    text = estadoActual,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = badgeColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = TechCardDark,
                            border = BorderStroke(1.dp, TechPurpleGlow.copy(alpha = 0.4f))
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = if (enRevision1h) {
                                        "VENTANA PARA EDITAR / ANULAR (1H): EN REVISIÓN → PRODUCCIÓN"
                                    } else {
                                        "EN PRODUCCIÓN • DURACIÓN SEGÚN SERVICIO"
                                    },
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.7.sp,
                                    color = badgeColor,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = cronometroTexto,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (!enRevision1h) {
                                        mensajeReglaPopUp = "Este servicio ya superó la ventana de 1 hora y está en APROBADO / EN PRODUCCIÓN; ya no se puede modificar."
                                    } else {
                                        mensajeReglaPopUp = "Puedes modificar este servicio mientras el cronómetro de 1 hora esté activo. Tras cumplirse la hora pasará a APROBADO / EN PRODUCCIÓN y no podrá modificarse."
                                        editServicioTexto = srv.servicio
                                        editDireccionTexto = srv.direccion
                                        servicioParaEditar = srv
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (enRevision1h) TechCyanAccent else TechTextMuted.copy(alpha = 0.4f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "Editar servicio",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (enRevision1h) TechCyanAccent else TechTextMuted
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    if (!enRevision1h) {
                                        mensajeReglaPopUp = "Este servicio ya pasó a APROBADO / EN PRODUCCIÓN tras la hora inicial y ya no se puede anular."
                                    } else {
                                        val (_, msg) = ServiciosActivosManager.anularServicioSiEnVentana(
                                            context = context,
                                            id = srv.id
                                        )
                                        servicios = ServiciosActivosManager.cargarTodos(context)
                                        mensajeReglaPopUp = msg
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (enRevision1h) TechErrorRed else TechTextMuted.copy(alpha = 0.4f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "Anular servicio",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (enRevision1h) TechErrorRed else TechTextMuted
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!srv.rutaPdf.isNullOrBlank()) {
                                OutlinedButton(
                                    onClick = { abrirPdfComprobante(context, srv.rutaPdf) },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, TechCyanAccent),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Ver PDF", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TechCyanAccent)
                                }
                            }

                            Button(
                                onClick = { servicioModalAbierto = srv },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = TechPurplePrimary),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = if (restanteCicloMs <= 0L) "Ver Alerta" else "Soporte Dev",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VistaServiciosAnulados(
    usuarioActualUid: String,
    nombreUsuario: String
) {
    val context = LocalContext.current
    var servicios by remember { mutableStateOf(ServiciosActivosManager.cargarTodos(context)) }

    DisposableEffect(usuarioActualUid) {
        servicios = ServiciosActivosManager.cargarTodos(context)
        val reg = ServiciosActivosManager.observarServiciosUsuarioEnNube(context, usuarioActualUid) { actualizados ->
            servicios = actualizados
        }
        onDispose { reg?.remove() }
    }

    LaunchedEffect(Unit) {
        while (true) {
            servicios = ServiciosActivosManager.cargarTodos(context)
            delay(5000L)
        }
    }

    val anuladosUsuario = remember(servicios, usuarioActualUid) {
        servicios.filter { item ->
            item.anulado && (usuarioActualUid.isBlank() || item.uid == usuarioActualUid)
        }
    }

    ContenedorSeccionEstilizado(
        titulo = "Servicios Anulados",
        subtitulo = "HISTORIAL POR USUARIO • EXPIRA EN 10 DÍAS"
    ) {
        if (anuladosUsuario.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = TechSurfaceDark,
                border = BorderStroke(1.dp, TechPurpleGlow.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "No tienes servicios anulados${if (nombreUsuario.isNotBlank()) " para $nombreUsuario" else ""}.",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Los servicios anulados dentro de su hora se conservan aquí por 10 días.",
                        fontSize = 12.sp,
                        color = TechTextMuted,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            anuladosUsuario.forEach { srv ->
                val fechaAnulacion = formatearHoraGeneracion(
                    if (srv.anuladoEnMillis > 0L) srv.anuladoEnMillis else srv.inicioMillis
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = TechSurfaceDark,
                    border = BorderStroke(1.3.dp, TechErrorRed.copy(alpha = 0.75f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = srv.servicio,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "${srv.tipoComprobante} • ${srv.documentoFiscal} • S/. ${"%.2f".format(srv.totalPen)}",
                                    fontSize = 12.sp,
                                    color = TechTextMuted
                                )
                                Text(
                                    text = "Anulado el: $fechaAnulacion • Se purga a los 10 días",
                                    fontSize = 11.sp,
                                    color = TechTextMuted
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFF450A0A).copy(alpha = 0.75f),
                                border = BorderStroke(1.dp, TechErrorRed)
                            ) {
                                Text(
                                    text = "ANULADO",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = TechErrorRed,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Button(
                            onClick = { abrirWhatsAppProgramador(context, srv) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = TechPurplePrimary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Retomar por WhatsApp Dev",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BloqueValoranosProduccion(
    usuarioActualUid: String,
    nombreUsuario: String,
    urlExternaValoracion: String = "https://play.google.com/store"
) {
    val context = LocalContext.current
    val sesionValida = usuarioActualUid.isNotBlank() &&
            !usuarioActualUid.startsWith("offline_") &&
            usuarioActualUid != "invitado" &&
            usuarioActualUid != "anonimo"

    if (!sesionValida) {
        ContenedorSeccionEstilizado(
            titulo = "Valoranos",
            subtitulo = "COMUNIDAD TECHCORP // SESIÓN REQUERIDA"
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = TechSurfaceDark,
                border = BorderStroke(1.dp, TechPurpleGlow.copy(alpha = 0.45f))
            ) {
                Text(
                    text = "Inicia sesión con tu cuenta para ver y publicar valoraciones de la comunidad.",
                    fontSize = 13.sp,
                    color = TechTextMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
        return
    }

    val nombreUsuarioVisible = nombreUsuario.trim().ifBlank { "Usuario TechCorp" }
    var valoraciones by remember { mutableStateOf(ServiciosActivosManager.cargarValoraciones(context)) }
    var estrellasSel by remember { mutableIntStateOf(5) }
    var comentario by remember { mutableStateOf("") }

    var mostrarPopupValoracion by remember { mutableStateOf(false) }
    var tituloPopupValoracion by remember { mutableStateOf("") }
    var mensajePopupValoracion by remember { mutableStateOf("") }
    var detallePopupValoracion by remember { mutableStateOf("") }
    var esExitoPopupValoracion by remember { mutableStateOf(false) }

    DisposableEffect(usuarioActualUid) {
        valoraciones = ServiciosActivosManager.cargarValoraciones(context)
        val reg = ServiciosActivosManager.observarValoracionesEnNube(context) { actualizadas ->
            valoraciones = actualizadas
        }
        onDispose { reg.remove() }
    }

    val promedio = remember(valoraciones) {
        if (valoraciones.isEmpty()) 5.0 else valoraciones.map { it.estrellas }.average()
    }

    if (mostrarPopupValoracion) {
        val colorAcento = if (esExitoPopupValoracion) TechCyanAccent else TechAmberWarn
        val gradienteCabecera = if (esExitoPopupValoracion) {
            Brush.horizontalGradient(listOf(Color(0xFF2E1065), TechPurplePrimary, Color(0xFF0369A1)))
        } else {
            Brush.horizontalGradient(listOf(Color(0xFF2E1065), Color(0xFF4C1D95), Color(0xFF78350F)))
        }

        AlertDialog(
            onDismissRequest = { mostrarPopupValoracion = false },
            containerColor = TechSurfaceDark,
            titleContentColor = Color.White,
            textContentColor = TechTextLight,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(BorderStroke(1.5.dp, colorAcento), RoundedCornerShape(16.dp)),
            title = null,
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(gradienteCabecera)
                            .border(BorderStroke(1.dp, colorAcento.copy(alpha = 0.7f)), RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tituloPopupValoracion,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "✕",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(TechCardDark.copy(alpha = 0.45f))
                                .clickable { mostrarPopupValoracion = false }
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = TechCardDark,
                        border = BorderStroke(1.dp, TechPurpleGlow.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = mensajePopupValoracion,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (esExitoPopupValoracion) TechSuccessGreen else TechAmberWarn
                            )
                            if (detallePopupValoracion.isNotBlank()) {
                                HorizontalDivider(color = TechPurpleGlow.copy(alpha = 0.25f))
                                Text(
                                    text = detallePopupValoracion,
                                    fontSize = 12.5.sp,
                                    lineHeight = 18.sp,
                                    color = Color(0xFFE0F2FE)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Button(
                            onClick = { mostrarPopupValoracion = false },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = TechPurplePrimary),
                            border = BorderStroke(1.dp, TechCyanAccent.copy(alpha = 0.7f)),
                            contentPadding = PaddingValues(horizontal = 30.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "Aceptar",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            },
            confirmButton = {}
        )
    }

    ContenedorSeccionEstilizado(
        titulo = "Valoranos",
        subtitulo = "OPINIONES DE LA COMUNIDAD // TECHCORP"
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = TechCardDark,
            border = BorderStroke(1.dp, TechCyanAccent.copy(alpha = 0.5f))
        ) {
            Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "${"%.1f".format(promedio)} / 5.0 ★",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TechAmberWarn
                )
                Text(
                    text = "${valoraciones.size} valoración(es) de la comunidad",
                    fontSize = 12.sp,
                    color = TechTextMuted
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Text(
            text = "Selecciona tu calificación (1 a 5 estrellas):",
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = TechCyanAccent
        )
        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            (1..5).forEach { n ->
                val activa = n <= estrellasSel
                Icon(
                    imageVector = if (activa) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                    contentDescription = "$n estrellas",
                    tint = if (activa) TechAmberWarn else TechTextMuted,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable { estrellasSel = n }
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        CampoMaterialTech(
            valor = comentario,
            onValorChange = { comentario = it },
            etiqueta = "Tu comentario (mínimo 10 letras)",
            icono = Icons.Outlined.RateReview,
            unaLinea = false
        )

        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                val textoLimpio = comentario.trim()
                val cantidadLetras = textoLimpio.count { it.isLetter() }
                if (textoLimpio.isEmpty()) {
                    esExitoPopupValoracion = false
                    tituloPopupValoracion = "Comentario Vacío"
                    mensajePopupValoracion = "Tienes que rellenar el mensaje de tu comentario."
                    detallePopupValoracion = "Escribe tu opinión con al menos 10 letras antes de enviar."
                    mostrarPopupValoracion = true
                    return@Button
                }
                if (cantidadLetras < 10) {
                    esExitoPopupValoracion = false
                    tituloPopupValoracion = "Mínimo 10 Letras"
                    mensajePopupValoracion = "Tu comentario debe tener al menos 10 letras (llevas $cantidadLetras)."
                    detallePopupValoracion = "Completa el mensaje hasta alcanzar un mínimo de 10 letras."
                    mostrarPopupValoracion = true
                    return@Button
                }
                ServiciosActivosManager.guardarValoracion(
                    context = context,
                    uid = usuarioActualUid,
                    autor = nombreUsuarioVisible,
                    estrellas = estrellasSel,
                    comentario = comentario
                )
                comentario = ""
                esExitoPopupValoracion = true
                tituloPopupValoracion = "Valoración Publicada"
                mensajePopupValoracion = "¡Gracias! Tu valoración ya es visible para la comunidad."
                detallePopupValoracion = "Se registró con $estrellasSel estrella(s) y fecha/hora actual."
                mostrarPopupValoracion = true
            },
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = TechPurplePrimary),
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Text("Enviar Valoración", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }

        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, urlExternaValoracion.toUri()))
                } catch (_: Exception) {
                }
            },
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, TechCyanAccent),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Abrir Encuesta / Tienda Externa", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TechCyanAccent)
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = "Comentarios de la comunidad",
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFD8B4FE)
        )
        Spacer(Modifier.height(6.dp))

        if (valoraciones.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = TechSurfaceDark,
                border = BorderStroke(1.dp, TechPurpleGlow.copy(alpha = 0.4f))
            ) {
                Text(
                    text = "Aún no hay comentarios publicados.",
                    fontSize = 13.sp,
                    color = TechTextMuted,
                    modifier = Modifier.padding(12.dp)
                )
            }
        } else {
            valoraciones.forEach { v ->
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = TechSurfaceDark,
                    border = BorderStroke(1.dp, TechPurpleGlow.copy(alpha = 0.4f))
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "@${v.autor.removePrefix("@")}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "★".repeat(v.estrellas) + "☆".repeat(5 - v.estrellas),
                                fontSize = 13.sp,
                                color = TechAmberWarn
                            )
                        }
                        Text(v.comentario, fontSize = 13.sp, color = TechTextLight)
                        Text(v.fechaTexto, fontSize = 11.sp, color = TechTextMuted)
                    }
                }
            }
        }
    }
}
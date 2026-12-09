package com.example.techcorpapp

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import androidx.core.net.toUri
import com.example.techcorpapp.ui.theme.ParrafoStyle
import com.example.techcorpapp.ui.theme.TituloStyle
import com.google.firebase.firestore.FirebaseFirestore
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
private const val VENTANA_REVISION_MS = 60L * 60L * 1000L // 1 hora exacta
private const val EXPIRACION_ANULADOS_MS = 10L * 24L * 60L * 60L * 1000L // 10 días

data class ServicioActivoItem(
    val id: String,
    val uid: String,
    val tipoComprobante: String, // "Boleta" o "Factura"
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

    fun limpiarAnuladosExpirados(context: Context, ahoraMillis: Long = System.currentTimeMillis()): List<ServicioActivoItem> {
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
        context.getSharedPreferences(PREFS_SERVICIOS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SERVICIOS_JSON, arr.toString())
            .apply()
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
                    item.copy(
                        servicio = nuevoServicio.trim().ifBlank { item.servicio },
                        direccion = nuevaDireccion.trim().ifBlank { item.direccion }
                    )
                }
            } else {
                item
            }
        }
        if (ok) guardarTodos(context, actualizada)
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
                    item.copy(
                        anulado = true,
                        anuladoEnMillis = ahora,
                        motivoAnulacion = motivo.trim()
                    )
                }
            } else {
                item
            }
        }
        if (ok) guardarTodos(context, actualizada)
        return ok to msg
    }

    fun marcarAlertaMostrada(context: Context, id: String) {
        val actual = cargarTodos(context).map {
            if (it.id == id) it.copy(alertaVencidaMostrada = true) else it
        }
        guardarTodos(context, actual)
    }

    fun renovarServicio(context: Context, id: String, extraMillis: Long = TimeUnit.DAYS.toMillis(1)) {
        val ahora = System.currentTimeMillis()
        val actual = cargarTodos(context).map {
            if (it.id == id) {
                val base = maxOf(it.finMillis, ahora)
                it.copy(finMillis = base + extraMillis, alertaVencidaMostrada = false)
            } else {
                it
            }
        }
        guardarTodos(context, actual)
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
        val item = ValoracionAppItem(
            id = "val_${System.currentTimeMillis()}_${(100..999).random()}",
            uid = uid,
            autor = autor.trim().ifBlank { "Cliente TechCorp" },
            estrellas = limpioEstrellas,
            comentario = limpioComentario,
            fechaTexto = fecha
        )

        val actual = cargarValoraciones(context).toMutableList()
        actual.add(0, item)
        val arr = JSONArray()
        actual.forEach { v ->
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
        context.getSharedPreferences(PREFS_SERVICIOS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_VALORACIONES_JSON, arr.toString())
            .apply()

        try {
            FirebaseFirestore.getInstance()
                .collection("valoraciones_app")
                .document(item.id)
                .set(
                    mapOf(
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

fun enviarComprobantePorCorreo(
    context: Context,
    rutaPdf: String,
    correoDestino: String,
    tipoComprobante: String,
    cliente: String,
    detalle: String
) {
    try {
        val archivo = File(rutaPdf)
        if (!archivo.exists()) return
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            archivo
        )
        val destinoLimpio = correoDestino.trim()
        val asunto = "TechCorp — $tipoComprobante electrónica ($cliente)"
        val cuerpo = "Hola ${cliente.ifBlank { "cliente" }},\n\nAdjuntamos tu $tipoComprobante en PDF correspondiente a: $detalle.\n\nSaludos,\nTechCorp"

        val intentCorreo = Intent(Intent.ACTION_SEND).apply {
            type = "message/rfc822"
            if (destinoLimpio.isNotBlank()) {
                putExtra(Intent.EXTRA_EMAIL, arrayOf(destinoLimpio))
            }
            putExtra(Intent.EXTRA_SUBJECT, asunto)
            putExtra(Intent.EXTRA_TEXT, cuerpo)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val intentGmail = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            setPackage("com.google.android.gm")
            if (destinoLimpio.isNotBlank()) {
                putExtra(Intent.EXTRA_EMAIL, arrayOf(destinoLimpio))
            }
            putExtra(Intent.EXTRA_SUBJECT, asunto)
            putExtra(Intent.EXTRA_TEXT, cuerpo)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        if (intentGmail.resolveActivity(context.packageManager) != null) {
            context.startActivity(intentGmail)
        } else if (intentCorreo.resolveActivity(context.packageManager) != null) {
            context.startActivity(intentCorreo)
        } else {
            val intentCompartirPdf = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                if (destinoLimpio.isNotBlank()) {
                    putExtra(Intent.EXTRA_EMAIL, arrayOf(destinoLimpio))
                }
                putExtra(Intent.EXTRA_SUBJECT, asunto)
                putExtra(Intent.EXTRA_TEXT, cuerpo)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intentCompartirPdf, "Enviar comprobante por correo"))
        }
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

    LaunchedEffect(usuarioActualUid) {
        servicios = ServiciosActivosManager.cargarTodos(context)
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

    LaunchedEffect(usuarioActualUid) {
        servicios = ServiciosActivosManager.cargarTodos(context)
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
    var valoraciones by remember { mutableStateOf(ServiciosActivosManager.cargarValoraciones(context)) }
    var estrellasSel by remember { mutableIntStateOf(5) }
    var comentario by remember { mutableStateOf("") }
    var mensajeEnvio by remember { mutableStateOf("") }

    val promedio = remember(valoraciones) {
        if (valoraciones.isEmpty()) 5.0 else valoraciones.map { it.estrellas }.average()
    }

    ContenedorSeccionEstilizado(
        titulo = "Valoranos",
        subtitulo = "RESEÑAS CONSISTENTES // PRODUCCIÓN TECHCORP"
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
                    text = "${valoraciones.size} valoración(es) registradas en persistencia",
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
            onValorChange = { comentario = it; mensajeEnvio = "" },
            etiqueta = "¿Por qué sí o por qué no? (tu comentario)",
            icono = Icons.Outlined.RateReview,
            unaLinea = false
        )

        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                if (comentario.trim().length < 3) {
                    mensajeEnvio = "Escribe un breve comentario de por qué sí o por qué no (mín. 3 caracteres)."
                    return@Button
                }
                ServiciosActivosManager.guardarValoracion(
                    context = context,
                    uid = usuarioActualUid,
                    autor = nombreUsuario,
                    estrellas = estrellasSel,
                    comentario = comentario
                )
                valoraciones = ServiciosActivosManager.cargarValoraciones(context)
                comentario = ""
                mensajeEnvio = "✓ ¡Gracias! Valoración guardada de forma persistente."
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

        if (mensajeEnvio.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = mensajeEnvio,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (mensajeEnvio.startsWith("✓")) TechSuccessGreen else TechAmberWarn
            )
        }

        if (valoraciones.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Text("Comentarios recientes", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD8B4FE))
            Spacer(Modifier.height(6.dp))
            valoraciones.take(5).forEach { v ->
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = TechSurfaceDark,
                    border = BorderStroke(1.dp, TechPurpleGlow.copy(alpha = 0.4f))
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(v.autor, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("★".repeat(v.estrellas), fontSize = 13.sp, color = TechAmberWarn)
                        }
                        Text(v.comentario, fontSize = 13.sp, color = TechTextLight)
                        Text(v.fechaTexto, fontSize = 11.sp, color = TechTextMuted)
                    }
                }
            }
        }
    }
}
package com.example.techcorpapp

import android.os.Bundle
import android.util.Base64
import android.util.Log
import android.util.Patterns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.example.techcorpapp.data.ComprobantePdfGenerator
import com.example.techcorpapp.data.DatosComprobantePdf
import com.example.techcorpapp.data.EstadoConsultaSunat
import com.example.techcorpapp.data.SunatConsultaService
import com.example.techcorpapp.data.TechCorpRemoteDataSource
import com.example.techcorpapp.ui.theme.ParrafoStyle
import com.example.techcorpapp.ui.theme.TechCorpAppTheme
import com.example.techcorpapp.ui.theme.TituloStyle
import com.example.techcorpapp.ui.viewmodel.TechCorpViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

private const val URL_BACKEND_CORREO = "https://techcorp-mail-api.onrender.com/api/enviar-comprobante"

data class BorradorComprobanteCotizador(
    val tipoComprobante: String,
    val documentoFiscal: String,
    val cliente: String,
    val direccion: String,
    val servicioDetalle: String,
    val montoPen: Double,
    val semanas: Int,
    val esGuiaCotizacion: Boolean = false
)

object ComprobantesPrefillStore {
    var borradorPendiente: BorradorComprobanteCotizador? = null
}

private data class OpcionServicioComprobante(
    val nombre: String,
    val precioReferencialPen: Double?,
    val semanasReferenciales: Int
)

private data class ResumenComprobanteEmitido(
    val tipo: String,
    val cliente: String,
    val documento: String,
    val concepto: String,
    val correo: String,
    val totalPen: Double,
    val totalUsd: Double,
    val fechaEntrega: String,
    val rutaPdf: String
)

private data class EstadoPopupBootstrap(
    val esExito: Boolean,
    val titulo: String,
    val mensaje: String,
    val correoDestino: String = ""
)

private fun limpiarEtiquetaCotizadorComprobante(texto: String, esGuiaCotizacion: Boolean = false): String {
    val limpio = texto.replace(Regex("\\s*\\(Cotizador\\)", RegexOption.IGNORE_CASE), "").trim()
    return if (esGuiaCotizacion && limpio.isNotBlank()) "Guía Cotización - $limpio" else limpio
}

private fun parsearCorreosDestino(texto: String): List<String> {
    return texto
        .split(",", ";")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
}

private fun validarListaCorreos(texto: String): String? {
    val lista = parsearCorreosDestino(texto)
    if (lista.isEmpty()) {
        return "Ingresa al menos un correo electrónico."
    }
    val invalidos = lista.filterNot { Patterns.EMAIL_ADDRESS.matcher(it).matches() }
    if (invalidos.isNotEmpty()) {
        return "Correo inválido: ${invalidos.joinToString(", ")}"
    }
    return null
}

private fun validarDniPeru(dni: String): String? {
    val limpio = dni.trim()
    return when {
        limpio.length != 8 || !limpio.all { it.isDigit() } ->
            "El DNI debe tener exactamente 8 dígitos numéricos."
        limpio.toSet().size == 1 ->
            "Ingresa un DNI válido (no puede repetir un solo dígito como 00000000)."
        limpio == "12345678" || limpio == "87654321" ->
            "Ingresa un DNI real de 8 dígitos."
        else -> null
    }
}

private fun validarRucPeru(ruc: String): String? {
    val limpio = ruc.trim()
    val prefijosValidos = listOf("10", "15", "16", "17", "20")
    return when {
        limpio.length != 11 || !limpio.all { it.isDigit() } ->
            "El RUC debe tener exactamente 11 dígitos numéricos."
        limpio.toSet().size == 1 ->
            "Ingresa un RUC válido."
        prefijosValidos.none { limpio.startsWith(it) } ->
            "El RUC debe iniciar con 10, 15, 16, 17 o 20."
        else -> null
    }
}

private suspend fun enviarPdfDirectoAlBackend(
    resumen: ResumenComprobanteEmitido
): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    if (URL_BACKEND_CORREO.isBlank()) {
        return@withContext false to "Configura URL_BACKEND_CORREO para enviar directamente."
    }
    val destinos = parsearCorreosDestino(resumen.correo)
    if (destinos.isEmpty()) {
        return@withContext false to "Ingresa al menos un correo destino válido."
    }
    try {
        val archivoPdf = File(resumen.rutaPdf)
        if (!archivoPdf.exists() || !archivoPdf.canRead()) {
            Log.w("TechCorpCorreo", "PDF no encontrado o ilegible en: ${resumen.rutaPdf}")
            return@withContext false to "No se encontró el archivo PDF generado."
        }

        val bytesPdf = archivoPdf.readBytes()
        val pdfBase64 = Base64.encodeToString(bytesPdf, Base64.NO_WRAP)
        val arrCorreos = JSONArray().apply {
            destinos.forEach { put(it) }
        }

        val payload = JSONObject().apply {
            put("correo", destinos.joinToString(", "))
            put("correos", arrCorreos)
            put("tipo", resumen.tipo)
            put("cliente", resumen.cliente)
            put("documento", resumen.documento)
            put("concepto", resumen.concepto)
            put("totalPen", resumen.totalPen)
            put("totalUsd", resumen.totalUsd)
            put("fechaEntrega", resumen.fechaEntrega)
            put("nombreArchivoPdf", archivoPdf.name)
            put("pdfBase64", pdfBase64)
        }

        val conn = (URL(URL_BACKEND_CORREO).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 60000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }

        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
            writer.write(payload.toString())
            writer.flush()
        }

        val code = conn.responseCode
        val streamRespuesta = if (code in 200..299) conn.inputStream else conn.errorStream
        val cuerpoRespuesta = streamRespuesta?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        conn.disconnect()

        Log.d("TechCorpCorreo", "HTTP $code -> $cuerpoRespuesta")

        if (code in 200..299) {
            true to "Correo enviado exitosamente a ${destinos.joinToString(", ")}"
        } else {
            val errJson = try {
                JSONObject(cuerpoRespuesta).optString("error")
            } catch (_: Exception) {
                ""
            }
            false to errJson.ifBlank { "El servidor respondió con código $code." }
        }
    } catch (e: Exception) {
        Log.e("TechCorpCorreo", "Error de red al enviar correo: ${e.message}", e)
        false to "No se pudo conectar al servidor de correo (verifica que esté encendido y con internet)."
    }
}

@Composable
private fun FilaResumenModal(
    etiqueta: String,
    valor: String,
    colorValor: Color = TechTextLight,
    negritaValor: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = "$etiqueta:",
            fontSize = 12.sp,
            color = TechTextMuted,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = valor,
            fontSize = 12.5.sp,
            fontWeight = if (negritaValor) FontWeight.Bold else FontWeight.Medium,
            color = colorValor,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

class ComprobantesFragment : Fragment() {
    private val vm: TechCorpViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = ComposeView(requireContext()).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
            TechCorpAppTheme {
                val state by vm.uiState.collectAsState()
                VistaComprobantesYFacturacion(
                    vm = vm,
                    tasaUsdPorPen = state.tasaUsdPorPen,
                    correoUsuario = state.perfilUsuario?.correo ?: state.usuarioActual?.email.orEmpty()
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VistaComprobantesYFacturacion(
    vm: TechCorpViewModel,
    tasaUsdPorPen: Double?,
    correoUsuario: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val remoteSource = remember { TechCorpRemoteDataSource() }

    val opcionesServicio = remember {
        listOf(
            OpcionServicioComprobante("Web Corporativa", 2800.0, 3),
            OpcionServicioComprobante("App Móvil", 4500.0, 5),
            OpcionServicioComprobante("ERP / CRM", 6800.0, 7),
            OpcionServicioComprobante("Arquitectura Cloud", 3600.0, 4),
            OpcionServicioComprobante("Plan SLA Startup Anual", 590.0, 1),
            OpcionServicioComprobante("Plan SLA Business Anual", 1290.0, 1),
            OpcionServicioComprobante("Plan SLA Enterprise Anual", 2690.0, 1),
            OpcionServicioComprobante("Otros", null, 2)
        )
    }

    val borradorInicial = remember {
        ComprobantesPrefillStore.borradorPendiente.also {
            ComprobantesPrefillStore.borradorPendiente = null
        }
    }

    val conceptoLimpioInicial = remember(borradorInicial) {
        borradorInicial?.let {
            limpiarEtiquetaCotizadorComprobante(it.servicioDetalle, it.esGuiaCotizacion)
        }.orEmpty()
    }

    val opcionInicial = remember(borradorInicial, conceptoLimpioInicial) {
        if (borradorInicial == null) {
            opcionesServicio.first()
        } else {
            val match = opcionesServicio.firstOrNull { op ->
                op.nombre != "Otros" && conceptoLimpioInicial.startsWith(op.nombre, ignoreCase = true)
            }
            match ?: opcionesServicio.last { it.nombre == "Otros" }
        }
    }

    var tipoComprobante by remember { mutableStateOf(borradorInicial?.tipoComprobante ?: "Boleta") }
    var documentoFiscal by remember { mutableStateOf(borradorInicial?.documentoFiscal ?: "") }
    var cliente by remember { mutableStateOf(borradorInicial?.cliente ?: "") }
    var correo by remember(correoUsuario) { mutableStateOf(correoUsuario) }
    var direccionCliente by remember {
        mutableStateOf(borradorInicial?.direccion?.takeIf { it.isNotBlank() } ?: "Av. Brasil 790, Breña, Lima")
    }

    var estadoConsultaDoc by remember { mutableStateOf<EstadoConsultaSunat>(EstadoConsultaSunat.Inactivo) }

    var menuConceptoAbierto by remember { mutableStateOf(false) }
    var servicioSeleccionado by remember { mutableStateOf(opcionInicial) }
    var conceptoOtroTexto by remember {
        mutableStateOf(
            if (borradorInicial != null && opcionInicial.nombre == "Otros") {
                conceptoLimpioInicial
            } else {
                ""
            }
        )
    }

    var montoTotalPenStr by remember {
        mutableStateOf(
            if (borradorInicial != null) {
                "%.2f".format(borradorInicial.montoPen)
            } else {
                "2800.00"
            }
        )
    }
    var semanasEntregaStr by remember {
        mutableStateOf(
            if (borradorInicial != null) {
                borradorInicial.semanas.coerceIn(1, 52).toString()
            } else {
                "3"
            }
        )
    }

    var errDocumento by remember { mutableStateOf<String?>(null) }
    var errCliente by remember { mutableStateOf<String?>(null) }
    var errCorreo by remember { mutableStateOf<String?>(null) }
    var errDireccion by remember { mutableStateOf<String?>(null) }
    var errConcepto by remember { mutableStateOf<String?>(null) }
    var errMonto by remember { mutableStateOf<String?>(null) }
    var errSemanas by remember { mutableStateOf<String?>(null) }

    var distanciaKm by remember { mutableStateOf<Double?>(null) }
    var direccionValidada by remember { mutableStateOf("") }
    var fechaEntregaHabil by remember { mutableStateOf("") }
    var estadoServicios by remember { mutableStateOf("") }
    var mensajeError by remember { mutableStateOf("") }
    var popupBootstrap by remember { mutableStateOf<EstadoPopupBootstrap?>(null) }
    var enviandoCorreo by remember { mutableStateOf(false) }
    var resumenModalExito by remember { mutableStateOf<ResumenComprobanteEmitido?>(null) }
    var procesando by remember { mutableStateOf(false) }

    if (popupBootstrap != null) {
        val pop = popupBootstrap!!
        val acentoEstado = if (pop.esExito) TechSuccessGreen else TechErrorRed
        val gradienteHeader = if (pop.esExito) {
            Brush.horizontalGradient(listOf(TechPurplePrimary, Color(0xFF0F766E)))
        } else {
            Brush.horizontalGradient(listOf(TechPurplePrimary, Color(0xFF991B1B)))
        }

        AlertDialog(
            onDismissRequest = { popupBootstrap = null },
            containerColor = TechSurfaceDark,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(BorderStroke(1.5.dp, TechCyanAccent.copy(alpha = 0.75f)), RoundedCornerShape(16.dp)),
            title = null,
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(gradienteHeader)
                            .border(BorderStroke(1.dp, acentoEstado.copy(alpha = 0.7f)), RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (pop.esExito) Icons.Outlined.MarkEmailRead else Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = if (pop.esExito) TechCyanAccent else Color(0xFFFCA5A5),
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = pop.titulo,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "✕",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(TechCardDark.copy(alpha = 0.45f))
                                .clickable { popupBootstrap = null }
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = TechCardDark,
                        border = BorderStroke(1.dp, TechPurpleGlow.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = pop.mensaje,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (pop.esExito) acentoEstado else Color(0xFFFCA5A5)
                            )
                            if (pop.correoDestino.isNotBlank()) {
                                Text(
                                    text = "Destinatario: ${pop.correoDestino}",
                                    fontSize = 12.sp,
                                    color = TechCyanAccent.copy(alpha = 0.85f)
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
                            onClick = { popupBootstrap = null },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = TechPurplePrimary),
                            border = BorderStroke(1.dp, TechCyanAccent.copy(alpha = 0.75f)),
                            contentPadding = PaddingValues(horizontal = 32.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "Cerrar",
                                fontSize = 13.5.sp,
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

    if (resumenModalExito != null) {
        val resModal = resumenModalExito!!
        AlertDialog(
            onDismissRequest = { if (!enviandoCorreo) resumenModalExito = null },
            containerColor = TechSurfaceDark,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.border(BorderStroke(1.5.dp, TechSuccessGreen), RoundedCornerShape(18.dp)),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = TechSuccessGreen,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = "${resModal.tipo} Generada",
                        style = TituloStyle.copy(fontSize = 19.sp),
                        color = TechSuccessGreen
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = TechCardDark,
                        border = BorderStroke(1.dp, TechCyanAccent.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Comprobante emitido y enviado a Servicios Activos.",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            HorizontalDivider(color = TechPurpleGlow.copy(alpha = 0.25f))
                            FilaResumenModal("Cliente", resModal.cliente, negritaValor = true)
                            FilaResumenModal("Documento", resModal.documento, colorValor = TechTextMuted)
                            FilaResumenModal("Concepto", resModal.concepto, colorValor = TechCyanAccent, negritaValor = true)
                            FilaResumenModal("Correos", resModal.correo, colorValor = TechTextMuted)
                            HorizontalDivider(color = TechPurpleGlow.copy(alpha = 0.25f))
                            FilaResumenModal(
                                "Total",
                                "S/. ${"%.2f".format(resModal.totalPen)} (USD $ ${"%.2f".format(resModal.totalUsd)})",
                                colorValor = TechSuccessGreen,
                                negritaValor = true
                            )
                            FilaResumenModal("Entrega", resModal.fechaEntrega, colorValor = TechAmberWarn)
                        }
                    }

                    OutlinedButton(
                        onClick = { abrirPdfComprobante(context, resModal.rutaPdf) },
                        enabled = !enviandoCorreo,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.2.dp, TechSuccessGreen),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PictureAsPdf,
                            contentDescription = null,
                            tint = TechSuccessGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Ver / Generar PDF",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = TechSuccessGreen,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                enviandoCorreo = true
                                scope.launch {
                                    val (ok, msg) = enviarPdfDirectoAlBackend(resModal)
                                    enviandoCorreo = false
                                    resumenModalExito = null
                                    popupBootstrap = EstadoPopupBootstrap(
                                        esExito = ok,
                                        titulo = if (ok) "¡Envío completado!" else "No se pudo enviar",
                                        mensaje = msg,
                                        correoDestino = resModal.correo
                                    )
                                }
                            },
                            enabled = !enviandoCorreo,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.2.dp, TechCyanAccent),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                        ) {
                            Text(
                                text = if (enviandoCorreo) "Enviando..." else "Enviar por correo",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TechCyanAccent,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                imprimirComprobantePdf(
                                    context = context,
                                    rutaPdf = resModal.rutaPdf,
                                    tituloDoc = "${resModal.tipo} - ${resModal.cliente}"
                                )
                            },
                            enabled = !enviandoCorreo,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.2.dp, TechPurpleGlow),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                        ) {
                            Text(
                                text = "Imprimir PDF",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFD8B4FE),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { resumenModalExito = null },
                    enabled = !enviandoCorreo,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TechPurplePrimary)
                ) {
                    Text(
                        text = "Aceptar",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        )
    }

    LaunchedEffect(documentoFiscal, tipoComprobante) {
        val docLimpio = documentoFiscal.trim()
        val esFactura = tipoComprobante == "Factura"
        val longitudEsperada = if (esFactura) 11 else 8

        if (docLimpio.length != longitudEsperada) {
            estadoConsultaDoc = EstadoConsultaSunat.Inactivo
            return@LaunchedEffect
        }

        val errFormato = if (esFactura) validarRucPeru(docLimpio) else validarDniPeru(docLimpio)
        if (errFormato != null) {
            estadoConsultaDoc = EstadoConsultaSunat.Error(errFormato)
            return@LaunchedEffect
        }

        if (!vm.tieneConexionInternet()) {
            estadoConsultaDoc = EstadoConsultaSunat.Error("Sin conexión para consultar SUNAT/RENIEC; puedes escribirlo manualmente.")
            return@LaunchedEffect
        }

        delay(350L)
        estadoConsultaDoc = EstadoConsultaSunat.Cargando

        val res = if (esFactura) {
            SunatConsultaService.consultarRuc(docLimpio)
        } else {
            SunatConsultaService.consultarDni(docLimpio)
        }

        res.onSuccess { datos ->
            if (datos.nombreORazonSocial.isNotBlank()) {
                cliente = datos.nombreORazonSocial
                errCliente = null
            }
            if (!datos.direccion.isNullOrBlank()) {
                direccionCliente = datos.direccion
            } else if (direccionCliente.isBlank()) {
                direccionCliente = "Breña, Lima, Perú"
            }
            errDireccion = null
            val extraSunat = listOfNotNull(
                datos.estadoContribuyente?.takeIf { it.isNotBlank() }?.let { "Estado: $it" },
                datos.condicionContribuyente?.takeIf { it.isNotBlank() }?.let { "Condición: $it" }
            ).joinToString(" • ")

            estadoConsultaDoc = EstadoConsultaSunat.Exito(
                datos.copy(estadoContribuyente = extraSunat.ifBlank { null })
            )
        }.onFailure { err ->
            estadoConsultaDoc = EstadoConsultaSunat.Error(
                err.message ?: "No se pudo autocompletar; ingresa los datos manualmente."
            )
        }
    }

    LaunchedEffect(semanasEntregaStr, direccionCliente) {
        if (!vm.tieneConexionInternet()) {
            estadoServicios = "Sin conexión a internet: no es posible emitir nuevos comprobantes."
            return@LaunchedEffect
        }
        val semanas = semanasEntregaStr.trim().toIntOrNull()?.coerceIn(1, 52) ?: 2
        val resFecha = remoteSource.calcularFechaEntregaDiasHabilesPeru(semanas)
        if (resFecha.isSuccess && resFecha.data != null) {
            fechaEntregaHabil = resFecha.data
        }
        val resGeo = remoteSource.geocodificarDireccionYDistancia(direccionCliente)
        if (resGeo.isSuccess && resGeo.data != null) {
            distanciaKm = resGeo.data.distanciaDesdeBrenaKm
            direccionValidada = resGeo.data.direccionFormateada
            val tasaTxt = tasaUsdPorPen?.let { "1 PEN = ${"%.4f".format(it)} USD" } ?: "Consultando USD..."
            estadoServicios = "$tasaTxt • Entrega hábil: $fechaEntregaHabil • Sede Breña: ${"%.2f".format(distanciaKm)} km"
        }
    }

    ContenedorSeccionEstilizado(
        titulo = "Boletas y Facturas",
        subtitulo = "COMPROBANTES ELECTRÓNICOS & PDF // TECHCORP"
    ) {
        if (estadoServicios.isNotBlank()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                shape = RoundedCornerShape(10.dp),
                color = TechSurfaceDark,
                border = BorderStroke(1.dp, TechCyanAccent.copy(alpha = 0.5f))
            ) {
                Text(
                    text = estadoServicios,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFE0F2FE),
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        Text(
            text = "Tipo de comprobante:",
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFD8B4FE),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            listOf("Boleta", "Factura").forEach { tipo ->
                val seleccionado = tipoComprobante == tipo
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            tipoComprobante = tipo
                            documentoFiscal = ""
                            errDocumento = null
                            estadoConsultaDoc = EstadoConsultaSunat.Inactivo
                        },
                    shape = RoundedCornerShape(10.dp),
                    color = if (seleccionado) TechPurplePrimary else TechSurfaceDark,
                    border = BorderStroke(
                        1.2.dp,
                        if (seleccionado) TechCyanAccent else TechPurpleGlow.copy(alpha = 0.45f)
                    )
                ) {
                    Text(
                        text = tipo.uppercase(),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 13.dp, horizontal = 8.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        CampoMaterialTech(
            valor = documentoFiscal,
            onValorChange = { nuevo ->
                val maxDigitos = if (tipoComprobante == "Factura") 11 else 8
                documentoFiscal = nuevo.filter { it.isDigit() }.take(maxDigitos)
                errDocumento = null
            },
            etiqueta = if (tipoComprobante == "Factura") "RUC del cliente (11 dígitos) *" else "DNI del cliente (8 dígitos) *",
            icono = Icons.Outlined.Badge,
            errorTexto = errDocumento,
            keyboardType = KeyboardType.Number
        )

        when (val consulta = estadoConsultaDoc) {
            is EstadoConsultaSunat.Cargando -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        color = TechCyanAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Consultando datos en SUNAT / padrón...",
                        fontSize = 12.sp,
                        color = TechCyanAccent
                    )
                }
            }
            is EstadoConsultaSunat.Exito -> {
                val detalleExtra = consulta.datos.estadoContribuyente?.let { " • $it" }.orEmpty()
                Text(
                    text = "✓ Datos autocompletados$detalleExtra",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TechSuccessGreen,
                    modifier = Modifier.padding(top = 6.dp, bottom = 6.dp)
                )
            }
            is EstadoConsultaSunat.Error -> {
                Text(
                    text = consulta.mensaje,
                    fontSize = 12.sp,
                    color = TechAmberWarn,
                    modifier = Modifier.padding(top = 6.dp, bottom = 6.dp)
                )
            }
            EstadoConsultaSunat.Inactivo -> Unit
        }

        Spacer(modifier = Modifier.height(12.dp))

        CampoMaterialTech(
            valor = cliente,
            onValorChange = { cliente = it; errCliente = null },
            etiqueta = if (tipoComprobante == "Factura") "Razón Social *" else "Nombres y Apellidos *",
            icono = Icons.Outlined.Person,
            errorTexto = errCliente
        )

        Spacer(modifier = Modifier.height(12.dp))

        CampoMaterialTech(
            valor = correo,
            onValorChange = { correo = it; errCorreo = null },
            etiqueta = "Correo(s) destino (separados por coma) *",
            icono = Icons.Outlined.Email,
            errorTexto = errCorreo,
            keyboardType = KeyboardType.Email
        )

        Spacer(modifier = Modifier.height(12.dp))

        CampoMaterialTech(
            valor = direccionCliente,
            onValorChange = { direccionCliente = it; errDireccion = null },
            etiqueta = "Dirección del cliente (distancia desde Breña) *",
            icono = Icons.Outlined.LocationOn,
            errorTexto = errDireccion
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Concepto o servicio de TechCorp:",
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = TechCyanAccent
        )
        Spacer(modifier = Modifier.height(6.dp))

        ExposedDropdownMenuBox(
            expanded = menuConceptoAbierto,
            onExpandedChange = { menuConceptoAbierto = !menuConceptoAbierto },
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = servicioSeleccionado.nombre,
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                label = { Text("Servicio / Concepto *", fontSize = 14.sp) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = "Concepto",
                        tint = TechCyanAccent
                    )
                },
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuConceptoAbierto)
                },
                shape = RoundedCornerShape(10.dp),
                textStyle = ParrafoStyle.copy(fontSize = 16.sp, lineHeight = 22.sp, color = Color.White),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = TechSurfaceDark.copy(alpha = 0.85f),
                    unfocusedContainerColor = TechSurfaceDark.copy(alpha = 0.55f),
                    focusedBorderColor = TechCyanAccent,
                    unfocusedBorderColor = TechPurpleGlow.copy(alpha = 0.5f),
                    focusedLabelColor = TechCyanAccent,
                    unfocusedLabelColor = TechTextMuted,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth()
            )

            ExposedDropdownMenu(
                expanded = menuConceptoAbierto,
                onDismissRequest = { menuConceptoAbierto = false },
                containerColor = TechSurfaceDark
            ) {
                opcionesServicio.forEach { opcion ->
                    val etiquetaMenu = if (opcion.precioReferencialPen != null) {
                        "${opcion.nombre} — S/. ${"%.0f".format(opcion.precioReferencialPen)}"
                    } else {
                        opcion.nombre
                    }
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = etiquetaMenu,
                                fontSize = 14.sp,
                                fontWeight = if (opcion == servicioSeleccionado) FontWeight.Bold else FontWeight.Normal,
                                color = if (opcion.nombre == "Otros") TechAmberWarn else Color.White
                            )
                        },
                        onClick = {
                            servicioSeleccionado = opcion
                            semanasEntregaStr = opcion.semanasReferenciales.toString()
                            if (opcion.precioReferencialPen != null) {
                                montoTotalPenStr = "%.2f".format(opcion.precioReferencialPen)
                                conceptoOtroTexto = ""
                                errConcepto = null
                                errMonto = null
                            } else {
                                montoTotalPenStr = ""
                            }
                            menuConceptoAbierto = false
                        }
                    )
                }
            }
        }

        if (servicioSeleccionado.nombre == "Otros") {
            Spacer(modifier = Modifier.height(10.dp))
            CampoMaterialTech(
                valor = conceptoOtroTexto,
                onValorChange = { conceptoOtroTexto = it; errConcepto = null },
                etiqueta = "Especifica el concepto *",
                icono = Icons.Outlined.EditNote,
                errorTexto = errConcepto
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        CampoMaterialTech(
            valor = montoTotalPenStr,
            onValorChange = { montoTotalPenStr = it; errMonto = null },
            etiqueta = "Importe total con IGV (S/.) *",
            icono = Icons.Outlined.Payments,
            errorTexto = errMonto,
            keyboardType = KeyboardType.Decimal
        )

        Spacer(modifier = Modifier.height(12.dp))

        CampoMaterialTech(
            valor = semanasEntregaStr,
            onValorChange = {
                semanasEntregaStr = it.filter { c -> c.isDigit() }.take(2)
                errSemanas = null
            },
            etiqueta = "Semanas de entrega (días hábiles Perú) *",
            icono = Icons.Outlined.CalendarMonth,
            errorTexto = errSemanas,
            keyboardType = KeyboardType.Number
        )

        Spacer(modifier = Modifier.height(20.dp))

        Button(
            onClick = {
                mensajeError = ""
                popupBootstrap = null

                if (!vm.refrescarEstadoConexion()) {
                    mensajeError = "Sin conexión a internet: no es posible registrar un nuevo comprobante."
                    return@Button
                }

                val docLimpio = documentoFiscal.trim()
                val cliLimpio = cliente.trim()
                val mailLimpio = correo.trim()
                val dirLimpia = direccionCliente.trim()
                val totalPen = montoTotalPenStr.replace(",", ".").trim().toDoubleOrNull()
                val semanas = semanasEntregaStr.trim().toIntOrNull()

                val eDoc = if (tipoComprobante == "Factura") {
                    validarRucPeru(docLimpio)
                } else {
                    validarDniPeru(docLimpio)
                }

                val eCli = when {
                    cliLimpio.length < 3 -> "Ingresa el nombre o razón social (mín. 3 caracteres)."
                    !cliLimpio.any { it.isLetter() } -> "El nombre del cliente debe contener letras."
                    else -> null
                }

                val eMail = validarListaCorreos(mailLimpio)

                val eDir = if (dirLimpia.length < 5) {
                    "Ingresa una dirección válida (mín. 5 caracteres)."
                } else null

                val conceptoCrudo = if (servicioSeleccionado.nombre == "Otros") {
                    conceptoOtroTexto.trim()
                } else {
                    servicioSeleccionado.nombre
                }
                val conceptoFinal = limpiarEtiquetaCotizadorComprobante(
                    texto = conceptoCrudo,
                    esGuiaCotizacion = borradorInicial?.esGuiaCotizacion == true
                )

                val eCon = if (servicioSeleccionado.nombre == "Otros" && conceptoFinal.length < 4) {
                    "Escribe el detalle de 'Otros' (mín. 4 caracteres)."
                } else null

                val eMon = if (totalPen == null || totalPen <= 0.0 || totalPen > 10000000.0) {
                    "Ingresa un importe válido mayor a S/. 0.00."
                } else null

                val eSem = if (semanas == null || semanas !in 1..52) {
                    "Ingresa entre 1 y 52 semanas."
                } else null

                errDocumento = eDoc
                errCliente = eCli
                errCorreo = eMail
                errDireccion = eDir
                errConcepto = eCon
                errMonto = eMon
                errSemanas = eSem

                if (
                    eDoc != null || eCli != null || eMail != null ||
                    eDir != null || eCon != null || eMon != null || eSem != null ||
                    totalPen == null || semanas == null
                ) {
                    return@Button
                }

                val listaDestinos = parsearCorreosDestino(mailLimpio)
                val primerCorreo = listaDestinos.first()

                procesando = true
                scope.launch {
                    val resFecha = remoteSource.calcularFechaEntregaDiasHabilesPeru(semanas)
                    val fechaCalc = resFecha.data ?: "Por coordinar"

                    val resGeo = remoteSource.geocodificarDireccionYDistancia(dirLimpia)
                    val distCalc = resGeo.data?.distanciaDesdeBrenaKm
                    val dirCalc = resGeo.data?.direccionFormateada ?: dirLimpia

                    val tasa = tasaUsdPorPen ?: 0.27
                    val totalUsd = totalPen * tasa
                    val docFormateado = if (tipoComprobante == "Factura") "RUC $docLimpio" else "DNI $docLimpio"

                    val rutaPdf = ComprobantePdfGenerator.generarPdf(
                        context = context,
                        datos = DatosComprobantePdf(
                            tipoComprobante = tipoComprobante,
                            documentoFiscal = docFormateado,
                            cliente = cliLimpio,
                            correo = primerCorreo,
                            direccionEntrega = dirCalc,
                            distanciaSedeKm = distCalc,
                            fechaEntregaEstimada = fechaCalc,
                            detalle = conceptoFinal,
                            totalPen = totalPen,
                            totalUsd = totalUsd
                        )
                    )

                    procesando = false
                    if (rutaPdf != null) {
                        val uidActivo = vm.uiState.value.perfilUsuario?.uid
                            ?.takeIf { it.isNotBlank() }
                            ?: vm.uiState.value.usuarioActual?.uid.orEmpty()

                        val nuevoSrv = ServiciosActivosManager.registrarServicioEmitido(
                            context = context,
                            uid = uidActivo,
                            tipoComprobante = tipoComprobante,
                            documentoFiscal = docFormateado,
                            cliente = cliLimpio,
                            servicio = conceptoFinal,
                            totalPen = totalPen,
                            semanas = semanas,
                            rutaPdf = rutaPdf,
                            correo = listaDestinos.joinToString(", "),
                            direccion = dirCalc
                        )
                        vm.sincronizarServicioEmitido(nuevoSrv)

                        resumenModalExito = ResumenComprobanteEmitido(
                            tipo = tipoComprobante,
                            cliente = cliLimpio,
                            documento = docFormateado,
                            concepto = conceptoFinal,
                            correo = listaDestinos.joinToString(", "),
                            totalPen = totalPen,
                            totalUsd = totalUsd,
                            fechaEntrega = fechaCalc,
                            rutaPdf = rutaPdf
                        )
                    } else {
                        mensajeError = "No se pudo generar el archivo PDF del comprobante."
                    }
                }
            },
            enabled = !procesando,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = TechPurplePrimary),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
        ) {
            if (procesando) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(24.dp))
            } else {
                Text(
                    text = "Emitir $tipoComprobante y Generar PDF",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = Color.White
                )
            }
        }

        if (mensajeError.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF450A0A).copy(alpha = 0.65f),
                border = BorderStroke(1.dp, TechErrorRed)
            ) {
                Text(
                    text = mensajeError,
                    style = ParrafoStyle.copy(fontSize = 15.sp, lineHeight = 22.sp),
                    color = TechErrorRed,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    }
}
@file:Suppress("SpellCheckingInspection", "Typo")

package com.example.techcorpapp

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Message
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.techcorpapp.data.EstadoConsultaSunat
import com.example.techcorpapp.data.RegistroCotizacionItem
import com.example.techcorpapp.data.RegistroTicketItem
import com.example.techcorpapp.data.SunatConsultaService
import com.example.techcorpapp.ui.theme.TituloStyle
import com.example.techcorpapp.ui.viewmodel.TechCorpViewModel
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds

private fun validarDniCotizacion(dni: String): String? {
    val limpio = dni.trim()
    return when {
        limpio.length != 8 || !limpio.all { it.isDigit() } ->
            "El DNI debe tener exactamente 8 dígitos numéricos."
        limpio.toSet().size == 1 ->
            "Ingresa un DNI válido (no todos iguales)."
        else -> null
    }
}

private fun validarRucCotizacion(ruc: String): String? {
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

private fun slaMillisPorPrioridad(prioridad: String): Long {
    val duracion = when (prioridad) {
        "Crítica" -> 2.hours
        "Alta" -> 6.hours
        "Media" -> 24.hours
        else -> 48.hours
    }
    return duracion.inWholeMilliseconds
}

// ==================== 1. COTIZADOR SAAS ====================

@Composable
fun VistaCotizador(
    vm: TechCorpViewModel,
    tasaUsdPorPen: Double?,
    correoInicial: String,
    nombreInicial: String,
    historial: List<RegistroCotizacionItem>,
    usuarioActualUid: String = ""
) {
    val soluciones = listOf(
        Triple("Web Corporativa", 2800.0, 3),
        Triple("App Móvil", 4500.0, 5),
        Triple("ERP / CRM", 6800.0, 7),
        Triple("Arquitectura Cloud", 3600.0, 4)
    )
    val alcances = listOf(
        Triple("MVP", 1.0, 0),
        Triple("Profesional", 1.45, 2),
        Triple("Enterprise", 2.1, 4)
    )
    val extras = listOf(
        Triple("Pasarela de pagos", 950.0, 1),
        Triple("Panel Admin Web", 1200.0, 1),
        Triple("API REST & Integraciones", 1100.0, 1),
        Triple("Soporte 24/7 SLA", 800.0, 0)
    )

    var solucionSel by remember { mutableStateOf(soluciones[1]) }
    var alcanceSel by remember { mutableStateOf(alcances[1]) }
    var extrasSel by remember { mutableStateOf(setOf("Panel Admin Web")) }

    var cliente by remember(nombreInicial) { mutableStateOf(nombreInicial) }
    var correo by remember(correoInicial) { mutableStateOf(correoInicial) }
    var errCliente by remember { mutableStateOf<String?>(null) }
    var errCorreo by remember { mutableStateOf<String?>(null) }
    var guardando by remember { mutableStateOf(false) }

    var mostrarPopupCotizacion by remember { mutableStateOf(false) }
    var esExitoPopupCotizacion by remember { mutableStateOf(true) }
    var tituloPopupCotizacion by remember { mutableStateOf("") }
    var mensajePopupCotizacion by remember { mutableStateOf("") }
    var detallePopupCotizacion by remember { mutableStateOf("") }

    var cotizacionVistaPrevia by remember { mutableStateOf<RegistroCotizacionItem?>(null) }
    var cotizacionParaComprobante by remember { mutableStateOf<RegistroCotizacionItem?>(null) }
    var tipoComprobanteModal by remember { mutableStateOf("Boleta") }
    var docFiscalModal by remember { mutableStateOf("") }
    var razonSocialModal by remember { mutableStateOf("") }
    var direccionModal by remember { mutableStateOf("") }
    var estadoConsultaModal by remember { mutableStateOf<EstadoConsultaSunat>(EstadoConsultaSunat.Inactivo) }
    var errDocModal by remember { mutableStateOf<String?>(null) }
    var errRazonModal by remember { mutableStateOf<String?>(null) }
    var errDirModal by remember { mutableStateOf<String?>(null) }

    val extraPen = extras.filter { it.first in extrasSel }.sumOf { it.second }
    val extraSem = extras.filter { it.first in extrasSel }.sumOf { it.third }
    val totalPen = (solucionSel.second * alcanceSel.second) + extraPen
    val tasa = tasaUsdPorPen?.takeIf { it > 0.0 } ?: 0.27
    val totalUsd = totalPen * tasa
    val semanas = solucionSel.third + alcanceSel.third + extraSem

    val cotizacionesUsuario = remember(historial, usuarioActualUid) {
        if (usuarioActualUid.isBlank()) {
            historial
        } else {
            historial.filter { it.uid == usuarioActualUid }
        }
    }

    if (mostrarPopupCotizacion) {
        val colorAcento = if (esExitoPopupCotizacion) TechCyanAccent else TechAmberWarn
        val gradienteCabecera = if (esExitoPopupCotizacion) {
            Brush.horizontalGradient(listOf(Color(0xFF2E1065), TechPurplePrimary, Color(0xFF0369A1)))
        } else {
            Brush.horizontalGradient(listOf(Color(0xFF2E1065), Color(0xFF4C1D95), Color(0xFF78350F)))
        }

        AlertDialog(
            onDismissRequest = { mostrarPopupCotizacion = false },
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (esExitoPopupCotizacion) Icons.Outlined.CheckCircle else Icons.Outlined.Info,
                                contentDescription = null,
                                tint = colorAcento,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = tituloPopupCotizacion,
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
                                .clickable { mostrarPopupCotizacion = false }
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
                                text = mensajePopupCotizacion,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (esExitoPopupCotizacion) TechSuccessGreen else TechAmberWarn
                            )
                            if (detallePopupCotizacion.isNotBlank()) {
                                HorizontalDivider(color = TechPurpleGlow.copy(alpha = 0.25f))
                                Text(
                                    text = detallePopupCotizacion,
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
                            onClick = { mostrarPopupCotizacion = false },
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

    LaunchedEffect(docFiscalModal, tipoComprobanteModal, cotizacionParaComprobante) {
        if (cotizacionParaComprobante == null) {
            estadoConsultaModal = EstadoConsultaSunat.Inactivo
            return@LaunchedEffect
        }
        val limpio = docFiscalModal.trim()
        val esFactura = tipoComprobanteModal.equals("Factura", ignoreCase = true)
        val largoEsperado = if (esFactura) 11 else 8

        if (limpio.length != largoEsperado || !limpio.all { it.isDigit() }) {
            estadoConsultaModal = EstadoConsultaSunat.Inactivo
            return@LaunchedEffect
        }

        val errVal = if (esFactura) validarRucCotizacion(limpio) else validarDniCotizacion(limpio)
        if (errVal != null) {
            estadoConsultaModal = EstadoConsultaSunat.Error(errVal)
            return@LaunchedEffect
        }

        if (!vm.tieneConexionInternet()) {
            estadoConsultaModal = EstadoConsultaSunat.Error("Sin conexión para consultar; puedes escribirlo manualmente.")
            return@LaunchedEffect
        }

        delay(350.milliseconds)
        estadoConsultaModal = EstadoConsultaSunat.Cargando

        val res = if (esFactura) {
            SunatConsultaService.consultarRuc(limpio)
        } else {
            SunatConsultaService.consultarDni(limpio)
        }

        res.onSuccess { datos ->
            if (datos.nombreORazonSocial.isNotBlank()) {
                razonSocialModal = datos.nombreORazonSocial
                errRazonModal = null
            }
            if (!datos.direccion.isNullOrBlank()) {
                direccionModal = datos.direccion
            } else if (direccionModal.isBlank()) {
                direccionModal = "Breña, Lima, Perú"
            }
            errDirModal = null
            estadoConsultaModal = EstadoConsultaSunat.Exito(datos)
        }.onFailure { err ->
            estadoConsultaModal = EstadoConsultaSunat.Error(
                err.message ?: "No se pudo consultar el documento."
            )
        }
    }

    if (cotizacionVistaPrevia != null) {
        val item = cotizacionVistaPrevia!!
        val subtotal = item.totalPen / 1.18
        val igv = item.totalPen - subtotal
        val descripcionItem = "${item.tipoSolucion} (${item.alcance}) • ${item.modulos}"

        AlertDialog(
            onDismissRequest = { cotizacionVistaPrevia = null },
            containerColor = TechSurfaceDark,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.border(BorderStroke(1.5.dp, TechCyanAccent), RoundedCornerShape(16.dp)),
            title = {
                Text(
                    text = "Detalle del Servicio",
                    style = TituloStyle.copy(fontSize = 19.sp),
                    color = TechCyanAccent
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TechCardDark,
                        border = BorderStroke(1.dp, TechPurpleGlow.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = descripcionItem,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "Tiempo estimado: ${item.semanas} semanas",
                                fontSize = 12.sp,
                                color = TechCyanAccent
                            )
                            HorizontalDivider(color = TechPurpleGlow.copy(alpha = 0.25f))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Subtotal:", fontSize = 13.sp, color = TechTextMuted)
                                Text("S/. ${"%.2f".format(subtotal)}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("IGV (18%):", fontSize = 13.sp, color = TechTextMuted)
                                Text("S/. ${"%.2f".format(igv)}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TechAmberWarn)
                            }
                            HorizontalDivider(color = TechPurpleGlow.copy(alpha = 0.25f))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Total con IGV:", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TechSuccessGreen)
                                Text("S/. ${"%.2f".format(item.totalPen)}", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = TechSuccessGreen)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { cotizacionVistaPrevia = null },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TechPurplePrimary)
                ) {
                    Text("Cerrar", fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        )
    }

    if (cotizacionParaComprobante != null) {
        val item = cotizacionParaComprobante!!
        val subtotal = item.totalPen / 1.18
        val igv = item.totalPen - subtotal
        val detalleServicio = "${item.tipoSolucion} (${item.alcance}) • ${item.modulos}"

        AlertDialog(
            onDismissRequest = { cotizacionParaComprobante = null },
            containerColor = TechSurfaceDark,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.border(BorderStroke(1.5.dp, TechPurpleGlow), RoundedCornerShape(16.dp)),
            title = {
                Text(
                    text = "Datos para Comprobante",
                    style = TituloStyle.copy(fontSize = 19.sp),
                    color = TechCyanAccent
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "$detalleServicio — S/. ${"%.2f".format(item.totalPen)}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "Subtotal: S/. ${"%.2f".format(subtotal)} • IGV (18%): S/. ${"%.2f".format(igv)}",
                        fontSize = 12.sp,
                        color = TechTextMuted
                    )

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Boleta", "Factura").forEach { tipo ->
                            val sel = tipoComprobanteModal == tipo
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        tipoComprobanteModal = tipo
                                        docFiscalModal = ""
                                        razonSocialModal = ""
                                        direccionModal = ""
                                        errDocModal = null
                                        errRazonModal = null
                                        errDirModal = null
                                        estadoConsultaModal = EstadoConsultaSunat.Inactivo
                                    },
                                shape = RoundedCornerShape(8.dp),
                                color = if (sel) TechPurplePrimary else TechCardDark,
                                border = BorderStroke(1.dp, if (sel) TechCyanAccent else TechPurpleGlow.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = tipo,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 10.dp)
                                )
                            }
                        }
                    }

                    CampoMaterialTech(
                        valor = docFiscalModal,
                        onValorChange = { nuevo ->
                            val maxLen = if (tipoComprobanteModal == "Factura") 11 else 8
                            docFiscalModal = nuevo.filter { it.isDigit() }.take(maxLen)
                            errDocModal = null
                        },
                        etiqueta = if (tipoComprobanteModal == "Factura") "RUC (11 dígitos) *" else "DNI (8 dígitos) *",
                        icono = Icons.Outlined.Badge,
                        errorTexto = errDocModal,
                        keyboardType = KeyboardType.Number
                    )

                    when (val st = estadoConsultaModal) {
                        is EstadoConsultaSunat.Cargando -> {
                            Text(text = "Consultando datos...", fontSize = 12.sp, color = TechCyanAccent)
                        }
                        is EstadoConsultaSunat.Exito -> {
                            val dirAviso = if (st.datos.direccion.isNullOrBlank()) " (sin dirección en padrón; editable)" else ""
                            Text(
                                text = "✓ Datos cargados$dirAviso",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TechSuccessGreen
                            )
                        }
                        is EstadoConsultaSunat.Error -> {
                            Text(text = st.mensaje, fontSize = 12.sp, color = TechAmberWarn)
                        }
                        EstadoConsultaSunat.Inactivo -> Unit
                    }

                    CampoMaterialTech(
                        valor = razonSocialModal,
                        onValorChange = { razonSocialModal = it; errRazonModal = null },
                        etiqueta = if (tipoComprobanteModal == "Factura") "Razón Social *" else "Nombres y Apellidos *",
                        icono = Icons.Outlined.Business,
                        errorTexto = errRazonModal
                    )

                    CampoMaterialTech(
                        valor = direccionModal,
                        onValorChange = { direccionModal = it; errDirModal = null },
                        etiqueta = "Dirección *",
                        icono = Icons.Outlined.LocationOn,
                        errorTexto = errDirModal
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val eDoc = if (tipoComprobanteModal == "Factura") {
                            validarRucCotizacion(docFiscalModal)
                        } else {
                            validarDniCotizacion(docFiscalModal)
                        }
                        val eRaz = if (razonSocialModal.trim().length < 3) {
                            "Ingresa el nombre o razón social (mín. 3 caracteres)."
                        } else null
                        val eDir = if (direccionModal.trim().length < 5) {
                            "Ingresa una dirección válida."
                        } else null

                        errDocModal = eDoc
                        errRazonModal = eRaz
                        errDirModal = eDir
                        if (eDoc != null || eRaz != null || eDir != null) return@Button

                        ComprobantesPrefillStore.borradorPendiente = BorradorComprobanteCotizador(
                            tipoComprobante = tipoComprobanteModal,
                            documentoFiscal = docFiscalModal.trim(),
                            cliente = razonSocialModal.trim(),
                            direccion = direccionModal.trim(),
                            servicioDetalle = detalleServicio,
                            montoPen = item.totalPen,
                            semanas = item.semanas,
                            esGuiaCotizacion = true
                        )
                        cotizacionParaComprobante = null
                        vm.navegarA("Comprobantes")
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TechPurplePrimary)
                ) {
                    Text("Generar Documento", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { cotizacionParaComprobante = null }
                ) {
                    Text("Cerrar", color = TechTextMuted)
                }
            }
        )
    }

    ContenedorSeccionEstilizado(
        titulo = "Cotizador de Proyectos",
        subtitulo = "ESTIMACIÓN EN TIEMPO REAL // PEN & USD"
    ) {
        Text("1. Tipo de solución", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TechCyanAccent)
        Spacer(Modifier.height(8.dp))
        soluciones.chunked(2).forEach { fila ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                fila.forEach { item ->
                    val activo = solucionSel.first == item.first
                    val bg by animateColorAsState(if (activo) TechPurplePrimary else TechSurfaceDark, tween(200), label = "solBg")
                    Surface(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { solucionSel = item },
                        shape = RoundedCornerShape(10.dp),
                        color = bg,
                        border = BorderStroke(1.2.dp, if (activo) TechCyanAccent else TechPurpleGlow.copy(alpha = 0.4f))
                    ) {
                        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(item.first, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center)
                            Text("Desde S/. ${item.second.toInt()}", fontSize = 11.sp, color = if (activo) Color(0xFFE0F2FE) else TechTextMuted)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Spacer(Modifier.height(8.dp))
        Text("2. Nivel de alcance", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TechCyanAccent)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            alcances.forEach { alc ->
                val activo = alcanceSel.first == alc.first
                Surface(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { alcanceSel = alc },
                    shape = RoundedCornerShape(10.dp),
                    color = if (activo) TechPurplePrimary else TechSurfaceDark,
                    border = BorderStroke(1.2.dp, if (activo) TechCyanAccent else TechPurpleGlow.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = alc.first,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text("3. Módulos adicionales", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TechCyanAccent)
        Spacer(Modifier.height(8.dp))
        extras.forEach { ext ->
            val activo = ext.first in extrasSel
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        extrasSel = if (activo) extrasSel - ext.first else extrasSel + ext.first
                    },
                shape = RoundedCornerShape(10.dp),
                color = if (activo) Color(0xFF1E1B4B) else TechSurfaceDark,
                border = BorderStroke(1.dp, if (activo) TechSuccessGreen else TechPurpleGlow.copy(alpha = 0.35f))
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (activo) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (activo) TechSuccessGreen else TechTextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(ext.first, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                    Text("+ S/. ${ext.second.toInt()}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TechCyanAccent)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF064E3B).copy(alpha = 0.35f),
            border = BorderStroke(1.4.dp, TechSuccessGreen)
        ) {
            Column(Modifier.padding(14.dp)) {
                Text("PRESUPUESTO ESTIMADO", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp, color = TechSuccessGreen)
                Spacer(Modifier.height(4.dp))
                Text("S/. ${"%.2f".format(totalPen)}   |   USD $ ${"%.2f".format(totalUsd)}", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                Text("Tiempo estimado de entrega: $semanas semanas", fontSize = 13.sp, color = Color(0xFFE0F2FE))
            }
        }

        Spacer(Modifier.height(16.dp))
        CampoMaterialTech(
            valor = cliente,
            onValorChange = { cliente = it; errCliente = null },
            etiqueta = "Nombre o empresa *",
            icono = Icons.Outlined.Business,
            errorTexto = errCliente
        )
        Spacer(Modifier.height(12.dp))
        CampoMaterialTech(
            valor = correo,
            onValorChange = { correo = it; errCorreo = null },
            etiqueta = "Correo de contacto *",
            icono = Icons.Outlined.Email,
            errorTexto = errCorreo,
            keyboardType = KeyboardType.Email
        )
        Spacer(Modifier.height(16.dp))

        Button(
            onClick = {
                val solActual = solucionSel.first
                val alcActual = alcanceSel.first
                vm.guardarCotizacion(
                    cliente = cliente,
                    correo = correo,
                    tipoSolucion = solActual,
                    alcance = alcActual,
                    modulosSeleccionados = extrasSel,
                    totalPen = totalPen,
                    totalUsd = totalUsd,
                    semanas = semanas,
                    onErrorCampos = { eC, eM -> errCliente = eC; errCorreo = eM },
                    onEstadoCarga = { guardando = it },
                    onResultado = { ok, msg, _ ->
                        if (ok) {
                            esExitoPopupCotizacion = true
                            tituloPopupCotizacion = "Cotización Generada"
                            mensajePopupCotizacion = "Tu cotización ha sido generada y guardada correctamente."
                            detallePopupCotizacion = "$solActual ($alcActual) • S/. ${"%.2f".format(totalPen)} • $semanas semanas"
                        } else {
                            esExitoPopupCotizacion = false
                            tituloPopupCotizacion = "No se Generó la Cotización"
                            mensajePopupCotizacion = msg
                            detallePopupCotizacion = "Verifica los datos ingresados e inténtalo nuevamente."
                        }
                        mostrarPopupCotizacion = true
                    }
                )
            },
            enabled = !guardando,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = TechPurplePrimary),
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            if (guardando) CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
            else Text("Guardar Cotización", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }

        if (cotizacionesUsuario.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            HorizontalDivider(color = TechPurpleGlow.copy(alpha = 0.35f))
            Spacer(Modifier.height(12.dp))
            Text("Historial de Cotizaciones", style = TituloStyle.copy(fontSize = 18.sp), color = TechCyanAccent)
            Spacer(Modifier.height(8.dp))
            cotizacionesUsuario.forEach { c ->
                val estaActivado = c.estado.contains("activ", ignoreCase = true) ||
                        c.estado.contains("emitid", ignoreCase = true)

                Surface(
                    Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = TechSurfaceDark,
                    border = BorderStroke(
                        1.dp,
                        if (estaActivado) TechSuccessGreen.copy(alpha = 0.7f) else TechPurpleGlow.copy(alpha = 0.4f)
                    )
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("${c.tipoSolucion} (${c.alcance})", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                Text("S/. ${"%.2f".format(c.totalPen)}", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = TechSuccessGreen)
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { cotizacionVistaPrevia = c },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Visibility,
                                        contentDescription = "Ver detalle del servicio",
                                        tint = TechCyanAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        tipoComprobanteModal = "Boleta"
                                        docFiscalModal = ""
                                        razonSocialModal = ""
                                        direccionModal = ""
                                        errDocModal = null
                                        errRazonModal = null
                                        errDirModal = null
                                        estadoConsultaModal = EstadoConsultaSunat.Inactivo
                                        cotizacionParaComprobante = c
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ReceiptLong,
                                        contentDescription = "Generar boleta o factura",
                                        tint = TechSuccessGreen,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (estaActivado) {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = Color(0xFF064E3B).copy(alpha = 0.7f),
                                    border = BorderStroke(1.dp, TechSuccessGreen)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(TechSuccessGreen)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = "ACTIVADO",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = TechSuccessGreen
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "${c.cliente} • ${c.semanas} sem • ${c.estado}",
                                fontSize = 12.sp,
                                color = TechTextMuted
                            )
                        }
                        Text(if (c.sincronizado) "☁ Sincronizado" else "💾 Guardado offline", fontSize = 11.sp, color = if (c.sincronizado) TechCyanAccent else TechAmberWarn)
                    }
                }
            }
        }
    }
}

// ==================== 2. PORTAFOLIO Y CASOS DE ÉXITO ====================

@Composable
fun VistaPortafolio(onNavegar: (String) -> Unit) {
    data class CasoExito(
        val titulo: String,
        val categoria: String,
        val stack: List<String>,
        val metrica: String,
        val reto: String,
        val solucion: String
    )

    val casos = listOf(
        CasoExito("Fintech PayGo", "Móvil", listOf("Kotlin", "Compose", "Firebase"), "+320% transacciones", "Procesos de cobro lentos en campo.", "App nativa offline-first con sincronización instantánea y biometría."),
        CasoExito("LogiTrack ERP", "Web", listOf("React", "Node.js", "PostgreSQL"), "-52% errores stock", "Descontrol de inventarios entre 14 sedes.", "Dashboard web SaaS con trazabilidad en tiempo real y alertas."),
        CasoExito("CloudMed 24/7", "Cloud", listOf("AWS", "Docker", "REST API"), "99.98% uptime", "Caídas frecuentes en horas pico.", "Migración a microservicios con autoescalado y respaldo multi-región."),
        CasoExito("SmartSupport IA", "IA", listOf("Python", "Gemini API", "Firestore"), "-60% tiempo respuesta", "Alto volumen de tickets repetitivos.", "Clasificación automática de incidencias y respuestas asistidas por IA.")
    )

    val categorias = listOf("Todos", "Web", "Móvil", "Cloud", "IA")
    var catSel by remember { mutableStateOf("Todos") }
    var casoDetalle by remember { mutableStateOf<CasoExito?>(null) }

    val filtrados = if (catSel == "Todos") casos else casos.filter { it.categoria == catSel }
    val pagerState = rememberPagerState(pageCount = { casos.size })

    if (casoDetalle != null) {
        val c = casoDetalle!!
        AlertDialog(
            onDismissRequest = { casoDetalle = null },
            containerColor = TechSurfaceDark,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.border(BorderStroke(1.5.dp, TechCyanAccent), RoundedCornerShape(16.dp)),
            title = { Text(c.titulo, style = TituloStyle.copy(fontSize = 20.sp), color = TechCyanAccent) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Impacto: ${c.metrica}", fontWeight = FontWeight.Bold, color = TechSuccessGreen)
                    Text("Reto: ${c.reto}", color = TechTextLight, fontSize = 14.sp)
                    Text("Solución: ${c.solucion}", color = TechTextLight, fontSize = 14.sp)
                    Text("Stack: ${c.stack.joinToString(" • ")}", color = TechAmberWarn, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            },
            confirmButton = {
                Button(
                    onClick = { casoDetalle = null; onNavegar("Cotizador") },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TechPurplePrimary)
                ) {
                    Text("Quiero algo similar", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { casoDetalle = null }) { Text("Cerrar", color = TechTextMuted) }
            }
        )
    }

    ContenedorSeccionEstilizado(
        titulo = "Portafolio & Casos",
        subtitulo = "PROYECTOS EN PRODUCCIÓN // TECHCORP"
    ) {
        Text("Destacados", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD8B4FE))
        Spacer(Modifier.height(8.dp))

        HorizontalPager(state = pagerState, pageSpacing = 12.dp, modifier = Modifier.fillMaxWidth()) { idx ->
            val item = casos[idx]
            Surface(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { casoDetalle = item },
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF1E1B4B),
                border = BorderStroke(1.2.dp, TechCyanAccent)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(item.categoria.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = TechCyanAccent)
                        Text(item.metrica, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TechSuccessGreen)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(item.titulo, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    Spacer(Modifier.height(4.dp))
                    Text(item.solucion, fontSize = 14.sp, color = TechTextMuted)
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categorias.forEach { cat ->
                val activa = catSel == cat
                Surface(
                    modifier = Modifier.clip(RoundedCornerShape(20.dp)).clickable { catSel = cat },
                    shape = RoundedCornerShape(20.dp),
                    color = if (activa) TechPurplePrimary else TechSurfaceDark,
                    border = BorderStroke(1.dp, if (activa) TechCyanAccent else TechPurpleGlow.copy(alpha = 0.4f))
                ) {
                    Text(cat, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp))
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        filtrados.forEach { caso ->
            Surface(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(12.dp)).clickable { casoDetalle = caso },
                shape = RoundedCornerShape(12.dp),
                color = TechSurfaceDark,
                border = BorderStroke(1.dp, TechPurpleGlow.copy(alpha = 0.45f))
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(caso.titulo, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text(caso.metrica, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TechSuccessGreen)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        caso.stack.forEach { tech ->
                            Surface(shape = RoundedCornerShape(6.dp), color = TechCardDark, border = BorderStroke(1.dp, TechCyanAccent.copy(alpha = 0.5f))) {
                                Text(tech, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TechCyanAccent, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==================== 3. MESA DE AYUDA / TICKETS ====================

@Composable
fun VistaSoporte(
    vm: TechCorpViewModel,
    historialTickets: List<RegistroTicketItem>
) {
    val categorias = listOf("Bug", "Infraestructura", "Mejora", "Facturación")
    val prioridades = listOf("Baja", "Media", "Alta", "Crítica")
    val cicloEstados = listOf("Abierto", "En Atención", "Resuelto")

    var asunto by remember { mutableStateOf("") }
    var catSel by remember { mutableStateOf(categorias.first()) }
    var prioSel by remember { mutableStateOf("Media") }
    var descripcion by remember { mutableStateOf("") }
    var errAsunto by remember { mutableStateOf<String?>(null) }
    var errDesc by remember { mutableStateOf<String?>(null) }
    var enviando by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf("") }
    var avisoOk by remember { mutableStateOf(false) }

    var ahoraMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var estadosLocales by remember { mutableStateOf(mapOf<String, String>()) }
    var inicioLocales by remember { mutableStateOf(mapOf<String, Long>()) }

    LaunchedEffect(Unit) {
        while (true) {
            ahoraMs = System.currentTimeMillis()
            delay(1000.milliseconds)
        }
    }

    LaunchedEffect(historialTickets) {
        val ahora = System.currentTimeMillis()
        inicioLocales = buildMap {
            putAll(inicioLocales)
            historialTickets.forEach { t ->
                if (t.id !in this) put(t.id, ahora)
            }
        }
    }

    ContenedorSeccionEstilizado(
        titulo = "Mesa de Ayuda",
        subtitulo = "TICKETS DE SOPORTE • SLA & ESTADOS // TECHCORP"
    ) {
        CampoMaterialTech(
            valor = asunto,
            onValorChange = { asunto = it; errAsunto = null },
            etiqueta = "Asunto del ticket *",
            icono = Icons.Outlined.ConfirmationNumber,
            errorTexto = errAsunto
        )
        Spacer(Modifier.height(12.dp))

        Text("Categoría", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TechCyanAccent)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            categorias.forEach { c ->
                val act = catSel == c
                Surface(
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { catSel = c },
                    shape = RoundedCornerShape(8.dp),
                    color = if (act) TechPurplePrimary else TechSurfaceDark,
                    border = BorderStroke(1.dp, if (act) TechCyanAccent else TechPurpleGlow.copy(alpha = 0.4f))
                ) {
                    Text(c, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Text("Prioridad (SLA automático)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TechCyanAccent)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            prioridades.forEach { p ->
                val act = prioSel == p
                Surface(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable { prioSel = p },
                    shape = RoundedCornerShape(8.dp),
                    color = if (act) TechPurplePrimary else TechSurfaceDark,
                    border = BorderStroke(1.dp, if (act) TechAmberWarn else TechPurpleGlow.copy(alpha = 0.4f))
                ) {
                    Text(p, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 8.dp))
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        CampoMaterialTech(
            valor = descripcion,
            onValorChange = { descripcion = it; errDesc = null },
            etiqueta = "Descripción detallada *",
            icono = Icons.AutoMirrored.Outlined.Message,
            errorTexto = errDesc,
            unaLinea = false
        )
        Spacer(Modifier.height(16.dp))

        Button(
            onClick = {
                aviso = ""
                val prioActual = prioSel
                vm.crearTicketSoporte(
                    asunto = asunto,
                    categoria = catSel,
                    prioridad = prioActual,
                    descripcion = descripcion,
                    onErrorCampos = { eA, eD -> errAsunto = eA; errDesc = eD },
                    onEstadoCarga = { enviando = it },
                    onResultado = { ok, msg ->
                        avisoOk = ok; aviso = msg
                        if (ok) {
                            asunto = ""
                            descripcion = ""
                            ahoraMs = System.currentTimeMillis()
                        }
                    }
                )
            },
            enabled = !enviando,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = TechPurplePrimary),
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            if (enviando) CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
            else Text("Registrar Ticket", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }

        if (aviso.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(aviso, fontSize = 14.sp, color = if (avisoOk) TechSuccessGreen else TechErrorRed)
        }

        if (historialTickets.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            HorizontalDivider(color = TechPurpleGlow.copy(alpha = 0.35f))
            Spacer(Modifier.height(12.dp))
            Text("Mis Tickets", style = TituloStyle.copy(fontSize = 18.sp), color = TechCyanAccent)
            Spacer(Modifier.height(8.dp))
            historialTickets.forEach { t ->
                val estadoActual = estadosLocales[t.id] ?: t.estado.ifBlank { "Abierto" }
                val inicioTicket = inicioLocales[t.id] ?: ahoraMs
                val finSla = inicioTicket + slaMillisPorPrioridad(t.prioridad)
                val restanteSla = (finSla - ahoraMs).coerceAtLeast(0L)

                val colorEstado = when (estadoActual) {
                    "Resuelto" -> TechSuccessGreen
                    "En Atención", "En Revisión" -> TechAmberWarn
                    else -> TechCyanAccent
                }
                Surface(
                    Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = TechSurfaceDark,
                    border = BorderStroke(1.dp, colorEstado.copy(alpha = 0.55f))
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(t.asunto, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = TechCardDark,
                                border = BorderStroke(1.dp, colorEstado),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        val idxActual = cicloEstados.indexOf(estadoActual).coerceAtLeast(0)
                                        val siguiente = cicloEstados[(idxActual + 1) % cicloEstados.size]
                                        estadosLocales = estadosLocales + (t.id to siguiente)
                                    }
                            ) {
                                Text(estadoActual, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colorEstado, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                            }
                        }
                        Text("${t.categoria} • Prioridad: ${t.prioridad}", fontSize = 12.sp, color = TechTextMuted)
                        Text(
                            text = if (estadoActual == "Resuelto") {
                                "Ticket atendido y cerrado"
                            } else {
                                "SLA restante: ${formatearTiempoDetallado(restanteSla)}"
                            },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (estadoActual == "Resuelto") TechSuccessGreen else TechAmberWarn
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(t.descripcion, fontSize = 13.sp, color = TechTextLight)
                    }
                }
            }
        }
    }
}

// ==================== 4. PLANES SLA (PRICING TABLE BOOTSTRAP) ====================

@Composable
fun BloquePlanesMantenimientoWeb(onNavegar: (String) -> Unit) {
    var anual by remember { mutableStateOf(true) }
    val planes = listOf(
        Triple("Startup", if (anual) "S/. 590/mes" else "S/. 720/mes", listOf("Monitoreo 12/5", "Backups semanales", "Soporte por ticket")),
        Triple("Business", if (anual) "S/. 1,290/mes" else "S/. 1,550/mes", listOf("Monitoreo 24/7", "Backups diarios", "SLA respuesta < 2h", "Mejoras mensuales")),
        Triple("Enterprise", if (anual) "S/. 2,690/mes" else "S/. 3,200/mes", listOf("Equipo dedicado", "Alta disponibilidad 99.9%", "Auditoría de seguridad", "SLA respuesta < 30m"))
    )

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Planes SLA", style = TituloStyle.copy(fontSize = 22.sp, lineHeight = 28.sp), color = Color(0xFFD8B4FE))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (anual) "Anual (-18%)" else "Mensual", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TechSuccessGreen)
                Spacer(Modifier.width(6.dp))
                Switch(checked = anual, onCheckedChange = { anual = it })
            }
        }
        Spacer(Modifier.height(10.dp))

        planes.forEachIndexed { idx, (nombre, precio, beneficios) ->
            val destacado = idx == 1
            Surface(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                shape = RoundedCornerShape(14.dp),
                color = if (destacado) Color(0xFF1E1B4B) else TechSurfaceDark,
                border = BorderStroke(if (destacado) 1.6.dp else 1.dp, if (destacado) TechCyanAccent else TechPurpleGlow.copy(alpha = 0.45f))
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Plan $nombre", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                        if (destacado) {
                            Surface(shape = RoundedCornerShape(6.dp), color = TechPurplePrimary) {
                                Text("RECOMENDADO", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(precio, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = TechCyanAccent)
                    Spacer(Modifier.height(10.dp))
                    beneficios.forEach { b ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                            Icon(Icons.Outlined.Check, contentDescription = null, tint = TechSuccessGreen, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(b, fontSize = 14.sp, color = TechTextLight)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { onNavegar("Cotizador") },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.2.dp, if (destacado) TechCyanAccent else TechPurpleGlow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Solicitar Plan $nombre", fontWeight = FontWeight.Bold, color = if (destacado) TechCyanAccent else Color(0xFFD8B4FE))
                    }
                }
            }
        }
    }
}
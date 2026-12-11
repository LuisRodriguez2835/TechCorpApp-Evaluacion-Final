package com.example.techcorpapp

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.Message
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.edit
import androidx.core.graphics.scale
import androidx.core.net.toUri
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.activityViewModels
import com.example.techcorpapp.data.PerfilUsuarioData
import com.example.techcorpapp.data.RegistroContactoItem
import com.example.techcorpapp.data.TechCorpRemoteDataSource
import com.example.techcorpapp.ui.theme.ParrafoStyle
import com.example.techcorpapp.ui.theme.TechCorpAppTheme
import com.example.techcorpapp.ui.theme.TituloStyle
import com.example.techcorpapp.ui.viewmodel.TechCorpViewModel
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import kotlin.time.Duration.Companion.milliseconds

internal val TechVoidBg = Color(0xFF070A13)
internal val TechDark = Color(0xFF0B1120)
internal val TechCardDark = Color(0xFF0D0B1A)
internal val TechSurfaceDark = Color(0xFF15122B)
internal val TechPurplePrimary = Color(0xFF7C3AED)
internal val TechPurpleGlow = Color(0xFF9333EA)
internal val TechCyanAccent = Color(0xFF0EA5E9)
internal val TechTextLight = Color(0xFFF8FAFC)
internal val TechTextMuted = Color(0xFF94A3B8)
internal val TechErrorRed = Color(0xFFF87171)
internal val TechSuccessGreen = Color(0xFF34D399)
internal val TechAmberWarn = Color(0xFFFBBF24)

private const val FOTO_PERFIL_PX = 256
private const val WHATSAPP_NUMERO_E164 = "51987654321"
private const val WHATSAPP_NUMERO_FORMATO = "+51 987 654 321"
private const val MAX_CAMBIOS_USUARIO_FACEBOOK = 2
private const val VENTANA_CAMBIO_USUARIO_MS = 60L * 24L * 60L * 60L * 1000L

enum class TechCorpPopupTipo {
    EXITO,
    ADVERTENCIA,
    ERROR
}

@Composable
internal fun TechCorpPopupCard(
    titulo: String,
    mensaje: String,
    detalle: String = "",
    tipo: TechCorpPopupTipo = TechCorpPopupTipo.EXITO,
    textoBoton: String = "Aceptar",
    onDismiss: () -> Unit
) {
    val colorAcento = when (tipo) {
        TechCorpPopupTipo.EXITO -> TechCyanAccent
        TechCorpPopupTipo.ADVERTENCIA -> TechAmberWarn
        TechCorpPopupTipo.ERROR -> TechErrorRed
    }
    val colorTextoMensaje = when (tipo) {
        TechCorpPopupTipo.EXITO -> TechSuccessGreen
        TechCorpPopupTipo.ADVERTENCIA -> TechAmberWarn
        TechCorpPopupTipo.ERROR -> TechErrorRed
    }
    val icono = when (tipo) {
        TechCorpPopupTipo.EXITO -> Icons.Outlined.CheckCircle
        TechCorpPopupTipo.ADVERTENCIA -> Icons.Outlined.Info
        TechCorpPopupTipo.ERROR -> Icons.Outlined.ErrorOutline
    }
    val gradienteCabecera = when (tipo) {
        TechCorpPopupTipo.EXITO -> Brush.horizontalGradient(
            listOf(Color(0xFF2E1065), TechPurplePrimary, Color(0xFF0369A1))
        )
        TechCorpPopupTipo.ADVERTENCIA -> Brush.horizontalGradient(
            listOf(Color(0xFF2E1065), Color(0xFF4C1D95), Color(0xFF78350F))
        )
        TechCorpPopupTipo.ERROR -> Brush.horizontalGradient(
            listOf(Color(0xFF2E1065), Color(0xFF581C87), Color(0xFF7F1D1D))
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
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
                            imageVector = icono,
                            contentDescription = null,
                            tint = colorAcento,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = titulo,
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
                            .clickable { onDismiss() }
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
                            text = mensaje,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorTextoMensaje
                        )
                        if (detalle.isNotBlank()) {
                            HorizontalDivider(color = TechPurpleGlow.copy(alpha = 0.25f))
                            Text(
                                text = detalle,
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
                        onClick = onDismiss,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TechPurplePrimary),
                        border = BorderStroke(1.dp, colorAcento.copy(alpha = 0.7f)),
                        contentPadding = PaddingValues(horizontal = 30.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = textoBoton,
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

class ServiciosActivosFragment : Fragment() {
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
                val uidActivo = state.perfilUsuario?.uid
                    ?.takeIf { it.isNotBlank() }
                    ?: state.usuarioActual?.uid.orEmpty()
                val nombreMostrar = state.perfilUsuario?.nombre
                    ?.takeIf { it.isNotBlank() }
                    ?: state.usuarioActual?.email.orEmpty().substringBefore("@")

                VistaServiciosActivos(
                    usuarioActualUid = uidActivo,
                    nombreUsuario = nombreMostrar,
                    onIrAAnulados = { vm.navegarA("Servicios Anulados") }
                )
            }
        }
    }
}

class ValoranosFragment : Fragment() {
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
                val uidActivo = state.perfilUsuario?.uid
                    ?.takeIf { it.isNotBlank() }
                    ?: state.usuarioActual?.uid.orEmpty()
                val nombreMostrar = state.perfilUsuario?.usuario
                    ?.takeIf { it.isNotBlank() }
                    ?: state.perfilUsuario?.nombre
                        ?.takeIf { it.isNotBlank() }
                    ?: state.usuarioActual?.email.orEmpty().substringBefore("@")

                BloqueValoranosProduccion(
                    usuarioActualUid = uidActivo,
                    nombreUsuario = nombreMostrar,
                    urlExternaValoracion = "https://play.google.com/store"
                )
            }
        }
    }
}

private fun uriABase64Redimensionado(context: android.content.Context, uri: Uri): String? {
    return try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val original: Bitmap = BitmapFactory.decodeStream(stream) ?: return null
            val redimensionado = original.scale(FOTO_PERFIL_PX, FOTO_PERFIL_PX)
            val baos = ByteArrayOutputStream()
            redimensionado.compress(Bitmap.CompressFormat.JPEG, 75, baos)
            Base64.encodeToString(baos.toByteArray(), Base64.DEFAULT)
        }
    } catch (_: Exception) {
        null
    }
}

fun base64AImageBitmap(base64: String): ImageBitmap? {
    if (base64.isBlank()) return null
    return try {
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    } catch (_: Exception) {
        null
    }
}

class MainActivity : AppCompatActivity() {

    private val vm: TechCorpViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val rootComposeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                TechCorpAppTheme {
                    val state by vm.uiState.collectAsState()

                    var cargandoVista by remember { mutableStateOf(false) }
                    var esPrimeraCarga by remember { mutableStateOf(true) }
                    var mostrarModalInfo by remember { mutableStateOf(false) }
                    var mostrarModalEliminarCuenta by remember { mutableStateOf(false) }
                    var passEliminarCuenta by remember { mutableStateOf("") }
                    var errorPassEliminar by remember { mutableStateOf<String?>(null) }
                    var errorGeneralEliminar by remember { mutableStateOf("") }
                    var eliminandoCuenta by remember { mutableStateOf(false) }
                    var containerMontado by remember { mutableStateOf(false) }

                    var correoParaModalClave by remember { mutableStateOf("") }
                    var errorCorreoModalClave by remember { mutableStateOf<String?>(null) }
                    var estadoModalClave by remember { mutableStateOf("") }
                    var exitoModalClave by remember { mutableStateOf(false) }
                    var enviandoDesdeModalClave by remember { mutableStateOf(false) }

                    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
                    val scope = rememberCoroutineScope()

                    LaunchedEffect(state.mensajeBienvenida) {
                        if (state.mensajeBienvenida.isNotEmpty()) {
                            delay(1400.milliseconds)
                            vm.limpiarMensajeBienvenida()
                        }
                    }

                    LaunchedEffect(state.seccionActual) {
                        if (esPrimeraCarga) {
                            esPrimeraCarga = false
                            cargandoVista = false
                        } else {
                            cargandoVista = true
                            delay(420.milliseconds)
                            cargandoVista = false
                        }
                    }

                    LaunchedEffect(state.mostrarModalOlvideClave) {
                        if (state.mostrarModalOlvideClave) {
                            correoParaModalClave = state.correoSugeridoRecuperacion
                            errorCorreoModalClave = null
                            estadoModalClave = ""
                            exitoModalClave = false
                        }
                    }

                    val estaLogueado = state.sesionIniciada || state.usuarioActual != null
                    val opcionesMenu = remember(estaLogueado) {
                        if (estaLogueado) {
                            listOf(
                                "Inicio",
                                "Nosotros",
                                "Portafolio",
                                "Cotizador",
                                "Contactos",
                                "Comprobantes",
                                "Servicios Activos",
                                "Servicios Anulados",
                                "Soporte",
                                "Valoranos",
                                "Editar Perfil"
                            )
                        } else {
                            listOf("Inicio", "Nosotros", "Login")
                        }
                    }

                    val iconosMenu = remember {
                        mapOf(
                            "Inicio" to android.R.drawable.ic_menu_compass,
                            "Nosotros" to android.R.drawable.ic_menu_info_details,
                            "Portafolio" to android.R.drawable.ic_menu_gallery,
                            "Cotizador" to android.R.drawable.ic_menu_manage,
                            "Contactos" to android.R.drawable.ic_menu_send,
                            "Login" to android.R.drawable.ic_lock_idle_lock,
                            "Comprobantes" to android.R.drawable.ic_menu_agenda,
                            "Servicios Activos" to android.R.drawable.ic_menu_recent_history,
                            "Servicios Anulados" to android.R.drawable.ic_menu_delete,
                            "Soporte" to android.R.drawable.ic_menu_help,
                            "Valoranos" to android.R.drawable.star_on,
                            "Editar Perfil" to android.R.drawable.ic_menu_edit
                        )
                    }

                    val fotoPerfilBitmap = remember(state.perfilUsuario?.fotoBase64) {
                        base64AImageBitmap(state.perfilUsuario?.fotoBase64.orEmpty())
                    }

                    LaunchedEffect(state.seccionActual, containerMontado, estaLogueado) {
                        val actividadActiva = !isFinishing && !isDestroyed
                        if (containerMontado && actividadActiva && findViewById<View>(R.id.fragment_container_view) != null) {
                            val seccionResuelta = when {
                                state.seccionActual == "Login" && estaLogueado -> {
                                    vm.navegarA("Inicio")
                                    "Inicio"
                                }
                                vm.esVistaProtegida(state.seccionActual) && !estaLogueado -> {
                                    vm.navegarA(state.seccionActual)
                                    "Login"
                                }
                                else -> state.seccionActual
                            }

                            val fragmentDestino: Fragment = when (seccionResuelta) {
                                "Inicio" -> InicioFragment()
                                "Nosotros" -> NosotrosFragment()
                                "Portafolio" -> PortafolioFragment()
                                "Cotizador" -> CotizadorFragment()
                                "Contactos" -> ContactosFragment()
                                "Login" -> LoginFragment()
                                "Comprobantes" -> ComprobantesFragment()
                                "Servicios Activos" -> ServiciosActivosFragment()
                                "Servicios Anulados" -> ServiciosAnuladosFragment()
                                "Soporte" -> SoporteFragment()
                                "Valoranos" -> ValoranosFragment()
                                "Editar Perfil" -> EditarPerfilFragment()
                                else -> InicioFragment()
                            }

                            try {
                                supportFragmentManager.beginTransaction()
                                    .setReorderingAllowed(true)
                                    .replace(R.id.fragment_container_view, fragmentDestino)
                                    .commitAllowingStateLoss()
                            } catch (_: Exception) {
                            }
                        }
                    }

                    if (state.mostrarModalOlvideClave) {
                        AlertDialog(
                            onDismissRequest = {
                                if (!enviandoDesdeModalClave) {
                                    vm.cerrarModalOlvideClave()
                                }
                            },
                            containerColor = TechSurfaceDark,
                            titleContentColor = Color.White,
                            textContentColor = TechTextLight,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.border(
                                BorderStroke(1.5.dp, TechAmberWarn),
                                RoundedCornerShape(16.dp)
                            ),
                            title = {
                                Text(
                                    text = "¿Olvidaste tu contraseña?",
                                    style = TituloStyle.copy(fontSize = 20.sp, lineHeight = 26.sp),
                                    color = TechAmberWarn
                                )
                            },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = state.mensajeModalOlvideClave.ifBlank {
                                            "Llevas 4 de 5 intentos. ¿Olvidaste tu contraseña? Confirma o escribe tu correo para enviarte el enlace de restablecimiento."
                                        },
                                        style = ParrafoStyle.copy(fontSize = 15.sp, lineHeight = 21.sp),
                                        color = TechTextLight
                                    )
                                    CampoMaterialTech(
                                        valor = correoParaModalClave,
                                        onValorChange = {
                                            correoParaModalClave = it
                                            errorCorreoModalClave = null
                                            estadoModalClave = ""
                                        },
                                        etiqueta = "Correo electrónico *",
                                        icono = Icons.Outlined.Email,
                                        errorTexto = errorCorreoModalClave,
                                        keyboardType = KeyboardType.Email
                                    )
                                    if (estadoModalClave.isNotBlank()) {
                                        Text(
                                            text = estadoModalClave,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (exitoModalClave) TechSuccessGreen else TechErrorRed
                                        )
                                    }
                                }
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        estadoModalClave = ""
                                        vm.irARecuperarPasswordDesdeModal(
                                            correoActualCampo = correoParaModalClave,
                                            onErrorCorreo = { err -> errorCorreoModalClave = err },
                                            onEstadoCarga = { enviandoDesdeModalClave = it },
                                            onResultado = { ok, msg ->
                                                exitoModalClave = ok
                                                estadoModalClave = msg
                                            }
                                        )
                                    },
                                    enabled = !enviandoDesdeModalClave,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = TechPurplePrimary)
                                ) {
                                    if (enviandoDesdeModalClave) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    } else {
                                        Text("Restablecer y enviar", fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }
                            },
                            dismissButton = {
                                TextButton(
                                    onClick = { vm.cerrarModalOlvideClave() },
                                    enabled = !enviandoDesdeModalClave
                                ) {
                                    Text("Cancelar", color = TechTextMuted)
                                }
                            }
                        )
                    }

                    if (mostrarModalEliminarCuenta) {
                        AlertDialog(
                            onDismissRequest = {
                                if (!eliminandoCuenta) {
                                    vm.limpiarAvisoRuta()
                                    mostrarModalEliminarCuenta = false
                                    passEliminarCuenta = ""
                                    errorPassEliminar = null
                                    errorGeneralEliminar = ""
                                }
                            },
                            containerColor = TechSurfaceDark,
                            titleContentColor = Color.White,
                            textContentColor = TechTextLight,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.border(
                                BorderStroke(1.5.dp, TechErrorRed),
                                RoundedCornerShape(16.dp)
                            ),
                            title = {
                                Text(
                                    text = "Eliminar cuenta y volver al Login",
                                    style = TituloStyle.copy(fontSize = 19.sp, lineHeight = 25.sp),
                                    color = TechErrorRed
                                )
                            },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = "Por seguridad, confirma tu contraseña actual. Se cerrará la sesión, se eliminará la cuenta y regresarás automáticamente al Login.",
                                        style = ParrafoStyle.copy(fontSize = 15.sp, lineHeight = 21.sp),
                                        color = TechTextLight
                                    )
                                    CampoMaterialTech(
                                        valor = passEliminarCuenta,
                                        onValorChange = {
                                            passEliminarCuenta = it
                                            errorPassEliminar = null
                                            errorGeneralEliminar = ""
                                        },
                                        etiqueta = "Contraseña actual *",
                                        icono = Icons.Outlined.Lock,
                                        errorTexto = errorPassEliminar,
                                        esPassword = true,
                                        keyboardType = KeyboardType.Password
                                    )
                                    if (errorGeneralEliminar.isNotBlank()) {
                                        Text(
                                            text = errorGeneralEliminar,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = TechErrorRed
                                        )
                                    }
                                }
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        vm.limpiarAvisoRuta()
                                        vm.eliminarCuentaConConfirmacion(
                                            passwordActual = passEliminarCuenta,
                                            onErrorPassword = { errorPassEliminar = it },
                                            onEstadoCarga = { eliminandoCuenta = it },
                                            onErrorGeneral = { errorGeneralEliminar = it },
                                            onEliminacionCompletada = {
                                                mostrarModalEliminarCuenta = false
                                                passEliminarCuenta = ""
                                                errorPassEliminar = null
                                                errorGeneralEliminar = ""
                                            }
                                        )
                                    },
                                    enabled = !eliminandoCuenta,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = TechErrorRed)
                                ) {
                                    if (eliminandoCuenta) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    } else {
                                        Text("Confirmar eliminación", fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }
                            },
                            dismissButton = {
                                TextButton(
                                    onClick = {
                                        vm.limpiarAvisoRuta()
                                        mostrarModalEliminarCuenta = false
                                        passEliminarCuenta = ""
                                        errorPassEliminar = null
                                        errorGeneralEliminar = ""
                                    },
                                    enabled = !eliminandoCuenta
                                ) {
                                    Text("Cancelar", color = TechTextMuted)
                                }
                            }
                        )
                    }

                    if (mostrarModalInfo) {
                        AlertDialog(
                            onDismissRequest = { mostrarModalInfo = false },
                            containerColor = TechSurfaceDark,
                            titleContentColor = Color.White,
                            textContentColor = Color(0xFFE2E8F0),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.border(
                                BorderStroke(1.5.dp, TechPurpleGlow),
                                RoundedCornerShape(16.dp)
                            ),
                            title = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Image(
                                        painter = painterResource(id = R.drawable.ic_techcorp_logo),
                                        contentDescription = "TechCorp",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "TECHCORP // SISTEMA",
                                        style = TituloStyle.copy(fontSize = 19.sp, lineHeight = 25.sp),
                                        color = TechPurpleGlow
                                    )
                                }
                            },
                            text = {
                                Text(
                                    text = "Arquitectura MVVM en Kotlin con Jetpack Compose, Fragments, SQLite offline-first, Firebase Auth, Cloud Firestore y Google Maps SDK.",
                                    style = ParrafoStyle.copy(fontSize = 17.sp, lineHeight = 24.sp),
                                    color = Color(0xFFE2E8F0)
                                )
                            },
                            confirmButton = {
                                Button(
                                    onClick = { mostrarModalInfo = false },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = TechPurplePrimary)
                                ) {
                                    Text("Entendido", fontWeight = FontWeight.SemiBold, color = Color.White)
                                }
                            }
                        )
                    }

                    ModalNavigationDrawer(
                        drawerState = drawerState,
                        drawerContent = {
                            ModalDrawerSheet(
                                drawerContainerColor = TechDark,
                                drawerContentColor = Color.White
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(Color(0xFF2E1065), TechPurplePrimary.copy(alpha = 0.85f), TechDark)
                                            )
                                        )
                                        .padding(top = 32.dp, start = 20.dp, end = 20.dp, bottom = 20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    if (estaLogueado) {
                                        val nombreMostrar = state.perfilUsuario?.nombre
                                            ?.takeIf { it.isNotBlank() }
                                            ?: state.usuarioActual?.email.orEmpty().substringBefore("@")
                                        val usuarioMostrar = state.perfilUsuario?.usuario
                                            ?.takeIf { it.isNotBlank() }
                                            ?: nombreMostrar
                                        val correoMostrar = state.perfilUsuario?.correo
                                            ?.takeIf { it.isNotBlank() }
                                            ?: state.usuarioActual?.email.orEmpty()

                                        if (fotoPerfilBitmap != null) {
                                            Image(
                                                bitmap = fotoPerfilBitmap,
                                                contentDescription = "Foto de perfil",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(92.dp)
                                                    .clip(CircleShape)
                                                    .border(BorderStroke(3.dp, TechCyanAccent), CircleShape)
                                            )
                                        } else {
                                            Image(
                                                painter = painterResource(id = R.drawable.ic_techcorp_logo),
                                                contentDescription = "Logo TechCorp",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(92.dp)
                                                    .clip(CircleShape)
                                                    .border(BorderStroke(3.dp, TechCyanAccent), CircleShape)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = nombreMostrar.uppercase(),
                                            fontFamily = FontFamily.SansSerif,
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "@$usuarioMostrar • $correoMostrar",
                                            fontFamily = FontFamily.SansSerif,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFFE0F2FE),
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Surface(
                                            shape = RoundedCornerShape(20.dp),
                                            color = TechCardDark.copy(alpha = 0.85f),
                                            border = BorderStroke(1.dp, TechSuccessGreen.copy(alpha = 0.7f))
                                        ) {
                                            Text(
                                                text = "● CONECTADO",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                letterSpacing = 0.8.sp,
                                                color = TechSuccessGreen,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    } else {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Image(
                                                painter = painterResource(id = R.drawable.ic_techcorp_logo),
                                                contentDescription = "Logo TechCorp",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(56.dp)
                                                    .clip(CircleShape)
                                                    .border(BorderStroke(2.dp, TechCyanAccent), CircleShape)
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column {
                                                Text(
                                                    text = "TECHCORP",
                                                    fontFamily = FontFamily.SansSerif,
                                                    fontSize = 22.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    letterSpacing = 1.2.sp,
                                                    color = Color.White
                                                )
                                                Text(
                                                    text = "INVITADO // SIN SESIÓN",
                                                    fontFamily = FontFamily.SansSerif,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 0.7.sp,
                                                    color = TechCyanAccent
                                                )
                                            }
                                        }
                                    }
                                }

                                HorizontalDivider(
                                    color = TechPurpleGlow.copy(alpha = 0.35f),
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                )

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .verticalScroll(rememberScrollState())
                                ) {
                                    opcionesMenu.forEach { opcion ->
                                        val seleccionada = state.seccionActual == opcion
                                        val colorContenido = if (seleccionada) Color.White else Color(0xFFE2E8F0)

                                        NavigationDrawerItem(
                                            icon = {
                                                val iconoRes = iconosMenu[opcion]
                                                if (iconoRes != null) {
                                                    Icon(
                                                        painter = painterResource(id = iconoRes),
                                                        contentDescription = opcion,
                                                        tint = if (seleccionada) Color.White else TechPurpleGlow,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }
                                            },
                                            label = {
                                                Text(
                                                    text = opcion,
                                                    fontFamily = FontFamily.SansSerif,
                                                    fontSize = 17.sp,
                                                    lineHeight = 22.sp,
                                                    fontWeight = if (seleccionada) FontWeight.Bold else FontWeight.Medium,
                                                    color = colorContenido
                                                )
                                            },
                                            selected = seleccionada,
                                            onClick = {
                                                vm.navegarA(opcion)
                                                scope.launch { drawerState.close() }
                                            },
                                            colors = NavigationDrawerItemDefaults.colors(
                                                selectedContainerColor = TechPurplePrimary,
                                                unselectedContainerColor = Color.Transparent
                                            ),
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
                                        )
                                    }

                                    if (estaLogueado) {
                                        HorizontalDivider(
                                            color = TechPurpleGlow.copy(alpha = 0.35f),
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                        )

                                        NavigationDrawerItem(
                                            icon = {
                                                Icon(
                                                    painter = painterResource(id = android.R.drawable.ic_lock_power_off),
                                                    contentDescription = "Cerrar sesión",
                                                    tint = TechAmberWarn,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = "Cerrar sesión",
                                                    fontFamily = FontFamily.SansSerif,
                                                    fontSize = 17.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = TechAmberWarn
                                                )
                                            },
                                            selected = false,
                                            onClick = {
                                                vm.cerrarSesion()
                                                scope.launch { drawerState.close() }
                                            },
                                            colors = NavigationDrawerItemDefaults.colors(
                                                unselectedContainerColor = Color.Transparent
                                            ),
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
                                        )

                                        NavigationDrawerItem(
                                            icon = {
                                                Icon(
                                                    imageVector = Icons.Outlined.DeleteForever,
                                                    contentDescription = "Eliminar cuenta",
                                                    tint = TechErrorRed,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = "Eliminar cuenta",
                                                    fontFamily = FontFamily.SansSerif,
                                                    fontSize = 17.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = TechErrorRed
                                                )
                                            },
                                            selected = false,
                                            onClick = {
                                                vm.limpiarAvisoRuta()
                                                passEliminarCuenta = ""
                                                errorPassEliminar = null
                                                errorGeneralEliminar = ""
                                                scope.launch { drawerState.close() }
                                                mostrarModalEliminarCuenta = true
                                            },
                                            colors = NavigationDrawerItemDefaults.colors(
                                                unselectedContainerColor = Color.Transparent
                                            ),
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    ) {
                        Scaffold(
                            containerColor = TechVoidBg,
                            contentWindowInsets = WindowInsets(0, 0, 0, 0),
                            topBar = {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(TechDark)
                                        .statusBarsPadding()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 12.dp, horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(
                                            onClick = {
                                                scope.launch {
                                                    if (drawerState.isClosed) drawerState.open() else drawerState.close()
                                                }
                                            }
                                        ) {
                                            Text(
                                                text = "☰",
                                                fontFamily = FontFamily.SansSerif,
                                                fontSize = 23.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = TechPurpleGlow
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = state.seccionActual,
                                            fontFamily = FontFamily.SansSerif,
                                            fontSize = 21.sp,
                                            lineHeight = 26.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.7.sp,
                                            color = Color.White,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = TechSurfaceDark,
                                            border = BorderStroke(1.dp, TechCyanAccent.copy(alpha = 0.55f)),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { mostrarModalInfo = true }
                                        ) {
                                            Text(
                                                text = "INFO",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                letterSpacing = 1.sp,
                                                color = TechCyanAccent,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                    HorizontalDivider(color = TechPurpleGlow.copy(alpha = 0.25f))
                                }
                            }
                        ) { innerPadding ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(TechVoidBg, Color(0xFF110D24), TechDark)
                                        )
                                    )
                                    .padding(top = innerPadding.calculateTopPadding())
                                    .navigationBarsPadding()
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val paso = 48.dp.toPx()
                                    val colorLinea = Color(0xFF9333EA).copy(alpha = 0.06f)
                                    var x = 0f
                                    while (x <= size.width) {
                                        drawLine(colorLinea, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                                        x += paso
                                    }
                                    var y = 0f
                                    while (y <= size.height) {
                                        drawLine(colorLinea, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                                        y += paso
                                    }
                                }

                                val mostrarOverlay = state.mensajeBienvenida.isNotEmpty() || cargandoVista

                                AndroidView(
                                    factory = { ctx ->
                                        FragmentContainerView(ctx).apply {
                                            id = R.id.fragment_container_view
                                            containerMontado = true
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .alpha(if (mostrarOverlay) 0f else 1f)
                                )

                                if (state.mensajeBienvenida.isNotEmpty()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    colors = listOf(TechVoidBg, Color(0xFF110D24), TechDark)
                                                )
                                            ),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        if (fotoPerfilBitmap != null) {
                                            Image(
                                                bitmap = fotoPerfilBitmap,
                                                contentDescription = "Foto perfil",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(116.dp)
                                                    .clip(CircleShape)
                                                    .border(BorderStroke(2.5.dp, TechCyanAccent), CircleShape)
                                            )
                                        } else {
                                            Image(
                                                painter = painterResource(id = R.drawable.ic_techcorp_logo),
                                                contentDescription = "Logo TechCorp",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(116.dp)
                                                    .clip(CircleShape)
                                                    .border(BorderStroke(2.5.dp, TechPurpleGlow), CircleShape)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(18.dp))
                                        Text(
                                            text = state.mensajeBienvenida,
                                            fontFamily = FontFamily.SansSerif,
                                            fontSize = 22.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(horizontal = 20.dp)
                                        )
                                        Spacer(modifier = Modifier.height(18.dp))
                                        CircularProgressIndicator(
                                            color = TechCyanAccent,
                                            trackColor = TechPurplePrimary.copy(alpha = 0.25f),
                                            strokeWidth = 3.5.dp,
                                            modifier = Modifier.size(38.dp)
                                        )
                                    }
                                } else if (cargandoVista) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    colors = listOf(TechVoidBg, Color(0xFF110D24), TechDark)
                                                )
                                            ),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(112.dp)
                                                .clip(CircleShape)
                                                .background(TechCardDark)
                                                .border(BorderStroke(2.5.dp, TechPurpleGlow), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Image(
                                                painter = painterResource(id = R.drawable.ic_techcorp_logo),
                                                contentDescription = "Logo TechCorp",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(CircleShape)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(16.dp))
                                        Text(
                                            text = "Cargando ${state.seccionActual}...",
                                            fontFamily = FontFamily.SansSerif,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            letterSpacing = 0.8.sp,
                                            color = Color(0xFFD8B4FE)
                                        )
                                        Spacer(modifier = Modifier.height(18.dp))
                                        CircularProgressIndicator(
                                            color = TechPurpleGlow,
                                            trackColor = TechPurplePrimary.copy(alpha = 0.25f),
                                            strokeWidth = 3.5.dp,
                                            modifier = Modifier.size(38.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        setContentView(rootComposeView)
    }
}

@Composable
internal fun AvatarEstiloFacebook(
    fotoBase64: String,
    descripcion: String,
    tamanoDp: Int = 44,
    bordeColor: Color = TechCyanAccent
) {
    val bitmap = remember(fotoBase64) { base64AImageBitmap(fotoBase64) }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = descripcion,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(tamanoDp.dp)
                .clip(CircleShape)
                .border(BorderStroke(1.5.dp, bordeColor), CircleShape)
        )
    } else {
        Box(
            modifier = Modifier
                .size(tamanoDp.dp)
                .clip(CircleShape)
                .background(Color(0xFF272442))
                .border(BorderStroke(1.2.dp, TechPurpleGlow.copy(alpha = 0.65f)), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Person,
                contentDescription = descripcion,
                tint = TechTextLight,
                modifier = Modifier.size((tamanoDp * 0.58f).dp)
            )
        }
    }
}

@Composable
internal fun ContenedorSeccionEstilizado(
    titulo: String,
    subtitulo: String,
    mostrarLogo: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 14.dp, start = 14.dp, end = 14.dp, bottom = 28.dp)
    ) {
        ElevatedCard(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    BorderStroke(
                        1.2.dp,
                        Brush.linearGradient(listOf(TechPurpleGlow.copy(alpha = 0.85f), TechCyanAccent.copy(alpha = 0.75f)))
                    ),
                    RoundedCornerShape(14.dp)
                ),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.elevatedCardColors(containerColor = TechCardDark),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 8.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(Brush.horizontalGradient(listOf(TechCyanAccent, TechPurpleGlow, TechPurplePrimary)))
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(Color(0xFF2E1065), Color(0xFF4C1D95), TechSurfaceDark)
                            )
                        )
                        .padding(horizontal = 18.dp, vertical = 15.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = titulo, style = TituloStyle, color = Color.White)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = subtitulo,
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            color = Color(0xFFE0F2FE)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = TechCardDark.copy(alpha = 0.9f),
                        border = BorderStroke(1.dp, TechCyanAccent.copy(alpha = 0.65f))
                    ) {
                        Text(
                            text = "WEB UI",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.9.sp,
                            color = TechCyanAccent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 18.dp)
                ) {
                    if (mostrarLogo) {
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .align(Alignment.CenterHorizontally)
                                .clip(CircleShape)
                                .background(Color(0xFF131124))
                                .border(
                                    BorderStroke(
                                        2.5.dp,
                                        Brush.linearGradient(listOf(TechCyanAccent, TechPurpleGlow))
                                    ),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_techcorp_logo),
                                contentDescription = "Logo TechCorp",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    content()
                }
            }
        }
    }
}

@Composable
internal fun CampoMaterialTech(
    valor: String,
    onValorChange: (String) -> Unit,
    etiqueta: String,
    icono: ImageVector,
    errorTexto: String? = null,
    esPassword: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    unaLinea: Boolean = true
) {
    var mostrarClave by remember { mutableStateOf(false) }

    OutlinedTextField(
        value = valor,
        onValueChange = onValorChange,
        singleLine = unaLinea,
        minLines = if (unaLinea) 1 else 3,
        isError = errorTexto != null,
        label = { Text(text = etiqueta, fontSize = 15.sp, fontWeight = FontWeight.Medium) },
        leadingIcon = {
            Icon(
                imageVector = icono,
                contentDescription = etiqueta,
                tint = if (errorTexto != null) TechErrorRed else TechCyanAccent
            )
        },
        trailingIcon = if (esPassword) {
            {
                IconButton(onClick = { mostrarClave = !mostrarClave }) {
                    Icon(
                        imageVector = if (mostrarClave) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = "Mostrar contraseña",
                        tint = TechTextMuted
                    )
                }
            }
        } else null,
        supportingText = if (errorTexto != null) {
            {
                Text(
                    text = errorTexto,
                    color = TechErrorRed,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        } else null,
        visualTransformation = if (esPassword && !mostrarClave) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(10.dp),
        textStyle = ParrafoStyle.copy(fontSize = 18.sp, lineHeight = 24.sp, color = Color.White),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = TechSurfaceDark.copy(alpha = 0.85f),
            unfocusedContainerColor = TechSurfaceDark.copy(alpha = 0.55f),
            errorContainerColor = Color(0xFF2A121C),
            focusedBorderColor = TechCyanAccent,
            unfocusedBorderColor = TechPurpleGlow.copy(alpha = 0.5f),
            errorBorderColor = TechErrorRed,
            focusedLabelColor = TechCyanAccent,
            unfocusedLabelColor = TechTextMuted,
            errorLabelColor = TechErrorRed,
            cursorColor = TechCyanAccent,
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun BannerTransformacionDigitalCanvas(
    indiceSlide: Int
) {
    val acento = when (indiceSlide) {
        0 -> TechCyanAccent
        1 -> TechPurpleGlow
        else -> TechSuccessGreen
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(126.dp)
            .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
            .background(
                Brush.horizontalGradient(
                    colors = listOf(Color(0xFF1E1B4B), Color(0xFF312E81), Color(0xFF0F172A))
                )
            )
            .border(BorderStroke(1.dp, acento.copy(alpha = 0.55f)), RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            drawCircle(
                color = acento.copy(alpha = 0.16f),
                radius = h * 0.65f,
                center = Offset(w * 0.85f, h * 0.25f)
            )
            drawCircle(
                color = TechPurplePrimary.copy(alpha = 0.22f),
                radius = h * 0.45f,
                center = Offset(w * 0.72f, h * 0.85f)
            )

            when (indiceSlide) {
                0 -> {
                    val p1 = Offset(w * 0.62f, h * 0.68f)
                    val p2 = Offset(w * 0.76f, h * 0.34f)
                    val p3 = Offset(w * 0.90f, h * 0.62f)
                    drawLine(acento.copy(alpha = 0.65f), p1, p2, strokeWidth = 3f)
                    drawLine(acento.copy(alpha = 0.65f), p2, p3, strokeWidth = 3f)
                    drawLine(acento.copy(alpha = 0.4f), p1, p3, strokeWidth = 2f)
                    listOf(p1, p2, p3).forEach { pt ->
                        drawCircle(color = Color.White, radius = 8f, center = pt)
                        drawCircle(color = acento, radius = 5f, center = pt)
                    }
                }
                1 -> {
                    val barW = 14.dp.toPx()
                    val gap = 10.dp.toPx()
                    val baseX = w * 0.65f
                    val heights = listOf(0.32f, 0.54f, 0.76f, 0.92f)
                    heights.forEachIndexed { i, factor ->
                        val bx = baseX + i * (barW + gap)
                        val bh = h * 0.62f * factor
                        val by = h * 0.82f - bh
                        drawRoundRect(
                            color = if (i == 3) TechCyanAccent else TechPurpleGlow.copy(alpha = 0.85f),
                            topLeft = Offset(bx, by),
                            size = Size(barW, bh),
                            cornerRadius = CornerRadius(6f, 6f)
                        )
                    }
                }
                else -> {
                    val centro = Offset(w * 0.78f, h * 0.5f)
                    listOf(0.16f, 0.28f, 0.40f).forEach { rFrac ->
                        drawCircle(
                            color = TechSuccessGreen.copy(alpha = 0.55f),
                            radius = h * rFrac,
                            center = centro,
                            style = Stroke(width = 2.5f)
                        )
                    }
                    drawCircle(color = TechSuccessGreen, radius = 7f, center = centro)
                }
            }
        }
    }
}

@Composable
private fun CarruselCasosTransformacion() {
    data class SlideTransformacion(
        val badge: String,
        val titulo: String,
        val resumen: String,
        val metrica: String
    )

    val slides = remember {
        listOf(
            SlideTransformacion(
                badge = "TRANSFORMACIÓN DIGITAL",
                titulo = "Digitalización de Procesos Operativos",
                resumen = "Reemplazamos registros manuales y hojas dispersas por flujos digitales conectados, trazables y en tiempo real.",
                metrica = "-45% tiempo operativo"
            ),
            SlideTransformacion(
                badge = "MODERNIZACIÓN CLOUD",
                titulo = "Migración y Automatización Empresarial",
                resumen = "Integramos sistemas heredados con servicios en la nube, APIs seguras y paneles de control para gerencia.",
                metrica = "99.9% disponibilidad"
            ),
            SlideTransformacion(
                badge = "MOVILIDAD CORPORATIVA",
                titulo = "Operación en Campo con o sin Conexión",
                resumen = "Equipos comerciales, técnicos y de supervisión gestionan información desde el móvil con sincronización confiable.",
                metrica = "Soporte 24/7 en sedes"
            )
        )
    }

    val pagerState = rememberPagerState(pageCount = { slides.size })

    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pagerState,
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth()
        ) { pagina ->
            val slide = slides[pagina]
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = TechSurfaceDark,
                border = BorderStroke(1.1.dp, TechCyanAccent.copy(alpha = 0.6f))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    BannerTransformacionDigitalCanvas(indiceSlide = pagina)

                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = TechPurplePrimary.copy(alpha = 0.28f),
                                border = BorderStroke(1.dp, TechPurpleGlow)
                            ) {
                                Text(
                                    text = slide.badge,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                    color = Color(0xFFE9D5FF),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = slide.metrica,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = TechSuccessGreen
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = slide.titulo,
                            fontSize = 19.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = slide.resumen,
                            fontSize = 15.sp,
                            lineHeight = 21.sp,
                            color = TechTextMuted
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(slides.size) { idx ->
                val activa = pagerState.currentPage == idx
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .height(7.dp)
                        .width(if (activa) 22.dp else 7.dp)
                        .clip(CircleShape)
                        .background(if (activa) TechCyanAccent else TechTextMuted.copy(alpha = 0.4f))
                )
            }
        }
    }
}

@Composable
private fun BloqueQuienesSomosWeb() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = TechSurfaceDark.copy(alpha = 0.94f),
        border = BorderStroke(1.1.dp, TechPurpleGlow.copy(alpha = 0.55f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Brush.horizontalGradient(listOf(TechPurpleGlow, TechCyanAccent)))
            )
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "OVERVIEW // QUIÉNES SOMOS",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.9.sp,
                        color = TechCyanAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = TechCardDark,
                        border = BorderStroke(1.dp, TechSuccessGreen.copy(alpha = 0.65f))
                    ) {
                        Text(
                            text = "ONLINE / OFFLINE",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                            color = TechSuccessGreen,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Construyamos una operación digital más ágil y conectada",
                    fontSize = 21.sp,
                    lineHeight = 27.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Desde consultoría estratégica hasta arquitecturas en la nube y respaldo local, diseñamos soluciones que modernizan procesos y acompañan el crecimiento de cada empresa.",
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    color = TechTextLight.copy(alpha = 0.92f)
                )
                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = TechPurpleGlow.copy(alpha = 0.25f))
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    listOf(
                        "+120" to "Sistemas TI",
                        "99.9%" to "Uptime Cloud",
                        "24/7" to "Soporte"
                    ).forEach { (cifra, etiqueta) ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(TechCardDark.copy(alpha = 0.88f))
                                .border(BorderStroke(1.dp, TechCyanAccent.copy(alpha = 0.35f)), RoundedCornerShape(10.dp))
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = cifra,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = TechCyanAccent
                            )
                            Text(
                                text = etiqueta,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TechTextMuted,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CardServicioBootstrap(
    indice: Int,
    categoria: String,
    titulo: String,
    descripcion: String,
    alcance: String,
    icono: ImageVector
) {
    var visible by remember { mutableStateOf(false) }
    var enfocado by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay((indice * 70L).coerceAtMost(350L).milliseconds)
        visible = true
    }

    val alphaAnim by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 420),
        label = "cardAlpha"
    )
    val offsetYAnim by animateFloatAsState(
        targetValue = if (visible) 0f else 24f,
        animationSpec = tween(durationMillis = 420),
        label = "cardOffsetY"
    )
    val scaleAnim by animateFloatAsState(
        targetValue = if (enfocado) 1.018f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "cardScale"
    )

    val colorBorde = if (enfocado) TechCyanAccent else TechPurpleGlow.copy(alpha = 0.45f)
    val colorFondo = if (enfocado) Color(0xFF1B1638) else TechSurfaceDark

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = alphaAnim
                translationY = offsetYAnim
                scaleX = scaleAnim
                scaleY = scaleAnim
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        when (event.type) {
                            PointerEventType.Enter,
                            PointerEventType.Press -> enfocado = true
                            PointerEventType.Exit,
                            PointerEventType.Release -> enfocado = false
                            else -> Unit
                        }
                    }
                }
            },
        shape = RoundedCornerShape(14.dp),
        color = colorFondo,
        border = BorderStroke(if (enfocado) 1.5.dp else 1.dp, colorBorde),
        shadowElevation = if (enfocado) 10.dp else 2.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E1B4B).copy(alpha = 0.9f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icono,
                        contentDescription = titulo,
                        tint = if (enfocado) TechSuccessGreen else TechCyanAccent,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = categoria,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        color = TechCyanAccent
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = TechPurplePrimary.copy(alpha = 0.25f),
                    border = BorderStroke(1.dp, if (enfocado) TechSuccessGreen.copy(alpha = 0.6f) else TechPurpleGlow.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = if (enfocado) "Destacado" else "Activo",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (enfocado) TechSuccessGreen else Color(0xFFD8B4FE),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            Column(modifier = Modifier.padding(15.dp)) {
                Text(
                    text = titulo,
                    fontSize = 19.sp,
                    lineHeight = 25.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = descripcion,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                    color = TechTextLight
                )
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = TechPurpleGlow.copy(alpha = 0.25f))
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = alcance,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = TechTextMuted
                )
            }
        }
    }
}

@Composable
fun VistaInicio(
    correoUsuario: String? = null,
    perfilUsuario: PerfilUsuarioData? = null,
    onNavegar: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var avisoCanal by remember { mutableStateOf("") }

    val nombreCompletoMostrar = remember(perfilUsuario?.nombre, perfilUsuario?.usuario, correoUsuario) {
        perfilUsuario?.nombre?.trim()?.takeIf { it.isNotBlank() }
            ?: perfilUsuario?.usuario?.trim()?.takeIf { it.isNotBlank() }
            ?: correoUsuario.orEmpty().substringBefore("@")
    }

    val usuarioMostrar = remember(perfilUsuario?.usuario, perfilUsuario?.nombre, correoUsuario) {
        perfilUsuario?.usuario?.trim()?.takeIf { it.isNotBlank() }
            ?: perfilUsuario?.nombre?.trim()?.replace(" ", "")?.takeIf { it.isNotBlank() }
            ?: correoUsuario.orEmpty().substringBefore("@")
    }

    ContenedorSeccionEstilizado(
        titulo = "Bienvenido a TechCorp",
        subtitulo = "TRANSFORMACIÓN DIGITAL & INGENIERÍA TI",
        mostrarLogo = true
    ) {
        if (correoUsuario != null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF1E1B4B),
                border = BorderStroke(1.dp, TechCyanAccent.copy(alpha = 0.55f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VerifiedUser,
                        contentDescription = "Sesión activa",
                        tint = TechSuccessGreen,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = nombreCompletoMostrar,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "@$usuarioMostrar",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFFE0F2FE)
                        )
                    }
                }
            }
        }

        BloqueQuienesSomosWeb()

        Spacer(modifier = Modifier.height(22.dp))

        Text(
            text = "Rutas de Transformación",
            style = TituloStyle.copy(fontSize = 22.sp, lineHeight = 28.sp),
            color = Color(0xFFD8B4FE)
        )
        Text(
            text = "Desliza el carrusel para explorar nuestros frentes estratégicos.",
            fontSize = 14.sp,
            color = TechTextMuted,
            modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)
        )

        CarruselCasosTransformacion()

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Servicios Ofrecidos",
            style = TituloStyle.copy(fontSize = 22.sp, lineHeight = 28.sp),
            color = Color(0xFFD8B4FE)
        )
        Spacer(modifier = Modifier.height(12.dp))

        CardServicioBootstrap(
            indice = 0,
            categoria = "SOFTWARE A MEDIDA",
            titulo = "Sistemas Empresariales y ERP/CRM",
            descripcion = "Diseñamos aplicaciones web y móviles adaptadas a la operación real de cada área, integrando bases de datos, APIs y control de roles.",
            alcance = "Incluye: Levantamiento de procesos • Arquitectura escalable • Pruebas y despliegue",
            icono = Icons.Outlined.Code
        )

        Spacer(modifier = Modifier.height(12.dp))

        CardServicioBootstrap(
            indice = 1,
            categoria = "CLOUD & DEVOPS",
            titulo = "Infraestructura en la Nube y Sincronización",
            descripcion = "Implementamos arquitecturas cloud con respaldo continuo, sincronización de datos en tiempo real y continuidad operativa ante cortes de red.",
            alcance = "Incluye: Bases de datos cloud + local • APIs REST • Monitoreo y alta disponibilidad",
            icono = Icons.Outlined.CloudDone
        )

        Spacer(modifier = Modifier.height(12.dp))

        CardServicioBootstrap(
            indice = 2,
            categoria = "MOVILIDAD CORPORATIVA",
            titulo = "Aplicaciones Nativas Android en Kotlin",
            descripcion = "Creamos apps móviles rápidas e intuitivas con geolocalización, gestión de comprobantes, formularios validados y experiencia Material Design.",
            alcance = "Incluye: Kotlin & Compose • Google Maps SDK • Autenticación y control de accesos",
            icono = Icons.Outlined.Smartphone
        )

        Spacer(modifier = Modifier.height(12.dp))

        CardServicioBootstrap(
            indice = 3,
            categoria = "CIBERSEGURIDAD & GOBERNANZA",
            titulo = "Seguridad de Datos y Trazabilidad",
            descripcion = "Protegemos la información corporativa mediante autenticación robusta, políticas de acceso por usuario y registro auditable de operaciones.",
            alcance = "Incluye: Control de sesiones • Validación de datos • Auditoría de cambios",
            icono = Icons.Outlined.Security
        )

        Spacer(modifier = Modifier.height(12.dp))

        CardServicioBootstrap(
            indice = 4,
            categoria = "INTELIGENCIA ARTIFICIAL & ANALÍTICA",
            titulo = "Automatización Inteligente y Datos",
            descripcion = "Incorporamos flujos asistidos por IA y tableros operativos para acelerar decisiones, clasificar información y reducir tareas repetitivas.",
            alcance = "Incluye: Automatización de flujos • Indicadores operativos • Integración con APIs",
            icono = Icons.Outlined.AutoAwesome
        )

        Spacer(modifier = Modifier.height(12.dp))

        CardServicioBootstrap(
            indice = 5,
            categoria = "IOT & OPERACIÓN CONECTADA",
            titulo = "Monitoreo en Campo y Sedes Distribuidas",
            descripcion = "Conectamos sucursales, puntos de control y equipos móviles para supervisar estados en tiempo real incluso con conectividad intermitente.",
            alcance = "Incluye: Soporte offline/online • Alertas de estado • Trazabilidad por sede",
            icono = Icons.Outlined.Hub
        )

        Spacer(modifier = Modifier.height(24.dp))

        BloquePlanesMantenimientoWeb(onNavegar = onNavegar)

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Canales de Atención Corporativa",
            style = TituloStyle.copy(fontSize = 22.sp, lineHeight = 28.sp),
            color = Color(0xFFD8B4FE)
        )
        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = TechSurfaceDark,
            border = BorderStroke(1.2.dp, TechCyanAccent.copy(alpha = 0.55f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Atención Directa y Mesa de Ayuda",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(12.dp))

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            avisoCanal = ""
                            try {
                                val uri = "https://wa.me/$WHATSAPP_NUMERO_E164?text=${Uri.encode("Hola TechCorp, deseo información sobre transformación digital.")}".toUri()
                                val intent = Intent(Intent.ACTION_VIEW, uri)
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                avisoCanal = "WhatsApp: $WHATSAPP_NUMERO_FORMATO (sin app externa disponible en este dispositivo)."
                            }
                        },
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF064E3B).copy(alpha = 0.45f),
                    border = BorderStroke(1.2.dp, TechSuccessGreen.copy(alpha = 0.75f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(TechSuccessGreen.copy(alpha = 0.22f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Chat,
                                    contentDescription = "WhatsApp TechCorp",
                                    tint = TechSuccessGreen,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "WHATSAPP COMERCIAL / SOPORTE",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                    color = TechSuccessGreen
                                )
                                Text(
                                    text = WHATSAPP_NUMERO_FORMATO,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                                Text(
                                    text = "Respuesta inmediata • Lun a Vie 08:00–19:00",
                                    fontSize = 12.sp,
                                    color = TechTextLight.copy(alpha = 0.85f)
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = "Abrir chat",
                            tint = TechSuccessGreen,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.PhoneInTalk,
                        contentDescription = "Central telefónica",
                        tint = TechCyanAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Central Lima: (01) 480-9210",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Mesa de ayuda y seguimiento de proyectos",
                            fontSize = 12.sp,
                            color = TechTextMuted
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Email,
                        contentDescription = "Correo corporativo",
                        tint = Color(0xFFD8B4FE),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "contacto@techcorp.pe  |  soporte@techcorp.pe",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFE0F2FE)
                        )
                        Text(
                            text = "Sede Principal: Lima, Perú",
                            fontSize = 12.sp,
                            color = TechTextMuted
                        )
                    }
                }

                if (avisoCanal.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = avisoCanal,
                        fontSize = 12.sp,
                        color = TechAmberWarn
                    )
                }
            }
        }

        if (correoUsuario != null) {
            Spacer(modifier = Modifier.height(22.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { onNavegar("Comprobantes") },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TechPurplePrimary),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text("Comprobantes", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                OutlinedButton(
                    onClick = { onNavegar("Contactos") },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.5.dp, TechCyanAccent),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text("Contáctanos", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TechCyanAccent)
                }
            }
        }
    }
}

@Composable
fun VistaNosotros(onNavegar: (String) -> Unit = {}) {
    val context = LocalContext.current
    val remoteSource = remember { TechCorpRemoteDataSource() }
    val ubicacionEmpresa = remember { LatLng(-12.0665, -77.0485) }
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(ubicacionEmpresa, 15.5f)
    }

    var direccionConsultaGeo by remember { mutableStateOf("Av. Brasil 790, Breña, Lima") }
    var infoGeoTexto by remember { mutableStateOf("Sede Principal Breña • Geocodificación y distancia listas") }
    var modoMapaIdx by remember { mutableIntStateOf(0) }

    val estiloMapaOscuro = remember {
        MapStyleOptions(
            """
            [
              {"elementType":"geometry","stylers":[{"color":"#1d2c4d"}]},
              {"elementType":"labels.text.fill","stylers":[{"color":"#8ec3b9"}]},
              {"elementType":"labels.text.stroke","stylers":[{"color":"#1a3646"}]},
              {"featureType":"road","elementType":"geometry","stylers":[{"color":"#304a7d"}]},
              {"featureType":"water","elementType":"geometry","stylers":[{"color":"#0e1626"}]}
            ]
            """.trimIndent()
        )
    }

    val propiedadesMapa = remember(modoMapaIdx) {
        when (modoMapaIdx) {
            1 -> MapProperties(mapType = MapType.SATELLITE, mapStyleOptions = null)
            2 -> MapProperties(mapType = MapType.NORMAL, mapStyleOptions = estiloMapaOscuro)
            else -> MapProperties(mapType = MapType.NORMAL, mapStyleOptions = null)
        }
    }

    val etiquetaModoMapa = when (modoMapaIdx) {
        1 -> "Satélite"
        2 -> "Oscuro"
        else -> "Normal"
    }

    LaunchedEffect(direccionConsultaGeo) {
        if (direccionConsultaGeo.trim().length >= 5) {
            val res = remoteSource.geocodificarDireccionYDistancia(direccionConsultaGeo.trim())
            if (res.isSuccess && res.data != null) {
                infoGeoTexto = "${res.data.direccionFormateada} • ${"%.2f".format(res.data.distanciaDesdeBrenaKm)} km desde sede Breña"
            }
        }
    }

    val valores = remember {
        listOf(
            Triple("Innovación", "Arquitecturas modernas en Kotlin, Cloud y IA.", Icons.Outlined.AutoAwesome),
            Triple("Seguridad", "Cifrado, control de roles y trazabilidad total.", Icons.Outlined.Security),
            Triple("Continuidad", "Operación offline-first sin pérdida de datos.", Icons.Outlined.CloudDone),
            Triple("Agilidad", "Entregas iterativas con métricas verificables.", Icons.Outlined.Speed)
        )
    }

    val hitos = remember {
        listOf(
            Triple("2022", "Fundación en Lima", "Nacimiento de TechCorp enfocado en digitalización operativa y soporte técnico."),
            Triple("2024", "Arquitectura Cloud + Local", "Integración de sincronización híbrida, facturación y geolocalización."),
            Triple("2026", "Suite Empresarial v1.0", "Cotizador en tiempo real, PDFs electrónicos, cronómetros por servicio y SLA.")
        )
    }

    val equipo = remember {
        listOf(
            Triple("Luis Rodriguez", "Arquitecto Mobile & Lead Android", "Kotlin • Compose • MVVM"),
            Triple("Christian Puscan", "UI/UX & Frontend Cloud Engineer", "Material 3 • Maps SDK • Firebase"),
            Triple("Santiago Rosado", "Backend, Datos & QA Specialist", "SQLite • Firestore • APIs REST")
        )
    }

    ContenedorSeccionEstilizado(
        titulo = "Nuestra Empresa",
        subtitulo = "IDENTIDAD, EQUIPO Y SEDE // TECHCORP"
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF1A1636),
            border = BorderStroke(
                1.4.dp,
                Brush.linearGradient(listOf(TechCyanAccent, TechPurpleGlow))
            )
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = TechCyanAccent.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, TechCyanAccent)
                    ) {
                        Text(
                            text = "INGENIERÍA TI // LIMA, PERÚ",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = TechCyanAccent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = TechSuccessGreen.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, TechSuccessGreen)
                    ) {
                        Text(
                            text = "PRODUCCIÓN",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = TechSuccessGreen,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Text(
                    text = "Impulsamos la evolución digital de empresas en Latinoamérica",
                    fontSize = 20.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                Text(
                    text = "En TechCorp combinamos desarrollo móvil nativo, plataformas web y sincronización en la nube para construir sistemas robustos listos para producción y defensa técnica.",
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    color = TechTextMuted
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            listOf(
                "+120" to "Proyectos TI",
                "99.9%" to "Uptime Cloud",
                "10d" to "Purga Anulados"
            ).forEach { (valor, etiqueta) ->
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    color = TechSurfaceDark,
                    border = BorderStroke(1.dp, TechPurpleGlow.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = valor,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = TechCyanAccent
                        )
                        Text(
                            text = etiqueta,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TechTextMuted,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = TechSurfaceDark,
            border = BorderStroke(1.dp, TechPurpleGlow.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(15.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Flag, contentDescription = null, tint = TechCyanAccent, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Misión Corporativa", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TechCyanAccent)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Proveer sistemas tecnológicos seguros, escalables y eficientes que optimicen la operación y aceleren el crecimiento de nuestros clientes a nivel global.",
                    style = ParrafoStyle.copy(fontSize = 15.sp, lineHeight = 22.sp),
                    color = TechTextLight
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = TechSurfaceDark,
            border = BorderStroke(1.dp, TechCyanAccent.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(15.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Visibility, contentDescription = null, tint = Color(0xFFD8B4FE), modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Visión Estratégica", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD8B4FE))
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Ser reconocidos internacionalmente como referentes en innovación digital, arquitectura móvil-cloud y calidad de ingeniería de software.",
                    style = ParrafoStyle.copy(fontSize = 15.sp, lineHeight = 22.sp),
                    color = TechTextLight
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "Evolución y Hitos",
            style = TituloStyle.copy(fontSize = 20.sp, lineHeight = 26.sp),
            color = Color(0xFFD8B4FE)
        )
        Spacer(modifier = Modifier.height(10.dp))

        hitos.forEach { (anio, tituloHito, descHito) ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                shape = RoundedCornerShape(12.dp),
                color = TechSurfaceDark,
                border = BorderStroke(1.dp, TechCyanAccent.copy(alpha = 0.4f))
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = TechPurplePrimary.copy(alpha = 0.3f),
                        border = BorderStroke(1.dp, TechCyanAccent)
                    ) {
                        Text(
                            text = anio,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = TechCyanAccent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(tituloHito, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text(descHito, fontSize = 13.sp, lineHeight = 18.sp, color = TechTextMuted)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "Pilares de Ingeniería",
            style = TituloStyle.copy(fontSize = 20.sp, lineHeight = 26.sp),
            color = Color(0xFFD8B4FE)
        )
        Spacer(modifier = Modifier.height(10.dp))

        valores.chunked(2).forEach { fila ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                fila.forEach { (tituloVal, descVal, iconoVal) ->
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        color = TechSurfaceDark,
                        border = BorderStroke(1.dp, TechPurpleGlow.copy(alpha = 0.4f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Icon(iconoVal, contentDescription = null, tint = TechCyanAccent, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(tituloVal, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(descVal, fontSize = 12.sp, lineHeight = 17.sp, color = TechTextMuted)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "Equipo de Arquitectura",
            style = TituloStyle.copy(fontSize = 20.sp, lineHeight = 26.sp),
            color = Color(0xFFD8B4FE)
        )
        Spacer(modifier = Modifier.height(10.dp))

        equipo.forEach { (nombre, cargo, stack) ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                shape = RoundedCornerShape(12.dp),
                color = TechSurfaceDark,
                border = BorderStroke(1.dp, TechCyanAccent.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(TechPurplePrimary.copy(alpha = 0.35f))
                            .border(BorderStroke(1.5.dp, TechCyanAccent), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = nombre.take(2).uppercase(),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(nombre, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text(cargo, fontSize = 13.sp, color = TechTextLight)
                        Text(stack, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TechCyanAccent)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Sede Corporativa & Ubicación",
                    style = TituloStyle.copy(fontSize = 20.sp, lineHeight = 26.sp),
                    color = Color(0xFFD8B4FE)
                )
                Text(
                    text = "Av. Brasil / Breña — Lima, Perú",
                    fontSize = 13.sp,
                    color = TechTextMuted
                )
            }
            OutlinedButton(
                onClick = { modoMapaIdx = (modoMapaIdx + 1) % 3 },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, TechCyanAccent),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "Modo: $etiquetaModoMapa",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = TechCyanAccent
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        CampoMaterialTech(
            valor = direccionConsultaGeo,
            onValorChange = { direccionConsultaGeo = it },
            etiqueta = "Calcular distancia desde sede Breña",
            icono = Icons.Outlined.MyLocation
        )

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = infoGeoTexto,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = TechSuccessGreen
        )

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(BorderStroke(1.5.dp, TechPurpleGlow), RoundedCornerShape(14.dp))
        ) {
            GoogleMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = cameraPositionState,
                properties = propiedadesMapa
            ) {
                Marker(
                    state = MarkerState(position = ubicacionEmpresa),
                    title = "TechCorp",
                    snippet = "Sede Corporativa TechCorp - Lima"
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedButton(
            onClick = {
                try {
                    val uri = "geo:-12.0665,-77.0485?q=-12.0665,-77.0485(TechCorp+Lima)".toUri()
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                } catch (_: Exception) {
                }
            },
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.2.dp, TechCyanAccent),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Outlined.NearMe, contentDescription = null, tint = TechCyanAccent, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Abrir Ruta en Google Maps", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TechCyanAccent)
        }

        Spacer(modifier = Modifier.height(14.dp))

        Button(
            onClick = { onNavegar("Portafolio") },
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = TechPurplePrimary),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Text("Explorar Portafolio de Casos", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}

@Composable
fun VistaContactos(
    vm: TechCorpViewModel,
    historialContactos: List<RegistroContactoItem> = emptyList(),
    usuarioActualUid: String = ""
) {
    var nombre by remember { mutableStateOf("") }
    var correo by remember { mutableStateOf("") }
    var telefono by remember { mutableStateOf("") }
    val servicios = remember {
        listOf("Software a Medida", "Cloud & Firebase", "App Móvil Android", "Ciberseguridad")
    }
    var servicioSeleccionado by remember { mutableStateOf(servicios.first()) }
    var mensaje by remember { mutableStateOf("") }

    var errorNombre by remember { mutableStateOf<String?>(null) }
    var errorCorreo by remember { mutableStateOf<String?>(null) }
    var errorTelefono by remember { mutableStateOf<String?>(null) }
    var errorMensaje by remember { mutableStateOf<String?>(null) }

    var enviando by remember { mutableStateOf(false) }

    var mostrarPopupContacto by remember { mutableStateOf(false) }
    var tituloPopupContacto by remember { mutableStateOf("") }
    var mensajePopupContacto by remember { mutableStateOf("") }
    var detallePopupContacto by remember { mutableStateOf("") }
    var tipoPopupContacto by remember { mutableStateOf(TechCorpPopupTipo.EXITO) }

    var comentarioEditando by remember { mutableStateOf<RegistroContactoItem?>(null) }
    var servicioEdit by remember { mutableStateOf(servicios.first()) }
    var mensajeEdit by remember { mutableStateOf("") }
    var errorMensajeEdit by remember { mutableStateOf<String?>(null) }
    var procesandoCrud by remember { mutableStateOf(false) }

    var comentarioEliminando by remember { mutableStateOf<RegistroContactoItem?>(null) }

    if (mostrarPopupContacto) {
        TechCorpPopupCard(
            titulo = tituloPopupContacto,
            mensaje = mensajePopupContacto,
            detalle = detallePopupContacto,
            tipo = tipoPopupContacto,
            onDismiss = { mostrarPopupContacto = false }
        )
    }

    if (comentarioEditando != null) {
        val itemEditar = comentarioEditando!!
        AlertDialog(
            onDismissRequest = { if (!procesandoCrud) comentarioEditando = null },
            containerColor = TechSurfaceDark,
            titleContentColor = Color.White,
            textContentColor = TechTextLight,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.border(BorderStroke(1.5.dp, TechCyanAccent), RoundedCornerShape(16.dp)),
            title = {
                Text(
                    text = "Editar tu Comentario",
                    style = TituloStyle.copy(fontSize = 20.sp, lineHeight = 26.sp),
                    color = TechCyanAccent
                )
            },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = "Área tecnológica:",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TechTextMuted
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        servicios.take(2).forEach { srv ->
                            val activo = servicioEdit == srv
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { servicioEdit = srv },
                                shape = RoundedCornerShape(8.dp),
                                color = if (activo) TechPurplePrimary else TechCardDark,
                                border = BorderStroke(1.dp, if (activo) TechCyanAccent else TechPurpleGlow.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = srv,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        servicios.drop(2).forEach { srv ->
                            val activo = servicioEdit == srv
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { servicioEdit = srv },
                                shape = RoundedCornerShape(8.dp),
                                color = if (activo) TechPurplePrimary else TechCardDark,
                                border = BorderStroke(1.dp, if (activo) TechCyanAccent else TechPurpleGlow.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = srv,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    CampoMaterialTech(
                        valor = mensajeEdit,
                        onValorChange = { mensajeEdit = it; errorMensajeEdit = null },
                        etiqueta = "Comentario o consulta *",
                        icono = Icons.AutoMirrored.Outlined.Message,
                        errorTexto = errorMensajeEdit,
                        unaLinea = false
                    )
                }
            },
            confirmButton = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { comentarioEditando = null },
                        enabled = !procesandoCrud,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("Cancelar", fontSize = 13.sp, color = TechTextMuted)
                    }
                    Button(
                        onClick = {
                            vm.editarContactoPropio(
                                item = itemEditar,
                                nuevoServicio = servicioEdit,
                                nuevoMensaje = mensajeEdit,
                                onErrorMensaje = { errorMensajeEdit = it },
                                onEstadoCarga = { procesandoCrud = it },
                                onResultado = { ok, msg ->
                                    if (ok) comentarioEditando = null
                                    tipoPopupContacto = if (ok) TechCorpPopupTipo.EXITO else TechCorpPopupTipo.ERROR
                                    tituloPopupContacto = if (ok) "¡Comentario actualizado!" else "No pudimos guardar el cambio"
                                    mensajePopupContacto = if (ok) {
                                        "Listo, ya actualizamos tu comentario."
                                    } else {
                                        msg
                                    }
                                    detallePopupContacto = if (ok) {
                                        "Tu aporte en $servicioEdit ya se ve reflejado para todo el equipo."
                                    } else ""
                                    mostrarPopupContacto = true
                                }
                            )
                        },
                        enabled = !procesandoCrud,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TechPurplePrimary)
                    ) {
                        if (procesandoCrud) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Text("Guardar", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        )
    }

    if (comentarioEliminando != null) {
        val itemEliminar = comentarioEliminando!!
        AlertDialog(
            onDismissRequest = { if (!procesandoCrud) comentarioEliminando = null },
            containerColor = TechSurfaceDark,
            titleContentColor = Color.White,
            textContentColor = TechTextLight,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.border(BorderStroke(1.5.dp, TechErrorRed), RoundedCornerShape(16.dp)),
            title = {
                Text(
                    text = "Eliminar Comentario",
                    style = TituloStyle.copy(fontSize = 20.sp, lineHeight = 26.sp),
                    color = TechErrorRed
                )
            },
            text = {
                Text(
                    text = "¿Seguro que deseas eliminar tu comentario sobre \"${itemEliminar.servicio}\"? Esta acción no se puede deshacer.",
                    style = ParrafoStyle.copy(fontSize = 17.sp, lineHeight = 24.sp),
                    color = TechTextLight
                )
            },
            confirmButton = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { comentarioEliminando = null },
                        enabled = !procesandoCrud,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("Cancelar", fontSize = 13.sp, color = TechTextMuted)
                    }
                    Button(
                        onClick = {
                            vm.eliminarContactoPropio(
                                item = itemEliminar,
                                onEstadoCarga = { procesandoCrud = it },
                                onResultado = { ok, msg ->
                                    if (ok) comentarioEliminando = null
                                    tipoPopupContacto = if (ok) TechCorpPopupTipo.EXITO else TechCorpPopupTipo.ERROR
                                    tituloPopupContacto = if (ok) "Comentario eliminado" else "No se pudo eliminar"
                                    mensajePopupContacto = if (ok) {
                                        "Tu comentario sobre \"${itemEliminar.servicio}\" se eliminó correctamente."
                                    } else {
                                        msg
                                    }
                                    detallePopupContacto = if (ok) {
                                        "Ya no aparecerá en el historial de consultas."
                                    } else ""
                                    mostrarPopupContacto = true
                                }
                            )
                        },
                        enabled = !procesandoCrud,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TechErrorRed)
                    ) {
                        if (procesandoCrud) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Text("Eliminar", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        )
    }

    ContenedorSeccionEstilizado(
        titulo = "Formulario de Contacto",
        subtitulo = "CANAL CORPORATIVO // TECHCORP"
    ) {
        Text(
            text = "Selecciona el área tecnológica y envíanos tu requerimiento.",
            style = ParrafoStyle.copy(fontSize = 18.sp, lineHeight = 25.sp),
            color = TechTextMuted
        )

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            servicios.take(2).forEach { srv ->
                val activo = servicioSeleccionado == srv
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { servicioSeleccionado = srv },
                    shape = RoundedCornerShape(8.dp),
                    color = if (activo) TechPurplePrimary else TechSurfaceDark,
                    border = BorderStroke(1.dp, if (activo) TechCyanAccent else TechPurpleGlow.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = srv,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            servicios.drop(2).forEach { srv ->
                val activo = servicioSeleccionado == srv
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { servicioSeleccionado = srv },
                    shape = RoundedCornerShape(8.dp),
                    color = if (activo) TechPurplePrimary else TechSurfaceDark,
                    border = BorderStroke(1.dp, if (activo) TechCyanAccent else TechPurpleGlow.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = srv,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        CampoMaterialTech(
            valor = nombre,
            onValorChange = { nombre = it; errorNombre = null },
            etiqueta = "Nombre completo *",
            icono = Icons.Outlined.Person,
            errorTexto = errorNombre
        )
        Spacer(modifier = Modifier.height(14.dp))

        CampoMaterialTech(
            valor = correo,
            onValorChange = { correo = it; errorCorreo = null },
            etiqueta = "Correo corporativo o personal *",
            icono = Icons.Outlined.Email,
            errorTexto = errorCorreo,
            keyboardType = KeyboardType.Email
        )
        Spacer(modifier = Modifier.height(14.dp))

        CampoMaterialTech(
            valor = telefono,
            onValorChange = { nuevo ->
                telefono = nuevo.filter { it.isDigit() }.take(9)
                errorTelefono = null
            },
            etiqueta = "Teléfono celular (9 dígitos, inicia con 9) *",
            icono = Icons.Outlined.Phone,
            errorTexto = errorTelefono,
            keyboardType = KeyboardType.Phone
        )
        Spacer(modifier = Modifier.height(14.dp))

        CampoMaterialTech(
            valor = mensaje,
            onValorChange = { mensaje = it; errorMensaje = null },
            etiqueta = "Detalle del proyecto o consulta *",
            icono = Icons.AutoMirrored.Outlined.Message,
            errorTexto = errorMensaje,
            unaLinea = false
        )
        Spacer(modifier = Modifier.height(22.dp))

        Button(
            onClick = {
                val areaActual = servicioSeleccionado
                vm.enviarFormularioContacto(
                    nombre = nombre,
                    correo = correo,
                    telefono = telefono,
                    servicio = areaActual,
                    mensaje = mensaje,
                    onErrorCampos = { eN, eC, eT, eM ->
                        errorNombre = eN
                        errorCorreo = eC
                        errorTelefono = eT
                        errorMensaje = eM
                    },
                    onEstadoCarga = { enviando = it },
                    onResultado = { ok, texto ->
                        if (ok) {
                            nombre = ""
                            correo = ""
                            telefono = ""
                            mensaje = ""
                        }
                        tipoPopupContacto = if (ok) TechCorpPopupTipo.EXITO else TechCorpPopupTipo.ERROR
                        tituloPopupContacto = if (ok) "¡Mensaje enviado!" else "No pudimos enviar tu consulta"
                        mensajePopupContacto = if (ok) {
                            "¡Gracias por escribirnos! Ya recibimos tu solicitud."
                        } else {
                            texto
                        }
                        detallePopupContacto = if (ok) {
                            "Nuestro equipo de $areaActual la revisará pronto. Si lo necesitas, puedes editarla o borrarla aquí abajo."
                        } else ""
                        mostrarPopupContacto = true
                    }
                )
            },
            enabled = !enviando,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            colors = ButtonDefaults.buttonColors(containerColor = TechPurplePrimary)
        ) {
            if (enviando) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(24.dp))
            } else {
                Text("Enviar Datos", fontSize = 19.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = Color.White)
            }
        }

        if (historialContactos.isNotEmpty()) {
            Spacer(modifier = Modifier.height(22.dp))
            HorizontalDivider(color = TechPurpleGlow.copy(alpha = 0.35f))
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Solicitudes y Comentarios (Firestore)",
                style = TituloStyle.copy(fontSize = 18.sp, lineHeight = 24.sp),
                color = TechCyanAccent
            )
            Spacer(modifier = Modifier.height(10.dp))
            historialContactos.forEach { item ->
                val esPropio = usuarioActualUid.isNotBlank() && item.uid == usuarioActualUid
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = TechSurfaceDark,
                    border = BorderStroke(
                        1.dp,
                        if (esPropio) TechCyanAccent.copy(alpha = 0.75f) else TechPurpleGlow.copy(alpha = 0.35f)
                    )
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            AvatarEstiloFacebook(
                                fotoBase64 = item.fotoBase64,
                                descripcion = "Foto de ${item.nombre}",
                                tamanoDp = 44,
                                bordeColor = if (esPropio) TechSuccessGreen else TechCyanAccent
                            )

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.nombre,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = item.servicio,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TechCyanAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (esPropio) "Tu comentario • ${item.correo}" else item.correo,
                                    fontSize = 12.sp,
                                    color = if (esPropio) TechSuccessGreen else TechTextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (esPropio) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = {
                                            servicioEdit = item.servicio
                                            mensajeEdit = item.mensaje
                                            errorMensajeEdit = null
                                            comentarioEditando = item
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = "Editar comentario",
                                            tint = TechCyanAccent,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { comentarioEliminando = item },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = "Eliminar comentario",
                                            tint = TechErrorRed,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (item.mensaje.isNotBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(color = TechPurpleGlow.copy(alpha = 0.2f))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = item.mensaje,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                color = TechTextLight
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VistaLogin(
    vm: TechCorpViewModel,
    usuarioActualEmail: String? = null,
    avisoRutaProtegida: String = ""
) {
    val context = LocalContext.current
    var modoRegistro by remember { mutableStateOf(false) }
    var nombreUsuario by remember { mutableStateOf("") }
    var usuarioAlias by remember { mutableStateOf("") }
    var correo by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmarPassword by remember { mutableStateOf("") }
    var fotoBase64 by remember { mutableStateOf("") }

    var errorNombre by remember { mutableStateOf<String?>(null) }
    var errorUsuario by remember { mutableStateOf<String?>(null) }
    var errorCorreo by remember { mutableStateOf<String?>(null) }
    var errorPassword by remember { mutableStateOf<String?>(null) }
    var errorConfirmar by remember { mutableStateOf<String?>(null) }
    var procesando by remember { mutableStateOf(false) }

    var mostrarPopupLogin by remember { mutableStateOf(false) }
    var tituloPopupLogin by remember { mutableStateOf("") }
    var mensajePopupLogin by remember { mutableStateOf("") }
    var detallePopupLogin by remember { mutableStateOf("") }
    var tipoPopupLogin by remember { mutableStateOf(TechCorpPopupTipo.EXITO) }

    val selectorFotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val base64 = uriABase64Redimensionado(context, uri)
            if (base64 != null) {
                fotoBase64 = base64
            } else {
                tipoPopupLogin = TechCorpPopupTipo.ERROR
                tituloPopupLogin = "No pudimos cargar esa foto"
                mensajePopupLogin = "Hubo un problema al procesar la imagen que elegiste."
                detallePopupLogin = "Prueba seleccionando otra fotografía de tu galería."
                mostrarPopupLogin = true
            }
        }
    }

    val previewFoto = remember(fotoBase64) { base64AImageBitmap(fotoBase64) }

    if (mostrarPopupLogin) {
        TechCorpPopupCard(
            titulo = tituloPopupLogin,
            mensaje = mensajePopupLogin,
            detalle = detallePopupLogin,
            tipo = tipoPopupLogin,
            onDismiss = { mostrarPopupLogin = false }
        )
    }

    ContenedorSeccionEstilizado(
        titulo = if (modoRegistro) "Crear Cuenta" else "Acceso Corporativo",
        subtitulo = if (modoRegistro) "REGISTRO EN AUTH & FIRESTORE" else "INICIO DE SESIÓN // TECHCORP",
        mostrarLogo = !modoRegistro || previewFoto == null
    ) {
        if (avisoRutaProtegida.isNotEmpty()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF422006).copy(alpha = 0.65f),
                border = BorderStroke(1.dp, TechAmberWarn)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = "Ruta protegida",
                        tint = TechAmberWarn,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = avisoRutaProtegida,
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TechAmberWarn
                    )
                }
            }
        }

        if (usuarioActualEmail != null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 18.dp),
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF1E1B4B),
                border = BorderStroke(1.dp, TechCyanAccent)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(text = "Sesión iniciada actualmente como:", fontSize = 14.sp, color = TechTextMuted)
                    Text(text = usuarioActualEmail, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { vm.cerrarSesion() },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, TechErrorRed),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(text = "Cerrar sesión actual", color = TechErrorRed, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (modoRegistro) {
            if (previewFoto != null) {
                Box(
                    modifier = Modifier
                        .size(112.dp)
                        .align(Alignment.CenterHorizontally)
                        .clip(CircleShape)
                        .border(BorderStroke(2.5.dp, TechCyanAccent), CircleShape)
                ) {
                    Image(
                        bitmap = previewFoto,
                        contentDescription = "Foto seleccionada",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            OutlinedButton(
                onClick = { selectorFotoLauncher.launch("image/*") },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.5.dp, TechCyanAccent),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AddAPhoto,
                    contentDescription = "Subir foto",
                    tint = TechCyanAccent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (fotoBase64.isNotEmpty()) "Cambiar foto (${FOTO_PERFIL_PX}x${FOTO_PERFIL_PX} px)" else "Subir foto de perfil (${FOTO_PERFIL_PX}x${FOTO_PERFIL_PX} px)",
                    color = TechCyanAccent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
            Spacer(modifier = Modifier.height(14.dp))

            CampoMaterialTech(
                valor = nombreUsuario,
                onValorChange = { nombreUsuario = it; errorNombre = null; vm.limpiarAvisoRuta() },
                etiqueta = "Nombre y apellido *",
                icono = Icons.Outlined.Badge,
                errorTexto = errorNombre
            )
            Spacer(modifier = Modifier.height(14.dp))

            CampoMaterialTech(
                valor = usuarioAlias,
                onValorChange = { usuarioAlias = it; errorUsuario = null; vm.limpiarAvisoRuta() },
                etiqueta = "Nombre de usuario *",
                icono = Icons.Outlined.AccountCircle,
                errorTexto = errorUsuario
            )
            Spacer(modifier = Modifier.height(14.dp))
        }

        CampoMaterialTech(
            valor = correo,
            onValorChange = { correo = it; errorCorreo = null; vm.limpiarAvisoRuta() },
            etiqueta = "Correo electrónico *",
            icono = Icons.Outlined.Email,
            errorTexto = errorCorreo,
            keyboardType = KeyboardType.Email
        )
        Spacer(modifier = Modifier.height(14.dp))

        CampoMaterialTech(
            valor = password,
            onValorChange = { password = it; errorPassword = null; vm.limpiarAvisoRuta() },
            etiqueta = "Contraseña *",
            icono = Icons.Outlined.Lock,
            errorTexto = errorPassword,
            esPassword = true,
            keyboardType = KeyboardType.Password
        )

        if (modoRegistro) {
            Spacer(modifier = Modifier.height(14.dp))
            CampoMaterialTech(
                valor = confirmarPassword,
                onValorChange = { confirmarPassword = it; errorConfirmar = null },
                etiqueta = "Confirmar contraseña *",
                icono = Icons.Outlined.LockReset,
                errorTexto = errorConfirmar,
                esPassword = true,
                keyboardType = KeyboardType.Password
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        Button(
            onClick = {
                vm.autenticar(
                    modoRegistro = modoRegistro,
                    nombre = nombreUsuario,
                    usuario = usuarioAlias,
                    correo = correo,
                    password = password,
                    confirmarPassword = confirmarPassword,
                    fotoBase64 = fotoBase64,
                    onErrorCampos = { eN, eU, eC, eP, eCf ->
                        errorNombre = eN
                        errorUsuario = eU
                        errorCorreo = eC
                        errorPassword = eP
                        errorConfirmar = eCf
                    },
                    onEstadoCarga = { procesando = it },
                    onErrorGeneral = { msgErr ->
                        if (msgErr.isNotBlank()) {
                            val esBloqueo = msgErr.contains("Límite alcanzado", ignoreCase = true) ||
                                    msgErr.contains("Bloqueado", ignoreCase = true)
                            tipoPopupLogin = if (esBloqueo) TechCorpPopupTipo.ADVERTENCIA else TechCorpPopupTipo.ERROR
                            tituloPopupLogin = when {
                                esBloqueo -> "Acceso pausado por seguridad"
                                modoRegistro -> "No pudimos crear tu cuenta"
                                else -> "No pudimos iniciar sesión"
                            }
                            mensajePopupLogin = msgErr
                            detallePopupLogin = if (esBloqueo) {
                                "Tómate un respiro de 2 minutos o toca \"¿Olvidaste tu contraseña?\" para crear una clave nueva."
                            } else {
                                "Revisa que tu correo y contraseña estén bien escritos e inténtalo otra vez."
                            }
                            mostrarPopupLogin = true
                        }
                    }
                )
            },
            enabled = !procesando,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            colors = ButtonDefaults.buttonColors(containerColor = TechPurplePrimary)
        ) {
            if (procesando) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(24.dp))
            } else {
                Text(
                    text = if (modoRegistro) "Registrarse y Guardar" else "Ingresar al Sistema",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = Color.White
                )
            }
        }

        if (!modoRegistro) {
            TextButton(
                onClick = {
                    vm.recuperarPassword(
                        correo = correo,
                        onErrorCorreo = { errC -> errorCorreo = errC },
                        onEstadoCarga = { cargando -> procesando = cargando },
                        onResultado = { ok, msg ->
                            tipoPopupLogin = if (ok) TechCorpPopupTipo.EXITO else TechCorpPopupTipo.ERROR
                            tituloPopupLogin = if (ok) "¡Revisa tu correo!" else "No pudimos enviar el correo"
                            mensajePopupLogin = if (ok) {
                                "Te enviamos un enlace a ${correo.trim()} para que cambies tu contraseña."
                            } else {
                                msg
                            }
                            detallePopupLogin = if (ok) {
                                "Si no lo ves en tu bandeja principal en un minuto, dale un vistazo a la carpeta de spam."
                            } else ""
                            mostrarPopupLogin = true
                        }
                    )
                },
                enabled = !procesando,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "¿Olvidaste tu contraseña?",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFD8B4FE)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        TextButton(
            onClick = {
                modoRegistro = !modoRegistro
                errorNombre = null
                errorUsuario = null
                errorCorreo = null
                errorPassword = null
                errorConfirmar = null
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = if (modoRegistro) "¿Ya tienes cuenta? Inicia sesión aquí" else "¿No tienes cuenta? Regístrate aquí",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = TechCyanAccent
            )
        }
    }
}

@Composable
fun VistaEditarPerfil(
    vm: TechCorpViewModel,
    perfilUsuario: PerfilUsuarioData?,
    correoActual: String,
    fotoBitmap: ImageBitmap?
) {
    val context = LocalContext.current
    val uidClave = remember(perfilUsuario?.uid, correoActual) {
        perfilUsuario?.uid?.takeIf { it.isNotBlank() }
            ?: correoActual.trim().lowercase().ifBlank { "usuario_general" }
    }
    val prefsCambiosUsuario = remember(context) {
        context.getSharedPreferences("techcorp_perfil_username_limits", android.content.Context.MODE_PRIVATE)
    }

    fun obtenerTimestampsCambiosVigentes(ahoraMs: Long = System.currentTimeMillis()): List<Long> {
        val raw = prefsCambiosUsuario.getString("cambios_$uidClave", "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(",")
            .mapNotNull { it.toLongOrNull() }
            .filter { (ahoraMs - it) < VENTANA_CAMBIO_USUARIO_MS }
            .sorted()
    }

    fun guardarTimestampsCambios(timestamps: List<Long>) {
        prefsCambiosUsuario.edit {
            putString("cambios_$uidClave", timestamps.joinToString(","))
        }
    }

    fun formatearEsperaRestante(hastaMs: Long, ahoraMs: Long = System.currentTimeMillis()): String {
        val diffMs = (hastaMs - ahoraMs).coerceAtLeast(1000L)
        val totalHoras = diffMs / (60L * 60L * 1000L)
        val dias = totalHoras / 24L
        val horas = totalHoras % 24L
        return if (dias > 0L) "${dias}d ${horas}h" else "${horas.coerceAtLeast(1L)}h"
    }

    val usuarioInicial = remember(perfilUsuario?.usuario, correoActual) {
        perfilUsuario?.usuario?.takeIf { it.isNotBlank() } ?: correoActual.substringBefore("@")
    }
    var nuevoUsuario by remember(usuarioInicial) { mutableStateOf(usuarioInicial) }
    var errorUsuario by remember { mutableStateOf<String?>(null) }
    var guardandoUsuario by remember { mutableStateOf(false) }

    var tituloPopupPerfil by remember { mutableStateOf("") }
    var mensajePopupPerfil by remember { mutableStateOf("") }
    var detallePopupPerfil by remember { mutableStateOf("") }
    var tipoPopupPerfil by remember { mutableStateOf(TechCorpPopupTipo.EXITO) }
    var mostrarPopupPerfil by remember { mutableStateOf(false) }

    var mostrarModalPassword by remember { mutableStateOf(false) }
    var passActual by remember { mutableStateOf("") }
    var passNueva by remember { mutableStateOf("") }
    var passConfirmar by remember { mutableStateOf("") }
    var errorPassActual by remember { mutableStateOf<String?>(null) }
    var errorPassNueva by remember { mutableStateOf<String?>(null) }
    var errorPassConfirm by remember { mutableStateOf<String?>(null) }
    var actualizandoPass by remember { mutableStateOf(false) }

    var mostrarModalEliminar by remember { mutableStateOf(false) }
    var passEliminar by remember { mutableStateOf("") }
    var errorPassEliminar by remember { mutableStateOf<String?>(null) }
    var errorGeneralEliminar by remember { mutableStateOf("") }
    var eliminando by remember { mutableStateOf(false) }

    val selectorFotoPerfilLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val base64 = uriABase64Redimensionado(context, uri)
            if (base64 != null) {
                vm.guardarFotoPerfilDesdeCodigo(
                    fotoBase64 = base64,
                    onEstadoCarga = { cargando -> guardandoUsuario = cargando },
                    onResultado = { ok, msg ->
                        tipoPopupPerfil = if (ok) TechCorpPopupTipo.EXITO else TechCorpPopupTipo.ERROR
                        tituloPopupPerfil = if (ok) "¡Nueva foto guardada!" else "No pudimos cambiar tu foto"
                        mensajePopupPerfil = if (ok) {
                            "¡Genial! Tu foto de perfil ya está actualizada."
                        } else {
                            msg
                        }
                        detallePopupPerfil = if (ok) {
                            "Puedes cambiarla las veces que quieras."
                        } else {
                            ""
                        }
                        mostrarPopupPerfil = true
                    }
                )
            } else {
                tipoPopupPerfil = TechCorpPopupTipo.ERROR
                tituloPopupPerfil = "No pudimos cargar esa foto"
                mensajePopupPerfil = "Hubo un problema al procesar la imagen que elegiste."
                detallePopupPerfil = "Intenta con otra fotografía válida desde tu galería."
                mostrarPopupPerfil = true
            }
        }
    }

    if (mostrarPopupPerfil) {
        TechCorpPopupCard(
            titulo = tituloPopupPerfil,
            mensaje = mensajePopupPerfil,
            detalle = detallePopupPerfil,
            tipo = tipoPopupPerfil,
            onDismiss = { mostrarPopupPerfil = false }
        )
    }

    if (mostrarModalEliminar) {
        AlertDialog(
            onDismissRequest = {
                if (!eliminando) {
                    vm.limpiarAvisoRuta()
                    mostrarModalEliminar = false
                    passEliminar = ""
                    errorPassEliminar = null
                    errorGeneralEliminar = ""
                }
            },
            containerColor = TechSurfaceDark,
            titleContentColor = Color.White,
            textContentColor = TechTextLight,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.border(BorderStroke(1.5.dp, TechErrorRed), RoundedCornerShape(16.dp)),
            title = {
                Text(
                    text = "Eliminar cuenta",
                    style = TituloStyle.copy(fontSize = 20.sp, lineHeight = 26.sp),
                    color = TechErrorRed
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Confirma tu contraseña actual para eliminar la cuenta y volver automáticamente al Login.",
                        style = ParrafoStyle.copy(fontSize = 15.sp, lineHeight = 21.sp),
                        color = TechTextLight
                    )
                    CampoMaterialTech(
                        valor = passEliminar,
                        onValorChange = {
                            passEliminar = it
                            errorPassEliminar = null
                            errorGeneralEliminar = ""
                        },
                        etiqueta = "Contraseña actual *",
                        icono = Icons.Outlined.Lock,
                        errorTexto = errorPassEliminar,
                        esPassword = true,
                        keyboardType = KeyboardType.Password
                    )
                    if (errorGeneralEliminar.isNotBlank()) {
                        Text(text = errorGeneralEliminar, fontSize = 13.sp, color = TechErrorRed)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.limpiarAvisoRuta()
                        vm.eliminarCuentaConConfirmacion(
                            passwordActual = passEliminar,
                            onErrorPassword = { errorPassEliminar = it },
                            onEstadoCarga = { eliminando = it },
                            onErrorGeneral = { errorGeneralEliminar = it },
                            onEliminacionCompletada = {
                                mostrarModalEliminar = false
                                passEliminar = ""
                                errorPassEliminar = null
                                errorGeneralEliminar = ""
                            }
                        )
                    },
                    enabled = !eliminando,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TechErrorRed)
                ) {
                    if (eliminando) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    } else {
                        Text("Eliminar cuenta", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        vm.limpiarAvisoRuta()
                        mostrarModalEliminar = false
                        passEliminar = ""
                        errorPassEliminar = null
                        errorGeneralEliminar = ""
                    },
                    enabled = !eliminando
                ) {
                    Text("Cancelar", color = TechTextMuted)
                }
            }
        )
    }

    if (mostrarModalPassword) {
        AlertDialog(
            onDismissRequest = { if (!actualizandoPass) mostrarModalPassword = false },
            containerColor = TechSurfaceDark,
            titleContentColor = Color.White,
            textContentColor = TechTextLight,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.border(
                BorderStroke(1.5.dp, TechCyanAccent),
                RoundedCornerShape(16.dp)
            ),
            title = {
                Text(
                    text = "Actualizar Contraseña",
                    style = TituloStyle.copy(fontSize = 20.sp, lineHeight = 26.sp),
                    color = TechCyanAccent
                )
            },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    CampoMaterialTech(
                        valor = passActual,
                        onValorChange = { passActual = it; errorPassActual = null },
                        etiqueta = "Contraseña actual *",
                        icono = Icons.Outlined.Lock,
                        errorTexto = errorPassActual,
                        esPassword = true,
                        keyboardType = KeyboardType.Password
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    CampoMaterialTech(
                        valor = passNueva,
                        onValorChange = { passNueva = it; errorPassNueva = null },
                        etiqueta = "Nueva contraseña *",
                        icono = Icons.Outlined.LockReset,
                        errorTexto = errorPassNueva,
                        esPassword = true,
                        keyboardType = KeyboardType.Password
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    CampoMaterialTech(
                        valor = passConfirmar,
                        onValorChange = { passConfirmar = it; errorPassConfirm = null },
                        etiqueta = "Confirmar nueva contraseña *",
                        icono = Icons.Outlined.LockReset,
                        errorTexto = errorPassConfirm,
                        esPassword = true,
                        keyboardType = KeyboardType.Password
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.cambiarPasswordConValidacion(
                            passwordActual = passActual,
                            passwordNueva = passNueva,
                            confirmarNueva = passConfirmar,
                            onErrorCampos = { eAct, eNue, eConf ->
                                errorPassActual = eAct
                                errorPassNueva = eNue
                                errorPassConfirm = eConf
                            },
                            onEstadoCarga = { cargando -> actualizandoPass = cargando },
                            onResultado = { ok, msg ->
                                if (ok) {
                                    passActual = ""
                                    passNueva = ""
                                    passConfirmar = ""
                                    mostrarModalPassword = false
                                    tipoPopupPerfil = TechCorpPopupTipo.EXITO
                                    tituloPopupPerfil = "¡Contraseña actualizada!"
                                    mensajePopupPerfil = "Tu nueva contraseña ya está activa."
                                    detallePopupPerfil = "Úsala la próxima vez que inicies sesión en TechCorpApp."
                                    mostrarPopupPerfil = true
                                } else {
                                    tipoPopupPerfil = TechCorpPopupTipo.ERROR
                                    tituloPopupPerfil = "No pudimos cambiar tu clave"
                                    mensajePopupPerfil = msg
                                    detallePopupPerfil = ""
                                    mostrarPopupPerfil = true
                                }
                            }
                        )
                    },
                    enabled = !actualizandoPass,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TechPurplePrimary)
                ) {
                    if (actualizandoPass) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(20.dp))
                    } else {
                        Text("Guardar Clave", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { mostrarModalPassword = false },
                    enabled = !actualizandoPass
                ) {
                    Text("Cancelar", color = TechTextMuted)
                }
            }
        )
    }

    ContenedorSeccionEstilizado(
        titulo = "Editar Perfil",
        subtitulo = "CUENTA ACTIVA // TECHCORP"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (fotoBitmap != null) {
                Image(
                    bitmap = fotoBitmap,
                    contentDescription = "Foto de perfil del usuario",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(110.dp)
                        .clip(CircleShape)
                        .border(BorderStroke(2.5.dp, TechCyanAccent), CircleShape)
                )
            } else {
                Image(
                    painter = painterResource(id = R.drawable.ic_techcorp_logo),
                    contentDescription = "Logo TechCorp",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(110.dp)
                        .clip(CircleShape)
                        .border(BorderStroke(2.5.dp, TechPurpleGlow), CircleShape)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = perfilUsuario?.nombre?.takeIf { it.isNotBlank() } ?: correoActual.substringBefore("@"),
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
            Text(
                text = correoActual,
                fontSize = 14.sp,
                color = TechTextMuted
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        CampoMaterialTech(
            valor = nuevoUsuario,
            onValorChange = { nuevoUsuario = it; errorUsuario = null },
            etiqueta = "Nombre de usuario *",
            icono = Icons.Outlined.AccountCircle,
            errorTexto = errorUsuario
        )

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {
                val limpio = nuevoUsuario.trim()
                val usuarioActualRegistrado = (perfilUsuario?.usuario ?: usuarioInicial).trim()

                when {
                    limpio.length < 3 -> {
                        errorUsuario = "El nombre de usuario debe tener mínimo 3 caracteres."
                        return@Button
                    }
                    limpio.any { it.isWhitespace() } -> {
                        errorUsuario = "El nombre de usuario no puede contener espacios."
                        return@Button
                    }
                    limpio == usuarioActualRegistrado -> {
                        errorUsuario = "Ingresa un nombre de usuario diferente al actual (@$usuarioActualRegistrado)."
                        tipoPopupPerfil = TechCorpPopupTipo.ADVERTENCIA
                        tituloPopupPerfil = "Es el mismo usuario"
                        mensajePopupPerfil = "Ya estás usando @$usuarioActualRegistrado actualmente."
                        detallePopupPerfil = "Escribe un alias distinto (sin espacios y de al menos 3 letras) para actualizarlo."
                        mostrarPopupPerfil = true
                        return@Button
                    }
                }

                val ahoraMs = System.currentTimeMillis()
                val cambiosVigentes = obtenerTimestampsCambiosVigentes(ahoraMs)
                if (cambiosVigentes.size >= MAX_CAMBIOS_USUARIO_FACEBOOK) {
                    val proximoDisponibleMs = cambiosVigentes.first() + VENTANA_CAMBIO_USUARIO_MS
                    val esperaFormateada = formatearEsperaRestante(proximoDisponibleMs, ahoraMs)
                    tipoPopupPerfil = TechCorpPopupTipo.ADVERTENCIA
                    tituloPopupPerfil = "Límite de cambios alcanzado"
                    mensajePopupPerfil = "Por ahora no puedes volver a cambiar tu nombre de usuario."
                    detallePopupPerfil = "Permitimos hasta $MAX_CAMBIOS_USUARIO_FACEBOOK cambios cada 60 días. Podrás hacerlo de nuevo en $esperaFormateada."
                    mostrarPopupPerfil = true
                    return@Button
                }

                vm.guardarNombreUsuario(
                    nuevoUsuario = limpio,
                    onError = { errU -> errorUsuario = errU },
                    onEstadoCarga = { cargando -> guardandoUsuario = cargando },
                    onResultado = { ok, msg ->
                        if (ok) {
                            val actualizados = (cambiosVigentes + ahoraMs).takeLast(MAX_CAMBIOS_USUARIO_FACEBOOK)
                            guardarTimestampsCambios(actualizados)
                            val restantes = (MAX_CAMBIOS_USUARIO_FACEBOOK - actualizados.size).coerceAtLeast(0)
                            tipoPopupPerfil = TechCorpPopupTipo.EXITO
                            tituloPopupPerfil = "¡Usuario actualizado!"
                            mensajePopupPerfil = "Ahora aparecerás como @$limpio."
                            detallePopupPerfil = if (restantes > 0) {
                                "Recuerda que puedes hacer $restantes cambio más en los próximos 60 días."
                            } else {
                                "Usaste tus $MAX_CAMBIOS_USUARIO_FACEBOOK cambios permitidos cada 60 días; podrás volver a editarlo pasado ese tiempo."
                            }
                            mostrarPopupPerfil = true
                        } else {
                            tipoPopupPerfil = TechCorpPopupTipo.ERROR
                            tituloPopupPerfil = "No pudimos actualizar tu usuario"
                            mensajePopupPerfil = msg
                            detallePopupPerfil = "Revisa tu conexión e inténtalo otra vez."
                            mostrarPopupPerfil = true
                        }
                    }
                )
            },
            enabled = !guardandoUsuario,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = TechPurplePrimary)
        ) {
            if (guardandoUsuario) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(22.dp))
            } else {
                Text("Actualizar Nombre de Usuario", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedButton(
            onClick = { selectorFotoPerfilLauncher.launch("image/*") },
            enabled = !guardandoUsuario,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.5.dp, TechPurpleGlow),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.AddAPhoto,
                contentDescription = "Foto de perfil",
                tint = Color(0xFFD8B4FE),
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (fotoBitmap != null) "Editar Foto de Perfil" else "Añadir Foto de Perfil",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFD8B4FE)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedButton(
            onClick = {
                errorPassActual = null
                errorPassNueva = null
                errorPassConfirm = null
                mostrarModalPassword = true
            },
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.5.dp, TechCyanAccent),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.LockReset,
                contentDescription = "Actualizar contraseña",
                tint = TechCyanAccent,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Actualizar Contraseña", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TechCyanAccent)
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedButton(
            onClick = {
                vm.limpiarAvisoRuta()
                passEliminar = ""
                errorPassEliminar = null
                errorGeneralEliminar = ""
                mostrarModalEliminar = true
            },
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.5.dp, TechErrorRed),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.DeleteForever,
                contentDescription = "Eliminar cuenta",
                tint = TechErrorRed,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Eliminar Cuenta", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TechErrorRed)
        }
    }
}
package com.example.techcorpapp.ui.viewmodel

import android.app.Application
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Environment
import android.util.Patterns
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.techcorpapp.ServicioActivoItem
import com.example.techcorpapp.ServiciosActivosManager
import com.example.techcorpapp.ValoracionAppItem
import com.example.techcorpapp.data.PerfilUsuarioData
import com.example.techcorpapp.data.RegistroContactoItem
import com.example.techcorpapp.data.RegistroCotizacionItem
import com.example.techcorpapp.data.RegistroSalarioItem
import com.example.techcorpapp.data.RegistroTicketItem
import com.example.techcorpapp.data.TechCorpRepository
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val MAX_INTENTOS_LOGIN = 5
private const val INTENTO_SUGERIR_RECUPERACION = 4
private const val DURACION_BLOQUEO_MS = 2 * 60 * 1000L

data class TechCorpUiState(
    val usuarioActual: FirebaseUser? = null,
    val perfilUsuario: PerfilUsuarioData? = null,
    val seccionActual: String = "Login",
    val sesionIniciada: Boolean = false,
    val avisoRutaProtegida: String = "",
    val mensajeBienvenida: String = "",
    val hayInternet: Boolean = true,
    val mostrarModalOlvideClave: Boolean = false,
    val correoSugeridoRecuperacion: String = "",
    val mensajeModalOlvideClave: String = "",
    val historialSalarios: List<RegistroSalarioItem> = emptyList(),
    val historialContactos: List<RegistroContactoItem> = emptyList(),
    val tasaUsdPorPen: Double? = null,
    val estadoApiRest: String = "",
    val historialCotizaciones: List<RegistroCotizacionItem> = emptyList(),
    val historialTickets: List<RegistroTicketItem> = emptyList(),
    val serviciosUsuario: List<ServicioActivoItem> = emptyList(),
    val valoracionesApp: List<ValoracionAppItem> = emptyList()
)

class TechCorpViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val prefs = appContext.getSharedPreferences("techcorp_prefs", Context.MODE_PRIVATE)
    private val repository = TechCorpRepository(context = appContext)
    private val vistasProtegidas = setOf(
        "Portafolio",
        "Cotizador",
        "Salarios",
        "Contactos",
        "Comprobantes",
        "Servicios Activos",
        "Servicios Anulados",
        "Valoranos",
        "Editar Perfil",
        "Soporte"
    )
    private val seccionesValidas = setOf(
        "Inicio",
        "Nosotros",
        "Portafolio",
        "Cotizador",
        "Contactos",
        "Login",
        "Salarios",
        "Comprobantes",
        "Servicios Activos",
        "Servicios Anulados",
        "Soporte",
        "Valoranos",
        "Editar Perfil"
    )

    private data class EstadoBloqueo(
        val fallos: Int = 0,
        val bloqueadoHastaMs: Long = 0L
    )

    private val fallosPorIdentificador = mutableMapOf<String, EstadoBloqueo>()
    private val fallosPorPasswordHash = mutableMapOf<String, EstadoBloqueo>()

    private fun hashClave(clave: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(clave.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun verificarBloqueoLogin(correoLimpio: String, passLimpia: String): String? {
        val ahora = System.currentTimeMillis()
        val keyIdentificador = correoLimpio.lowercase(Locale.ROOT)
        val keyPass = hashClave(passLimpia)

        val estadoId = fallosPorIdentificador[keyIdentificador]
        if (estadoId != null && estadoId.bloqueadoHastaMs > ahora) {
            val segRestantes = ((estadoId.bloqueadoHastaMs - ahora) / 1000L).coerceAtLeast(1L)
            return "Límite alcanzado: este usuario/correo superó el máximo de $MAX_INTENTOS_LOGIN intentos. Intenta nuevamente en ${segRestantes}s."
        }

        val estadoPass = fallosPorPasswordHash[keyPass]
        if (estadoPass != null && estadoPass.bloqueadoHastaMs > ahora) {
            val segRestantes = ((estadoPass.bloqueadoHastaMs - ahora) / 1000L).coerceAtLeast(1L)
            return "Límite alcanzado: esta contraseña superó el máximo de $MAX_INTENTOS_LOGIN intentos. Intenta nuevamente en ${segRestantes}s."
        }

        return null
    }

    private fun registrarFalloLogin(
        correoLimpio: String,
        passLimpia: String,
        mensajeBase: String
    ): String {
        val ahora = System.currentTimeMillis()
        val keyIdentificador = correoLimpio.lowercase(Locale.ROOT)
        val keyPass = hashClave(passLimpia)

        val prevId = fallosPorIdentificador[keyIdentificador]?.let {
            if (it.bloqueadoHastaMs > 0L && it.bloqueadoHastaMs <= ahora) EstadoBloqueo() else it
        } ?: EstadoBloqueo()

        val nuevosFallosId = prevId.fallos + 1
        val bloqueoIdHasta = if (nuevosFallosId >= MAX_INTENTOS_LOGIN) {
            ahora + DURACION_BLOQUEO_MS
        } else 0L
        fallosPorIdentificador[keyIdentificador] = EstadoBloqueo(
            fallos = nuevosFallosId,
            bloqueadoHastaMs = bloqueoIdHasta
        )

        val prevPass = fallosPorPasswordHash[keyPass]?.let {
            if (it.bloqueadoHastaMs > 0L && it.bloqueadoHastaMs <= ahora) EstadoBloqueo() else it
        } ?: EstadoBloqueo()

        val nuevosFallosPass = prevPass.fallos + 1
        val bloqueoPassHasta = if (nuevosFallosPass >= MAX_INTENTOS_LOGIN) {
            ahora + DURACION_BLOQUEO_MS
        } else 0L
        fallosPorPasswordHash[keyPass] = EstadoBloqueo(
            fallos = nuevosFallosPass,
            bloqueadoHastaMs = bloqueoPassHasta
        )

        val maxFallosActual = maxOf(nuevosFallosId, nuevosFallosPass)
        val restantesId = (MAX_INTENTOS_LOGIN - nuevosFallosId).coerceAtLeast(0)
        val restantesPass = (MAX_INTENTOS_LOGIN - nuevosFallosPass).coerceAtLeast(0)

        if (maxFallosActual == INTENTO_SUGERIR_RECUPERACION && bloqueoIdHasta == 0L && bloqueoPassHasta == 0L) {
            _uiState.update {
                it.copy(
                    mostrarModalOlvideClave = true,
                    correoSugeridoRecuperacion = correoLimpio,
                    mensajeModalOlvideClave = "¿Olvidaste tu contraseña? Llevas $maxFallosActual de $MAX_INTENTOS_LOGIN intentos. Puedes ir a restablecer tu contraseña y enviar el enlace a tu correo."
                )
            }
        }

        return when {
            bloqueoIdHasta > 0L ->
                "Límite alcanzado: se superaron los $MAX_INTENTOS_LOGIN intentos para $correoLimpio. Bloqueado por 2 minutos."
            bloqueoPassHasta > 0L ->
                "Límite alcanzado: se superaron los $MAX_INTENTOS_LOGIN intentos con esta contraseña. Bloqueado por 2 minutos."
            else ->
                "$mensajeBase (Intentos restantes — correo/usuario: $restantesId/$MAX_INTENTOS_LOGIN • contraseña: $restantesPass/$MAX_INTENTOS_LOGIN)."
        }
    }

    private fun limpiarContadoresLogin(correoLimpio: String, passLimpia: String) {
        fallosPorIdentificador.remove(correoLimpio.lowercase(Locale.ROOT))
        fallosPorPasswordHash.remove(hashClave(passLimpia))
    }

    fun cerrarModalOlvideClave() {
        _uiState.update {
            it.copy(
                mostrarModalOlvideClave = false,
                mensajeModalOlvideClave = ""
            )
        }
    }

    fun irARecuperarPasswordDesdeModal(
        correoActualCampo: String,
        onErrorCorreo: (String?) -> Unit,
        onEstadoCarga: (Boolean) -> Unit,
        onResultado: (exito: Boolean, msg: String) -> Unit
    ) {
        val correoObjetivo = correoActualCampo.trim().ifBlank { _uiState.value.correoSugeridoRecuperacion.trim() }
        cerrarModalOlvideClave()
        guardarSeccionPersistida("Login")
        _uiState.update { it.copy(seccionActual = "Login", avisoRutaProtegida = "") }
        recuperarPassword(
            correo = correoObjetivo,
            onErrorCorreo = onErrorCorreo,
            onEstadoCarga = onEstadoCarga,
            onResultado = onResultado
        )
    }

    private val usuarioInicial = repository.obtenerUsuarioActual()
    private val sesionActivaInicial = repository.tieneSesionLocalActiva()
    private val uidInicial = repository.obtenerUidActivo()
    private val correoInicial = repository.obtenerCorreoActivo().orEmpty()

    fun tieneConexionInternet(): Boolean {
        return try {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val redActiva = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(redActiva) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (_: Exception) {
            false
        }
    }

    fun refrescarEstadoConexion(): Boolean {
        val online = tieneConexionInternet()
        _uiState.update { it.copy(hayInternet = online) }
        return online
    }

    private fun seccionPersistidaInicial(): String {
        if (sesionActivaInicial) {
            return "Inicio"
        }
        val guardada = prefs.getString("ultima_seccion", null)
        if (guardada != null && guardada in seccionesValidas && guardada !in vistasProtegidas) {
            return guardada
        }
        return "Login"
    }

    private fun guardarSeccionPersistida(seccion: String) {
        if (seccion in seccionesValidas) {
            prefs.edit { putString("ultima_seccion", seccion) }
        }
    }

    private val perfilInicial: PerfilUsuarioData? = if (sesionActivaInicial) {
        val fallback = correoInicial.substringBefore("@").ifBlank { "Usuario" }
        PerfilUsuarioData(
            uid = uidInicial,
            nombre = fallback,
            usuario = fallback,
            correo = correoInicial,
            fotoBase64 = ""
        )
    } else null

    private val _uiState = MutableStateFlow(
        TechCorpUiState(
            usuarioActual = usuarioInicial,
            perfilUsuario = perfilInicial,
            seccionActual = seccionPersistidaInicial(),
            sesionIniciada = sesionActivaInicial,
            hayInternet = tieneConexionInternet(),
            historialSalarios = repository.obtenerSalariosLocales(),
            historialContactos = repository.obtenerContactosLocales(),
            historialCotizaciones = repository.obtenerCotizacionesLocales(),
            historialTickets = repository.obtenerTicketsLocales(),
            serviciosUsuario = ServiciosActivosManager.cargarTodos(appContext),
            valoracionesApp = ServiciosActivosManager.cargarValoraciones(appContext)
        )
    )
    val uiState: StateFlow<TechCorpUiState> = _uiState.asStateFlow()

    private var salariosListener: ListenerRegistration? = null
    private var contactosListener: ListenerRegistration? = null
    private var cotizacionesListener: ListenerRegistration? = null
    private var ticketsListener: ListenerRegistration? = null
    private var serviciosListener: ListenerRegistration? = null
    private var valoracionesListener: ListenerRegistration? = null
    private var perfilListener: ListenerRegistration? = null

    init {
        guardarSeccionPersistida(_uiState.value.seccionActual)
        if (sesionActivaInicial) {
            iniciarListenersAutenticados(uidInicial)
            repository.obtenerPerfilUsuario(uidInicial, correoInicial) { perfil ->
                _uiState.update { it.copy(perfilUsuario = perfil) }
            }
            if (tieneConexionInternet()) {
                if (uidInicial.isNotBlank()) {
                    repository.registrarYLimitarSesionesActivas(uidInicial)
                }
                repository.sincronizarTodoOffline()
            }
        }
        sincronizarTipoCambioUsd()
    }

    fun sincronizarServicioEmitido(item: ServicioActivoItem) {
        repository.guardarServicioEnNube(item)
        _uiState.update {
            it.copy(serviciosUsuario = ServiciosActivosManager.cargarTodos(appContext))
        }
    }

    private fun iniciarListenersAutenticados(uidActiva: String = repository.obtenerUidActivo()) {
        detenerListenersAutenticados()
        try {
            salariosListener = repository.observarUltimosSalarios { lista ->
                if (lista.isNotEmpty()) {
                    _uiState.update { it.copy(historialSalarios = lista) }
                }
            }
            contactosListener = repository.observarContactosRecientes { lista ->
                if (lista.isNotEmpty()) {
                    _uiState.update { it.copy(historialContactos = lista) }
                }
            }
            cotizacionesListener = repository.observarCotizacionesRecientes { lista ->
                if (lista.isNotEmpty()) {
                    _uiState.update { it.copy(historialCotizaciones = lista) }
                }
            }
            ticketsListener = repository.observarTicketsPropios { lista ->
                if (lista.isNotEmpty()) {
                    _uiState.update { it.copy(historialTickets = lista) }
                }
            }
            if (uidActiva.isNotBlank()) {
                serviciosListener = ServiciosActivosManager.observarServiciosUsuarioEnNube(
                    context = appContext,
                    uid = uidActiva
                ) { listaServicios ->
                    _uiState.update { it.copy(serviciosUsuario = listaServicios) }
                }
                perfilListener = repository.observarPerfilUsuario(
                    uid = uidActiva,
                    correoFallback = _uiState.value.perfilUsuario?.correo
                        ?: _uiState.value.usuarioActual?.email
                        ?: repository.obtenerCorreoActivo().orEmpty()
                ) { perfilRemoto ->
                    _uiState.update { state ->
                        val contactosActualizados = if (perfilRemoto.fotoBase64.isNotBlank()) {
                            state.historialContactos.map { item ->
                                if (item.uid == perfilRemoto.uid) {
                                    item.copy(fotoBase64 = perfilRemoto.fotoBase64)
                                } else {
                                    item
                                }
                            }
                        } else {
                            state.historialContactos
                        }
                        state.copy(
                            perfilUsuario = perfilRemoto,
                            historialContactos = contactosActualizados
                        )
                    }
                }
            }
            valoracionesListener = ServiciosActivosManager.observarValoracionesEnNube(
                context = appContext
            ) { listaVal ->
                _uiState.update { it.copy(valoracionesApp = listaVal) }
            }
        } catch (_: Exception) {
        }
    }

    private fun detenerListenersAutenticados() {
        salariosListener?.remove()
        salariosListener = null
        contactosListener?.remove()
        contactosListener = null
        cotizacionesListener?.remove()
        cotizacionesListener = null
        ticketsListener?.remove()
        ticketsListener = null
        serviciosListener?.remove()
        serviciosListener = null
        valoracionesListener?.remove()
        valoracionesListener = null
        perfilListener?.remove()
        perfilListener = null
    }

    fun sincronizarSalariosOffline(onAviso: (String) -> Unit = {}) {
        val estaAutenticado = _uiState.value.sesionIniciada || _uiState.value.usuarioActual != null
        if (!estaAutenticado) {
            navegarA("Salarios")
            return
        }
        if (!refrescarEstadoConexion()) {
            onAviso("Sin conexión a internet: solo puedes revisar los datos ya registrados en el dispositivo.")
            return
        }
        val uidActual = _uiState.value.perfilUsuario?.uid
            ?.takeIf { it.isNotBlank() }
            ?: _uiState.value.usuarioActual?.uid
            ?: repository.obtenerUidActivo()
        if (uidActual.isNotBlank()) {
            repository.registrarYLimitarSesionesActivas(uidActual)
        }
        repository.sincronizarTodoOffline()
        repository.sincronizarSalariosPendientes { actualizados, cantidad ->
            _uiState.update {
                it.copy(
                    historialSalarios = actualizados,
                    historialContactos = repository.obtenerContactosLocales().ifEmpty { it.historialContactos },
                    historialCotizaciones = repository.obtenerCotizacionesLocales().ifEmpty { it.historialCotizaciones },
                    historialTickets = repository.obtenerTicketsLocales().ifEmpty { it.historialTickets },
                    serviciosUsuario = ServiciosActivosManager.cargarTodos(appContext),
                    valoracionesApp = ServiciosActivosManager.cargarValoraciones(appContext)
                )
            }
            if (cantidad > 0) {
                onAviso("Se sincronizaron $cantidad registro(s) con Cloud Firestore.")
            } else {
                onAviso("SQLite y Cloud Firestore ya están sincronizados.")
            }
        }
    }

    fun sincronizarTipoCambioUsd() {
        viewModelScope.launch {
            if (!refrescarEstadoConexion()) {
                _uiState.update {
                    it.copy(estadoApiRest = "Sin internet: usando valores registrados localmente.")
                }
                return@launch
            }
            _uiState.update { it.copy(estadoApiRest = "Consultando servicio REST...") }
            val res = repository.consultarTipoCambioUsd()
            if (res.isSuccess && res.data != null) {
                _uiState.update {
                    it.copy(
                        tasaUsdPorPen = res.data,
                        estadoApiRest = "REST OK (${res.statusCode ?: 200}): 1 PEN = ${"%.4f".format(res.data)} USD"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(estadoApiRest = res.errorMessage)
                }
            }
        }
    }

    fun esVistaProtegida(seccion: String): Boolean = seccion in vistasProtegidas

    fun navegarA(seccion: String) {
        val online = refrescarEstadoConexion()
        val estaAutenticado = _uiState.value.sesionIniciada || _uiState.value.usuarioActual != null
        if (seccion == "Login" && estaAutenticado) {
            guardarSeccionPersistida("Inicio")
            _uiState.update { it.copy(seccionActual = "Inicio", avisoRutaProtegida = "") }
            return
        }
        if (seccion in vistasProtegidas && !estaAutenticado) {
            guardarSeccionPersistida("Login")
            _uiState.update {
                it.copy(
                    seccionActual = "Login",
                    avisoRutaProtegida = "Ruta protegida: inicia sesión o crea una cuenta para acceder a $seccion."
                )
            }
            return
        }

        if (estaAutenticado && online) {
            repository.sincronizarTodoOffline()
        }

        guardarSeccionPersistida(seccion)
        _uiState.update {
            it.copy(
                seccionActual = seccion,
                avisoRutaProtegida = ""
            )
        }
    }

    fun limpiarAvisoRuta() {
        _uiState.update { it.copy(avisoRutaProtegida = "") }
    }

    fun limpiarMensajeBienvenida() {
        _uiState.update { it.copy(mensajeBienvenida = "") }
    }

    fun cerrarSesion() {
        detenerListenersAutenticados()
        repository.cerrarSesion()
        guardarSeccionPersistida("Login")
        _uiState.update {
            it.copy(
                usuarioActual = null,
                perfilUsuario = null,
                sesionIniciada = false,
                seccionActual = "Login",
                avisoRutaProtegida = "",
                mensajeBienvenida = "",
                historialSalarios = emptyList(),
                historialContactos = emptyList(),
                historialCotizaciones = emptyList(),
                historialTickets = emptyList(),
                serviciosUsuario = emptyList()
            )
        }
    }

    fun eliminarCuentaConConfirmacion(
        passwordActual: String,
        onErrorPassword: (String?) -> Unit,
        onEstadoCarga: (Boolean) -> Unit,
        onErrorGeneral: (String) -> Unit,
        onEliminacionCompletada: () -> Unit = {}
    ) {
        _uiState.update { it.copy(avisoRutaProtegida = "") }
        if (passwordActual.trim().isEmpty()) {
            onErrorPassword("Ingresa tu contraseña actual para confirmar la eliminación.")
            return
        }
        onErrorPassword(null)
        onErrorGeneral("")
        onEstadoCarga(true)

        repository.eliminarCuentaUsuario(
            passwordActual = passwordActual,
            onExito = {
                onEstadoCarga(false)
                detenerListenersAutenticados()
                guardarSeccionPersistida("Login")
                _uiState.update {
                    it.copy(
                        usuarioActual = null,
                        perfilUsuario = null,
                        sesionIniciada = false,
                        seccionActual = "Login",
                        avisoRutaProtegida = "",
                        mensajeBienvenida = "",
                        historialSalarios = emptyList(),
                        historialContactos = emptyList(),
                        historialCotizaciones = emptyList(),
                        historialTickets = emptyList(),
                        serviciosUsuario = emptyList()
                    )
                }
                onEliminacionCompletada()
            },
            onError = { err ->
                onEstadoCarga(false)
                onErrorGeneral(err)
            }
        )
    }

    fun recuperarPassword(
        correo: String,
        onErrorCorreo: (String?) -> Unit,
        onEstadoCarga: (Boolean) -> Unit,
        onResultado: (exito: Boolean, msg: String) -> Unit
    ) {
        if (!refrescarEstadoConexion()) {
            onResultado(false, "Sin conexión a internet: no es posible enviar el enlace de restablecimiento.")
            return
        }
        val emailLimpio = correo.trim()
        if (emailLimpio.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(emailLimpio).matches()) {
            onErrorCorreo("Error 400: Ingresa un correo electrónico válido para enviarte el enlace.")
            return
        }
        onErrorCorreo(null)
        onEstadoCarga(true)

        repository.enviarCorreoRecuperacion(
            correo = emailLimpio,
            onExito = {
                onEstadoCarga(false)
                onResultado(true, "Se envió un correo de restablecimiento a $emailLimpio.")
            },
            onError = { err ->
                onEstadoCarga(false)
                val msgFinal = if (err.contains("no existe", ignoreCase = true) ||
                    err.contains("no encontrado", ignoreCase = true) ||
                    err.contains("no registrada", ignoreCase = true) ||
                    err.contains("datos", ignoreCase = true) ||
                    err.contains("conexión", ignoreCase = true)
                ) {
                    err
                } else {
                    "No es posible restablecer la contraseña: no existen registros de cuenta asociados a $emailLimpio en TechCorpApp."
                }
                onResultado(false, msgFinal)
            }
        )
    }

    private fun validarPasswordSegura(pass: String): String? {
        val tieneMayuscula = pass.any { it.isUpperCase() }
        val tieneLetra = pass.any { it.isLetter() }
        val tieneNumero = pass.any { it.isDigit() }
        val tieneSimbolo = pass.any { !it.isLetterOrDigit() }

        return when {
            pass.isEmpty() -> "La contraseña es obligatoria."
            pass.length !in 8..12 -> "La contraseña debe tener entre 8 y 12 caracteres."
            !tieneMayuscula -> "Debe incluir al menos 1 letra mayúscula."
            !tieneLetra || !tieneNumero -> "Debe ser alfanumérica (letras y números)."
            !tieneSimbolo -> "Debe incluir al menos 1 símbolo."
            else -> null
        }
    }

    fun autenticar(
        modoRegistro: Boolean,
        nombre: String,
        usuario: String,
        correo: String,
        password: String,
        confirmarPassword: String,
        fotoBase64: String,
        onErrorCampos: (
            errNombre: String?,
            errUsuario: String?,
            errCorreo: String?,
            errPass: String?,
            errConfirm: String?
        ) -> Unit,
        onEstadoCarga: (Boolean) -> Unit,
        onErrorGeneral: (String) -> Unit
    ) {
        val online = refrescarEstadoConexion()
        if (modoRegistro && !online) {
            onErrorGeneral("Sin conexión a internet: no es posible registrar una cuenta nueva. Solo puedes iniciar sesión con cuentas ya registradas.")
            return
        }

        val nomLimpio = nombre.trim()
        val usrLimpio = usuario.trim()
        val emailLimpio = correo.trim()
        val passLimpio = password.trim()
        val confLimpio = confirmarPassword.trim()

        val errNom = if (modoRegistro) {
            when {
                nomLimpio.length < 3 -> "Ingresa tu nombre y apellido (mín. 3 caracteres)."
                !nomLimpio.any { it.isLetter() } -> "El nombre debe contener letras."
                else -> null
            }
        } else null

        val errUsr = if (modoRegistro) {
            when {
                usrLimpio.length < 3 -> "Ingresa un nombre de usuario (mín. 3 caracteres)."
                usrLimpio.any { it.isWhitespace() } -> "El nombre de usuario no debe tener espacios."
                else -> null
            }
        } else null

        val errMail = when {
            emailLimpio.isEmpty() -> "El correo electrónico es obligatorio."
            !Patterns.EMAIL_ADDRESS.matcher(emailLimpio).matches() -> "Error 400: Correo inválido (ej. nombre@techcorp.com)."
            else -> null
        }

        val errPass = if (modoRegistro) {
            validarPasswordSegura(passLimpio)
        } else {
            if (passLimpio.isEmpty()) "La contraseña es obligatoria." else null
        }

        val errConf = if (modoRegistro) {
            when {
                confLimpio.isEmpty() -> "Confirma tu contraseña."
                confLimpio != passLimpio -> "Las contraseñas no coinciden."
                else -> null
            }
        } else null

        onErrorCampos(errNom, errUsr, errMail, errPass, errConf)
        if (errNom != null || errUsr != null || errMail != null || errPass != null || errConf != null) return

        if (!modoRegistro) {
            val mensajeBloqueo = verificarBloqueoLogin(emailLimpio, passLimpio)
            if (mensajeBloqueo != null) {
                onErrorGeneral(mensajeBloqueo)
                return
            }
        }

        onEstadoCarga(true)
        onErrorGeneral("")

        val onSuccess: (PerfilUsuarioData) -> Unit = { perfil ->
            if (!modoRegistro) {
                limpiarContadoresLogin(emailLimpio, passLimpio)
            }
            onEstadoCarga(false)
            val userActual = repository.obtenerUsuarioActual()
            val uidLogueado = perfil.uid.ifBlank { userActual?.uid.orEmpty() }
            if (uidLogueado.isNotBlank()) {
                if (tieneConexionInternet()) {
                    repository.registrarYLimitarSesionesActivas(uidLogueado)
                }
                iniciarListenersAutenticados(uidLogueado)
            } else if (userActual != null) {
                iniciarListenersAutenticados()
            }
            guardarSeccionPersistida("Inicio")
            val nombreSaludo = perfil.nombre.trim().ifBlank { perfil.usuario.trim() }
            _uiState.update {
                it.copy(
                    usuarioActual = userActual,
                    perfilUsuario = perfil,
                    sesionIniciada = true,
                    seccionActual = "Inicio",
                    avisoRutaProtegida = "",
                    mostrarModalOlvideClave = false,
                    mensajeBienvenida = "Bienvenido $nombreSaludo",
                    historialSalarios = repository.obtenerSalariosLocales().ifEmpty { it.historialSalarios },
                    historialContactos = repository.obtenerContactosLocales().ifEmpty { it.historialContactos },
                    historialCotizaciones = repository.obtenerCotizacionesLocales().ifEmpty { it.historialCotizaciones },
                    historialTickets = repository.obtenerTicketsLocales().ifEmpty { it.historialTickets },
                    serviciosUsuario = ServiciosActivosManager.cargarTodos(appContext),
                    valoracionesApp = ServiciosActivosManager.cargarValoraciones(appContext)
                )
            }
        }

        val onFailure: (String) -> Unit = { msg ->
            onEstadoCarga(false)
            if (!modoRegistro) {
                onErrorGeneral(registrarFalloLogin(emailLimpio, passLimpio, msg))
            } else {
                onErrorGeneral(msg)
            }
        }

        if (modoRegistro) {
            repository.registrarUsuario(
                nombre = nomLimpio,
                usuario = usrLimpio,
                correo = emailLimpio,
                password = passLimpio,
                fotoBase64 = fotoBase64,
                onExito = onSuccess,
                onError = onFailure
            )
        } else {
            repository.iniciarSesion(
                correo = emailLimpio,
                password = passLimpio,
                onExito = onSuccess,
                onError = onFailure
            )
        }
    }

    fun guardarNombreUsuario(
        nuevoUsuario: String,
        onError: (String?) -> Unit,
        onEstadoCarga: (Boolean) -> Unit,
        onResultado: (exito: Boolean, msg: String) -> Unit
    ) {
        val estaAutenticado = _uiState.value.sesionIniciada || _uiState.value.usuarioActual != null
        val uid = _uiState.value.perfilUsuario?.uid
            ?: _uiState.value.usuarioActual?.uid
            ?: repository.obtenerUidActivo()
        if (!estaAutenticado || uid.isBlank()) {
            navegarA("Editar Perfil")
            return
        }

        val limpio = nuevoUsuario.trim()
        when {
            limpio.length < 3 -> {
                onError("El nombre de usuario debe tener mínimo 3 caracteres.")
                return
            }
            limpio.any { it.isWhitespace() } -> {
                onError("El nombre de usuario no puede contener espacios.")
                return
            }
        }
        onError(null)
        onEstadoCarga(true)

        repository.actualizarNombreUsuario(
            uid = uid,
            nuevoUsuario = limpio,
            onExito = {
                onEstadoCarga(false)
                _uiState.update { state ->
                    val actual = state.perfilUsuario
                    state.copy(
                        perfilUsuario = actual?.copy(usuario = limpio)
                            ?: PerfilUsuarioData(
                                uid = uid,
                                usuario = limpio,
                                correo = state.usuarioActual?.email ?: repository.obtenerCorreoActivo().orEmpty()
                            )
                    )
                }
                onResultado(true, "Nombre de usuario actualizado a $limpio.")
            },
            onError = { err ->
                onEstadoCarga(false)
                onResultado(false, err)
            }
        )
    }

    fun guardarFotoPerfilDesdeCodigo(
        fotoBase64: String,
        onEstadoCarga: (Boolean) -> Unit,
        onResultado: (exito: Boolean, msg: String) -> Unit
    ) {
        val estaAutenticado = _uiState.value.sesionIniciada || _uiState.value.usuarioActual != null
        val uid = _uiState.value.perfilUsuario?.uid
            ?: _uiState.value.usuarioActual?.uid
            ?: repository.obtenerUidActivo()
        if (!estaAutenticado || uid.isBlank()) {
            navegarA("Editar Perfil")
            return
        }
        onEstadoCarga(true)
        repository.actualizarFotoPerfilUsuario(
            uid = uid,
            fotoBase64 = fotoBase64,
            onExito = {
                onEstadoCarga(false)
                _uiState.update { state ->
                    val actual = state.perfilUsuario
                    val perfilActualizado = actual?.copy(fotoBase64 = fotoBase64)
                        ?: PerfilUsuarioData(
                            uid = uid,
                            correo = state.usuarioActual?.email ?: repository.obtenerCorreoActivo().orEmpty(),
                            fotoBase64 = fotoBase64
                        )
                    val contactosActualizados = state.historialContactos.map { item ->
                        if (item.uid == uid) item.copy(fotoBase64 = fotoBase64) else item
                    }
                    state.copy(
                        perfilUsuario = perfilActualizado,
                        historialContactos = contactosActualizados
                    )
                }
                onResultado(true, "Foto de perfil actualizada.")
            },
            onError = { err ->
                onEstadoCarga(false)
                onResultado(false, err)
            }
        )
    }

    fun cambiarPasswordConValidacion(
        passwordActual: String,
        passwordNueva: String,
        confirmarNueva: String,
        onErrorCampos: (errActual: String?, errNueva: String?, errConfirm: String?) -> Unit,
        onEstadoCarga: (Boolean) -> Unit,
        onResultado: (exito: Boolean, msg: String) -> Unit
    ) {
        val estaAutenticado = _uiState.value.sesionIniciada || _uiState.value.usuarioActual != null
        if (!estaAutenticado) {
            navegarA("Editar Perfil")
            return
        }

        val actualLimpia = passwordActual.trim()
        val nuevaLimpia = passwordNueva.trim()
        val confLimpia = confirmarNueva.trim()

        val errActual = if (actualLimpia.isEmpty()) "Ingresa tu contraseña actual." else null
        val errNuevaBase = validarPasswordSegura(nuevaLimpia)
        val errNueva = when {
            errNuevaBase != null -> errNuevaBase
            actualLimpia.isNotEmpty() && nuevaLimpia == actualLimpia ->
                "No puedes repetir la contraseña que ya usaste anteriormente."
            else -> null
        }
        val errConfirm = if (confLimpia != nuevaLimpia) {
            "Las contraseñas nuevas no coinciden."
        } else null

        onErrorCampos(errActual, errNueva, errConfirm)
        if (errActual != null || errNueva != null || errConfirm != null) return

        onEstadoCarga(true)
        repository.actualizarPasswordUsuario(
            passwordActual = actualLimpia,
            passwordNueva = nuevaLimpia,
            onExito = {
                onEstadoCarga(false)
                onResultado(true, "Contraseña actualizada correctamente.")
            },
            onError = { err ->
                onEstadoCarga(false)
                onResultado(false, err)
            }
        )
    }

    fun enviarFormularioContacto(
        nombre: String,
        correo: String,
        telefono: String,
        servicio: String,
        mensaje: String,
        onErrorCampos: (errNombre: String?, errCorreo: String?, errTelefono: String?, errMensaje: String?) -> Unit,
        onEstadoCarga: (Boolean) -> Unit,
        onResultado: (exito: Boolean, texto: String) -> Unit
    ) {
        val estaAutenticado = _uiState.value.sesionIniciada || _uiState.value.usuarioActual != null
        if (!estaAutenticado) {
            navegarA("Contactos")
            return
        }
        if (!refrescarEstadoConexion()) {
            onResultado(false, "Sin conexión a internet: no es posible registrar un nuevo comentario. Solo puedes consultar los ya registrados.")
            return
        }

        val nomLimpio = nombre.trim()
        val emailLimpio = correo.trim()
        val telLimpio = telefono.trim()
        val msgLimpio = mensaje.trim()

        val errNom = if (nomLimpio.length < 3 || !nomLimpio.any { it.isLetter() }) {
            "Error 400: Ingresa un nombre válido (mín. 3 caracteres)."
        } else null

        val errMail = if (!Patterns.EMAIL_ADDRESS.matcher(emailLimpio).matches()) {
            "Error 400: Ingresa un correo válido."
        } else null

        val soloDigitos = telLimpio.filter { it.isDigit() }
        val errTel = when {
            soloDigitos.length != 9 -> "Error 400: El teléfono debe tener exactamente 9 dígitos."
            !soloDigitos.startsWith("9") -> "Error 400: El número celular debe empezar con 9."
            else -> null
        }

        val errMsg = if (msgLimpio.length < 10) {
            "Error 400: Detalla tu consulta (mín. 10 caracteres)."
        } else null

        onErrorCampos(errNom, errMail, errTel, errMsg)
        if (errNom != null || errMail != null || errTel != null || errMsg != null) return

        val fotoActualUsuario = _uiState.value.perfilUsuario?.fotoBase64.orEmpty()

        onEstadoCarga(true)
        repository.enviarContacto(
            nombre = nomLimpio,
            correo = emailLimpio,
            telefono = soloDigitos,
            servicio = servicio,
            mensaje = msgLimpio,
            fotoBase64 = fotoActualUsuario,
            onExito = {
                onEstadoCarga(false)
                _uiState.update { it.copy(historialContactos = repository.obtenerContactosLocales().ifEmpty { it.historialContactos }) }
                onResultado(true, "Comentario / solicitud registrada en Cloud Firestore y SQLite para $nomLimpio.")
            },
            onError = { err ->
                onEstadoCarga(false)
                onResultado(false, err)
            }
        )
    }

    fun editarContactoPropio(
        item: RegistroContactoItem,
        nuevoServicio: String,
        nuevoMensaje: String,
        onErrorMensaje: (String?) -> Unit,
        onEstadoCarga: (Boolean) -> Unit,
        onResultado: (exito: Boolean, msg: String) -> Unit
    ) {
        val estaAutenticado = _uiState.value.sesionIniciada || _uiState.value.usuarioActual != null
        if (!estaAutenticado) {
            navegarA("Contactos")
            return
        }
        val uidActual = _uiState.value.perfilUsuario?.uid
            ?: _uiState.value.usuarioActual?.uid
            ?: repository.obtenerUidActivo()
        if (uidActual.isBlank() || uidActual != item.uid) {
            onResultado(false, "Error 403: Solo puedes editar tus propios comentarios.")
            return
        }

        val msgLimpio = nuevoMensaje.trim()
        if (msgLimpio.length < 10) {
            onErrorMensaje("Error 400: El comentario debe tener mínimo 10 caracteres.")
            return
        }

        onErrorMensaje(null)
        onEstadoCarga(true)
        repository.actualizarContactoPropio(
            id = item.id,
            uidAutor = item.uid,
            nuevoServicio = nuevoServicio,
            nuevoMensaje = msgLimpio,
            onExito = {
                onEstadoCarga(false)
                _uiState.update { it.copy(historialContactos = repository.obtenerContactosLocales().ifEmpty { it.historialContactos }) }
                onResultado(true, "Comentario actualizado correctamente.")
            },
            onError = { err ->
                onEstadoCarga(false)
                onResultado(false, err)
            }
        )
    }

    fun eliminarContactoPropio(
        item: RegistroContactoItem,
        onEstadoCarga: (Boolean) -> Unit,
        onResultado: (exito: Boolean, msg: String) -> Unit
    ) {
        val estaAutenticado = _uiState.value.sesionIniciada || _uiState.value.usuarioActual != null
        if (!estaAutenticado) {
            navegarA("Contactos")
            return
        }
        val uidActual = _uiState.value.perfilUsuario?.uid
            ?: _uiState.value.usuarioActual?.uid
            ?: repository.obtenerUidActivo()
        if (uidActual.isBlank() || uidActual != item.uid) {
            onResultado(false, "Error 403: Solo puedes eliminar tus propios comentarios.")
            return
        }

        onEstadoCarga(true)
        repository.eliminarContactoPropio(
            id = item.id,
            uidAutor = item.uid,
            onExito = {
                onEstadoCarga(false)
                _uiState.update { it.copy(historialContactos = repository.obtenerContactosLocales()) }
                onResultado(true, "Comentario eliminado correctamente.")
            },
            onError = { err ->
                onEstadoCarga(false)
                onResultado(false, err)
            }
        )
    }

    fun calcularYGuardarSalario(
        trabajador: String,
        cargo: String,
        sueldoBaseStr: String,
        descuentoStr: String,
        onErrorCampos: (errTrab: String?, errBase: String?, errDesc: String?) -> Unit,
        onEstadoCarga: (Boolean) -> Unit,
        onResultado: (String) -> Unit
    ) {
        val estaAutenticado = _uiState.value.sesionIniciada || _uiState.value.usuarioActual != null
        if (!estaAutenticado) {
            navegarA("Salarios")
            return
        }
        if (!refrescarEstadoConexion()) {
            onResultado("Sin conexión a internet: no es posible registrar un nuevo salario. Solo puedes consultar los ya registrados.")
            return
        }

        val nomLimpio = trabajador.trim()
        val base = sueldoBaseStr.replace(",", ".").trim().toDoubleOrNull()
        val desc = descuentoStr.replace("%", "").replace(",", ".").trim().toDoubleOrNull()

        val errTrab = if (nomLimpio.length < 3 || !nomLimpio.any { it.isLetter() }) {
            "Error 400: Ingresa el nombre del trabajador (mín. 3 letras)."
        } else null

        val errBase = if (base == null || base <= 0.0 || base > 1000000.0) {
            "Error 402: Ingresa un sueldo base válido entre S/. 0.01 y S/. 1,000,000.00."
        } else null

        val errDesc = if (desc == null || desc < 0.0 || desc > 100.0) {
            "Error 400: El descuento debe estar entre 0% y 100%."
        } else null

        onErrorCampos(errTrab, errBase, errDesc)
        if (errTrab != null || errBase != null || errDesc != null || base == null || desc == null) return

        onEstadoCarga(true)
        val montoDesc = base * (desc / 100.0)
        val salarioNeto = base - montoDesc
        val cargoMostrar = if (cargo.isBlank()) "Ingeniero de Sistemas" else cargo.trim()
        val tasaUsd = _uiState.value.tasaUsdPorPen
        val lineaUsd = if (tasaUsd != null && tasaUsd > 0.0) {
            "\nReferencia REST (USD): $ ${"%.2f".format(salarioNeto * tasaUsd)}"
        } else ""

        val boleta = "Colaborador: $nomLimpio ($cargoMostrar)\n" +
                "Sueldo Bruto: S/. ${"%.2f".format(base)}\n" +
                "Retención Ley (${"%.1f".format(desc)}%): -S/. ${"%.2f".format(montoDesc)}\n" +
                "Neto a Depositar: S/. ${"%.2f".format(salarioNeto)}$lineaUsd"

        repository.registrarSalario(
            trabajador = nomLimpio,
            cargo = cargoMostrar,
            sueldoBase = base,
            descuentoPorcentaje = desc,
            montoDescuento = montoDesc,
            salarioNeto = salarioNeto,
            onGuardadoLocal = { listaLocal ->
                _uiState.update { it.copy(historialSalarios = listaLocal) }
                onEstadoCarga(false)
                onResultado("$boleta\n✓ Registrado en Cloud Firestore y SQLite")
            },
            onSincronizadoNube = { listaSync ->
                _uiState.update { it.copy(historialSalarios = listaSync) }
            },
            onError = { err ->
                onEstadoCarga(false)
                onResultado("$boleta\n($err)")
            }
        )
    }

    fun guardarCotizacion(
        cliente: String,
        correo: String,
        tipoSolucion: String,
        alcance: String,
        modulosSeleccionados: Set<String>,
        totalPen: Double,
        totalUsd: Double,
        semanas: Int,
        tipoComprobante: String = "Boleta",
        documentoFiscal: String = "",
        onErrorCampos: (errCliente: String?, errCorreo: String?) -> Unit,
        onEstadoCarga: (Boolean) -> Unit,
        onResultado: (exito: Boolean, msg: String, rutaPdf: String?) -> Unit = { _, _, _ -> }
    ) {
        val estaAutenticado = _uiState.value.sesionIniciada || _uiState.value.usuarioActual != null
        if (!estaAutenticado) {
            navegarA("Cotizador")
            return
        }
        if (!refrescarEstadoConexion()) {
            onResultado(false, "Sin conexión a internet: no es posible registrar una nueva compra o cotización. Solo puedes revisar las ya registradas.", null)
            return
        }

        val cliLimpio = cliente.trim()
        val mailLimpio = correo.trim()
        val errCli = if (cliLimpio.length < 3) "Ingresa tu nombre o empresa (mín. 3 caracteres)." else null
        val errMail = if (!Patterns.EMAIL_ADDRESS.matcher(mailLimpio).matches()) "Ingresa un correo válido." else null
        onErrorCampos(errCli, errMail)
        if (errCli != null || errMail != null) return

        onEstadoCarga(true)
        val modulosStr = if (modulosSeleccionados.isEmpty()) "Base estándar" else modulosSeleccionados.joinToString(" • ")
        val comprobanteNormalizado = if (tipoComprobante.equals("Factura", ignoreCase = true)) "Factura" else "Boleta"
        val docFiscalLimpio = documentoFiscal.trim().ifBlank {
            if (comprobanteNormalizado == "Factura") "RUC 20600000001" else "DNI 00000000"
        }

        repository.registrarCotizacion(
            cliente = cliLimpio,
            correo = mailLimpio,
            tipoSolucion = tipoSolucion,
            alcance = alcance,
            modulos = modulosStr,
            totalPen = totalPen,
            totalUsd = totalUsd,
            semanas = semanas,
            onGuardadoLocal = { lista ->
                val rutaPdf = emitirComprobantePdfCompra(
                    tipoComprobante = comprobanteNormalizado,
                    documentoFiscal = docFiscalLimpio,
                    cliente = cliLimpio,
                    correo = mailLimpio,
                    detalle = "$tipoSolucion ($alcance) • $modulosStr • $semanas sem.",
                    totalPen = totalPen,
                    totalUsd = totalUsd
                )
                _uiState.update { it.copy(historialCotizaciones = lista) }
                onEstadoCarga(false)
                val msgPdf = if (rutaPdf != null) " PDF generado en: $rutaPdf" else ""
                onResultado(true, "$comprobanteNormalizado registrada para $cliLimpio.$msgPdf", rutaPdf)
            },
            onSincronizadoNube = { lista ->
                _uiState.update { it.copy(historialCotizaciones = lista) }
            },
            onError = { err ->
                onEstadoCarga(false)
                onResultado(false, err, null)
            }
        )
    }

    fun emitirComprobantePdfCompra(
        tipoComprobante: String,
        documentoFiscal: String,
        cliente: String,
        correo: String,
        detalle: String,
        totalPen: Double,
        totalUsd: Double
    ): String? {
        return try {
            val esFactura = tipoComprobante.equals("Factura", ignoreCase = true)
            val serie = if (esFactura) "F001" else "B001"
            val correlativo = (System.currentTimeMillis() % 900000 + 100000).toString()
            val numeroDoc = "$serie-$correlativo"
            val fechaStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())

            val baseImporte = totalPen / 1.18
            val igvImporte = totalPen - baseImporte

            val pdfDocument = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas: Canvas = page.canvas

            val paintTitulo = Paint().apply {
                textSize = 20f
                isFakeBoldText = true
            }
            val paintSubtitulo = Paint().apply {
                textSize = 13f
                isFakeBoldText = true
            }
            val paintTexto = Paint().apply {
                textSize = 12f
            }

            var y = 60f
            canvas.drawText("TECHCORP S.A.C. // COMPROBANTE ELECTRÓNICO", 48f, y, paintTitulo)
            y += 28f
            canvas.drawText("${tipoComprobante.uppercase(Locale.getDefault())} N°: $numeroDoc", 48f, y, paintSubtitulo)
            y += 20f
            canvas.drawText("Fecha de emisión: $fechaStr", 48f, y, paintTexto)
            y += 32f
            canvas.drawText("Cliente: $cliente", 48f, y, paintTexto)
            y += 20f
            canvas.drawText("Documento: $documentoFiscal", 48f, y, paintTexto)
            y += 20f
            canvas.drawText("Correo: $correo", 48f, y, paintTexto)
            y += 32f
            canvas.drawText("Detalle de compra / servicio:", 48f, y, paintSubtitulo)
            y += 20f
            canvas.drawText(detalle.take(85), 48f, y, paintTexto)
            y += 36f
            canvas.drawText("Subtotal (sin IGV): S/. ${"%.2f".format(baseImporte)}", 48f, y, paintTexto)
            y += 20f
            canvas.drawText("IGV (18%): S/. ${"%.2f".format(igvImporte)}", 48f, y, paintTexto)
            y += 24f
            canvas.drawText("TOTAL A PAGAR (PEN): S/. ${"%.2f".format(totalPen)}", 48f, y, paintSubtitulo)
            y += 20f
            canvas.drawText("Referencia USD: $ ${"%.2f".format(totalUsd)}", 48f, y, paintTexto)

            pdfDocument.finishPage(page)

            val carpetaDocs = appContext.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: appContext.filesDir
            if (!carpetaDocs.exists()) carpetaDocs.mkdirs()
            val archivoPdf = File(carpetaDocs, "${tipoComprobante}_${serie}_${correlativo}.pdf")
            FileOutputStream(archivoPdf).use { out ->
                pdfDocument.writeTo(out)
            }
            pdfDocument.close()
            archivoPdf.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    fun crearTicketSoporte(
        asunto: String,
        categoria: String,
        prioridad: String,
        descripcion: String,
        onErrorCampos: (errAsunto: String?, errDesc: String?) -> Unit,
        onEstadoCarga: (Boolean) -> Unit,
        onResultado: (exito: Boolean, msg: String) -> Unit
    ) {
        val estaAutenticado = _uiState.value.sesionIniciada || _uiState.value.usuarioActual != null
        if (!estaAutenticado) {
            navegarA("Soporte")
            return
        }
        if (!refrescarEstadoConexion()) {
            onResultado(false, "Sin conexión a internet: no es posible registrar un nuevo ticket. Solo puedes consultar los ya registrados.")
            return
        }

        val asuLimpio = asunto.trim()
        val descLimpia = descripcion.trim()
        val errAsu = if (asuLimpio.length < 5) "Ingresa un asunto claro (mín. 5 caracteres)." else null
        val errDesc = if (descLimpia.length < 15) "Describe el incidente o solicitud (mín. 15 caracteres)." else null
        onErrorCampos(errAsu, errDesc)
        if (errAsu != null || errDesc != null) return

        onEstadoCarga(true)
        repository.registrarTicketSoporte(
            asunto = asuLimpio,
            categoria = categoria,
            prioridad = prioridad,
            descripcion = descLimpia,
            onGuardadoLocal = { lista ->
                _uiState.update { it.copy(historialTickets = lista) }
                onEstadoCarga(false)
                onResultado(true, "Ticket #$prioridad registrado en Cloud Firestore y SQLite.")
            },
            onSincronizadoNube = { lista ->
                _uiState.update { it.copy(historialTickets = lista) }
            },
            onError = { err ->
                onEstadoCarga(false)
                onResultado(false, err)
            }
        )
    }

    override fun onCleared() {
        detenerListenersAutenticados()
        try {
            repository.cerrarDbLocal()
        } catch (_: Exception) {
        }
        super.onCleared()
    }
}
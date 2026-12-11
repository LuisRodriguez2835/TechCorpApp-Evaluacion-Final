package com.example.techcorpapp.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.example.techcorpapp.ServicioActivoItem
import com.example.techcorpapp.ServiciosActivosManager
import com.example.techcorpapp.ValoracionAppItem
import com.google.firebase.Timestamp
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.ktx.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.ktx.Firebase
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val MAX_SESIONES_ACTIVAS = 3

data class PerfilUsuarioData(
    val uid: String = "",
    val nombre: String = "",
    val usuario: String = "",
    val correo: String = "",
    val fotoBase64: String = ""
)

data class RegistroSalarioItem(
    val id: String = "",
    val trabajador: String = "",
    val cargo: String = "",
    val sueldoBase: Double = 0.0,
    val descuentoPorcentaje: Double = 0.0,
    val salarioNeto: Double = 0.0,
    val sincronizado: Boolean = true
)

data class RegistroContactoItem(
    val id: String = "",
    val uid: String = "",
    val nombre: String = "",
    val correo: String = "",
    val servicio: String = "",
    val mensaje: String = "",
    val fotoBase64: String = ""
)

data class RegistroCotizacionItem(
    val id: String = "",
    val uid: String = "",
    val cliente: String = "",
    val correo: String = "",
    val tipoSolucion: String = "",
    val alcance: String = "",
    val modulos: String = "",
    val totalPen: Double = 0.0,
    val totalUsd: Double = 0.0,
    val semanas: Int = 4,
    val estado: String = "En evaluación",
    val sincronizado: Boolean = true
)

data class RegistroTicketItem(
    val id: String = "",
    val uid: String = "",
    val asunto: String = "",
    val categoria: String = "",
    val prioridad: String = "",
    val descripcion: String = "",
    val estado: String = "Abierto",
    val sincronizado: Boolean = true
)

class TechCorpRepository(
    context: Context? = null,
    private val auth: FirebaseAuth = Firebase.auth,
    private val db: FirebaseFirestore = Firebase.firestore,
    private val remoteDataSource: TechCorpRemoteDataSource = TechCorpRemoteDataSource()
) {
    private val appContext: Context? = context?.applicationContext
    private val prefs = appContext?.getSharedPreferences("techcorp_session_prefs", Context.MODE_PRIVATE)
    private val localDb: TechCorpLocalDbHelper? = appContext?.let {
        TechCorpLocalDbHelper(it)
    }

    private val fotosPorUidCache = mutableMapOf<String, String>()
    private val fotosPorCorreoCache = mutableMapOf<String, String>()
    private val fotosPorComentarioIdCache = mutableMapOf<String, String>()

    fun hayConexionInternet(): Boolean {
        val ctx = appContext ?: return true
        return try {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val redActiva = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(redActiva) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (_: Exception) {
            false
        }
    }

    private fun hashPassword(password: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(password.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun guardarSesionLocalActiva(uid: String, correo: String) {
        prefs?.edit()
            ?.putString("sesion_uid", uid)
            ?.putString("sesion_correo", correo)
            ?.apply()
    }

    private fun limpiarSesionLocalActiva() {
        prefs?.edit()
            ?.remove("sesion_uid")
            ?.remove("sesion_correo")
            ?.apply()
    }

    private fun obtenerIdSesionDispositivo(): String {
        val existente = prefs?.getString("device_session_id", null)
        if (!existente.isNullOrBlank()) return existente
        val nuevo = "dev_${UUID.randomUUID()}"
        prefs?.edit()?.putString("device_session_id", nuevo)?.apply()
        return nuevo
    }

    fun registrarYLimitarSesionesActivas(uid: String, maxSesiones: Int = MAX_SESIONES_ACTIVAS) {
        if (uid.isBlank() || uid.startsWith("offline_") || !hayConexionInternet()) return
        val sessionId = obtenerIdSesionDispositivo()
        val sesionesRef = db.collection("usuarios").document(uid).collection("sesiones")
        val ahoraMs = System.currentTimeMillis()

        val datosSesion = hashMapOf(
            "sessionId" to sessionId,
            "uid" to uid,
            "modelo" to "${Build.MANUFACTURER} ${Build.MODEL}",
            "lastActiveAtMillis" to ahoraMs,
            "actualizadoEn" to Timestamp.now()
        )

        sesionesRef.document(sessionId)
            .set(datosSesion)
            .addOnSuccessListener {
                sesionesRef.get().addOnSuccessListener { snapshot ->
                    if (snapshot == null) return@addOnSuccessListener
                    val ordenadas = snapshot.documents.sortedByDescending { doc ->
                        doc.getLong("lastActiveAtMillis") ?: 0L
                    }
                    if (ordenadas.size > maxSesiones) {
                        ordenadas.drop(maxSesiones).forEach { docExcedente ->
                            docExcedente.reference.delete()
                        }
                    }
                }
            }
    }

    fun eliminarSesionActualEnNube(uid: String) {
        if (uid.isBlank() || uid.startsWith("offline_") || !hayConexionInternet()) return
        val sessionId = obtenerIdSesionDispositivo()
        try {
            db.collection("usuarios").document(uid)
                .collection("sesiones").document(sessionId)
                .delete()
        } catch (_: Exception) {
        }
    }

    fun obtenerUidActivo(): String {
        return auth.currentUser?.uid
            ?: prefs?.getString("sesion_uid", null).orEmpty()
    }

    fun obtenerCorreoActivo(): String? {
        return auth.currentUser?.email
            ?: prefs?.getString("sesion_correo", null)
    }

    fun tieneSesionLocalActiva(): Boolean {
        return auth.currentUser != null || !prefs?.getString("sesion_uid", null).isNullOrBlank()
    }

    fun cerrarDbLocal() {
        try {
            localDb?.close()
        } catch (_: Exception) {
        }
    }

    suspend fun consultarTipoCambioUsd(): ApiResult<Double> = remoteDataSource.obtenerTasaUsdDesdePen()

    fun obtenerUsuarioActual(): FirebaseUser? = auth.currentUser

    fun cerrarSesion() {
        val uidActual = obtenerUidActivo()
        eliminarSesionActualEnNube(uidActual)
        auth.signOut()
        limpiarSesionLocalActiva()
    }

    private fun registrarFotoUsuarioEnCache(uid: String, correo: String, fotoBase64: String) {
        if (fotoBase64.isNotBlank()) {
            if (uid.isNotBlank()) fotosPorUidCache[uid] = fotoBase64
            if (correo.isNotBlank()) fotosPorCorreoCache[correo.trim().lowercase()] = fotoBase64
        }
    }

    private fun resolverFotoAutorActual(
        uid: String,
        correo: String,
        fotoRespaldoComentario: String = ""
    ): String {
        if (uid.isNotBlank()) {
            fotosPorUidCache[uid]?.takeIf { it.isNotBlank() }?.let { return it }
            localDb?.obtenerUsuarioOfflinePorUid(uid)?.fotoBase64?.takeIf { it.isNotBlank() }?.let {
                fotosPorUidCache[uid] = it
                return it
            }
        }
        if (correo.isNotBlank()) {
            val claveCorreo = correo.trim().lowercase()
            fotosPorCorreoCache[claveCorreo]?.takeIf { it.isNotBlank() }?.let { return it }
            localDb?.obtenerUsuarioOfflinePorCorreo(correo)?.fotoBase64?.takeIf { it.isNotBlank() }?.let {
                fotosPorCorreoCache[claveCorreo] = it
                return it
            }
        }
        return fotoRespaldoComentario
    }

    fun cargarFotosUsuariosParaComentarios(
        comentarios: List<RegistroContactoItem>,
        onActualizado: (List<RegistroContactoItem>) -> Unit
    ) {
        if (!hayConexionInternet() || comentarios.isEmpty()) return

        val uidsPendientes = comentarios
            .map { it.uid.trim() }
            .filter {
                it.isNotBlank() &&
                        !it.startsWith("offline_") &&
                        it != "invitado" &&
                        !fotosPorUidCache.containsKey(it)
            }
            .distinct()

        uidsPendientes.forEach { uidDoc ->
            db.collection("usuarios").document(uidDoc)
                .get()
                .addOnSuccessListener { doc ->
                    if (doc != null && doc.exists()) {
                        val foto = doc.getString("fotoBase64").orEmpty()
                        val correo = doc.getString("correo").orEmpty()
                        fotosPorUidCache[uidDoc] = foto
                        if (correo.isNotBlank() && foto.isNotBlank()) {
                            fotosPorCorreoCache[correo.trim().lowercase()] = foto
                        }
                        val actualizada = comentarios.map { item ->
                            val fotoResuelta = if (item.uid == uidDoc) {
                                foto.ifBlank { item.fotoBase64 }
                            } else {
                                resolverFotoAutorActual(item.uid, item.correo, item.fotoBase64)
                            }
                            item.copy(fotoBase64 = fotoResuelta)
                        }
                        onActualizado(actualizada)
                    }
                }
        }
    }

    private fun perfilFallback(uid: String, correoFallback: String): PerfilUsuarioData {
        val offline = localDb?.obtenerUsuarioOfflinePorCorreo(correoFallback)
            ?: localDb?.obtenerUsuarioOfflinePorUid(uid)
        if (offline != null) {
            registrarFotoUsuarioEnCache(offline.uid, offline.correo, offline.fotoBase64)
            return PerfilUsuarioData(
                uid = offline.uid.ifBlank { uid },
                nombre = offline.nombre,
                usuario = offline.usuario,
                correo = offline.correo,
                fotoBase64 = offline.fotoBase64
            )
        }
        val alias = correoFallback.substringBefore("@").ifBlank { "Usuario" }
        return PerfilUsuarioData(
            uid = uid,
            nombre = alias,
            usuario = alias,
            correo = correoFallback,
            fotoBase64 = ""
        )
    }

    private fun esErrorDeRed(exception: Exception?): Boolean {
        if (exception == null) return false
        val msg = (exception.message.orEmpty() + " " + exception.cause?.message.orEmpty()).lowercase()
        return msg.contains("network") ||
                msg.contains("unable to resolve host") ||
                msg.contains("timeout") ||
                msg.contains("unreachable") ||
                msg.contains("unavailable") ||
                exception is java.net.UnknownHostException ||
                exception is java.net.SocketTimeoutException ||
                exception is java.io.IOException
    }

    private fun formatearErrorFirebase(exception: Exception?, codigoFallback: Int, contexto: String): String {
        if (exception is FirebaseFirestoreException) {
            return when (exception.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                    ApiErrorMapper.mensajePorCodigoHttp(403, "Permisos insuficientes en Firestore ($contexto)")
                FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                    ApiErrorMapper.mensajePorCodigoHttp(401, "Sesión requerida ($contexto)")
                FirebaseFirestoreException.Code.NOT_FOUND ->
                    ApiErrorMapper.mensajePorCodigoHttp(404, "Registro no encontrado ($contexto)")
                FirebaseFirestoreException.Code.UNAVAILABLE ->
                    ApiErrorMapper.mensajePorCodigoHttp(503, "Servicio no disponible ($contexto)")
                else -> exception.localizedMessage ?: ApiErrorMapper.mensajePorCodigoHttp(codigoFallback, contexto)
            }
        }
        if (exception is FirebaseAuthException) {
            return when (exception.errorCode) {
                "ERROR_INVALID_EMAIL" ->
                    ApiErrorMapper.mensajePorCodigoHttp(400, "Formato de correo inválido")
                "ERROR_USER_NOT_FOUND" ->
                    ApiErrorMapper.mensajePorCodigoHttp(404, "Correo no registrado en el sistema")
                "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL" ->
                    ApiErrorMapper.mensajePorCodigoHttp(401, "Credenciales incorrectas")
                "ERROR_EMAIL_ALREADY_IN_USE" ->
                    ApiErrorMapper.mensajePorCodigoHttp(409, "El correo ya se encuentra registrado")
                "ERROR_TOO_MANY_REQUESTS" ->
                    ApiErrorMapper.mensajePorCodigoHttp(429, "Demasiados intentos; espera unos minutos")
                else -> exception.localizedMessage ?: ApiErrorMapper.mensajePorCodigoHttp(codigoFallback, contexto)
            }
        }
        return exception?.localizedMessage ?: ApiErrorMapper.mensajePorCodigoHttp(codigoFallback, contexto)
    }

    fun enviarCorreoRecuperacion(
        correo: String,
        onExito: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (!hayConexionInternet()) {
            onError("No es posible enviar el enlace de restablecimiento sin conexión a Internet.")
            return
        }

        val correoLimpio = correo.trim()
        val existeLocal = try {
            localDb?.obtenerUsuarioOfflinePorCorreo(correoLimpio) != null
        } catch (_: Exception) {
            false
        }

        val enviarEnlaceAuth: () -> Unit = {
            auth.sendPasswordResetEmail(correoLimpio)
                .addOnSuccessListener { onExito() }
                .addOnFailureListener { e ->
                    onError(formatearErrorFirebase(e, 400, "Envío de enlace de recuperación"))
                }
        }

        db.collection("usuarios")
            .whereEqualTo("correo", correoLimpio)
            .limit(1)
            .get()
            .addOnSuccessListener { snapshot ->
                val existeEnFirestore = snapshot != null && !snapshot.isEmpty
                if (existeEnFirestore || existeLocal) {
                    enviarEnlaceAuth()
                } else {
                    onError(
                        "No es posible restablecer la contraseña: no existen datos de cuenta registrados con este correo en TechCorpApp."
                    )
                }
            }
            .addOnFailureListener { e ->
                if (esErrorDeRed(e)) {
                    onError("No es posible enviar el enlace de restablecimiento sin conexión a Internet.")
                } else if (existeLocal) {
                    enviarEnlaceAuth()
                } else {
                    onError(
                        "No es posible restablecer la contraseña: no existen datos de cuenta registrados con este correo en TechCorpApp."
                    )
                }
            }
    }

    fun obtenerPerfilUsuario(
        uid: String,
        correoFallback: String,
        onResultado: (PerfilUsuarioData) -> Unit
    ) {
        val local = perfilFallback(uid, correoFallback)
        if (uid.isBlank() || uid.startsWith("offline_") || !hayConexionInternet()) {
            onResultado(local)
            return
        }
        onResultado(local)
        db.collection("usuarios").document(uid)
            .get()
            .addOnSuccessListener { doc ->
                if (doc != null && doc.exists()) {
                    val correoDoc = doc.getString("correo") ?: correoFallback
                    val nombreDoc = doc.getString("nombre") ?: correoDoc.substringBefore("@")
                    val usuarioDoc = doc.getString("usuario") ?: correoDoc.substringBefore("@")
                    val fotoDoc = doc.getString("fotoBase64") ?: ""
                    registrarFotoUsuarioEnCache(uid, correoDoc, fotoDoc)
                    val existente = localDb?.obtenerUsuarioOfflinePorCorreo(correoDoc)
                    localDb?.guardarUsuarioOffline(
                        uid = uid,
                        nombre = nombreDoc,
                        usuario = usuarioDoc,
                        correo = correoDoc,
                        passwordHash = existente?.passwordHash.orEmpty(),
                        fotoBase64 = fotoDoc,
                        sincronizado = true
                    )
                    onResultado(
                        PerfilUsuarioData(
                            uid = uid,
                            nombre = nombreDoc,
                            usuario = usuarioDoc,
                            correo = correoDoc,
                            fotoBase64 = fotoDoc
                        )
                    )
                }
            }
    }

    fun observarPerfilUsuario(
        uid: String,
        correoFallback: String,
        onCambio: (PerfilUsuarioData) -> Unit
    ): ListenerRegistration? {
        val uidEfectivo = uid.ifBlank { obtenerUidActivo() }
        if (uidEfectivo.isBlank() || uidEfectivo.startsWith("offline_")) return null

        return db.collection("usuarios").document(uidEfectivo)
            .addSnapshotListener { doc, error ->
                if (error != null || doc == null || !doc.exists()) return@addSnapshotListener
                val correoDoc = doc.getString("correo") ?: correoFallback
                val nombreDoc = doc.getString("nombre") ?: correoDoc.substringBefore("@")
                val usuarioDoc = doc.getString("usuario") ?: correoDoc.substringBefore("@")
                val fotoDoc = doc.getString("fotoBase64") ?: ""
                registrarFotoUsuarioEnCache(uidEfectivo, correoDoc, fotoDoc)

                val existente = localDb?.obtenerUsuarioOfflinePorCorreo(correoDoc)
                    ?: localDb?.obtenerUsuarioOfflinePorUid(uidEfectivo)
                localDb?.guardarUsuarioOffline(
                    uid = uidEfectivo,
                    nombre = nombreDoc,
                    usuario = usuarioDoc,
                    correo = correoDoc,
                    passwordHash = existente?.passwordHash.orEmpty(),
                    fotoBase64 = fotoDoc,
                    sincronizado = true
                )

                onCambio(
                    PerfilUsuarioData(
                        uid = uidEfectivo,
                        nombre = nombreDoc,
                        usuario = usuarioDoc,
                        correo = correoDoc,
                        fotoBase64 = fotoDoc
                    )
                )
            }
    }

    fun iniciarSesion(
        correo: String,
        password: String,
        onExito: (PerfilUsuarioData) -> Unit,
        onError: (String) -> Unit
    ) {
        val emailLimpio = correo.trim()
        val passHash = hashPassword(password)
        val localUser = localDb?.obtenerUsuarioOfflinePorCorreo(emailLimpio)

        if (!hayConexionInternet()) {
            if (localUser != null && localUser.passwordHash == passHash) {
                val uidEfectivo = localUser.uid.ifBlank { "offline_${UUID.randomUUID()}" }
                registrarFotoUsuarioEnCache(uidEfectivo, localUser.correo, localUser.fotoBase64)
                guardarSesionLocalActiva(uidEfectivo, localUser.correo)
                onExito(
                    PerfilUsuarioData(
                        uid = uidEfectivo,
                        nombre = localUser.nombre,
                        usuario = localUser.usuario,
                        correo = localUser.correo,
                        fotoBase64 = localUser.fotoBase64
                    )
                )
            } else {
                onError("Sin conexión a internet: solo puedes iniciar sesión con cuentas ya registradas en este dispositivo.")
            }
            return
        }

        auth.signInWithEmailAndPassword(emailLimpio, password)
            .addOnSuccessListener { result ->
                val user = result.user
                val uid = user?.uid.orEmpty()
                val emailReal = user?.email ?: emailLimpio
                guardarSesionLocalActiva(uid, emailReal)
                registrarYLimitarSesionesActivas(uid)
                obtenerPerfilUsuario(uid, emailReal) { perfil ->
                    registrarFotoUsuarioEnCache(uid, emailReal, perfil.fotoBase64)
                    localDb?.guardarUsuarioOffline(
                        uid = uid,
                        nombre = perfil.nombre,
                        usuario = perfil.usuario,
                        correo = emailReal,
                        passwordHash = passHash,
                        fotoBase64 = perfil.fotoBase64,
                        sincronizado = true
                    )
                    sincronizarTodoOffline()
                    onExito(perfil)
                }
            }
            .addOnFailureListener { e ->
                if (esErrorDeRed(e) && localUser != null && localUser.passwordHash == passHash) {
                    val uidEfectivo = localUser.uid.ifBlank { "offline_${UUID.randomUUID()}" }
                    registrarFotoUsuarioEnCache(uidEfectivo, localUser.correo, localUser.fotoBase64)
                    guardarSesionLocalActiva(uidEfectivo, localUser.correo)
                    onExito(
                        PerfilUsuarioData(
                            uid = uidEfectivo,
                            nombre = localUser.nombre,
                            usuario = localUser.usuario,
                            correo = localUser.correo,
                            fotoBase64 = localUser.fotoBase64
                        )
                    )
                } else {
                    onError(formatearErrorFirebase(e, 401, "Inicio de sesión"))
                }
            }
    }

    fun registrarUsuario(
        nombre: String,
        usuario: String,
        correo: String,
        password: String,
        fotoBase64: String,
        onExito: (PerfilUsuarioData) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!hayConexionInternet()) {
            onError("Sin conexión a internet: no es posible registrar una cuenta nueva. Conéctate a internet para crear un usuario.")
            return
        }

        val emailLimpio = correo.trim()
        val passHash = hashPassword(password)

        auth.createUserWithEmailAndPassword(emailLimpio, password)
            .addOnSuccessListener { result ->
                val user = result.user
                val uid = user?.uid.orEmpty()
                val perfilData = PerfilUsuarioData(
                    uid = uid,
                    nombre = nombre,
                    usuario = usuario,
                    correo = emailLimpio,
                    fotoBase64 = fotoBase64
                )
                if (uid.isEmpty()) {
                    onExito(perfilData)
                    return@addOnSuccessListener
                }
                registrarFotoUsuarioEnCache(uid, emailLimpio, fotoBase64)
                guardarSesionLocalActiva(uid, emailLimpio)
                registrarYLimitarSesionesActivas(uid)
                localDb?.guardarUsuarioOffline(
                    uid = uid,
                    nombre = nombre,
                    usuario = usuario,
                    correo = emailLimpio,
                    passwordHash = passHash,
                    fotoBase64 = fotoBase64,
                    sincronizado = false
                )
                val docMap = hashMapOf(
                    "uid" to uid,
                    "nombre" to nombre,
                    "usuario" to usuario,
                    "correo" to emailLimpio,
                    "fotoBase64" to fotoBase64,
                    "rol" to "Ingeniero / Colaborador",
                    "empresa" to "TechCorp S.A.C.",
                    "fechaRegistro" to Timestamp.now()
                )
                db.collection("usuarios").document(uid)
                    .set(docMap)
                    .addOnCompleteListener { task ->
                        if (task.isSuccessful) {
                            localDb?.marcarUsuarioSincronizado(emailLimpio, uid)
                        }
                        onExito(perfilData)
                    }
            }
            .addOnFailureListener { e ->
                if (esErrorDeRed(e)) {
                    onError("Sin conexión a internet: no es posible registrar una cuenta nueva.")
                } else {
                    onError(formatearErrorFirebase(e, 409, "Registro de usuario"))
                }
            }
    }

    private fun actualizarCampoUsuario(
        uid: String,
        campo: String,
        valor: String,
        contextoError: String,
        onExito: () -> Unit,
        onError: (String) -> Unit
    ) {
        val uidEfectivo = uid.ifBlank { obtenerUidActivo() }
        if (uidEfectivo.isBlank()) {
            onError(ApiErrorMapper.mensajePorCodigoHttp(401, "Sesión no activa"))
            return
        }
        val actualLocal = localDb?.obtenerUsuarioOfflinePorUid(uidEfectivo)
        if (actualLocal != null) {
            localDb?.guardarUsuarioOffline(
                uid = actualLocal.uid,
                nombre = if (campo == "nombre") valor else actualLocal.nombre,
                usuario = if (campo == "usuario") valor else actualLocal.usuario,
                correo = actualLocal.correo,
                passwordHash = actualLocal.passwordHash,
                fotoBase64 = if (campo == "fotoBase64") valor else actualLocal.fotoBase64,
                sincronizado = false
            )
        }
        if (campo == "fotoBase64") {
            fotosPorUidCache[uidEfectivo] = valor
            actualLocal?.correo?.takeIf { it.isNotBlank() }?.let {
                fotosPorCorreoCache[it.trim().lowercase()] = valor
            }
        }
        if (uidEfectivo.startsWith("offline_") || !hayConexionInternet()) {
            onExito()
            return
        }
        db.collection("usuarios").document(uidEfectivo)
            .update(campo, valor)
            .addOnSuccessListener {
                actualLocal?.let { localDb?.marcarUsuarioSincronizado(it.correo, uidEfectivo) }
                onExito()
            }
            .addOnFailureListener { e ->
                if (esErrorDeRed(e) && actualLocal != null) {
                    onExito()
                } else {
                    onError(formatearErrorFirebase(e, 400, contextoError))
                }
            }
    }

    fun actualizarNombreUsuario(
        uid: String,
        nuevoUsuario: String,
        onExito: () -> Unit,
        onError: (String) -> Unit
    ) = actualizarCampoUsuario(uid, "usuario", nuevoUsuario, "Actualizar usuario", onExito, onError)

    fun actualizarFotoPerfilUsuario(
        uid: String,
        fotoBase64: String,
        onExito: () -> Unit,
        onError: (String) -> Unit
    ) = actualizarCampoUsuario(uid, "fotoBase64", fotoBase64, "Actualizar foto", onExito, onError)

    fun actualizarPasswordUsuario(
        passwordActual: String,
        passwordNueva: String,
        onExito: () -> Unit,
        onError: (String) -> Unit
    ) {
        val user = auth.currentUser
        val email = user?.email ?: obtenerCorreoActivo()
        if (email.isNullOrBlank()) {
            onError(ApiErrorMapper.mensajePorCodigoHttp(401, "Usuario no autenticado"))
            return
        }

        if (user == null || !hayConexionInternet()) {
            val local = localDb?.obtenerUsuarioOfflinePorCorreo(email)
            if (local != null && local.passwordHash == hashPassword(passwordActual)) {
                localDb?.guardarUsuarioOffline(
                    uid = local.uid,
                    nombre = local.nombre,
                    usuario = local.usuario,
                    correo = local.correo,
                    passwordHash = hashPassword(passwordNueva),
                    fotoBase64 = local.fotoBase64,
                    sincronizado = false
                )
                onExito()
            } else {
                onError(ApiErrorMapper.mensajePorCodigoHttp(401, "Contraseña actual incorrecta"))
            }
            return
        }

        val credential = EmailAuthProvider.getCredential(email, passwordActual)
        user.reauthenticate(credential)
            .addOnSuccessListener {
                user.updatePassword(passwordNueva)
                    .addOnSuccessListener {
                        val local = localDb?.obtenerUsuarioOfflinePorCorreo(email)
                        if (local != null) {
                            localDb?.guardarUsuarioOffline(
                                uid = local.uid,
                                nombre = local.nombre,
                                usuario = local.usuario,
                                correo = local.correo,
                                passwordHash = hashPassword(passwordNueva),
                                fotoBase64 = local.fotoBase64,
                                sincronizado = true
                            )
                        }
                        onExito()
                    }
                    .addOnFailureListener { e ->
                        onError(formatearErrorFirebase(e, 400, "Actualizar contraseña"))
                    }
            }
            .addOnFailureListener { e ->
                onError(formatearErrorFirebase(e, 401, "Reautenticación de contraseña actual"))
            }
    }

    fun eliminarCuentaUsuario(
        passwordActual: String,
        onExito: () -> Unit,
        onError: (String) -> Unit
    ) {
        val passLimpia = passwordActual.trim()
        if (passLimpia.isEmpty()) {
            onError(ApiErrorMapper.mensajePorCodigoHttp(401, "Ingresa tu contraseña actual para confirmar"))
            return
        }

        val user = auth.currentUser
        val emailActivo = user?.email ?: obtenerCorreoActivo().orEmpty()
        val uidActivo = user?.uid ?: obtenerUidActivo()

        val limpiarLocalYFinalizar: () -> Unit = {
            if (uidActivo.isNotBlank()) {
                localDb?.eliminarUsuarioOfflinePorUid(uidActivo)
                fotosPorUidCache.remove(uidActivo)
            }
            if (emailActivo.isNotBlank()) {
                localDb?.eliminarUsuarioOfflinePorCorreo(emailActivo)
                fotosPorCorreoCache.remove(emailActivo.trim().lowercase())
            }
            auth.signOut()
            limpiarSesionLocalActiva()
            onExito()
        }

        if (user == null || !hayConexionInternet()) {
            val local = if (emailActivo.isNotBlank()) {
                localDb?.obtenerUsuarioOfflinePorCorreo(emailActivo)
            } else {
                localDb?.obtenerUsuarioOfflinePorUid(uidActivo)
            }
            if (local != null && local.passwordHash == hashPassword(passLimpia)) {
                if (uidActivo.isNotBlank() && !uidActivo.startsWith("offline_") && hayConexionInternet()) {
                    db.collection("usuarios").document(uidActivo).delete()
                }
                limpiarLocalYFinalizar()
            } else {
                onError(ApiErrorMapper.mensajePorCodigoHttp(401, "Contraseña actual incorrecta"))
            }
            return
        }

        val correoAuth = user.email
        if (correoAuth.isNullOrBlank()) {
            onError(ApiErrorMapper.mensajePorCodigoHttp(400, "No se pudo verificar el correo de la cuenta"))
            return
        }

        val credential = EmailAuthProvider.getCredential(correoAuth, passLimpia)
        user.reauthenticate(credential)
            .addOnSuccessListener {
                val uid = user.uid
                val borrarAuth: () -> Unit = {
                    user.delete()
                        .addOnSuccessListener { limpiarLocalYFinalizar() }
                        .addOnFailureListener { e ->
                            onError(formatearErrorFirebase(e, 400, "Eliminar cuenta en autenticación"))
                        }
                }
                db.collection("usuarios").document(uid).delete()
                    .addOnCompleteListener { borrarAuth() }
            }
            .addOnFailureListener { e ->
                if (esErrorDeRed(e)) {
                    val local = localDb?.obtenerUsuarioOfflinePorCorreo(correoAuth)
                    if (local != null && local.passwordHash == hashPassword(passLimpia)) {
                        limpiarLocalYFinalizar()
                    } else {
                        onError("Sin conexión: verifica tu contraseña actual guardada en este equipo.")
                    }
                } else {
                    onError(formatearErrorFirebase(e, 401, "Verificación de contraseña para eliminar cuenta"))
                }
            }
    }

    // ==================== SERVICIOS ACTIVOS / ANULADOS & VALORACIONES ====================

    fun guardarServicioEnNube(item: ServicioActivoItem) {
        val uidEfectivo = item.uid.ifBlank { obtenerUidActivo() }
        if (uidEfectivo.isBlank() || uidEfectivo.startsWith("offline_") || !hayConexionInternet()) return
        val doc = mapOf(
            "id" to item.id,
            "uid" to uidEfectivo,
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
            db.collection("usuarios").document(uidEfectivo)
                .collection("servicios").document(item.id)
                .set(doc)
        } catch (_: Exception) {
        }
    }

    fun observarServiciosUsuario(
        context: Context,
        uid: String,
        onCambio: (List<ServicioActivoItem>) -> Unit
    ): ListenerRegistration? {
        val uidEfectivo = uid.ifBlank { obtenerUidActivo() }
        if (uidEfectivo.isBlank() || uidEfectivo.startsWith("offline_")) return null

        return db.collection("usuarios").document(uidEfectivo)
            .collection("servicios")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    onCambio(ServiciosActivosManager.cargarTodos(context))
                    return@addSnapshotListener
                }
                val remotos = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id")?.ifBlank { null } ?: doc.id
                    val inicio = doc.getLong("inicioMillis") ?: 0L
                    if (inicio <= 0L) null
                    else ServicioActivoItem(
                        id = id,
                        uid = doc.getString("uid") ?: uidEfectivo,
                        tipoComprobante = doc.getString("tipoComprobante") ?: "Boleta",
                        documentoFiscal = doc.getString("documentoFiscal") ?: "",
                        cliente = doc.getString("cliente") ?: "",
                        correo = doc.getString("correo") ?: "",
                        direccion = doc.getString("direccion") ?: "",
                        servicio = doc.getString("servicio") ?: "",
                        totalPen = doc.getDouble("totalPen") ?: 0.0,
                        inicioMillis = inicio,
                        finMillis = doc.getLong("finMillis") ?: (inicio + TimeUnit.DAYS.toMillis(1)),
                        finVentanaEdicionMillis = doc.getLong("finVentanaEdicionMillis") ?: (inicio + 3600000L),
                        anulado = doc.getBoolean("anulado") ?: false,
                        anuladoEnMillis = doc.getLong("anuladoEnMillis") ?: 0L,
                        motivoAnulacion = doc.getString("motivoAnulacion") ?: "",
                        rutaPdf = doc.getString("rutaPdf")?.takeIf { it.isNotBlank() },
                        alertaVencidaMostrada = doc.getBoolean("alertaVencidaMostrada") ?: false
                    )
                }
                val localesOtrosUsuarios = ServiciosActivosManager.cargarTodos(context).filter { it.uid != uidEfectivo }
                val combinados = (remotos + localesOtrosUsuarios).sortedByDescending { it.inicioMillis }
                ServiciosActivosManager.reemplazarListaYPurgar(context, combinados)
                onCambio(ServiciosActivosManager.cargarTodos(context))
            }
    }

    fun observarValoracionesGlobales(
        context: Context,
        onCambio: (List<ValoracionAppItem>) -> Unit
    ): ListenerRegistration {
        return db.collection("valoraciones_app")
            .orderBy("timestampMillis", Query.Direction.DESCENDING)
            .limit(30)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    onCambio(ServiciosActivosManager.cargarValoraciones(context))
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
                    ServiciosActivosManager.reemplazarValoraciones(context, remotos)
                }
                onCambio(ServiciosActivosManager.cargarValoraciones(context))
            }
    }

    // ==================== CRUD CONTACTOS / COMENTARIOS ====================

    fun obtenerContactosLocales(): List<RegistroContactoItem> {
        return try {
            (localDb?.obtenerContactosLocales() ?: emptyList()).map { item ->
                val respaldo = fotosPorComentarioIdCache[item.id] ?: item.fotoBase64
                item.copy(fotoBase64 = resolverFotoAutorActual(item.uid, item.correo, respaldo))
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun enviarContacto(
        nombre: String,
        correo: String,
        telefono: String,
        servicio: String,
        mensaje: String,
        fotoBase64: String = "",
        onExito: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (!hayConexionInternet()) {
            onError("Sin conexión a internet: no es posible registrar un nuevo comentario. Solo puedes consultar los ya registrados.")
            return
        }

        val uidActual = obtenerUidActivo().ifBlank { "invitado" }
        val fotoActual = resolverFotoAutorActual(uidActual, correo, fotoBase64)
        registrarFotoUsuarioEnCache(uidActual, correo, fotoActual)
        val idUnico = UUID.randomUUID().toString()
        if (fotoActual.isNotBlank()) {
            fotosPorComentarioIdCache[idUnico] = fotoActual
        }

        localDb?.guardarOActualizarContactoLocal(
            id = idUnico,
            uid = uidActual,
            nombre = nombre,
            correo = correo,
            telefono = telefono,
            servicio = servicio,
            mensaje = mensaje,
            estado = "Pendiente",
            sincronizado = false,
            eliminado = false
        )

        val datos = hashMapOf(
            "id" to idUnico,
            "nombre" to nombre,
            "correo" to correo,
            "telefono" to telefono,
            "servicio" to servicio,
            "mensaje" to mensaje,
            "fotoBase64" to fotoActual,
            "estado" to "Pendiente",
            "uid" to uidActual,
            "fecha" to Timestamp.now()
        )
        db.collection("contactos").document(idUnico)
            .set(datos)
            .addOnSuccessListener {
                localDb?.marcarContactoSincronizado(idUnico)
                onExito()
            }
            .addOnFailureListener { e ->
                if (esErrorDeRed(e)) {
                    onError("Sin conexión a internet: no es posible registrar un nuevo comentario.")
                } else {
                    onError(formatearErrorFirebase(e, 503, "Guardar contacto"))
                }
            }
    }

    fun actualizarContactoPropio(
        id: String,
        uidAutor: String,
        nuevoServicio: String,
        nuevoMensaje: String,
        onExito: () -> Unit,
        onError: (String) -> Unit
    ) {
        val uidActual = obtenerUidActivo()
        if (uidActual.isBlank() || uidActual != uidAutor) {
            onError(ApiErrorMapper.mensajePorCodigoHttp(403, "Solo puedes editar tus propios comentarios"))
            return
        }

        val actual = obtenerContactosLocales().find { it.id == id }
        localDb?.guardarOActualizarContactoLocal(
            id = id,
            uid = uidAutor,
            nombre = actual?.nombre ?: "Colaborador",
            correo = actual?.correo ?: obtenerCorreoActivo().orEmpty(),
            telefono = "",
            servicio = nuevoServicio,
            mensaje = nuevoMensaje,
            estado = "Actualizado",
            sincronizado = false,
            eliminado = false
        )

        if (!hayConexionInternet()) {
            onExito()
            return
        }

        db.collection("contactos").document(id)
            .update(
                mapOf(
                    "servicio" to nuevoServicio,
                    "mensaje" to nuevoMensaje,
                    "editadoEn" to Timestamp.now()
                )
            )
            .addOnSuccessListener {
                localDb?.marcarContactoSincronizado(id)
                onExito()
            }
            .addOnFailureListener { e ->
                if (esErrorDeRed(e) || localDb != null) {
                    onExito()
                } else {
                    onError(formatearErrorFirebase(e, 400, "Actualizar comentario"))
                }
            }
    }

    fun eliminarContactoPropio(
        id: String,
        uidAutor: String,
        onExito: () -> Unit,
        onError: (String) -> Unit
    ) {
        val uidActual = obtenerUidActivo()
        if (uidActual.isBlank() || uidActual != uidAutor) {
            onError(ApiErrorMapper.mensajePorCodigoHttp(403, "Solo puedes eliminar tus propios comentarios"))
            return
        }

        localDb?.marcarContactoEliminadoLocal(id)
        fotosPorComentarioIdCache.remove(id)

        if (!hayConexionInternet()) {
            onExito()
            return
        }

        db.collection("contactos").document(id)
            .delete()
            .addOnSuccessListener {
                localDb?.eliminarContactoFisicoLocal(id)
                onExito()
            }
            .addOnFailureListener { e ->
                if (esErrorDeRed(e) || localDb != null) {
                    onExito()
                } else {
                    onError(formatearErrorFirebase(e, 400, "Eliminar comentario"))
                }
            }
    }

    fun observarContactosRecientes(
        onCambio: (List<RegistroContactoItem>) -> Unit
    ): ListenerRegistration {
        val locales = obtenerContactosLocales()
        if (locales.isNotEmpty()) {
            onCambio(locales)
            cargarFotosUsuariosParaComentarios(locales, onCambio)
        }

        return db.collection("contactos")
            .orderBy("fecha", Query.Direction.DESCENDING)
            .limit(12)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    val actuales = obtenerContactosLocales()
                    if (actuales.isNotEmpty()) onCambio(actuales)
                    return@addSnapshotListener
                }
                val pendientesIds = localDb?.obtenerContactosPendientesSync()?.map { it.id }.orEmpty().toSet()
                snapshot.documents.forEach { doc ->
                    val id = doc.id
                    val uidDoc = doc.getString("uid") ?: ""
                    val correoDoc = doc.getString("correo") ?: ""
                    val fotoDoc = doc.getString("fotoBase64") ?: ""
                    if (fotoDoc.isNotBlank()) {
                        fotosPorComentarioIdCache[id] = fotoDoc
                        registrarFotoUsuarioEnCache(uidDoc, correoDoc, fotoDoc)
                    }
                    if (id !in pendientesIds) {
                        localDb?.guardarOActualizarContactoLocal(
                            id = id,
                            uid = uidDoc,
                            nombre = doc.getString("nombre") ?: "Cliente",
                            correo = correoDoc,
                            telefono = doc.getString("telefono") ?: "",
                            servicio = doc.getString("servicio") ?: "Consultoría TI",
                            mensaje = doc.getString("mensaje") ?: "",
                            estado = doc.getString("estado") ?: "Sincronizado",
                            sincronizado = true,
                            eliminado = false
                        )
                    }
                }
                val combinados = obtenerContactosLocales().ifEmpty {
                    snapshot.documents.map { doc ->
                        val uidDoc = doc.getString("uid") ?: ""
                        val correoDoc = doc.getString("correo") ?: ""
                        val fotoDoc = doc.getString("fotoBase64") ?: ""
                        RegistroContactoItem(
                            id = doc.id,
                            uid = uidDoc,
                            nombre = doc.getString("nombre") ?: "Cliente",
                            correo = correoDoc,
                            servicio = doc.getString("servicio") ?: "Consultoría TI",
                            mensaje = doc.getString("mensaje") ?: "",
                            fotoBase64 = resolverFotoAutorActual(uidDoc, correoDoc, fotoDoc)
                        )
                    }
                }
                onCambio(combinados)
                cargarFotosUsuariosParaComentarios(combinados, onCambio)
            }
    }

    // ==================== SALARIOS ====================

    fun obtenerSalariosLocales(): List<RegistroSalarioItem> {
        return try {
            localDb?.obtenerSalariosActivos() ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun registrarSalario(
        trabajador: String,
        cargo: String,
        sueldoBase: Double,
        descuentoPorcentaje: Double,
        montoDescuento: Double,
        salarioNeto: Double,
        onGuardadoLocal: (List<RegistroSalarioItem>) -> Unit,
        onSincronizadoNube: (List<RegistroSalarioItem>) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        if (!hayConexionInternet()) {
            onError("Sin conexión a internet: no es posible registrar un nuevo salario.")
            return
        }

        val uidActual = obtenerUidActivo().ifBlank { "anonimo" }
        val idUnico = UUID.randomUUID().toString()
        val item = RegistroSalarioItem(
            id = idUnico,
            trabajador = trabajador,
            cargo = cargo,
            sueldoBase = sueldoBase,
            descuentoPorcentaje = descuentoPorcentaje,
            salarioNeto = salarioNeto,
            sincronizado = false
        )

        val registro = hashMapOf(
            "trabajador" to trabajador,
            "cargo" to cargo,
            "sueldoBase" to sueldoBase,
            "descuentoPorcentaje" to descuentoPorcentaje,
            "montoDescuento" to montoDescuento,
            "salarioNeto" to salarioNeto,
            "uid" to uidActual,
            "fecha" to Timestamp.now()
        )

        db.collection("salarios").document(idUnico)
            .set(registro)
            .addOnSuccessListener {
                localDb?.guardarOActualizarSalario(item.copy(sincronizado = true), montoDescuento, uidActual, sincronizado = true)
                onGuardadoLocal(obtenerSalariosLocales())
                onSincronizadoNube(obtenerSalariosLocales())
            }
            .addOnFailureListener { e ->
                onError(formatearErrorFirebase(e, 503, "Guardar salario"))
            }
    }

    fun sincronizarSalariosPendientes(onTerminado: (List<RegistroSalarioItem>, Int) -> Unit = { _, _ -> }) {
        val dbLocal = localDb ?: run {
            onTerminado(emptyList(), 0)
            return
        }
        val pendientes = try {
            dbLocal.obtenerPendientesSincronizacion()
        } catch (_: Exception) {
            emptyList()
        }
        if (pendientes.isEmpty() || !hayConexionInternet()) {
            onTerminado(obtenerSalariosLocales(), 0)
            return
        }

        val uidActual = obtenerUidActivo().ifBlank { "anonimo" }
        var procesados = 0
        var exitosos = 0

        pendientes.forEach { (item, esEliminado) ->
            if (esEliminado) {
                db.collection("salarios").document(item.id)
                    .delete()
                    .addOnCompleteListener { task ->
                        if (task.isSuccessful) {
                            dbLocal.eliminarFisico(item.id)
                            exitosos++
                        }
                        procesados++
                        if (procesados == pendientes.size) {
                            onTerminado(obtenerSalariosLocales(), exitosos)
                        }
                    }
            } else {
                val montoDescuento = item.sueldoBase * (item.descuentoPorcentaje / 100.0)
                val registro = hashMapOf(
                    "trabajador" to item.trabajador,
                    "cargo" to item.cargo,
                    "sueldoBase" to item.sueldoBase,
                    "descuentoPorcentaje" to item.descuentoPorcentaje,
                    "montoDescuento" to montoDescuento,
                    "salarioNeto" to item.salarioNeto,
                    "uid" to uidActual,
                    "fecha" to Timestamp.now()
                )
                db.collection("salarios").document(item.id)
                    .set(registro)
                    .addOnCompleteListener { task ->
                        if (task.isSuccessful) {
                            dbLocal.marcarComoSincronizado(item.id)
                            exitosos++
                        }
                        procesados++
                        if (procesados == pendientes.size) {
                            onTerminado(obtenerSalariosLocales(), exitosos)
                        }
                    }
            }
        }
    }

    fun sincronizarTodoOffline() {
        if (!hayConexionInternet()) return
        val uidActual = obtenerUidActivo()
        if (uidActual.isNotBlank()) {
            registrarYLimitarSesionesActivas(uidActual)
        }
        sincronizarSalariosPendientes()
        val dbLocal = localDb
        if (dbLocal != null) {
            val contactosPendientes = try {
                dbLocal.obtenerContactosPendientesSync()
            } catch (_: Exception) {
                emptyList()
            }
            contactosPendientes.forEach { rec ->
                if (rec.eliminado) {
                    db.collection("contactos").document(rec.id).delete()
                        .addOnSuccessListener { dbLocal.eliminarContactoFisicoLocal(rec.id) }
                } else {
                    val fotoResuelta = resolverFotoAutorActual(rec.uid, rec.correo, fotosPorComentarioIdCache[rec.id].orEmpty())
                    val payload = hashMapOf(
                        "id" to rec.id,
                        "uid" to rec.uid,
                        "nombre" to rec.nombre,
                        "correo" to rec.correo,
                        "telefono" to rec.telefono,
                        "servicio" to rec.servicio,
                        "mensaje" to rec.mensaje,
                        "fotoBase64" to fotoResuelta,
                        "estado" to rec.estado,
                        "fecha" to Timestamp.now()
                    )
                    db.collection("contactos").document(rec.id).set(payload)
                        .addOnSuccessListener { dbLocal.marcarContactoSincronizado(rec.id) }
                }
            }
        }
        sincronizarCotizacionesYTicketsOffline()
    }

    fun observarUltimosSalarios(
        onCambio: (List<RegistroSalarioItem>) -> Unit
    ): ListenerRegistration {
        val locales = obtenerSalariosLocales()
        if (locales.isNotEmpty()) {
            onCambio(locales)
        }

        return db.collection("salarios")
            .orderBy("fecha", Query.Direction.DESCENDING)
            .limit(12)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    val actuales = obtenerSalariosLocales()
                    if (actuales.isNotEmpty()) onCambio(actuales)
                    return@addSnapshotListener
                }

                val uidActual = obtenerUidActivo().ifBlank { "anonimo" }
                snapshot.documents.forEach { doc ->
                    val id = doc.id
                    if (localDb?.estaPendienteEliminacion(id) != true) {
                        val sueldo = doc.getDouble("sueldoBase") ?: 0.0
                        val desc = doc.getDouble("descuentoPorcentaje") ?: 0.0
                        val neto = doc.getDouble("salarioNeto") ?: 0.0
                        val item = RegistroSalarioItem(
                            id = id,
                            trabajador = doc.getString("trabajador") ?: "Colaborador",
                            cargo = doc.getString("cargo") ?: "Ingeniería TI",
                            sueldoBase = sueldo,
                            descuentoPorcentaje = desc,
                            salarioNeto = neto,
                            sincronizado = true
                        )
                        localDb?.guardarOActualizarSalario(
                            item = item,
                            montoDescuento = sueldo * (desc / 100.0),
                            uid = uidActual,
                            sincronizado = true
                        )
                    }
                }
                val combinados = obtenerSalariosLocales().ifEmpty {
                    snapshot.documents.map { doc ->
                        RegistroSalarioItem(
                            id = doc.id,
                            trabajador = doc.getString("trabajador") ?: "Colaborador",
                            cargo = doc.getString("cargo") ?: "Ingeniería TI",
                            sueldoBase = doc.getDouble("sueldoBase") ?: 0.0,
                            descuentoPorcentaje = doc.getDouble("descuentoPorcentaje") ?: 0.0,
                            salarioNeto = doc.getDouble("salarioNeto") ?: 0.0,
                            sincronizado = true
                        )
                    }
                }
                onCambio(combinados)
            }
    }

    // ==================== COTIZACIONES / COMPRAS ====================

    fun obtenerCotizacionesLocales(): List<RegistroCotizacionItem> {
        return try { localDb?.obtenerCotizacionesLocales() ?: emptyList() } catch (_: Exception) { emptyList() }
    }

    fun registrarCotizacion(
        cliente: String,
        correo: String,
        tipoSolucion: String,
        alcance: String,
        modulos: String,
        totalPen: Double,
        totalUsd: Double,
        semanas: Int,
        onGuardadoLocal: (List<RegistroCotizacionItem>) -> Unit,
        onSincronizadoNube: (List<RegistroCotizacionItem>) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        if (!hayConexionInternet()) {
            onError("Sin conexión a internet: no es posible registrar una nueva compra o cotización.")
            return
        }

        val uidActual = obtenerUidActivo().ifBlank { "invitado" }
        val idUnico = UUID.randomUUID().toString()
        val item = RegistroCotizacionItem(
            id = idUnico,
            uid = uidActual,
            cliente = cliente,
            correo = correo,
            tipoSolucion = tipoSolucion,
            alcance = alcance,
            modulos = modulos,
            totalPen = totalPen,
            totalUsd = totalUsd,
            semanas = semanas,
            estado = "En evaluación",
            sincronizado = true
        )

        val payload = hashMapOf(
            "id" to idUnico,
            "uid" to uidActual,
            "cliente" to cliente,
            "correo" to correo,
            "tipoSolucion" to tipoSolucion,
            "alcance" to alcance,
            "modulos" to modulos,
            "totalPen" to totalPen,
            "totalUsd" to totalUsd,
            "semanas" to semanas,
            "estado" to "En evaluación",
            "fecha" to Timestamp.now()
        )
        db.collection("cotizaciones").document(idUnico)
            .set(payload)
            .addOnSuccessListener {
                localDb?.guardarOActualizarCotizacion(item, sincronizado = true)
                onGuardadoLocal(obtenerCotizacionesLocales())
                onSincronizadoNube(obtenerCotizacionesLocales())
            }
            .addOnFailureListener { e ->
                onError(formatearErrorFirebase(e, 503, "Guardar cotización"))
            }
    }

    fun observarCotizacionesRecientes(onCambio: (List<RegistroCotizacionItem>) -> Unit): ListenerRegistration {
        val locales = obtenerCotizacionesLocales()
        if (locales.isNotEmpty()) onCambio(locales)

        return db.collection("cotizaciones")
            .orderBy("fecha", Query.Direction.DESCENDING)
            .limit(12)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                snapshot.documents.forEach { doc ->
                    val item = RegistroCotizacionItem(
                        id = doc.id,
                        uid = doc.getString("uid") ?: "",
                        cliente = doc.getString("cliente") ?: "Cliente",
                        correo = doc.getString("correo") ?: "",
                        tipoSolucion = doc.getString("tipoSolucion") ?: "Web Corporativa",
                        alcance = doc.getString("alcance") ?: "Profesional",
                        modulos = doc.getString("modulos") ?: "",
                        totalPen = doc.getDouble("totalPen") ?: 0.0,
                        totalUsd = doc.getDouble("totalUsd") ?: 0.0,
                        semanas = (doc.getLong("semanas") ?: 4L).toInt(),
                        estado = doc.getString("estado") ?: "En evaluación",
                        sincronizado = true
                    )
                    localDb?.guardarOActualizarCotizacion(item, sincronizado = true)
                }
                onCambio(obtenerCotizacionesLocales())
            }
    }

    // ==================== TICKETS SOPORTE ====================

    fun obtenerTicketsLocales(): List<RegistroTicketItem> {
        val uidActual = obtenerUidActivo()
        return try { localDb?.obtenerTicketsLocales(uidActual) ?: emptyList() } catch (_: Exception) { emptyList() }
    }

    fun registrarTicketSoporte(
        asunto: String,
        categoria: String,
        prioridad: String,
        descripcion: String,
        onGuardadoLocal: (List<RegistroTicketItem>) -> Unit,
        onSincronizadoNube: (List<RegistroTicketItem>) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        if (!hayConexionInternet()) {
            onError("Sin conexión a internet: no es posible registrar un nuevo ticket.")
            return
        }

        val uidActual = obtenerUidActivo()
        if (uidActual.isBlank()) {
            onError(ApiErrorMapper.mensajePorCodigoHttp(401, "Inicia sesión para crear un ticket"))
            return
        }
        val idUnico = UUID.randomUUID().toString()
        val item = RegistroTicketItem(
            id = idUnico,
            uid = uidActual,
            asunto = asunto,
            categoria = categoria,
            prioridad = prioridad,
            descripcion = descripcion,
            estado = "Abierto",
            sincronizado = true
        )

        val payload = hashMapOf(
            "id" to idUnico,
            "uid" to uidActual,
            "asunto" to asunto,
            "categoria" to categoria,
            "prioridad" to prioridad,
            "descripcion" to descripcion,
            "estado" to "Abierto",
            "fecha" to Timestamp.now()
        )
        db.collection("tickets").document(idUnico)
            .set(payload)
            .addOnSuccessListener {
                localDb?.guardarOActualizarTicket(item, sincronizado = true)
                onGuardadoLocal(obtenerTicketsLocales())
                onSincronizadoNube(obtenerTicketsLocales())
            }
            .addOnFailureListener { e ->
                onError(formatearErrorFirebase(e, 503, "Crear ticket"))
            }
    }

    fun observarTicketsPropios(onCambio: (List<RegistroTicketItem>) -> Unit): ListenerRegistration {
        val locales = obtenerTicketsLocales()
        if (locales.isNotEmpty()) onCambio(locales)
        val uidActual = obtenerUidActivo()

        return db.collection("tickets")
            .whereEqualTo("uid", uidActual)
            .orderBy("fecha", Query.Direction.DESCENDING)
            .limit(15)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                snapshot.documents.forEach { doc ->
                    val item = RegistroTicketItem(
                        id = doc.id,
                        uid = doc.getString("uid") ?: uidActual,
                        asunto = doc.getString("asunto") ?: "Ticket",
                        categoria = doc.getString("categoria") ?: "Bug",
                        prioridad = doc.getString("prioridad") ?: "Media",
                        descripcion = doc.getString("descripcion") ?: "",
                        estado = doc.getString("estado") ?: "Abierto",
                        sincronizado = true
                    )
                    localDb?.guardarOActualizarTicket(item, sincronizado = true)
                }
                onCambio(obtenerTicketsLocales())
            }
    }

    fun sincronizarCotizacionesYTicketsOffline() {
        if (!hayConexionInternet()) return
        val dbLocal = localDb ?: return
        try {
            dbLocal.obtenerCotizacionesPendientesSync().forEach { item ->
                val payload = hashMapOf(
                    "id" to item.id, "uid" to item.uid, "cliente" to item.cliente, "correo" to item.correo,
                    "tipoSolucion" to item.tipoSolucion, "alcance" to item.alcance, "modulos" to item.modulos,
                    "totalPen" to item.totalPen, "totalUsd" to item.totalUsd, "semanas" to item.semanas,
                    "estado" to item.estado, "fecha" to Timestamp.now()
                )
                db.collection("cotizaciones").document(item.id).set(payload)
                    .addOnSuccessListener { dbLocal.marcarCotizacionSincronizada(item.id) }
            }
            dbLocal.obtenerTicketsPendientesSync().forEach { item ->
                val payload = hashMapOf(
                    "id" to item.id, "uid" to item.uid, "asunto" to item.asunto,
                    "categoria" to item.categoria, "prioridad" to item.prioridad,
                    "descripcion" to item.descripcion, "estado" to item.estado,
                    "fecha" to Timestamp.now()
                )
                db.collection("tickets").document(item.id).set(payload)
                    .addOnSuccessListener { dbLocal.marcarTicketSincronizado(item.id) }
            }
        } catch (_: Exception) {
        }
    }
}
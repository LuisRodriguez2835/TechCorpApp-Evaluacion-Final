package com.example.techcorpapp.data

import android.content.Context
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
    val mensaje: String = ""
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
        auth.signOut()
        limpiarSesionLocalActiva()
    }

    private fun perfilFallback(uid: String, correoFallback: String): PerfilUsuarioData {
        val offline = localDb?.obtenerUsuarioOfflinePorCorreo(correoFallback)
            ?: localDb?.obtenerUsuarioOfflinePorUid(uid)
        if (offline != null) {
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
                    if (existeLocal) {
                        onError(
                            "No es posible enviar el enlace de restablecimiento sin conexión a Internet."
                        )
                    } else {
                        onError(
                            "No es posible restablecer la contraseña: no hay datos de cuenta locales ni conexión para verificar el correo en TechCorpApp."
                        )
                    }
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
        if (uid.isBlank() || uid.startsWith("offline_")) {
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

    fun iniciarSesion(
        correo: String,
        password: String,
        onExito: (PerfilUsuarioData) -> Unit,
        onError: (String) -> Unit
    ) {
        val emailLimpio = correo.trim()
        val passHash = hashPassword(password)

        auth.signInWithEmailAndPassword(emailLimpio, password)
            .addOnSuccessListener { result ->
                val user = result.user
                val uid = user?.uid.orEmpty()
                val emailReal = user?.email ?: emailLimpio
                guardarSesionLocalActiva(uid, emailReal)
                obtenerPerfilUsuario(uid, emailReal) { perfil ->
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
                val localUser = localDb?.obtenerUsuarioOfflinePorCorreo(emailLimpio)
                if (esErrorDeRed(e) && localUser != null && localUser.passwordHash == passHash) {
                    val uidEfectivo = localUser.uid.ifBlank { "offline_${UUID.randomUUID()}" }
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
                guardarSesionLocalActiva(uid, emailLimpio)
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
                    val existente = localDb?.obtenerUsuarioOfflinePorCorreo(emailLimpio)
                    if (existente != null) {
                        onError("Error 409: Este correo ya está registrado en el dispositivo.")
                        return@addOnFailureListener
                    }
                    val uidOffline = "offline_${UUID.randomUUID()}"
                    localDb?.guardarUsuarioOffline(
                        uid = uidOffline,
                        nombre = nombre,
                        usuario = usuario,
                        correo = emailLimpio,
                        passwordHash = passHash,
                        fotoBase64 = fotoBase64,
                        sincronizado = false
                    )
                    guardarSesionLocalActiva(uidOffline, emailLimpio)
                    onExito(
                        PerfilUsuarioData(
                            uid = uidOffline,
                            nombre = nombre,
                            usuario = usuario,
                            correo = emailLimpio,
                            fotoBase64 = fotoBase64
                        )
                    )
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
        if (uidEfectivo.startsWith("offline_")) {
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

        if (user == null) {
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
            }
            if (emailActivo.isNotBlank()) {
                localDb?.eliminarUsuarioOfflinePorCorreo(emailActivo)
            }
            auth.signOut()
            limpiarSesionLocalActiva()
            onExito()
        }

        if (user == null) {
            val local = if (emailActivo.isNotBlank()) {
                localDb?.obtenerUsuarioOfflinePorCorreo(emailActivo)
            } else {
                localDb?.obtenerUsuarioOfflinePorUid(uidActivo)
            }
            if (local != null && local.passwordHash == hashPassword(passLimpia)) {
                if (uidActivo.isNotBlank() && !uidActivo.startsWith("offline_")) {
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

    // ==================== CRUD CONTACTOS / COMENTARIOS (OFFLINE-FIRST + FIRESTORE) ====================

    fun obtenerContactosLocales(): List<RegistroContactoItem> {
        return try {
            localDb?.obtenerContactosLocales() ?: emptyList()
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
        onExito: () -> Unit,
        onError: (String) -> Unit
    ) {
        val uidActual = obtenerUidActivo().ifBlank { "invitado" }
        val idUnico = UUID.randomUUID().toString()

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
                if (esErrorDeRed(e) || localDb != null) {
                    onExito()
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
                    if (id !in pendientesIds) {
                        localDb?.guardarOActualizarContactoLocal(
                            id = id,
                            uid = doc.getString("uid") ?: "",
                            nombre = doc.getString("nombre") ?: "Cliente",
                            correo = doc.getString("correo") ?: "",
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
                        RegistroContactoItem(
                            id = doc.id,
                            uid = doc.getString("uid") ?: "",
                            nombre = doc.getString("nombre") ?: "Cliente",
                            correo = doc.getString("correo") ?: "",
                            servicio = doc.getString("servicio") ?: "Consultoría TI",
                            mensaje = doc.getString("mensaje") ?: ""
                        )
                    }
                }
                onCambio(combinados)
            }
    }

    // ==================== SALARIOS OFFLINE-FIRST (SQLITE + FIRESTORE) ====================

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

        localDb?.guardarOActualizarSalario(item, montoDescuento, uidActual, sincronizado = false)
        onGuardadoLocal(obtenerSalariosLocales())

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
                localDb?.marcarComoSincronizado(idUnico)
                onSincronizadoNube(obtenerSalariosLocales())
            }
            .addOnFailureListener { e ->
                if (localDb == null) {
                    onError(formatearErrorFirebase(e, 503, "Guardar salario"))
                }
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
        if (pendientes.isEmpty()) {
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
                    val payload = hashMapOf(
                        "id" to rec.id,
                        "uid" to rec.uid,
                        "nombre" to rec.nombre,
                        "correo" to rec.correo,
                        "telefono" to rec.telefono,
                        "servicio" to rec.servicio,
                        "mensaje" to rec.mensaje,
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

    // ==================== COTIZACIONES OFFLINE-FIRST ====================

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
            sincronizado = false
        )
        localDb?.guardarOActualizarCotizacion(item, sincronizado = false)
        onGuardadoLocal(obtenerCotizacionesLocales())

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
                localDb?.marcarCotizacionSincronizada(idUnico)
                onSincronizadoNube(obtenerCotizacionesLocales())
            }
            .addOnFailureListener { e ->
                if (localDb == null) onError(formatearErrorFirebase(e, 503, "Guardar cotización"))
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

    // ==================== TICKETS SOPORTE OFFLINE-FIRST ====================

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
            sincronizado = false
        )
        localDb?.guardarOActualizarTicket(item, sincronizado = false)
        onGuardadoLocal(obtenerTicketsLocales())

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
                localDb?.marcarTicketSincronizado(idUnico)
                onSincronizadoNube(obtenerTicketsLocales())
            }
            .addOnFailureListener { e ->
                if (localDb == null) onError(formatearErrorFirebase(e, 503, "Crear ticket"))
            }
    }

    fun observarTicketsPropios(onCambio: (List<RegistroTicketItem>) -> Unit): ListenerRegistration {
        val locales = obtenerTicketsLocales()
        if (locales.isNotEmpty()) onCambio(locales)
        val uidActual = obtenerUidActivo()

        return db.collection("tickets")
            .whereEqualTo("uid", uidActual)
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
package com.example.techcorpapp.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class UsuarioOfflineRecord(
    val uid: String,
    val nombre: String,
    val usuario: String,
    val correo: String,
    val passwordHash: String,
    val fotoBase64: String,
    val sincronizado: Boolean
)

data class ContactoOfflineRecord(
    val id: String,
    val uid: String,
    val nombre: String,
    val correo: String,
    val telefono: String,
    val servicio: String,
    val mensaje: String,
    val estado: String,
    val sincronizado: Boolean,
    val eliminado: Boolean,
    val updatedAt: Long
)

data class ComprobanteLocalRecord(
    val id: String,
    val uid: String,
    val tipoComprobante: String,
    val documentoFiscal: String,
    val cliente: String,
    val correo: String,
    val direccionEntrega: String,
    val fechaEntregaEstimada: String,
    val totalPen: Double,
    val totalUsd: Double,
    val rutaPdf: String,
    val sincronizado: Boolean
)

class TechCorpLocalDbHelper(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    companion object {
        private const val DB_NAME = "techcorp_local.db"
        private const val DB_VERSION = 4
        private const val TABLE_SALARIOS = "salarios_local"
        private const val TABLE_USUARIOS = "usuarios_local"
        private const val TABLE_CONTACTOS = "contactos_local"
        private const val TABLE_COTIZACIONES = "cotizaciones_local"
        private const val TABLE_TICKETS = "tickets_local"
        private const val TABLE_COMPROBANTES = "comprobantes_local"
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_SALARIOS (
                id TEXT PRIMARY KEY,
                trabajador TEXT NOT NULL,
                cargo TEXT NOT NULL,
                sueldo_base REAL NOT NULL,
                descuento_porcentaje REAL NOT NULL,
                monto_descuento REAL NOT NULL,
                salario_neto REAL NOT NULL,
                uid TEXT NOT NULL,
                sincronizado INTEGER NOT NULL DEFAULT 0,
                eliminado INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE $TABLE_USUARIOS (
                correo TEXT PRIMARY KEY,
                uid TEXT NOT NULL,
                nombre TEXT NOT NULL,
                usuario TEXT NOT NULL,
                password_hash TEXT NOT NULL,
                foto_base64 TEXT NOT NULL,
                sincronizado INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE $TABLE_CONTACTOS (
                id TEXT PRIMARY KEY,
                uid TEXT NOT NULL,
                nombre TEXT NOT NULL,
                correo TEXT NOT NULL,
                telefono TEXT NOT NULL,
                servicio TEXT NOT NULL,
                mensaje TEXT NOT NULL,
                estado TEXT NOT NULL,
                sincronizado INTEGER NOT NULL DEFAULT 0,
                eliminado INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE $TABLE_COTIZACIONES (
                id TEXT PRIMARY KEY,
                uid TEXT NOT NULL,
                cliente TEXT NOT NULL,
                correo TEXT NOT NULL,
                tipo_solucion TEXT NOT NULL,
                alcance TEXT NOT NULL,
                modulos TEXT NOT NULL,
                total_pen REAL NOT NULL,
                total_usd REAL NOT NULL,
                semanas INTEGER NOT NULL,
                estado TEXT NOT NULL,
                sincronizado INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE $TABLE_TICKETS (
                id TEXT PRIMARY KEY,
                uid TEXT NOT NULL,
                asunto TEXT NOT NULL,
                categoria TEXT NOT NULL,
                prioridad TEXT NOT NULL,
                descripcion TEXT NOT NULL,
                estado TEXT NOT NULL,
                sincronizado INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE $TABLE_COMPROBANTES (
                id TEXT PRIMARY KEY,
                uid TEXT NOT NULL,
                tipo_comprobante TEXT NOT NULL,
                documento_fiscal TEXT NOT NULL,
                cliente TEXT NOT NULL,
                correo TEXT NOT NULL,
                direccion_entrega TEXT NOT NULL,
                fecha_entrega_estimada TEXT NOT NULL,
                total_pen REAL NOT NULL,
                total_usd REAL NOT NULL,
                ruta_pdf TEXT NOT NULL,
                sincronizado INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS $TABLE_SALARIOS")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_USUARIOS")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_CONTACTOS")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_COTIZACIONES")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_TICKETS")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_COMPROBANTES")
        onCreate(db)
    }

    // ==================== COMPROBANTES (BOLETA / FACTURA + PDF) ====================

    fun guardarComprobanteLocal(item: ComprobanteLocalRecord) {
        val values = ContentValues().apply {
            put("id", item.id)
            put("uid", item.uid)
            put("tipo_comprobante", item.tipoComprobante)
            put("documento_fiscal", item.documentoFiscal)
            put("cliente", item.cliente)
            put("correo", item.correo)
            put("direccion_entrega", item.direccionEntrega)
            put("fecha_entrega_estimada", item.fechaEntregaEstimada)
            put("total_pen", item.totalPen)
            put("total_usd", item.totalUsd)
            put("ruta_pdf", item.rutaPdf)
            put("sincronizado", if (item.sincronizado) 1 else 0)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(TABLE_COMPROBANTES, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun obtenerComprobantesLocales(): List<ComprobanteLocalRecord> {
        val lista = mutableListOf<ComprobanteLocalRecord>()
        readableDatabase.rawQuery(
            "SELECT id, uid, tipo_comprobante, documento_fiscal, cliente, correo, direccion_entrega, " +
                    "fecha_entrega_estimada, total_pen, total_usd, ruta_pdf, sincronizado " +
                    "FROM $TABLE_COMPROBANTES ORDER BY updated_at DESC LIMIT 20",
            null
        ).use { c ->
            while (c.moveToNext()) {
                lista.add(
                    ComprobanteLocalRecord(
                        id = c.getString(0),
                        uid = c.getString(1),
                        tipoComprobante = c.getString(2),
                        documentoFiscal = c.getString(3),
                        cliente = c.getString(4),
                        correo = c.getString(5),
                        direccionEntrega = c.getString(6),
                        fechaEntregaEstimada = c.getString(7),
                        totalPen = c.getDouble(8),
                        totalUsd = c.getDouble(9),
                        rutaPdf = c.getString(10),
                        sincronizado = c.getInt(11) == 1
                    )
                )
            }
        }
        return lista
    }

    // ==================== SALARIOS LOCAL ====================

    fun guardarOActualizarSalario(
        item: RegistroSalarioItem,
        montoDescuento: Double,
        uid: String,
        sincronizado: Boolean
    ) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", item.id)
            put("trabajador", item.trabajador)
            put("cargo", item.cargo)
            put("sueldo_base", item.sueldoBase)
            put("descuento_porcentaje", item.descuentoPorcentaje)
            put("monto_descuento", montoDescuento)
            put("salario_neto", item.salarioNeto)
            put("uid", uid)
            put("sincronizado", if (sincronizado) 1 else 0)
            put("eliminado", 0)
            put("updated_at", System.currentTimeMillis())
        }
        db.insertWithOnConflict(TABLE_SALARIOS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun obtenerSalariosActivos(): List<RegistroSalarioItem> {
        val lista = mutableListOf<RegistroSalarioItem>()
        val db = readableDatabase
        db.rawQuery(
            "SELECT id, trabajador, cargo, sueldo_base, descuento_porcentaje, salario_neto, sincronizado " +
                    "FROM $TABLE_SALARIOS WHERE eliminado = 0 ORDER BY updated_at DESC LIMIT 20",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                lista.add(
                    RegistroSalarioItem(
                        id = cursor.getString(0),
                        trabajador = cursor.getString(1),
                        cargo = cursor.getString(2),
                        sueldoBase = cursor.getDouble(3),
                        descuentoPorcentaje = cursor.getDouble(4),
                        salarioNeto = cursor.getDouble(5),
                        sincronizado = cursor.getInt(6) == 1
                    )
                )
            }
        }
        return lista
    }

    fun obtenerPendientesSincronizacion(): List<Pair<RegistroSalarioItem, Boolean>> {
        val lista = mutableListOf<Pair<RegistroSalarioItem, Boolean>>()
        val db = readableDatabase
        db.rawQuery(
            "SELECT id, trabajador, cargo, sueldo_base, descuento_porcentaje, salario_neto, eliminado " +
                    "FROM $TABLE_SALARIOS WHERE sincronizado = 0",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val item = RegistroSalarioItem(
                    id = cursor.getString(0),
                    trabajador = cursor.getString(1),
                    cargo = cursor.getString(2),
                    sueldoBase = cursor.getDouble(3),
                    descuentoPorcentaje = cursor.getDouble(4),
                    salarioNeto = cursor.getDouble(5),
                    sincronizado = false
                )
                lista.add(item to (cursor.getInt(6) == 1))
            }
        }
        return lista
    }

    fun estaPendienteEliminacion(id: String): Boolean {
        val db = readableDatabase
        db.rawQuery("SELECT eliminado FROM $TABLE_SALARIOS WHERE id = ?", arrayOf(id)).use { cursor ->
            return cursor.moveToFirst() && cursor.getInt(0) == 1
        }
    }

    fun marcarComoSincronizado(id: String) {
        val db = writableDatabase
        val values = ContentValues().apply { put("sincronizado", 1) }
        db.update(TABLE_SALARIOS, values, "id = ?", arrayOf(id))
    }

    fun marcarEliminadoLogico(id: String) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("eliminado", 1)
            put("sincronizado", 0)
        }
        db.update(TABLE_SALARIOS, values, "id = ?", arrayOf(id))
    }

    fun eliminarFisico(id: String) {
        writableDatabase.delete(TABLE_SALARIOS, "id = ?", arrayOf(id))
    }

    // ==================== USUARIOS / PERFIL OFFLINE ====================

    fun guardarUsuarioOffline(
        uid: String,
        nombre: String,
        usuario: String,
        correo: String,
        passwordHash: String,
        fotoBase64: String,
        sincronizado: Boolean
    ) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("correo", correo.lowercase().trim())
            put("uid", uid)
            put("nombre", nombre)
            put("usuario", usuario)
            put("password_hash", passwordHash)
            put("foto_base64", fotoBase64)
            put("sincronizado", if (sincronizado) 1 else 0)
            put("updated_at", System.currentTimeMillis())
        }
        db.insertWithOnConflict(TABLE_USUARIOS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun obtenerUsuarioOfflinePorCorreo(correo: String): UsuarioOfflineRecord? {
        val db = readableDatabase
        db.rawQuery(
            "SELECT uid, nombre, usuario, correo, password_hash, foto_base64, sincronizado " +
                    "FROM $TABLE_USUARIOS WHERE correo = ? LIMIT 1",
            arrayOf(correo.lowercase().trim())
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                return UsuarioOfflineRecord(
                    uid = cursor.getString(0),
                    nombre = cursor.getString(1),
                    usuario = cursor.getString(2),
                    correo = cursor.getString(3),
                    passwordHash = cursor.getString(4),
                    fotoBase64 = cursor.getString(5),
                    sincronizado = cursor.getInt(6) == 1
                )
            }
        }
        return null
    }

    fun obtenerUsuarioOfflinePorUid(uid: String): UsuarioOfflineRecord? {
        if (uid.isBlank()) return null
        val db = readableDatabase
        db.rawQuery(
            "SELECT uid, nombre, usuario, correo, password_hash, foto_base64, sincronizado " +
                    "FROM $TABLE_USUARIOS WHERE uid = ? LIMIT 1",
            arrayOf(uid)
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                return UsuarioOfflineRecord(
                    uid = cursor.getString(0),
                    nombre = cursor.getString(1),
                    usuario = cursor.getString(2),
                    correo = cursor.getString(3),
                    passwordHash = cursor.getString(4),
                    fotoBase64 = cursor.getString(5),
                    sincronizado = cursor.getInt(6) == 1
                )
            }
        }
        return null
    }

    fun marcarUsuarioSincronizado(correo: String, nuevoUid: String? = null) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("sincronizado", 1)
            if (!nuevoUid.isNullOrBlank()) put("uid", nuevoUid)
        }
        db.update(TABLE_USUARIOS, values, "correo = ?", arrayOf(correo.lowercase().trim()))
    }

    fun eliminarUsuarioOfflinePorCorreo(correo: String) {
        if (correo.isBlank()) return
        writableDatabase.delete(TABLE_USUARIOS, "correo = ?", arrayOf(correo.lowercase().trim()))
    }

    fun eliminarUsuarioOfflinePorUid(uid: String) {
        if (uid.isBlank()) return
        writableDatabase.delete(TABLE_USUARIOS, "uid = ?", arrayOf(uid))
    }

    // ==================== CONTACTOS OFFLINE ====================

    fun guardarOActualizarContactoLocal(
        id: String,
        uid: String,
        nombre: String,
        correo: String,
        telefono: String,
        servicio: String,
        mensaje: String,
        estado: String,
        sincronizado: Boolean,
        eliminado: Boolean = false
    ) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", id)
            put("uid", uid)
            put("nombre", nombre)
            put("correo", correo)
            put("telefono", telefono)
            put("servicio", servicio)
            put("mensaje", mensaje)
            put("estado", estado)
            put("sincronizado", if (sincronizado) 1 else 0)
            put("eliminado", if (eliminado) 1 else 0)
            put("updated_at", System.currentTimeMillis())
        }
        db.insertWithOnConflict(TABLE_CONTACTOS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun obtenerContactosLocales(): List<RegistroContactoItem> {
        val lista = mutableListOf<RegistroContactoItem>()
        val db = readableDatabase
        db.rawQuery(
            "SELECT id, uid, nombre, correo, servicio, mensaje " +
                    "FROM $TABLE_CONTACTOS WHERE eliminado = 0 ORDER BY updated_at DESC LIMIT 20",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                lista.add(
                    RegistroContactoItem(
                        id = cursor.getString(0),
                        uid = cursor.getString(1),
                        nombre = cursor.getString(2),
                        correo = cursor.getString(3),
                        servicio = cursor.getString(4),
                        mensaje = cursor.getString(5)
                    )
                )
            }
        }
        return lista
    }

    fun obtenerContactosPendientesSync(): List<ContactoOfflineRecord> {
        val lista = mutableListOf<ContactoOfflineRecord>()
        val db = readableDatabase
        db.rawQuery(
            "SELECT id, uid, nombre, correo, telefono, servicio, mensaje, estado, sincronizado, eliminado, updated_at " +
                    "FROM $TABLE_CONTACTOS WHERE sincronizado = 0",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                lista.add(
                    ContactoOfflineRecord(
                        id = cursor.getString(0),
                        uid = cursor.getString(1),
                        nombre = cursor.getString(2),
                        correo = cursor.getString(3),
                        telefono = cursor.getString(4),
                        servicio = cursor.getString(5),
                        mensaje = cursor.getString(6),
                        estado = cursor.getString(7),
                        sincronizado = cursor.getInt(8) == 1,
                        eliminado = cursor.getInt(9) == 1,
                        updatedAt = cursor.getLong(10)
                    )
                )
            }
        }
        return lista
    }

    fun marcarContactoSincronizado(id: String) {
        val values = ContentValues().apply { put("sincronizado", 1) }
        writableDatabase.update(TABLE_CONTACTOS, values, "id = ?", arrayOf(id))
    }

    fun marcarContactoEliminadoLocal(id: String) {
        val values = ContentValues().apply {
            put("eliminado", 1)
            put("sincronizado", 0)
        }
        writableDatabase.update(TABLE_CONTACTOS, values, "id = ?", arrayOf(id))
    }

    fun eliminarContactoFisicoLocal(id: String) {
        writableDatabase.delete(TABLE_CONTACTOS, "id = ?", arrayOf(id))
    }

    // ==================== COTIZACIONES OFFLINE ====================

    fun guardarOActualizarCotizacion(item: RegistroCotizacionItem, sincronizado: Boolean) {
        val values = ContentValues().apply {
            put("id", item.id)
            put("uid", item.uid)
            put("cliente", item.cliente)
            put("correo", item.correo)
            put("tipo_solucion", item.tipoSolucion)
            put("alcance", item.alcance)
            put("modulos", item.modulos)
            put("total_pen", item.totalPen)
            put("total_usd", item.totalUsd)
            put("semanas", item.semanas)
            put("estado", item.estado)
            put("sincronizado", if (sincronizado) 1 else 0)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(TABLE_COTIZACIONES, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun obtenerCotizacionesLocales(): List<RegistroCotizacionItem> {
        val lista = mutableListOf<RegistroCotizacionItem>()
        readableDatabase.rawQuery(
            "SELECT id, uid, cliente, correo, tipo_solucion, alcance, modulos, total_pen, total_usd, semanas, estado, sincronizado " +
                    "FROM $TABLE_COTIZACIONES ORDER BY updated_at DESC LIMIT 20",
            null
        ).use { c ->
            while (c.moveToNext()) {
                lista.add(
                    RegistroCotizacionItem(
                        id = c.getString(0),
                        uid = c.getString(1),
                        cliente = c.getString(2),
                        correo = c.getString(3),
                        tipoSolucion = c.getString(4),
                        alcance = c.getString(5),
                        modulos = c.getString(6),
                        totalPen = c.getDouble(7),
                        totalUsd = c.getDouble(8),
                        semanas = c.getInt(9),
                        estado = c.getString(10),
                        sincronizado = c.getInt(11) == 1
                    )
                )
            }
        }
        return lista
    }

    fun obtenerCotizacionesPendientesSync(): List<RegistroCotizacionItem> {
        val lista = mutableListOf<RegistroCotizacionItem>()
        readableDatabase.rawQuery(
            "SELECT id, uid, cliente, correo, tipo_solucion, alcance, modulos, total_pen, total_usd, semanas, estado, sincronizado " +
                    "FROM $TABLE_COTIZACIONES WHERE sincronizado = 0",
            null
        ).use { c ->
            while (c.moveToNext()) {
                lista.add(
                    RegistroCotizacionItem(
                        id = c.getString(0),
                        uid = c.getString(1),
                        cliente = c.getString(2),
                        correo = c.getString(3),
                        tipoSolucion = c.getString(4),
                        alcance = c.getString(5),
                        modulos = c.getString(6),
                        totalPen = c.getDouble(7),
                        totalUsd = c.getDouble(8),
                        semanas = c.getInt(9),
                        estado = c.getString(10),
                        sincronizado = false
                    )
                )
            }
        }
        return lista
    }

    fun marcarCotizacionSincronizada(id: String) {
        val values = ContentValues().apply { put("sincronizado", 1) }
        writableDatabase.update(TABLE_COTIZACIONES, values, "id = ?", arrayOf(id))
    }

    // ==================== TICKETS SOPORTE OFFLINE ====================

    fun guardarOActualizarTicket(item: RegistroTicketItem, sincronizado: Boolean) {
        val values = ContentValues().apply {
            put("id", item.id)
            put("uid", item.uid)
            put("asunto", item.asunto)
            put("categoria", item.categoria)
            put("prioridad", item.prioridad)
            put("descripcion", item.descripcion)
            put("estado", item.estado)
            put("sincronizado", if (sincronizado) 1 else 0)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(TABLE_TICKETS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun obtenerTicketsLocales(uidFiltro: String = ""): List<RegistroTicketItem> {
        val lista = mutableListOf<RegistroTicketItem>()
        val sql = if (uidFiltro.isNotBlank()) {
            "SELECT id, uid, asunto, categoria, prioridad, descripcion, estado, sincronizado FROM $TABLE_TICKETS WHERE uid = ? ORDER BY updated_at DESC LIMIT 20"
        } else {
            "SELECT id, uid, asunto, categoria, prioridad, descripcion, estado, sincronizado FROM $TABLE_TICKETS ORDER BY updated_at DESC LIMIT 20"
        }
        val args = if (uidFiltro.isNotBlank()) arrayOf(uidFiltro) else null
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                lista.add(
                    RegistroTicketItem(
                        id = c.getString(0),
                        uid = c.getString(1),
                        asunto = c.getString(2),
                        categoria = c.getString(3),
                        prioridad = c.getString(4),
                        descripcion = c.getString(5),
                        estado = c.getString(6),
                        sincronizado = c.getInt(7) == 1
                    )
                )
            }
        }
        return lista
    }

    fun obtenerTicketsPendientesSync(): List<RegistroTicketItem> {
        val lista = mutableListOf<RegistroTicketItem>()
        readableDatabase.rawQuery(
            "SELECT id, uid, asunto, categoria, prioridad, descripcion, estado, sincronizado FROM $TABLE_TICKETS WHERE sincronizado = 0",
            null
        ).use { c ->
            while (c.moveToNext()) {
                lista.add(
                    RegistroTicketItem(
                        id = c.getString(0),
                        uid = c.getString(1),
                        asunto = c.getString(2),
                        categoria = c.getString(3),
                        prioridad = c.getString(4),
                        descripcion = c.getString(5),
                        estado = c.getString(6),
                        sincronizado = false
                    )
                )
            }
        }
        return lista
    }

    fun marcarTicketSincronizado(id: String) {
        val values = ContentValues().apply { put("sincronizado", 1) }
        writableDatabase.update(TABLE_TICKETS, values, "id = ?", arrayOf(id))
    }
}
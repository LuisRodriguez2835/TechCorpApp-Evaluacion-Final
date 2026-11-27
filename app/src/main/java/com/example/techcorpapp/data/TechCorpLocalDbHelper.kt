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

class TechCorpLocalDbHelper(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    companion object {
        private const val DB_NAME = "techcorp_local.db"
        private const val DB_VERSION = 2
        private const val TABLE_SALARIOS = "salarios_local"
        private const val TABLE_USUARIOS = "usuarios_local"
        private const val TABLE_CONTACTOS = "contactos_local"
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
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS $TABLE_SALARIOS")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_USUARIOS")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_CONTACTOS")
        onCreate(db)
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
        db.insertWithOnConflict(
            TABLE_SALARIOS,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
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
                val esEliminado = cursor.getInt(6) == 1
                lista.add(item to esEliminado)
            }
        }
        return lista
    }

    fun estaPendienteEliminacion(id: String): Boolean {
        val db = readableDatabase
        db.rawQuery(
            "SELECT eliminado FROM $TABLE_SALARIOS WHERE id = ?",
            arrayOf(id)
        ).use { cursor ->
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
        val db = writableDatabase
        db.delete(TABLE_SALARIOS, "id = ?", arrayOf(id))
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
        db.insertWithOnConflict(
            TABLE_USUARIOS,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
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

    fun obtenerUsuariosPendientesSync(): List<UsuarioOfflineRecord> {
        val lista = mutableListOf<UsuarioOfflineRecord>()
        val db = readableDatabase
        db.rawQuery(
            "SELECT uid, nombre, usuario, correo, password_hash, foto_base64, sincronizado " +
                    "FROM $TABLE_USUARIOS WHERE sincronizado = 0",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                lista.add(
                    UsuarioOfflineRecord(
                        uid = cursor.getString(0),
                        nombre = cursor.getString(1),
                        usuario = cursor.getString(2),
                        correo = cursor.getString(3),
                        passwordHash = cursor.getString(4),
                        fotoBase64 = cursor.getString(5),
                        sincronizado = false
                    )
                )
            }
        }
        return lista
    }

    fun marcarUsuarioSincronizado(correo: String, nuevoUid: String? = null) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("sincronizado", 1)
            if (!nuevoUid.isNullOrBlank()) {
                put("uid", nuevoUid)
            }
        }
        db.update(TABLE_USUARIOS, values, "correo = ?", arrayOf(correo.lowercase().trim()))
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
        db.insertWithOnConflict(
            TABLE_CONTACTOS,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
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
        val db = writableDatabase
        val values = ContentValues().apply { put("sincronizado", 1) }
        db.update(TABLE_CONTACTOS, values, "id = ?", arrayOf(id))
    }

    fun marcarContactoEliminadoLocal(id: String) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("eliminado", 1)
            put("sincronizado", 0)
        }
        db.update(TABLE_CONTACTOS, values, "id = ?", arrayOf(id))
    }

    fun eliminarContactoFisicoLocal(id: String) {
        val db = writableDatabase
        db.delete(TABLE_CONTACTOS, "id = ?", arrayOf(id))
    }
}
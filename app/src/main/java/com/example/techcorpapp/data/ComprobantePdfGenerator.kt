package com.example.techcorpapp.data

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Environment
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DatosComprobantePdf(
    val tipoComprobante: String, // "Boleta" o "Factura"
    val documentoFiscal: String, // DNI o RUC
    val cliente: String,
    val correo: String,
    val direccionEntrega: String,
    val distanciaSedeKm: Double?,
    val fechaEntregaEstimada: String,
    val detalle: String,
    val totalPen: Double,
    val totalUsd: Double
)

object ComprobantePdfGenerator {

    private fun envolverTexto(texto: String, maxChars: Int): List<String> {
        val limpio = texto.trim()
        if (limpio.isEmpty()) return listOf("-")
        val palabras = limpio.split(" ")
        val lineas = mutableListOf<String>()
        var actual = StringBuilder()

        for (p in palabras) {
            if (p.length > maxChars) {
                if (actual.isNotEmpty()) {
                    lineas.add(actual.toString())
                    actual = StringBuilder()
                }
                p.chunked(maxChars).forEach { trozo -> lineas.add(trozo) }
                continue
            }
            val candidato = if (actual.isEmpty()) p else "${actual} $p"
            if (candidato.length <= maxChars) {
                actual = StringBuilder(candidato)
            } else {
                lineas.add(actual.toString())
                actual = StringBuilder(p)
            }
        }
        if (actual.isNotEmpty()) {
            lineas.add(actual.toString())
        }
        return lineas
    }

    private fun montoEnLetrasSoles(totalPen: Double): String {
        val entero = totalPen.toLong().coerceAtLeast(0L)
        val centavos = ((totalPen - entero) * 100.0).toInt().coerceIn(0, 99)
        val centStr = "%02d".format(centavos)
        return "SON: $entero CON $centStr/100 SOLES"
    }

    fun generarPdf(context: Context, datos: DatosComprobantePdf): String? {
        return try {
            val esFactura = datos.tipoComprobante.equals("Factura", ignoreCase = true)
            val serie = if (esFactura) "F001" else "B001"
            val correlativo = (System.currentTimeMillis() % 900000 + 100000).toString()
            val numeroDoc = "$serie-$correlativo"
            val fechaEmision = SimpleDateFormat("dd/MM/yyyy", Locale("es", "PE")).format(Date())

            val totalSeguro = datos.totalPen.coerceAtLeast(0.0)
            val subtotal = totalSeguro / 1.18
            val igv = totalSeguro - subtotal

            val pdfDocument = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas: Canvas = page.canvas

            val paintBorde = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.2f
                color = Color.rgb(30, 41, 59)
            }
            val paintHeaderFondo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.rgb(241, 245, 249)
            }
            val paintTituloEmisor = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 13f
                isFakeBoldText = true
                color = Color.rgb(15, 23, 42)
            }
            val paintRecuadroDoc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 11f
                isFakeBoldText = true
                color = Color.rgb(15, 23, 42)
            }
            val paintEtiqueta = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 9.5f
                isFakeBoldText = true
                color = Color.rgb(30, 41, 59)
            }
            val paintValor = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 9.5f
                color = Color.rgb(15, 23, 42)
            }
            val paintTotalBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 10f
                isFakeBoldText = true
                color = Color.rgb(15, 23, 42)
            }

            val left = 32f
            val right = 563f
            val ancho = right - left

            // Marco general del comprobante
            canvas.drawRect(left, 36f, right, 790f, paintBorde)

            // Encabezado superior: Empresa a la izquierda, recuadro de comprobante a la derecha
            val cajaDocLeft = 365f
            val cajaDocTop = 48f
            val cajaDocBottom = 122f
            canvas.drawRect(cajaDocLeft, cajaDocTop, right - 12f, cajaDocBottom, paintBorde)

            val tipoDocUpper = "${datos.tipoComprobante.uppercase(Locale.getDefault())} ELECTRÓNICA"
            canvas.drawText(tipoDocUpper, cajaDocLeft + 10f, cajaDocTop + 18f, paintRecuadroDoc)
            canvas.drawText("RUC: 20601234567", cajaDocLeft + 24f, cajaDocTop + 38f, paintRecuadroDoc)
            canvas.drawText(numeroDoc, cajaDocLeft + 44f, cajaDocTop + 58f, paintRecuadroDoc)

            canvas.drawText("TECHCORP S.A.C.", left + 12f, 62f, paintTituloEmisor)
            canvas.drawText("TRANSFORMACIÓN DIGITAL & INGENIERÍA TI", left + 12f, 78f, paintEtiqueta)
            canvas.drawText("AV. BRASIL 790 - BREÑA, LIMA - PERÚ", left + 12f, 94f, paintValor)
            canvas.drawText("TEL: (01) 480-9210  •  contacto@techcorp.pe", left + 12f, 110f, paintValor)

            // Bloque de datos del cliente
            var y = 148f
            val colDatoX = 142f

            fun filaCampo(etiqueta: String, valor: String) {
                val lineas = envolverTexto(valor, 56)
                canvas.drawText(etiqueta, left + 12f, y, paintEtiqueta)
                canvas.drawText(":", colDatoX - 8f, y, paintEtiqueta)
                lineas.forEachIndexed { idx, linea ->
                    canvas.drawText(linea, colDatoX, y + (idx * 14f), paintValor)
                }
                y += (lineas.size * 14f) + 4f
            }

            filaCampo("Fecha de Emisión", fechaEmision)
            filaCampo("Entrega Estimada", "${datos.fechaEntregaEstimada} (días hábiles)")
            filaCampo("Señor(es)", datos.cliente)
            filaCampo(if (esFactura) "RUC" else "DNI", datos.documentoFiscal)
            filaCampo("Dirección", datos.direccionEntrega)
            val distTxt = datos.distanciaSedeKm?.let { "${"%.2f".format(it)} km desde Breña" } ?: "Sede Breña, Lima"
            filaCampo("Ubicación / Dist.", distTxt)
            filaCampo("Correo", datos.correo)
            filaCampo("Moneda", "SOLES (PEN)")

            // Tabla de detalle
            y += 6f
            val tablaTop = y
            val tablaAltoHeader = 22f
            canvas.drawRect(left + 12f, tablaTop, right - 12f, tablaTop + tablaAltoHeader, paintHeaderFondo)
            canvas.drawRect(left + 12f, tablaTop, right - 12f, tablaTop + tablaAltoHeader, paintBorde)

            val headerY = tablaTop + 14f
            canvas.drawText("Cant.", left + 18f, headerY, paintEtiqueta)
            canvas.drawText("U.M.", left + 56f, headerY, paintEtiqueta)
            canvas.drawText("Descripción del Servicio / Concepto", left + 105f, headerY, paintEtiqueta)
            canvas.drawText("Valor Unit.", right - 145f, headerY, paintEtiqueta)
            canvas.drawText("Importe", right - 68f, headerY, paintEtiqueta)

            val filaTop = tablaTop + tablaAltoHeader
            val lineasDesc = envolverTexto(datos.detalle, 42)
            val altoFila = (lineasDesc.size * 14f).coerceAtLeast(24f) + 10f
            canvas.drawRect(left + 12f, filaTop, right - 12f, filaTop + altoFila, paintBorde)

            val itemY = filaTop + 15f
            canvas.drawText("1.00", left + 18f, itemY, paintValor)
            canvas.drawText("SERV", left + 56f, itemY, paintValor)
            lineasDesc.forEachIndexed { idx, l ->
                canvas.drawText(l, left + 105f, itemY + (idx * 14f), paintValor)
            }
            canvas.drawText("S/. ${"%.2f".format(subtotal)}", right - 145f, itemY, paintValor)
            canvas.drawText("S/. ${"%.2f".format(subtotal)}", right - 68f, itemY, paintValor)

            // Bloque inferior: Importe en letras a la izquierda y totales a la derecha
            val resumenTop = filaTop + altoFila + 14f
            val cajaTotalesLeft = 340f
            val cajaTotalesRight = right - 12f

            canvas.drawText(montoEnLetrasSoles(totalSeguro), left + 12f, resumenTop + 14f, paintEtiqueta)
            canvas.drawText("Ref. USD: $ ${"%.2f".format(datos.totalUsd)}", left + 12f, resumenTop + 32f, paintValor)

            val filasTotales = listOf(
                "Sub Total" to "S/. ${"%.2f".format(subtotal)}",
                "Descuentos" to "S/. 0.00",
                "Valor Venta" to "S/. ${"%.2f".format(subtotal)}",
                "IGV (18%)" to "S/. ${"%.2f".format(igv)}",
                "Importe Total" to "S/. ${"%.2f".format(totalSeguro)}"
            )

            var ty = resumenTop
            filasTotales.forEachIndexed { idx, (etq, valStr) ->
                val esFinal = idx == filasTotales.lastIndex
                val pEtq = if (esFinal) paintTotalBold else paintEtiqueta
                val pVal = if (esFinal) paintTotalBold else paintValor
                canvas.drawRect(cajaTotalesLeft, ty, cajaTotalesRight, ty + 20f, paintBorde)
                canvas.drawText(etq, cajaTotalesLeft + 8f, ty + 13f, pEtq)
                canvas.drawText(valStr, cajaTotalesRight - 82f, ty + 13f, pVal)
                ty += 20f
            }

            // Pie del comprobante
            val pieTop = ty.coerceAtLeast(resumenTop + 115f) + 16f
            canvas.drawRect(left + 12f, pieTop, right - 12f, pieTop + 34f, paintBorde)
            canvas.drawText(
                "Representación impresa de comprobante electrónico generado en TechCorpApp.",
                left + 22f,
                pieTop + 15f,
                paintValor
            )
            canvas.drawText(
                "Documento válido para control interno y registro del cliente.",
                left + 22f,
                pieTop + 28f,
                paintValor
            )

            pdfDocument.finishPage(page)

            val carpetaDocs = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
            if (!carpetaDocs.exists()) carpetaDocs.mkdirs()
            val archivoPdf = File(carpetaDocs, "${datos.tipoComprobante}_${serie}_${correlativo}.pdf")
            FileOutputStream(archivoPdf).use { out ->
                pdfDocument.writeTo(out)
            }
            pdfDocument.close()
            archivoPdf.absolutePath
        } catch (_: Exception) {
            null
        }
    }
}
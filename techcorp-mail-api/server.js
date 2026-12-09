require("dotenv").config();
const express = require("express");
const cors = require("cors");
const nodemailer = require("nodemailer");

const app = express();
app.use(cors());
app.use(express.json({ limit: "25mb" }));

const transporter = nodemailer.createTransport({
  host: "smtp.gmail.com",
  port: 465,
  secure: true,
  family: 4,
  connectionTimeout: 10000,
  greetingTimeout: 10000,
  socketTimeout: 15000,
  auth: {
    user: process.env.GMAIL_USER,
    pass: process.env.GMAIL_APP_PASSWORD
  }
});

function normalizarDestinatarios(entrada) {
  if (Array.isArray(entrada)) {
    return entrada.map((c) => String(c).trim()).filter(Boolean);
  }
  return String(entrada || "")
    .split(/[,;]/)
    .map((c) => c.trim())
    .filter(Boolean);
}

app.get("/health", (_req, res) => {
  res.json({ ok: true, service: "techcorp-mail-api" });
});

app.post("/api/enviar-comprobante", async (req, res) => {
  console.log("POST /api/enviar-comprobante recibido");
  try {
    const {
      correo,
      correos,
      tipo,
      cliente,
      documento,
      concepto,
      totalPen,
      totalUsd,
      fechaEntrega,
      pdfBase64,
      nombreArchivoPdf
    } = req.body;

    const destinos = normalizarDestinatarios(correos || correo);
    const destinosValidos = destinos.filter((d) => /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(d));

    if (destinosValidos.length === 0) {
      return res.status(400).json({ ok: false, error: "Ingresa al menos un correo destino válido." });
    }

    if (!pdfBase64) {
      return res.status(400).json({ ok: false, error: "Falta el archivo PDF." });
    }

    const limpio = String(pdfBase64).includes(",")
      ? String(pdfBase64).split(",")[1]
      : String(pdfBase64);

    await transporter.sendMail({
      from: `"TechCorp Facturación" <${process.env.GMAIL_USER}>`,
      to: destinosValidos.join(", "),
      subject: `TechCorp — ${tipo || "Comprobante"} (${cliente || "Cliente"})`,
      text: `Cliente: ${cliente || "-"}\nDocumento: ${documento || "-"}\nConcepto: ${concepto || "-"}\nTotal: S/. ${Number(totalPen || 0).toFixed(2)} (USD $ ${Number(totalUsd || 0).toFixed(2)})\nEntrega: ${fechaEntrega || "-"}`,
      attachments: [
        {
          filename: nombreArchivoPdf || "Comprobante_TechCorp.pdf",
          content: Buffer.from(limpio, "base64"),
          contentType: "application/pdf"
        }
      ]
    });

    console.log("Correo enviado a:", destinosValidos.join(", "));
    return res.json({
      ok: true,
      message: `Correo enviado exitosamente a ${destinosValidos.join(", ")}`
    });
  } catch (err) {
    console.error("Error enviando correo:", err.message || err);
    return res.status(500).json({ ok: false, error: err.message || "Error al enviar correo." });
  }
});

const PORT = process.env.PORT || 3000;
app.listen(PORT, "0.0.0.0", () => {
  console.log(`Servidor listo en http://localhost:${PORT}`);
});

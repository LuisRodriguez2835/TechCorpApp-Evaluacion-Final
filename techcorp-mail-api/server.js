const express = require('express');
const cors = require('cors');
require('dotenv').config();

const app = express();
const PORT = process.env.PORT || 3000;

app.use(cors());
app.use(express.json({ limit: '25mb' }));
app.use(express.urlencoded({ extended: true, limit: '25mb' }));

const RESEND_API_KEY = (process.env.RESEND_API_KEY || '').trim();
const MAIL_FROM = (process.env.MAIL_FROM || 'TechCorp <onboarding@resend.dev>').trim();

app.get('/', (_req, res) => {
  res.json({
    ok: true,
    service: 'techcorp-mail-api',
    provider: 'resend-https',
    endpoints: ['/health', '/api/enviar-comprobante']
  });
});

app.get('/health', (_req, res) => {
  res.json({ ok: true, service: 'techcorp-mail-api', provider: 'resend-https' });
});

function normalizarDestinos(body) {
  const rawList = [];

  if (Array.isArray(body.correos)) {
    for (const item of body.correos) {
      if (typeof item === 'string') {
        rawList.push(...item.split(/[,;]/));
      }
    }
  }

  if (typeof body.correo === 'string') {
    rawList.push(...body.correo.split(/[,;]/));
  }

  const limpios = rawList.map((c) => c.trim()).filter(Boolean);
  return [...new Set(limpios)];
}

app.post('/api/enviar-comprobante', async (req, res) => {
  console.log('POST /api/enviar-comprobante recibido');

  try {
    const destinos = normalizarDestinos(req.body || {});
    if (destinos.length === 0) {
      return res.status(400).json({
        ok: false,
        error: 'Debes indicar al menos un correo destino.'
      });
    }

    if (!RESEND_API_KEY) {
      return res.status(500).json({
        ok: false,
        error: 'Falta configurar RESEND_API_KEY en el servidor.'
      });
    }

    const {
      tipo = 'Comprobante',
      cliente = 'Cliente',
      documento = '',
      concepto = 'Servicio TechCorp',
      totalPen = 0,
      totalUsd = 0,
      fechaEntrega = 'Por coordinar',
      nombreArchivoPdf = 'comprobante.pdf',
      pdfBase64 = ''
    } = req.body || {};

    const penNum = Number(totalPen);
    const usdNum = Number(totalUsd);
    const penTexto = Number.isFinite(penNum) ? `S/. ${penNum.toFixed(2)}` : String(totalPen);
    const usdTexto = Number.isFinite(usdNum) ? `USD $ ${usdNum.toFixed(2)}` : String(totalUsd);

    const asunto = `${tipo} Electrónico - ${cliente} | TechCorp`;

    const htmlBody = `
      <div style="font-family: Arial, sans-serif; color: #1e293b; line-height: 1.5;">
        <h2 style="color: #4c1d95; margin-bottom: 8px;">${tipo} Electrónico Emitido — TechCorp</h2>
        <p>Se adjunta el comprobante en formato PDF con el siguiente resumen:</p>
        <ul>
          <li><strong>Cliente:</strong> ${cliente}</li>
          <li><strong>Documento:</strong> ${documento || 'No especificado'}</li>
          <li><strong>Concepto:</strong> ${concepto}</li>
          <li><strong>Importe Total:</strong> ${penTexto} (${usdTexto})</li>
          <li><strong>Fecha estimada de entrega:</strong> ${fechaEntrega}</li>
        </ul>
        <p style="font-size: 12px; color: #64748b;">Enviado automáticamente por TechCorpApp.</p>
      </div>
    `;

    const textBody = [
      `${tipo} Electronico Emitido - TechCorp`,
      `Cliente: ${cliente}`,
      `Documento: ${documento || 'No especificado'}`,
      `Concepto: ${concepto}`,
      `Importe Total: ${penTexto} (${usdTexto})`,
      `Fecha estimada de entrega: ${fechaEntrega}`
    ].join('\n');

    const payloadResend = {
      from: MAIL_FROM,
      to: destinos,
      subject: asunto,
      html: htmlBody,
      text: textBody
    };

    if (typeof pdfBase64 === 'string' && pdfBase64.trim().length > 0) {
      const base64Limpio = pdfBase64.includes(',')
        ? pdfBase64.split(',').pop().trim()
        : pdfBase64.trim();

      const nombreLimpio =
        String(nombreArchivoPdf || 'comprobante.pdf')
          .replace(/[^a-zA-Z0-9._-]/g, '_') || 'comprobante.pdf';

      payloadResend.attachments = [
        {
          filename: nombreLimpio.toLowerCase().endsWith('.pdf') ? nombreLimpio : `${nombreLimpio}.pdf`,
          content: base64Limpio
        }
      ];
    }

    const respuestaResend = await fetch('https://api.resend.com/emails', {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${RESEND_API_KEY}`,
        'Content-Type': 'application/json'
      },
      body: JSON.stringify(payloadResend)
    });

    const dataResend = await respuestaResend.json().catch(() => ({}));

    if (!respuestaResend.ok) {
      const detalleError =
        dataResend?.message ||
        dataResend?.error ||
        `Error HTTP ${respuestaResend.status} desde Resend`;
      console.error('Error enviando correo via Resend:', detalleError);
      return res.status(500).json({
        ok: false,
        error: detalleError
      });
    }

    console.log('Correo enviado exitosamente via Resend:', dataResend?.id || '');
    return res.json({
      ok: true,
      message: `Correo enviado exitosamente a ${destinos.join(', ')}`,
      id: dataResend?.id || null
    });
  } catch (err) {
    console.error('Error enviando correo:', err?.message || err);
    return res.status(500).json({
      ok: false,
      error: err?.message || 'Error interno al enviar el correo'
    });
  }
});

app.listen(PORT, () => {
  console.log(`Servidor listo en http://localhost:${PORT}`);
});

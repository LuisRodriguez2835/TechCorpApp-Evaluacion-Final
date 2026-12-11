# TechCorpApp — Aplicación Empresarial Nativa Android

Aplicación móvil empresarial para Android desarrollada en **Kotlin** para **TechCorp**, diseñada en orientación vertical (`portrait`) bajo arquitectura **MVVM** con **Jetpack Compose**, **Fragments** en **Navigation Drawer**, **Firebase Authentication**, **Cloud Firestore**, persistencia local **offline-first** en **SQLite** (`techcorp_local.db` v3), consumo de **4 APIs externas REST/SDK** y un microservicio backend en Node.js (`techcorp-mail-api`) conectado a **Brevo API** para el envío automatizado de comprobantes electrónicos PDF por correo.

---

## Descarga Directa del Instalador (APK Firmado — v1.0.0)

El paquete instalador firmado digitalmente (`TechCorpApp-Release.apk`) se encuentra publicado de forma oficial y verificable en **GitHub Releases**:

* **Descargar APK v1.0.0:** [TechCorpApp-Release.apk](https://github.com/LuisRodriguez2835/TechCorpApp-Evaluacion-Final/releases/download/v1.0.0/TechCorpApp-Release.apk)
* **Repositorio Oficial:** `https://github.com/LuisRodriguez2835/TechCorpApp-Evaluacion-Final.git`

> **Nota de instalación en Android:** Al ser una distribución directa fuera de Google Play Store, habilita **"Instalar apps desconocidas"** para tu navegador o gestor de archivos y, si Google Play Protect solicita confirmación, permite la instalación del paquete firmado.

---

## 1. Arquitectura General y Módulos del Sistema

* **Patrón Arquitectónico:** MVVM (`TechCorpViewModel.kt` con `StateFlow<TechCorpUiState>`) + capa de datos unificada (`TechCorpRepository.kt`).
* **Control de Rutas Protegidas:**
  * **Acceso Público (Invitado):** `Inicio`, `Nosotros` y `Login`.
  * **Acceso Protegido (Requiere sesión activa):** `Portafolio`, `Cotizador`, `Contactos`, `Comprobantes`, `Servicios Activos`, `Servicios Anulados`, `Soporte`, `Valóranos` y `Editar Perfil`.
* **Experiencia de Usuario Uniforme (`TechCorpPopupCard`):** Todos los formularios y acciones críticas (`Login`, `Registro`, `Recuperación de clave`, `Contactos`, `Cotizador`, `Soporte` y `Editar Perfil`) utilizan un componente modal unificado de alerta con mensajes claros y amigables para estados de éxito, advertencia y error.

---

## 2. Integración de APIs Externas y Servicios REST

| API / SDK Integrado | Módulos donde opera | Propósito Funcional |
| :--- | :--- | :--- |
| **Google Maps SDK / Maps Compose** | `Nosotros` | Mapa interactivo de la sede corporativa en Breña, Lima (`-12.0665, -77.0485`) con marcador personalizado, modos de vista y navegación GPS. |
| **API REST de Tipo de Cambio (PEN/USD)** | `Cotizador`, `Salarios`, `Comprobantes` | Consulta la tasa de cambio vigente en tiempo real para calcular presupuestos, boletas y comprobantes en Soles (`S/.`) y Dólares (`USD`). |
| **API de Días Feriados / Días Hábiles** | `Cotizador`, `Servicios Activos` | Calcula fechas reales de entrega descontando feriados y fines de semana para proyectar cronogramas exactos en días laborables. |
| **API de Consulta SUNAT / RENIEC** | `Comprobantes`, `Cotizador` | Valida y autocompleta datos fiscales del cliente (**RUC** para Facturas y **DNI** para Boletas) mediante token seguro (`BuildConfig.SUNAT_API_TOKEN`). |

---

## 3. Backend de Envío de Comprobantes (`techcorp-mail-api`)

En la carpeta `techcorp-mail-api/` se incluye el microservicio backend desarrollado en **Node.js** e integrado con **Brevo API** para el despacho transaccional de comprobantes electrónicos:

1. **Generación de PDF en Android:** `TechCorpViewModel.emitirComprobantePdfCompra()` construye la Boleta (`B001`) o Factura (`F001`) con `android.graphics.pdf.PdfDocument`, detallando Subtotal, IGV (18%), Total en PEN y equivalencia en USD.
2. **Despacho Automatizado por Correo:** La aplicación envía los datos fiscales y el comprobante al microservicio `techcorp-mail-api`, que autentica con **Brevo API** y entrega el documento en la bandeja de entrada del cliente.

---

## 4. Seguridad, Sesiones y Persistencia Offline-First

* **Control de Intentos y Sesiones:**
  * Bloqueo temporal de 2 minutos tras **5 intentos fallidos** de inicio de sesión (con sugerencia de restablecimiento de clave al 4.º intento).
  * Límite de máximo **3 sesiones activas simultáneas** por usuario registradas en `usuarios/{uid}/sesiones` en Cloud Firestore.
  * Recuperación directa de contraseña mediante `FirebaseAuth.sendPasswordResetEmail()`.
  * Eliminación segura de cuenta con reautenticación obligatoria y limpieza de datos en Firestore y SQLite.
* **Motor Offline-First (`TechCorpLocalDbHelper.kt`):**
  * Base de datos local SQLite v3 (`techcorp_local.db`) con tablas `salarios_local`, `usuarios_local`, `contactos_local`, `cotizaciones_local` y `tickets_local`.
  * Sincronización automática con Cloud Firestore (`sincronizarTodoOffline()`) al recuperar conectividad.

---

## 5. Estructura del Proyecto

```text
TechCorpApp-Evaluacion-Final/
├── app/
│   └── src/main/
│       ├── AndroidManifest.xml
│       └── java/com/example/techcorpapp/
│           ├── MainActivity.kt                  # Drawer, navegación, pop-ups uniformes y vistas base
│           ├── SplashActivity.kt                # Pantalla de bienvenida (5 segundos, portrait)
│           ├── TechCorpModulosAvanzados.kt      # Cotizador, Portafolio, Soporte SLA y Planes
│           ├── *Fragment.kt                     # Fragments de navegación modular
│           ├── data/
│           │   ├── TechCorpRepository.kt        # Coordinación Firebase Auth, Firestore, REST y SQLite
│           │   ├── TechCorpLocalDbHelper.kt     # Persistencia SQLite v3 y cola offline
│           │   └── TechCorpRemoteDataSource.kt  # Consumo de APIs REST (Cambio, Feriados, SUNAT)
│           └── ui/
│               ├── theme/                       # Color.kt, Theme.kt, Type.kt
│               └── viewmodel/TechCorpViewModel.kt
└── techcorp-mail-api/                           # Backend Node.js + Brevo API para envío de PDFs


Equipo de Desarrollo — IDAT (Lima, Perú — 2026)
Luis Alvarez — Arquitectura MVVM, SQLite Offline-First, APIs REST, Comprobantes & Backend

Christian Puscan — Identidad Visual, Tipografía, Navigation Drawer & Google Maps SDK

Santiago Rosado — Firebase Auth, Cloud Firestore, Persistencia de Sesión & Formularios

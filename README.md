# TechCorpApp — Aplicación Empresarial Nativa Android

Aplicación móvil empresarial para Android desarrollada en **Kotlin** para **TechCorp**, diseñada en orientación vertical (`portrait`) bajo arquitectura **MVVM** con **Jetpack Compose**, **Fragments** en **Navigation Drawer**, **Firebase Authentication**, **Cloud Firestore**, persistencia local en **SQLite** (`techcorp_local.db`) y **SharedPreferences**, consumo de servicio **REST** y ubicación corporativa con **Google Maps SDK**[cite: 15, 16, 18, 20, 32, 33].

---

## 1. Cumplimiento de Requisitos de Evaluación Final

* **Aplicación corporativa en vertical con identidad propia:** configurada en orientación vertical estricta (`screenOrientation="portrait"`) con ícono (`@mipmap/ic_launcher` / `@mipmap/ic_launcher_round`) y nombre de presentación (`@string/app_name`)[cite: 18].
* **Tipografía y diseño visual:** estilos tipográficos definidos (`TituloStyle` / `ParrafoStyle` y `ui/theme/Type.kt`), paleta corporativa oscura en **Material Design 3** y configuración de colores y temas en `ui/theme/` y `res/values/`[cite: 34, 35, 36].
* **Splash Player de 5 segundos y múltiples Activities:** `SplashActivity` como pantalla de inicio de 5 segundos con transición hacia `MainActivity`[cite: 18].
* **Navigation Drawer con Fragments:** menú lateral que integra `Inicio`, `Nosotros`, `Contactos`, `Login` (además de `Salarios` y `Editar Perfil`) respaldado por `Fragment`s reales y `ComposeView`[cite: 20, 34].
* **Autenticación, registro y sesión persistente:** pantalla inicial de `Login` cuando no hay sesión activa, flujo de registro e inicio de sesión con **Firebase Authentication** y **Cloud Firestore**, recuperación y cambio de contraseña, persistencia de sesión y última sección visitada, y botón **Cerrar sesión** dentro del **Navigation Drawer**[cite: 20, 32].
* **Presentación de la empresa y mapa con Google Maps:** vista de *Inicio* con presentación, carrusel, servicios y canales de atención, y vista de *Nosotros* con información institucional y mapa interactivo con **Google Maps API** (`com.google.android.geo.API_KEY`)[cite: 18, 33, 34].
* **Formulario de contactos y CRUD con control de autoría:** envío de solicitudes/comentarios a **Cloud Firestore** (con respaldo local) y acciones de **editar** y **eliminar** habilitadas exclusivamente para los comentarios creados por el `uid` del usuario autenticado[cite: 20, 32].
* **Formulario de salarios, persistencia offline-first y API REST:** cálculo de retención y salario neto, guardado inmediato en **SQLite**, sincronización con **Cloud Firestore** sin duplicados y consulta **REST** (`https://open.er-api.com/v6/latest/PEN`) con mapeo de códigos HTTP[cite: 32, 33].

---

## 2. Arquitectura y Flujo de Datos (MVVM + Offline-First)

La aplicación separa la interfaz visual, el estado reactivo y el acceso a datos en capas bien definidas:

* **Capa de Presentación (`Activities`, `Fragments` y `Composables`):** `SplashActivity` y `MainActivity` hospedan y coordinan `InicioFragment`, `NosotrosFragment`, `ContactosFragment`, `LoginFragment`, `SalarioFragment` y `EditarPerfilFragment`, observando `StateFlow<TechCorpUiState>`[cite: 18, 20, 34].
* **Capa de Estado y Validación (`TechCorpViewModel`):** gestiona `TechCorpUiState`, controla el acceso a rutas protegidas (`Salarios`, `Contactos`, `Editar Perfil`), valida campos de entrada antes de persistir, coordina listeners de Firestore y dispara sincronizaciones offline y consultas REST.
* **Capa de Datos (`TechCorpRepository`, `TechCorpLocalDbHelper`, `TechCorpRemoteDataSource`):**
  * **`TechCorpLocalDbHelper` (`techcorp_local.db`, versión 2):** administra las tablas `salarios_local`, `usuarios_local` y `contactos_local`, registrando estado de sincronización (`sincronizado`) y borrado lógico (`eliminado`) para operar con o sin internet[cite: 32].
  * **`TechCorpRemoteDataSource`:** realiza peticiones HTTP (`HttpURLConnection`) en `Dispatchers.IO` al endpoint `https://open.er-api.com/v6/latest/PEN` y traduce códigos y errores mediante `ApiErrorMapper` (`400`, `401`, `402`, `403`, `404`, `405`, `409`, `429`, `5xx`, `503`)[cite: 33].
  * **`TechCorpRepository`:** unifica **Firebase Auth**, **Cloud Firestore**, **SQLite** y **SharedPreferences** (persistencia de sección `ultima_seccion` y respaldo de sesión/datos)[cite: 32].

---

## 3. Validaciones Implementadas

* **Autenticación y registro:** exige correo electrónico válido; en registro exige nombre y apellido (mínimo 3 caracteres con letras) y usuario sin espacios; valida contraseñas de **8 a 12 caracteres** con al menos **1 mayúscula**, **letras**, **números** y **1 símbolo**, además de coincidencia en la confirmación.
* **Recuperación y cambio de contraseña:** valida correo válido para restablecimiento; en cambio de clave exige contraseña actual, impide repetir la clave anterior, aplica las reglas de seguridad y verifica confirmación.
* **Contactos y autoría:** valida nombre (mínimo 3 caracteres con letras), correo válido, teléfono celular de **9 dígitos** iniciado en `9` y mensaje de **mínimo 10 caracteres**; bloquea con `Error 403` cualquier intento de editar o eliminar comentarios que no pertenezcan al `uid` activo[cite: 20].
* **Cálculo de salarios:** valida nombre del trabajador (mínimo 3 letras), sueldo base mayor a `0.0` y hasta `1,000,000.00`, y porcentaje de descuento entre `0%` y `100%`, calculando monto descontado, salario neto y referencia en USD cuando hay tasa REST disponible.
* **Control de rutas protegidas:** redirige a `Login` con aviso de ruta protegida si se intenta acceder a vistas restringidas sin sesión activa.

---

## 4. Estructura del Proyecto

```text
TechCorpApp/
├── app/
│   ├── build.gradle.kts
│   ├── google-services.json
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/example/techcorpapp/
│       │   │   ├── SplashActivity.kt
│       │   │   ├── MainActivity.kt
│       │   │   ├── InicioFragment.kt
│       │   │   ├── NosotrosFragment.kt
│       │   │   ├── ContactosFragment.kt
│       │   │   ├── LoginFragment.kt
│       │   │   ├── SalarioFragment.kt
│       │   │   ├── EditarPerfilFragment.kt
│       │   │   ├── data/
│       │   │   │   ├── TechCorpLocalDbHelper.kt
│       │   │   │   ├── TechCorpRemoteDataSource.kt
│       │   │   │   └── TechCorpRepository.kt
│       │   │   └── ui/
│       │   │       ├── theme/
│       │   │       │   ├── Color.kt
│       │   │       │   ├── Theme.kt
│       │   │       │   └── Type.kt
│       │   │       └── viewmodel/
│       │   │           └── TechCorpViewModel.kt
│       │   └── res/
│       │       ├── drawable/
│       │       ├── layout/
│       │       ├── menu/
│       │       ├── mipmap-*/
│       │       ├── navigation/
│       │       ├── values/
│       │       └── xml/
│       ├── androidTest/
│       └── test/
├── build.gradle.kts
├── gradle.properties
├── settings.gradle.kts
└── README.md
```[cite: 15, 16, 18, 20, 32, 33, 34, 35, 36]

---

## 5. Tecnologías, Dependencias y Configuración

* **Lenguaje y UI:** Kotlin, Jetpack Compose BOM, Material 3, Material Icons Extended, ViewModel Compose, Fragment KTX, Navigation Fragment/UI KTX, AppCompat y ConstraintLayout[cite: 15].
* **SDKs:** `minSdk = 24`, `compileSdk = 37`, `targetSdk = 37`, Java/Kotlin `JVM 11`[cite: 15].
* **Firebase:** Firebase BoM `33.7.0` (`firebase-auth-ktx` y `firebase-firestore-ktx`), plugin `com.google.gms.google-services` y `app/google-services.json` (`com.example.techcorpapp`)[cite: 15, 16].
* **Google Maps:** `play-services-maps:19.0.0` y `maps-compose:6.2.1`, con `<meta-data android:name="com.google.android.geo.API_KEY" android:value="@string/google_maps_key" />` en `AndroidManifest.xml`[cite: 15, 18].
* **Permisos:** `INTERNET` y `ACCESS_NETWORK_STATE` declarados en `AndroidManifest.xml`[cite: 18].

---

## 6. Compilación, Ejecución y Generación del APK

1. Abre la carpeta `TechCorpApp` en **Android Studio** y permite que **Gradle** sincronice las dependencias[cite: 15].
2. Asegúrate de tener configurada tu clave en `@string/google_maps_key` y las reglas de **Cloud Firestore** habilitadas en Firebase Console para tu proyecto `techcorpapp`[cite: 16, 18].
3. Ejecuta la aplicación en un emulador o dispositivo físico con **Run** (`Shift + F10`).
4. Para generar el instalable APK:
   * Desde Android Studio: **Build → Generate App Bundles or APKs → Generate APKs...** (o **Build → Build Bundle(s) / APK(s) → Build APK(s)**)[cite: 15].
   * Desde terminal: `./gradlew assembleDebug` (o `.\gradlew.bat assembleDebug` en Windows)[cite: 15].

---

## 7. Integrantes del Equipo

* **Luis Rodriguez**
* **Christian Puscan**
* **Santiago Rosado**

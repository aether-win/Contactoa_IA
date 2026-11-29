# Inventario de dependencias y licencias de terceros

Estado: **0.3.0 (contactos completos, teléfono y mensajería SMS/MMS)**. Revisar este archivo cada vez que se añada o actualice una dependencia.

## Dependencias que se incluyen en la APK

| Artefacto | Versión | Licencia | Uso |
|---|---|---|---|
| `androidx.core:core-ktx` | 1.16.0 | Apache 2.0 | Utilidades de Android |
| `com.googlecode.libphonenumber:libphonenumber` | 9.0.44 | Apache 2.0 (Google) | Países, prefijos, formato, validación y E.164 (ADR-0017) |
| `androidx.savedstate:savedstate-ktx` | 1.3.0 | Apache 2.0 | Estado de Compose en la ventana flotante de llamada |
| `androidx.activity:activity-compose` | 1.10.1 | Apache 2.0 | Actividad Compose y permisos |
| `androidx.lifecycle:lifecycle-runtime-compose` | 2.9.1 | Apache 2.0 | Recolección de flujos según ciclo de vida |
| `androidx.lifecycle:lifecycle-viewmodel-compose` | 2.9.1 | Apache 2.0 | ViewModel |
| `androidx.navigation:navigation-compose` | 2.9.0 | Apache 2.0 | Navegación |
| `androidx.datastore:datastore-preferences` | 1.1.7 | Apache 2.0 | Ajustes locales |
| `androidx.compose:compose-bom` (ui, foundation, material3, material-icons-extended) | 2025.06.00 | Apache 2.0 | Interfaz e iconos |
| `org.jetbrains.kotlinx:kotlinx-coroutines-android` | 1.10.2 | Apache 2.0 | Concurrencia |
| `org.jetbrains.kotlin:kotlin-stdlib` | 2.3.10 | Apache 2.0 | Biblioteca estándar de Kotlin |
| `androidx.room:room-runtime`, `room-ktx` (incluye `androidx.sqlite`) | 2.8.5 | Apache 2.0 | Metadatos de conversaciones, MMS pendientes, programados, respuestas rápidas |
| `androidx.work:work-runtime-ktx` | 2.10.1 | Apache 2.0 | Mensajes programados (sobrevive a reinicios) |
| `androidx.biometric:biometric` | 1.1.0 | Apache 2.0 | Protección con huella/rostro/PIN |
| `androidx.fragment:fragment-ktx` | 1.8.6 | Apache 2.0 | Necesaria para Biometric; fijada en una versión actual (la 1.2.x que arrastraba Biometric cerraba la app al pedir permisos) |
| `androidx.exifinterface:exifinterface` | 1.3.7 | Apache 2.0 | Orientación correcta de las fotos de contacto |

Además, la APK incluye dependencias transitivas de AndroidX (annotation, collection, savedstate, etc.), todas publicadas por Google bajo Apache 2.0. Para obtener la lista exacta de una compilación: `./gradlew :app:dependencies --configuration releaseRuntimeClasspath`.

## Solo para compilar o probar (no se distribuyen)

| Artefacto | Licencia |
|---|---|
| Android Gradle Plugin 9.5.1 | Apache 2.0 |
| Gradle 9.8.2 (incluye `gradle-wrapper.jar`) | Apache 2.0 |
| Kotlin Gradle Plugin / complemento Compose 2.3.10 | Apache 2.0 |
| KSP 2.3.12 y `androidx.room:room-compiler` 2.8.5 (generan código al compilar) | Apache 2.0 |
| `androidx.compose.ui:ui-tooling` (solo depuración) | Apache 2.0 |
| `junit:junit` 4.13.2 | EPL 1.0 (solo pruebas) |
| `androidx.test:runner` 1.6.2, `androidx.test:rules` 1.6.1, `androidx.test.ext:junit` 1.2.1, `androidx.test.uiautomator:uiautomator` 2.3.0 | Apache 2.0 (solo pruebas instrumentadas) |
| `androidx.compose.ui:ui-test-junit4` y `ui-test-manifest` (vía compose-bom 2025.06.00) | Apache 2.0 (solo pruebas; `ui-test-manifest` va solo en la APK de depuración) |

### Acciones de GitHub usadas en CI (no forman parte de la app)
> Licencias tomadas de lo que publican esos proyectos; **no se pudieron comprobar en la sesión del 2026-11-28** (sin acceso a esos repositorios). Verificarlas en su archivo LICENSE antes de cualquier distribución.

| Acción | Licencia |
|---|---|
| `actions/checkout@v4`, `actions/setup-java@v4`, `actions/upload-artifact@v4` | MIT |
| `gradle/actions/setup-gradle@v4` | MIT |
| `reactivecircus/android-emulator-runner@v2` (solo el workflow «Pruebas en emulador») | Apache 2.0 |

## Compatibilidad con la licencia MIT del proyecto

Apache 2.0 permite redistribuir los binarios dentro de una app con otra licencia, incluso comercial, siempre que:
1. Se incluya una copia de la licencia Apache 2.0 y los avisos (NOTICE) de cada biblioteca.
2. No se use el nombre de los autores para promocionar el producto.

La pantalla «Licencias de código abierto» de Ajustes (`st_licenses_text`) lista las bibliotecas incluidas. **Pendiente antes de publicar:** incluir el texto completo de los avisos NOTICE de cada biblioteca.

## Recursos gráficos
- Icono de NEXORA (adaptativo, monocromo) y de notificación: diseños originales de este proyecto, vectores escritos a mano (`ic_launcher_*.xml`, `ic_stat_message.xml`; ver ADR-0010).
- Iconos de interfaz: Material Icons de Google, Apache 2.0 (vía `material-icons-extended`).
- No se usan tipografías externas (se usa la del sistema).

## Lo que NO se usa
- Ningún artefacto `org.fossify:*` ni otro código GPL/LGPL/AGPL.
- Ningún archivo, diseño, texto, icono (Ionicons/Twemoji) ni biblioteca de Relay SMS (ver ADR-0007).
- Ninguna biblioteca de análisis, publicidad ni red.

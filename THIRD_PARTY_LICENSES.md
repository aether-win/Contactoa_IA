# Inventario de dependencias y licencias de terceros

Estado: **0.3.0 (contactos completos, teléfono y mensajería SMS/MMS)**. Revisar este archivo cada vez que se añada o actualice una dependencia.

## Dependencias que se incluyen en la APK

| Artefacto | Versión | Licencia | Uso |
|---|---|---|---|
| `androidx.core:core-ktx` | 1.16.0 | Apache 2.0 | Utilidades de Android |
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
| `androidx.biometric:biometric` (incluye `androidx.fragment`) | 1.1.0 | Apache 2.0 | Protección con huella/rostro/PIN |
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

## Compatibilidad con la licencia MIT del proyecto

Apache 2.0 permite redistribuir los binarios dentro de una app con otra licencia, incluso comercial, siempre que:
1. Se incluya una copia de la licencia Apache 2.0 y los avisos (NOTICE) de cada biblioteca.
2. No se use el nombre de los autores para promocionar el producto.

**Pendiente antes de publicar:** añadir una pantalla "Licencias de código abierto" en Ajustes (etapa 8) que muestre estos avisos. Hasta entonces, este archivo cumple la función de registro.

## Recursos gráficos
- Icono de la app y de notificación: diseños originales de este proyecto (`ic_launcher_*.xml`, `ic_stat_message.xml`).
- Iconos de interfaz: Material Icons de Google, Apache 2.0 (vía `material-icons-extended`).
- No se usan tipografías externas (se usa la del sistema).

## Lo que NO se usa
- Ningún artefacto `org.fossify:*` ni otro código GPL/LGPL/AGPL.
- Ningún archivo, diseño, texto, icono (Ionicons/Twemoji) ni biblioteca de Relay SMS (ver ADR-0007).
- Ninguna biblioteca de análisis, publicidad ni red.

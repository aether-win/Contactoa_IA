# ADR-0010 — Marca NEXORA con continuidad técnica de Vínculo

**Estado:** aceptada · **Fecha:** 2026-11-28 · **Decisión del titular:** el producto se llama NEXORA.

## Contexto
El proyecto nació como **Vínculo**. El titular decidió que el producto se llame **NEXORA**, con una identidad visual propia: tecnológica, elegante y *premium*, en azul nocturno y azul eléctrico con acentos violeta y lavanda, independiente de Google, Samsung, Gemini, Fossify y Relay.

Renombrar los identificadores técnicos rompería las instalaciones y los datos existentes:

| Identificador | Valor | Qué se rompería si cambia |
|---|---|---|
| `applicationId` | `app.vinculo.contactos` (`.debug` en depuración) | Android lo trataría como **otra app**: rol SMS, permisos, datos y ajustes perdidos; dos iconos instalados |
| `namespace` y paquetes Kotlin | `app.vinculo.*` | Nada visible, pero obliga a tocar todo el código y los componentes declarados del manifiesto (receptores del rol SMS) |
| Autoridad del FileProvider | `${applicationId}.archivos` | URIs de adjuntos MMS pendientes |
| Room | `mensajeria.db` | Borradores, programados, archivadas, protegidas, MMS pendientes |
| DataStore | `ajustes` (clave `paleta`, etc.) | Preferencias del usuario |
| Cabecera de copias cifradas | `VINCULO1` (`BackupCrypto`) | Las copias `.vbk` ya hechas no podrían restaurarse |
| Acciones internas | `app.vinculo.messaging.*` | PendingIntent de notificaciones y estados de envío en curso |

## Decisión
1. **Se cambia lo visible:** nombre de la app (`app_name`), título de la lista, textos de permisos, pantalla del rol SMS, ajustes, licencias y nombre sugerido de las copias nuevas (`nexora-sms-AAAA-MM-DD.vbk`).
2. **No se cambia ningún identificador técnico** de la tabla anterior. NEXORA se instala como actualización de Vínculo y conserva rol, permisos y datos.
3. **Icono original nuevo** (`app/src/main/res/drawable/ic_launcher_*`): una N trazada como circuito que une dos nodos y dos arcos de órbita, sobre fondo azul nocturno en degradado. Hay versiones adaptativa (fondo y primer plano) y monocromática para los iconos temáticos de Android 13+, todas dentro de la zona segura de 66 dp. El icono de notificación es una burbuja con la N recortada. Son diseños propios, en vectores escritos a mano. Vista previa: `docs/marca/icono-nexora-vista-previa.png`.
4. **Paleta «Nocturno»** en `core/designsystem/.../theme/Color.kt`, añadida a las existentes (Turquesa, Índigo, Coral), que se conservan. Es la predeterminada **solo para quien nunca eligió paleta**: la elección guardada en DataStore se respeta, porque se guarda por nombre. Contraste WCAG calculado de los pares principales: ≥ 5,6:1 en claro y ≥ 5,6:1 en oscuro/AMOLED.
5. El fondo de ventana previo a Compose (`vinculo_background`) pasa a los tonos de Nocturno. Los nombres de recursos internos (`Theme.Vinculo`, `vinculo_background`, `VinculoTheme`) se mantienen, porque no son visibles.

## Consecuencias
- No hay migración de datos y la actualización es transparente.
- En el código siguen apareciendo nombres `Vinculo*`. Son identificadores internos y no deben renombrarse en bloque.
- Al publicar con otra cuenta o en otra tienda, el `applicationId` podrá revisarse **solo** para instalaciones nuevas y con un ADR propio.
- **Pendiente de verificar en dispositivo:** el aspecto del icono en distintos *launchers* (círculo, *squircle*, Samsung One UI), los iconos temáticos y las densidades. Las vistas previas solo se generaron rasterizando los vectores en el entorno de desarrollo.

## Adenda 2026-11-28 (2): escritura y diseño
- **Escritura del nombre:** el titular pidió «Nexora» (no «NEXORA») en todo lo visible. Los identificadores técnicos siguen sin cambios.
- **Diseño de interfaz:** a petición del titular, la interfaz se acerca a una estética de fabricante «para una mano», sin copiar iconos, textos ni recursos de nadie. `NexoraScreen` (cabecera grande que se pliega al desplazar, con el título al alcance del pulgar) y listas agrupadas en tarjetas redondeadas (`nexoraGroupItem`), en `core/designsystem`. Son patrones generales de diseño, implementados desde cero con Material 3 de Compose.

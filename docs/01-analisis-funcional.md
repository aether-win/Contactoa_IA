# Etapa 1 — Análisis funcional

> Documento redactado en lenguaje propio a partir de **observar el comportamiento** de una aplicación de contactos de referencia (Fossify Contacts, GPL‑3.0). Aquí solo se describen *qué hace* una aplicación de contactos y *qué necesita*; no se describe ni se reproduce *cómo* lo implementa la referencia. Ninguna clase, recurso, cadena de texto ni archivo de la referencia forma parte de este proyecto.

## 1. Observaciones generales sobre la referencia

| Aspecto | Lo observado | Consecuencia para Vínculo |
|---|---|---|
| Tecnología de interfaz | Vistas XML clásicas + `ViewPager` con fragmentos | Vínculo usa **Jetpack Compose + Material 3** (diseño desde cero) |
| Lógica de datos | La mayor parte vive en una biblioteca compartida externa (también GPL) | Vínculo escribe su propia capa de datos sobre la API pública `ContactsContract` de Android |
| vCard | Usa una biblioteca de terceros para leer/escribir | Vínculo implementará su propio lector/escritor vCard (ver ADR‑0005) |
| Contactos "privados" | Base de datos propia, fuera del proveedor del sistema | Se incluye como funcionalidad opcional en una etapa posterior (Room) |
| Versión mínima | Android 8.0 (API 26) | Se mantiene API 26 como mínimo: cubre >95 % de dispositivos |

## 2. Inventario de funcionalidades de una app de contactos

### 2.1 Pantalla principal
- Tres secciones navegables: **Contactos**, **Favoritos**, **Grupos**. El usuario puede elegir cuáles se muestran y cuál abre por defecto.
- Botón flotante para crear contacto.
- Barra de búsqueda que filtra en vivo por nombre, número, correo, organización y apodo.
- Índice alfabético lateral para saltar rápidamente por letra.
- Selección múltiple (pulsación larga) con acciones en lote: eliminar, añadir a favoritos, añadir a grupo, compartir, enviar SMS o correo a todos, crear acceso directo.
- Ordenación: por nombre, apellido, nombre completo o fecha de creación; ascendente/descendente. En Favoritos, orden manual (arrastrar).
- Filtro por **origen** (cuenta: Google, teléfono, SIM, otras apps de sincronización).
- Favoritos: vista en lista o en cuadrícula con número de columnas configurable.

### 2.2 Detalle de contacto
- Foto grande, nombre, organización.
- Secciones: teléfonos, correos, direcciones, mensajería (IM), sitios web, eventos (cumpleaños, aniversarios), grupos, notas, origen, tono de llamada.
- **Acciones rápidas**: llamar, SMS, videollamada, correo, abrir en apps de mensajería instaladas (WhatsApp, Telegram, Signal, etc.), abrir dirección en mapas.
- Copiar cualquier dato con pulsación larga.
- Compartir como vCard, editar, eliminar, marcar favorito.
- Cuando el contacto del sistema está unido a varios contactos "crudos" (*raw contacts*) de distintas cuentas, se muestran los datos combinados.

### 2.3 Crear / editar contacto
- Campos de nombre: prefijo, nombre, segundo nombre, apellido, sufijo, apodo.
- Listas repetibles con etiqueta: teléfonos (móvil, casa, trabajo, fax, personalizada…), correos, direcciones, IM, sitios web, eventos.
- Organización (empresa y cargo), notas, grupos, tono de llamada, foto (cámara, galería, quitar).
- Selección de la cuenta destino al crear.
- El usuario puede ocultar campos que no usa.
- Aviso al salir con cambios sin guardar.

### 2.4 Grupos
- Listar grupos con número de miembros; crear, renombrar, eliminar.
- Ver los miembros de un grupo, añadir y quitar contactos.
- Enviar SMS o correo a todo el grupo; asignar tono al grupo.

### 2.5 Importar / exportar
- Importar archivos `.vcf` (abrir desde el gestor de archivos o "compartir con").
- Exportar todos o una selección de orígenes a `.vcf` mediante el selector de archivos del sistema.
- Copias de seguridad automáticas periódicas (carpeta, nombre de archivo, orígenes).

### 2.6 Duplicados
- Opción para **fusionar visualmente** contactos duplicados (mismo nombre y datos coincidentes) en la lista.

### 2.7 Integración con Android (intents que atiende)
| Intent | Uso |
|---|---|
| `VIEW` de contacto / `QUICK_CONTACT` | Abrir el detalle desde otras apps |
| `INSERT`, `EDIT` | Crear/editar desde otras apps (p. ej., el marcador) |
| `INSERT_OR_EDIT` | "Añadir este número a un contacto" |
| `PICK` (contacto, teléfono, correo) | Seleccionar un contacto para otra app |
| `VIEW`/`SEND` de `text/vcard` | Importar un vCard recibido |
| `APPLICATION_PREFERENCES` | Acceso directo a ajustes desde el sistema |

### 2.8 Ajustes observados
Personalización de colores, idioma, tamaño de fuente, pestañas visibles y por defecto, campos visibles, acción al tocar un contacto (ver, editar, llamar), confirmación antes de llamar, mostrar miniaturas, mostrar números en la lista, solo contactos con número, formatear números, empezar nombre por apellido, fusionar duplicados, mostrar contactos privados, copias automáticas.

## 3. Permisos necesarios

| Permiso | Para qué | Decisión en Vínculo |
|---|---|---|
| `READ_CONTACTS` | Leer contactos | Obligatorio, solicitado en tiempo de ejecución con explicación previa |
| `WRITE_CONTACTS` | Crear/editar/eliminar | Se pide solo cuando el usuario intenta modificar |
| `GET_ACCOUNTS` | Listar cuentas destino | Se usa `AccountManager` en etapa de edición; evaluar necesidad real |
| `CALL_PHONE` | Llamar directamente | **No se usa**: se abre el marcador con `ACTION_DIAL` (sin permiso, más seguro) |
| `RECEIVE_BOOT_COMPLETED` | Reprogramar copias automáticas | Sustituido por **WorkManager** cuando llegue esa etapa |
| `WRITE_EXTERNAL_STORAGE` | Exportar en Android ≤ 9 | **No se usa**: Storage Access Framework (selector de archivos) |

## 4. Compatibilidad
- Mínimo Android 8.0 (API 26); objetivo API 36.
- Android 13+: idioma por app vía `LocaleManager` (configuración por app del sistema).
- Android 12+: colores dinámicos (Material You) opcionales.
- Teléfonos sin telefonía (tabletas): las acciones de llamada se ocultan si no hay app que las atienda.

## 5. Funcionalidades para Vínculo (alcance)

**MVP (etapas 4‑6):** listar, buscar, ver detalle, acciones rápidas, favoritos, crear/editar/eliminar, múltiples teléfonos y correos, foto.
**Versión 1.0 (etapas 7‑9):** grupos, importar/exportar vCard propio, duplicados, intents del sistema, ajustes completos.
**Posterior:** copias automáticas con WorkManager, contactos privados locales (Room), widgets.

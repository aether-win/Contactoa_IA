# Hoja de ruta por etapas

| # | Etapa | Estado | Contenido |
|---|---|---|---|
| 1 | Análisis funcional | ✅ | `docs/01-analisis-funcional.md` |
| 2 | Especificación técnica | ✅ | `docs/02-especificacion-tecnica.md` |
| 3 | Diseño de arquitectura | ✅ | `docs/03-arquitectura.md`, `docs/adr/` |
| 4 | Configuración del proyecto + primera funcionalidad | ✅ | Multimódulo, tema propio, permisos, lista, búsqueda, índice alfabético, favoritos, detalle, acciones rápidas, marcar favorito, eliminar |
| 5 | Editor de contactos | ✅ código escrito | `:feature:editor`: crear/editar con varios teléfonos, correos, direcciones, organización, notas; elegir cuenta; aviso de cambios sin guardar; sustituye al editor del sistema |
| 6 | Fotos y acciones avanzadas | ✅ compila | Foto desde cámara/galería con recorte; botones de WhatsApp/Telegram/Signal leyendo sus filas en `ContactsContract`; selección múltiple (pulsación larga) con favoritos, compartir vCard y eliminar en lote |
| 7 | Grupos y vCard | ✅ código escrito | `:feature:groups`; `:core:vcard` propio con pruebas; importar (`VIEW`/`SEND` de `text/vcard`) y exportar con el selector de archivos |
| 8 | Ajustes e integración con el sistema | ✅ código escrito | `:feature:settings` (orden, pestaña inicial, campos visibles, idioma, pantalla de licencias); *intents* `INSERT`, `EDIT`, `INSERT_OR_EDIT`, `PICK`, `QUICK_CONTACT` |
| 9 | Duplicados | ✅ código escrito | Detección por nombre normalizado + teléfono/correo coincidente; pantalla para revisar y unir (`AggregationExceptions`) |
| 10 | Calidad y publicación | ⏳ en curso | **Hecho:** 87 pruebas JVM (casos límite y entradas malformadas), lector PDU endurecido, `dataExtractionRules`. **Pendiente:** compilar, pruebas instrumentadas/UI/manuales (`docs/pruebas/01-matriz-de-pruebas.md`), accesibilidad en dispositivo, traducción al inglés, firma, Play Store |
| 11 | Marca NEXORA | ✅ código escrito | Nombre visible, icono adaptativo/monocromo/notificación originales, paleta Nocturno por defecto; identificadores técnicos sin cambios (ADR-0010). Pendiente de ver en dispositivo |

## Mensajería (ver `docs/mensajeria/02-plan-integracion.md`)

| Fase | Contenido | Estado |
|---|---|---|
| M1 | SMS completo, rol predeterminado, SIM dual, conversaciones, chat, notificaciones, integración con contactos, AMOLED | ✅ código escrito |
| M2 | MMS con formato PDU propio (recibir/descargar/enviar, grupos, adjuntos, visor y reproductor) y programados | ✅ código escrito |
| M3 | Bloqueo biométrico, copia cifrada, ajustes de mensajería, respuestas rápidas | ✅ código escrito |
| M4 | Teléfono: marcador con T9 y registro de llamadas (sin pantalla de llamada en curso) | ✅ código escrito |

> **28-nov-2026:** el conjunto **compila sin errores** en GitHub Actions (rama `nexora`), con las pruebas JVM superadas, APK de depuración guardado como artefacto y sin permiso `INTERNET`. **Falta probarlo en un teléfono real** con SIM y operador. La compilación en GitHub Actions es manual (pestaña *Actions → Compilar Vínculo → Run workflow*).

## Sesión NEXORA (28-nov-2026)

| Tema | Estado |
|---|---|
| Compilación Android completa | ✅ GitHub Actions, rama `nexora` (2 errores corregidos: `ACTION_RESPOND_VIA_MESSAGE`, alias en `MmsStore`) |
| Permisos en contexto (notificaciones, SIM, número propio) | ✅ compila · pendiente en dispositivo |
| «Mi número» para grupos MMS | ✅ compila · pendiente en dispositivo |
| Copia de mensajes v2 con adjuntos MMS (ADR-0012) | ✅ compila · `BackupArchive` probado en JVM · pendiente en dispositivo |
| Selección múltiple en contactos | ✅ compila · prueba de interfaz preparada |
| Duplicados: «Vincular» explicado; SIM de solo lectura explicada | ✅ compila |
| Pruebas instrumentadas y de interfaz | ✅ compilan · se ejecutan en emulador con la opción `emulador` |
| Traducción al inglés, firma de *release*, Google Play | ⏳ no empezado (fuera del encargo actual) |

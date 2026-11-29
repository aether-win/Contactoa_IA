# Hoja de ruta por etapas

| # | Etapa | Estado | Contenido |
|---|---|---|---|
| 1 | Análisis funcional | ✅ | `docs/01-analisis-funcional.md` |
| 2 | Especificación técnica | ✅ | `docs/02-especificacion-tecnica.md` |
| 3 | Diseño de arquitectura | ✅ | `docs/03-arquitectura.md`, `docs/adr/` |
| 4 | Configuración del proyecto + primera funcionalidad | ✅ | Multimódulo, tema propio, permisos, lista, búsqueda, índice alfabético, favoritos, detalle, acciones rápidas, marcar favorito, eliminar |
| 5 | Editor de contactos | ⏳ | `:feature:editor`: crear/editar con varios teléfonos, correos, direcciones, organización, notas; elegir cuenta; aviso de cambios sin guardar; sustituye al editor del sistema |
| 6 | Fotos y acciones avanzadas | ⏳ | Foto desde cámara/galería con recorte; botones de WhatsApp/Telegram/Signal leyendo sus filas en `ContactsContract`; selección múltiple con acciones en lote |
| 7 | Grupos y vCard | ⏳ | `:feature:groups`; `:core:vcard` propio con pruebas; importar (`VIEW`/`SEND` de `text/vcard`) y exportar con el selector de archivos |
| 8 | Ajustes e integración con el sistema | ⏳ | `:feature:settings` (orden, pestaña inicial, campos visibles, idioma, pantalla de licencias); *intents* `INSERT`, `EDIT`, `INSERT_OR_EDIT`, `PICK`, `QUICK_CONTACT` |
| 9 | Duplicados | ⏳ | Detección por nombre normalizado + teléfono/correo coincidente; pantalla para revisar y unir (`AggregationExceptions`) |
| 10 | Calidad y publicación | ⏳ | Pruebas instrumentadas, accesibilidad, traducción al inglés, firma, Play Store |

## Mensajería (ver `docs/mensajeria/02-plan-integracion.md`)

| Fase | Contenido | Estado |
|---|---|---|
| M1 | SMS completo, rol predeterminado, SIM dual, conversaciones, chat, notificaciones, integración con contactos, AMOLED | ✅ código escrito (pendiente de compilar) |
| M2 | MMS (recibir/enviar, grupos, adjuntos, reproductor) y programados | ⏳ decisión ADR-0008 |
| M3 | Bloqueo biométrico, copia de seguridad, ajustes de mensajería, respuestas predefinidas | ⏳ |
| M4 | Teléfono (marcador y registro de llamadas) | ⏳ |

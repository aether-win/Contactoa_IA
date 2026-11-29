# ADR-0011 — Excluir los datos propios de la copia y la transferencia del sistema

**Estado:** aceptada · **Fecha:** 2026-11-28

## Contexto
El manifiesto declara `android:allowBackup="false"`. Desde Android 12, para apps con `targetSdk` 31 o superior (NEXORA usa 36), ese atributo **ya no impide la transferencia entre dispositivos** (por ejemplo, al pasar los datos a un teléfono nuevo con cable o con la herramienta del fabricante). Room (`mensajeria.db`: borradores, mensajes programados, conversaciones archivadas y protegidas) y DataStore (`ajustes`) podían copiarse sin que la app lo controlara.

## Decisión
Se añade `android:dataExtractionRules="@xml/data_extraction_rules"`. Las reglas excluyen todos los dominios (`root`, `file`, `database`, `sharedpref`, `external`) tanto en `cloud-backup` como en `device-transfer`.

## Consecuencias
- Los datos propios de NEXORA no salen del teléfono por los mecanismos de copia del sistema, en coherencia con `allowBackup="false"` y con la promesa sin Internet.
- **Contactos y SMS/MMS no se ven afectados:** viven en los proveedores del sistema, que tienen su propia copia y transferencia.
- Al cambiar de teléfono hay que volver a configurar los ajustes de NEXORA y se pierden borradores, programados y la lista de conversaciones protegidas o archivadas. Para los mensajes existe la copia cifrada manual.
- **Pendiente de verificar:** que la compilación acepte las reglas (Lint `DataExtractionRules`) y probar una transferencia real en Android 12+.

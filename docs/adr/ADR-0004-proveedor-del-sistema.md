# ADR-0004 — ContactsContract como fuente principal

**Estado:** aceptada · **Fecha:** 2026-11-28

## Decisión
Los contactos se leen y escriben directamente en el proveedor del sistema (`ContactsContract`). No se mantiene una copia propia en base de datos.

## Motivo
- Los contactos se sincronizan con las cuentas del usuario (Google, etc.) y los ven el marcador y otras apps.
- Evita inconsistencias de caché.
- `ContentObserver` permite reaccionar a cambios hechos por otras apps.

## Consecuencias
La persistencia local propia (DataStore) se limita a ajustes. Room se añadirá solo si se implementan contactos privados fuera del sistema.

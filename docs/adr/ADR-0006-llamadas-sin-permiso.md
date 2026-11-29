# ADR-0006 — Acciones rápidas sin permisos peligrosos

**Estado:** aceptada · **Fecha:** 2026-11-28

## Decisión
- Llamar: `Intent.ACTION_DIAL` (abre el marcador con el número; no requiere `CALL_PHONE`).
- SMS: `ACTION_SENDTO` con `smsto:`.
- Correo: `ACTION_SENDTO` con `mailto:`.
- Mapas: `ACTION_VIEW` con `geo:0,0?q=`.
- WhatsApp/Telegram/Signal: se abren con los *data rows* que esas apps registran en `ContactsContract` (etapa 6).

## Motivo
Menos permisos = más confianza del usuario y revisión más simple en Play Store.

# ADR-0005 — Lector/escritor vCard propio

**Estado:** propuesta (se implementa en la etapa 7) · **Fecha:** 2026-11-28

## Opciones
1. Biblioteca de terceros (p. ej. ez-vcard, licencia BSD).
2. Implementación propia en un módulo Kotlin puro `:core:vcard`.

## Decisión preliminar
Opción 2: soportar vCard 2.1/3.0/4.0 con las propiedades que la app usa (`N`, `FN`, `NICKNAME`, `TEL`, `EMAIL`, `ADR`, `ORG`, `TITLE`, `URL`, `BDAY`, `ANNIVERSARY`, `NOTE`, `PHOTO`, `CATEGORIES`, `IMPP`), plegado/desplegado de líneas, *quoted-printable* y UTF-8.

## Motivo
Independencia total y pruebas unitarias propias. Si la compatibilidad con archivos raros resulta insuficiente, se reconsiderará una biblioteca BSD/Apache documentándola en el inventario.

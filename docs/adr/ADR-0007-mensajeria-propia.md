# ADR-0007 — Mensajería escrita desde cero (no se reutiliza Relay)

**Estado:** aceptada · **Fecha:** 2026-11-28

## Contexto
Se pidió integrar las capacidades de Relay SMS. La revisión (`docs/mensajeria/01-analisis-relay.md`) mostró que Relay es un proyecto mixto: la mayoría de sus archivos son **propietarios, todos los derechos reservados**; los heredados de SMS Tech (Apache 2.0) llevan modificaciones propietarias; y el diseño de interfaz se declara propietario.

## Decisión
- Relay se usa solo como referencia funcional, igual que Fossify (ADR‑0001).
- Todo el código, diseño, textos e iconos de mensajería de Vínculo son originales.
- Solo se añaden bibliotecas con licencia permisiva (Apache 2.0/MIT/BSD), documentadas en `THIRD_PARTY_LICENSES.md`.

## Consecuencias
La licencia MIT de Vínculo no cambia. Más trabajo de implementación, sobre todo en MMS (ver ADR‑0008).

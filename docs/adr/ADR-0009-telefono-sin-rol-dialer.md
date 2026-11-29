# ADR-0009 — Teléfono sin ROLE_DIALER

**Estado:** sustituida en parte por ADR-0014 (Nexora puede ser la app de teléfono predeterminada con pantalla de llamada propia) · **Fecha:** 2026-11-28

## Contexto
Para ser la app de teléfono predeterminada (`ROLE_DIALER`) Android exige implementar un `InCallService` completo: pantalla de llamada entrante y en curso, altavoz, silencio, espera, conferencias, Bluetooth, etc.

## Decisión
La pestaña Teléfono ofrece marcador (con búsqueda T9 en la agenda) y registro de llamadas. Las llamadas se hacen con `ACTION_CALL` (permiso `CALL_PHONE`, configurable) o `ACTION_DIAL`; la llamada en curso la gestiona la app de teléfono del sistema. Ser marcador predeterminado queda como trabajo futuro.

## Consecuencias
- `READ_CALL_LOG` es un permiso restringido en Google Play: solo se permite a apps de teléfono/SMS predeterminadas o con excepción aprobada. Como Vínculo puede ser la app de SMS predeterminada, se podrá declarar, pero Google revisará la ficha.

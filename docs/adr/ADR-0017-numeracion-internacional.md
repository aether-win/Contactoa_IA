# ADR-0017: Numeración internacional con libphonenumber

**Estado:** aceptada · **Fecha:** 2026-11-29 · **Encargo:** «PROMPT MAESTRO», secciones 7–11.

## Contexto
Al crear contactos se pide:
- selector de todos los países, con Honduras (+504) por defecto;
- formato según el país mientras se escribe (Honduras: `+504 9964-3422`);
- validación real, detección del país al pegar y guardado en E.164;
- evitar duplicados.

No se deben mantener reglas manuales por país.

## Decisión
- Dependencia **`com.googlecode.libphonenumber:libphonenumber` 9.0.44** (Apache 2.0, Google), expuesta por `:core:model` (`api`). Es Java puro: las pruebas JVM la usan igual que Android. No usa red.
- **`core:model/PhoneNumbers`** envuelve la biblioteca:
  - lista de países (`supportedRegions`, nombres con `Locale` en español, banderas con indicadores regionales, orden con `Collator`);
  - búsqueda por nombre sin tildes, prefijo e ISO;
  - formato mientras se escribe (`AsYouTypeFormatter`), mapeo de cursor contando dígitos y validación (`isPossibleNumberWithReason`, `isValidNumberForRegion`, tipo de número);
  - detección al pegar (`+…`, `00…`, o el prefijo del país sin «+»), E.164, formato internacional para mostrar y comparación `isNumberMatch`.
- **Editor (`InternationalPhoneField`):**
  - el campo guarda solo dígitos y el formato es una `VisualTransformation`, así el cursor no salta al borrar ni al editar en medio;
  - el selector es una hoja inferior con búsqueda;
  - cambiar de país conserva los dígitos;
  - los números no reconocibles (códigos de operador, `*611`) se editan tal cual.
- **Guardado:**
  - los números nuevos o cambiados se guardan en E.164 si son válidos;
  - los que el usuario no tocó **no se modifican**, para no alterar contactos existentes;
  - antes de guardar se busca en la agenda del sistema (`PhoneLookup`, que ignora el formato) y, si otro contacto ya tiene el número, se pregunta: abrir ese contacto, guardar igualmente o cancelar.
- La agenda sigue siendo la del sistema (ADR-0004): no hay base paralela.

## Consecuencias
- La APK crece por los metadatos de numeración (unos cientos de KB).
- `herramientas/pruebas-jvm/ejecutar.sh` necesita el JAR de libphonenumber (lo toma de la caché de Gradle o de `LIBPHONENUMBER_JAR`).
- Pruebas: `PhoneNumbersTest` (JVM) y `NuevoContactoTest` (emulador: Honduras por defecto, formato, búsqueda de país, pegado con prefijo, E.164 en la agenda, aviso de duplicado).

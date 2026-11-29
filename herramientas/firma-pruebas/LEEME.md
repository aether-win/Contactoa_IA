# Firma de pruebas de Nexora

`nexora-pruebas.jks` firma **solo** la variante `pruebas` (APK optimizado para probar en el teléfono).
Usar siempre la misma firma permite instalar cada versión nueva **encima** de la anterior, sin desinstalar
y sin perder los ajustes.

- Contraseña del almacén y de la clave: `nexora-pruebas` · alias: `nexora`.
- **No es secreta y no sirve para publicar.** Está en el repositorio a propósito. Para Google Play o
  cualquier distribución hace falta otra clave privada que nunca se suba al repositorio.
- La variante usa el identificador `app.vinculo.contactos.pruebas`: convive con la versión de depuración
  (`.debug`) y con la futura versión publicada.

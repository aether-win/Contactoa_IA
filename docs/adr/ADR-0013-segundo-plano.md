# ADR-0013: funcionamiento en segundo plano (batería y alarmas exactas)

**Estado:** aceptada · **Fecha:** 2026-11-28 · **Decisión del titular:** «agrega todos los permisos necesarios».

## Contexto
- **Recibir SMS y MMS no necesita que la app esté abierta.** Como app de SMS predeterminada, Android entrega `SMS_DELIVER` y `WAP_PUSH_DELIVER` aunque NEXORA esté cerrada o tras reiniciar.
- **Los mensajes programados sí dependían del ahorro de batería.** Iban solo con WorkManager, que Android (y aún más Samsung y Xiaomi) puede retrasar varios minutos en reposo.
- Ninguna app normal puede garantizar que «nunca se apague». Un servicio en primer plano permanente gastaría batería, mostraría una notificación fija y no es lo que Android permite para este caso.

## Decisión
1. **Alarmas exactas** (`SCHEDULE_EXACT_ALARM`, `ExactSchedule` + `ScheduledAlarmReceiver`). Al programar se pone una alarma `setExactAndAllowWhileIdle`, que funciona en reposo, y se mantiene WorkManager como respaldo. En Android 12+ el usuario concede «Alarmas y recordatorios»; sin ese permiso, solo queda WorkManager.
2. **Sin envíos duplicados.** Quien llega primero (alarma o trabajador) borra el mensaje de la lista de programados antes de enviarlo (`delete` devuelve el número de filas). El otro ve 0 y no hace nada.
3. **Tras reiniciar, actualizar la app o conceder el permiso** (`BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`), se vuelven a poner las alarmas de los programados pendientes.
4. **Batería** (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`). Ajustes de mensajes → «Funcionamiento en segundo plano» muestra el estado y abre el diálogo del sistema para quitar a NEXORA de la optimización. También hay acceso a los ajustes de la app (Samsung y Xiaomi tienen restricciones propias).
5. **No se usa:** `USE_EXACT_ALARM` (reservado a apps de alarma y calendario), un servicio en primer plano permanente ni trucos para evitar que el sistema cierre la app.

## Consecuencias
- Ninguno de estos permisos da acceso a Internet. El CI sigue comprobando que no aparece `INTERNET`.
- **Google Play:** `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` y `SCHEDULE_EXACT_ALARM` requieren justificación y pueden rechazarse. Si se publica allí y los rechazan:
  - quitar `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` del manifiesto de `core:messaging`. El botón cae solo a la pantalla general de optimización, que no necesita permiso;
  - si rechazan `SCHEDULE_EXACT_ALARM`, quitarlo también: los programados siguen saliendo con WorkManager, con posible retraso.
- Fuera de Play (APK directo) no hay esa restricción.
- **Pendiente de verificar en dispositivo:** programar con la pantalla apagada y con ahorro de batería, reiniciar con programados pendientes y comprobar que no salen duplicados.

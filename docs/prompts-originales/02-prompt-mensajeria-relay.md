# NUEVA FUNCIONALIDAD: INTEGRACIÓN DE RELAY SMS EN EL PROYECTO ACTUAL

## 1. CONTEXTO

Actualmente estás desarrollando nuestra aplicación Android de contactos, utilizando el proyecto base que ya proporcioné anteriormente.

Quiero ampliar el proyecto incorporando un módulo completo de mensajería SMS/MMS, tomando como referencia técnica y funcional el proyecto de código abierto Relay SMS.

Repositorio oficial:
https://github.com/Relay-SMS/relay-android

IMPORTANTE:

La aplicación de contactos que ya estás desarrollando debe seguir siendo el proyecto principal.

NO quiero crear una segunda aplicación.
NO quiero generar otro APK independiente.
NO quiero reemplazar el código existente.
NO quiero reconstruir desde cero las funcionalidades que ya están implementadas.

Quiero integrar las capacidades de Relay SMS dentro de nuestra aplicación actual, manteniendo una única aplicación Android.

## 2. ANÁLISIS DEL REPOSITORIO RELAY SMS

Antes de comenzar:

1. Examina el repositorio completo de Relay SMS.
2. Analiza su arquitectura Kotlin.
3. Identifica su sistema de navegación.
4. Examina la gestión de conversaciones.
5. Estudia el envío y recepción de SMS.
6. Analiza la implementación de MMS.
7. Examina sus permisos y componentes Android.
8. Identifica sus dependencias.
9. Revisa las licencias de todo el código y de las bibliotecas utilizadas.
10. Determina qué componentes pueden reutilizarse legalmente y cuáles deben implementarse de forma independiente.

No copies código indiscriminadamente ni incorpores dependencias incompatibles con la licencia prevista para nuestra aplicación.

## 3. INTEGRACIÓN ARQUITECTÓNICA

Incorpora un nuevo módulo:

features/
└── messaging/
    ├── conversations/
    ├── chat/
    ├── contacts/
    ├── attachments/
    ├── notifications/
    ├── scheduling/
    ├── drafts/
    ├── backup/
    └── settings/

Adapta la estructura a la arquitectura existente sin duplicar componentes.

El módulo debe utilizar:

- Kotlin.
- Jetpack Compose.
- Material Design 3.
- Room cuando corresponda.
- Android Telephony APIs.
- Kotlin Coroutines y Flow.
- Arquitectura MVVM.

Comparte el sistema de temas, componentes visuales, navegación y gestión de contactos de la aplicación principal.

## 4. FUNCIONALIDADES DE MENSAJERÍA

Implementa:

- Enviar SMS.
- Recibir SMS.
- Enviar MMS.
- Recibir MMS.
- Conversaciones individuales.
- Conversaciones grupales compatibles con MMS.
- Historial completo.
- Búsqueda de conversaciones.
- Búsqueda de mensajes.
- Adjuntar fotografías.
- Adjuntar vídeos.
- Adjuntar archivos compatibles.
- Guardar borradores.
- Programar mensajes.
- Archivar conversaciones.
- Bloquear remitentes.
- Eliminar conversaciones.
- Eliminar mensajes.
- Respuestas rápidas.
- Notificaciones de mensajes nuevos.
- Identificación automática de contactos.
- Soporte para SIM dual.
- Selección de SIM al enviar mensajes.
- Estados de envío y entrega cuando estén disponibles.

## 5. DISEÑO E IDENTIDAD VISUAL

No quiero conservar obligatoriamente la apariencia original de Relay SMS.

Quiero adaptar su funcionalidad al diseño premium de nuestra aplicación.

Implementa:

- Lista moderna de conversaciones.
- Fotografías de contactos.
- Burbujas de mensajes personalizadas.
- Diferenciación entre mensajes enviados y recibidos.
- Indicadores de envío.
- Animaciones fluidas.
- Transiciones entre conversaciones.
- Selector de archivos.
- Reproductor de contenido multimedia.
- Temas claro y oscuro.
- Modo AMOLED.
- Colores personalizados.
- Configuración de apariencia.

Todo debe utilizar el mismo motor de diseño de la aplicación principal.

## 6. INTEGRACIÓN CON CONTACTOS

Esta integración es fundamental.

La mensajería debe compartir el sistema de contactos existente.

Desde cualquier perfil de contacto debe existir una opción para abrir una conversación.

Desde cualquier conversación debe poder abrirse el perfil del remitente.

No crees una agenda duplicada.

Utiliza Android Contacts Provider como fuente principal de identificación.

Si un número no está guardado, permite agregarlo a Google o al almacenamiento local.

## 7. APLICACIÓN SMS PREDETERMINADA

Implementa la compatibilidad necesaria para solicitar el rol ROLE_SMS.

La aplicación debe poder convertirse en la aplicación de mensajería predeterminada de Android.

Configura correctamente los componentes requeridos por Android para SMS/MMS.

Gestiona los permisos de manera progresiva.

No intentes enviar ni recibir mensajes simulados.

Las operaciones deben utilizar los mecanismos reales de Android y del operador.

## 8. SEGURIDAD Y PRIVACIDAD

- No enviar mensajes a servidores externos.
- No recopilar conversaciones.
- Proteger archivos adjuntos.
- Permitir bloquear conversaciones mediante biometría.
- Gestionar permisos correctamente.
- Evitar registros de mensajes en logs.
- Implementar copias de seguridad opcionales.
- Permitir eliminar mensajes y conversaciones.

## 9. LICENCIAS

La aplicación principal debe conservar su independencia respecto al código GPL-3.0 de Fossify.

Relay SMS debe analizarse por separado.

Verifica la licencia del repositorio y de cada dependencia.

No incorpores código que obligue a cambiar la licencia de todo el proyecto sin informarme previamente.

Si la reutilización de alguna parte implica obligaciones de licencia incompatibles con el objetivo comercial del proyecto, implementa una alternativa original.

No cambies ni declares una licencia sin verificar su compatibilidad jurídica.

## 10. COMPATIBILIDAD

Comprueba:

- Diferentes versiones de Android.
- Samsung One UI.
- Google Android.
- Dispositivos con una SIM.
- Dispositivos con doble SIM.
- Restricciones de ejecución en segundo plano.
- Recepción de SMS con la aplicación cerrada.
- Recepción de MMS.
- Permisos revocados.
- Falta de conexión a Internet.

## 11. METODOLOGÍA DE INTEGRACIÓN

No interrumpas el desarrollo actual.

Primero analiza el estado del proyecto y determina cómo integrar este módulo sin modificar innecesariamente los componentes existentes.

Después:

1. Presenta el plan de integración.
2. Identifica archivos que deben crearse.
3. Identifica archivos existentes que necesitan modificaciones.
4. Implementa el módulo de mensajería.
5. Integra la navegación.
6. Integra los contactos.
7. Integra el sistema de temas.
8. Configura ROLE_SMS.
9. Ejecuta pruebas.
10. Comprueba que toda la aplicación siga compilando.

No reemplaces funcionalidades existentes ni elimines archivos sin justificación.

## 12. RESULTADO ESPERADO

Quiero una única aplicación Android con tres módulos integrados:

- Contactos.
- Teléfono.
- Mensajes SMS/MMS.

Todos deben compartir:

- Identidad visual.
- Sistema de navegación.
- Gestión de contactos.
- Personalización.
- Configuración.
- Seguridad.

La mensajería debe ser completamente funcional y utilizar los servicios reales de Android.
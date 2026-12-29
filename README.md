# TAVO COUNTER PRO

Aplicación Android nativa para contar detecciones de la palabra **Tavo** mediante reconocimiento de voz en español de México.

## Incluye esta primera versión

- Interfaz Android con contador grande.
- Botones para iniciar, pausar y reiniciar.
- Servicio en primer plano con notificación persistente mientras escucha.
- Reconocimiento de voz configurado para español de México (es-MX).
- Conteo e historial local con fecha y hora.

## Estructura

- `app/src/main/java/com/tavocounter/pro/MainActivity.kt`: pantalla y controles.
- `app/src/main/java/com/tavocounter/pro/TavoListeningService.kt`: servicio de reconocimiento de voz.
- `app/src/main/AndroidManifest.xml`: permisos y registro del servicio.
- Archivos Gradle Kotlin DSL: configuración del proyecto.

## Compilación e instalación

Este repositorio contiene el código fuente; todavía no contiene un APK instalable.
Para compilarlo se necesita Android Studio con JDK 17 y Android SDK 35:
1. Descarga el repositorio como ZIP o clónalo en Android Studio.
2. Abre la carpeta raíz del proyecto y espera la sincronización de Gradle.
3. Genera el APK desde **Build > Build APK(s)**.
4. Instala el APK en el Motorola y concede permiso de micrófono y notificaciones.

## Límites que deben probarse en el teléfono

- Android exige permiso de micrófono y una notificación visible para el servicio en primer plano.
- El fabricante o el sistema pueden detener la escucha por ahorro de batería, permisos o restricciones del sistema.
- El reconocimiento depende del servicio de voz disponible en Android y puede requerir Internet.
- El micrófono recoge el sonido que le llega. Esta versión no puede separar con certeza una conversación cercana del audio de una TV o bocina. Por tanto, no se debe prometer que excluirá todas las reproducciones.
- El reconocimiento automático puede omitir o repetir detecciones. La deduplicación actual es básica y debe validarse con pruebas reales, incluyendo pantalla apagada.

## Privacidad

El contador y el historial se guardan localmente en las preferencias de la aplicación. El audio puede ser procesado por el proveedor de reconocimiento de voz configurado en Android; consulta sus condiciones y permisos.

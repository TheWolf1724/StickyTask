# Sticky Task

Tareas con notificaciones que no se pierden. Cada tarea avisa a su hora y se queda en la barra de
notificaciones hasta que la marcas como hecha. Aplicación para Android 7 o posterior, escrita en Kotlin con
Jetpack Compose.

## Qué hace

- Tareas con título, descripción, vencimiento y preaviso (días, horas y minutos).
- Tareas sin fecha, que se quedan en la lista o, si quieres, como notificación fija.
- Categorías con color (Casa, Trabajo y las que crees) y filtro por ellas.
- Buscador por título y descripción.
- Notificación persistente. En las versiones de Android que permiten descartarla, se vuelve a enviar en
  silencio mientras la tarea siga pendiente.
- Botones «Hecha» y «Posponer» en la propia notificación, siempre con confirmación. Se puede posponer
  15 minutos, 1 hora o a mañana a las 9:00.
- Tareas repetitivas: cada día, semana, mes o año, cada varios de ellos o ciertos días de la semana. Al
  marcarla como hecha, la misma tarea pasa a la siguiente fecha y queda apuntada en su historial.
- Papelera de 30 días, con «Deshacer» al eliminar.
- Deshacer un «Hecha» de una tarea repetitiva durante 24 horas.
- Modo sencillo, que oculta las funciones avanzadas.
- Accesible con TalkBack y letra grande.
- Registro local de errores, que se puede ver, compartir o vaciar desde el menú. No se envía solo.
- Crear tareas desde el menú «Compartir» de otras aplicaciones, desde un botón en los ajustes rápidos o desde
  el widget.
- Widget con las cinco próximas tareas, que se pueden marcar como hechas desde él.
- Copia automática en la carpeta que elijas (desactivada de fábrica): un fichero por día y se guardan siete.
- Cada una de estas funciones se puede apagar en el menú, en «Funciones».
- Las notificaciones no aparecen en la pantalla de bloqueo.
- Importar y exportar las tareas en JSON.
- Tema claro y oscuro.
- Actualización desde la propia aplicación.
- Sin cuentas, publicidad ni estadísticas. Las tareas se quedan en el móvil (y en la copia de seguridad de
  Android, si está activada).

## Instalar

1. Descargar el APK de la última versión en **Releases**.
2. Abrirlo en el móvil y permitir la instalación desde ese origen.
3. La guía del primer arranque explica cada permiso y por qué se pide.

En móviles que cierran aplicaciones por su cuenta (Xiaomi, Huawei, Oppo y otros) conviene activar además el
inicio automático; si no, algún aviso puede no llegar.

## Batería

No tiene servicios permanentes, sondeos ni tareas periódicas. El móvil solo se despierta a la hora de un
aviso.

## Permisos

| Permiso | Para qué |
|---|---|
| Notificaciones | Mostrar los avisos |
| Alarmas exactas | Avisar a la hora fijada |
| Arranque | Recuperar los avisos después de reiniciar |
| Sin restricciones de batería (opcional) | Evitar que el sistema retrase los avisos |
| Internet e instalar aplicaciones | Buscar e instalar actualizaciones |

## Actualizaciones

Al abrir la aplicación se comprueba, una vez al día (a las 2 horas si la anterior falló), si hay una versión nueva en las publicaciones
de este repositorio (se puede desactivar en el menú). Nada se descarga ni se instala sin confirmarlo. Antes de
instalar se comprueban el tamaño, la huella SHA-256, el nombre del paquete, la firma y el número de versión.

## Límites

- Android no admite más de 50 notificaciones por aplicación (25 en Android 10): se muestran las 45 de aviso
  más reciente (20 en Android 10 y 11) y una de resumen con las demás.
- Al importar: 5 MB, 5000 tareas, 500 caracteres de título y 10 000 de descripción.

## Compilar

Requisitos: JDK 17, Android SDK (`platforms/android-37.0`, `build-tools/36.0.0`) y un `local.properties` con
`sdk.dir`.

    gradlew assembleDebug        # APK de depuración
    gradlew testDebugUnitTest    # pruebas
    gradlew lintDebug            # análisis estático
    gradlew assembleRelease      # APK de release, firmado

El release se firma con la clave indicada en `~/.stickytask/keystore.properties` (`storeFile`,
`storePassword`, `keyAlias`, `keyPassword`), que no forma parte del repositorio.

## Estructura

Código en `app/src/main/java/com/thewolf1724/stickytask/`:

- `datos/`: base de datos Room, preferencias y formato JSON.
- `avisos/`: reglas de alarmas y notificaciones.
- `ui/`: pantallas en Compose y guía del primer arranque.
- `actualizacion/`: búsqueda, descarga, verificación e instalación de versiones.

## Licencia

[MIT](LICENSE). Autor: TheWolf1724.

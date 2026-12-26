# Libera

App Android que analiza la memoria interna y la tarjeta SD para mostrar qué pesa más
(apps, videos, fotos, audio, documentos, descargas y carpetas) y ayudarte a borrarlo.

## Compilar el APK con GitHub Actions

1. Crea un repositorio y sube todo el contenido de esta carpeta, incluidos `.github/` y `libera.jks`.
2. Abre la pestaña **Actions**. El flujo **Compilar APK** corre solo con cada push (o con *Run workflow*).
3. Al terminar, descarga `Libera.apk` desde **Releases** (directo) o desde **Artifacts** del workflow.

La llave de firma (`libera.jks`) es fija, así que cada versión se instala encima de la anterior sin desinstalar.

## Widget

Mantén pulsada la pantalla de inicio, elige **Widgets** y busca **Libera** (o usa el botón **Agregar** de la pantalla de Inicio de la app).
Muestra el espacio libre de la memoria interna y de la tarjeta SD. Se actualiza solo cada 30 minutos, al abrir la app,
después de borrar algo y al tocar el botón de actualizar. Al tocarlo se abre Libera. Se adapta a 2x2 o 4x2.

## Permisos

- Acceso a todos los archivos: para medir y borrar en la memoria interna y la SD.
- Acceso de uso (opcional): para ver datos y caché reales de cada app y cuándo la usaste por última vez.
- No tiene permiso de internet: todo se procesa en el teléfono.

## Notas

- Borrar es permanente (no hay papelera). Siempre pide confirmación.
- En Android 10 o anterior, el sistema puede impedir borrar archivos en la tarjeta SD.

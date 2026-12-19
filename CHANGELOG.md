# Changelog

Todos los cambios importantes de Super TV se documentan acá.
El actualizador dentro de la app muestra esta misma información agrupada por tipo.

Secciones reconocidas (en español o inglés):
`Añadido / Added`, `Mejorado / Improved`, `Corregido / Fixed`, `Eliminado / Removed`.

También se aceptan viñetas con prefijo:
`+` añadido · `*` mejorado · `~` corregido · `-` eliminado.

## [3.1.3] - 2026-12-19

### Añadido
- Canales públicos y gratuitos de TV en vivo incluidos en la app (Latinoamérica, películas y series 24/7, animación, documentales, deportes, música, noticias y varios países), sin necesidad de cuenta.

### Mejorado
* La pantalla de TV en vivo muestra contenido aunque no haya credenciales de proveedor configuradas.

## [3.1.2] - 2026-12-19

### Añadido
- Configurar servidor IPTV propio (Xtream / StarLatino: URL, usuario y contraseña) desde Ajustes, sin recompilar la app.

### Mejorado
* Los datos del servidor IPTV se guardan en el dispositivo y se aplican al recargar el catálogo.

## [3.1.1] - 2026-12-19

### Mejorado
* La lista M3U propia y "Mi Lista" ahora se guardan en el dispositivo y se recuperan al abrir la app.
* La pantalla de inicio explica cuando no hay fuentes configuradas y lleva directo a Ajustes.

### Corregido
~ Al recompilar sin los secrets del proveedor el catálogo aparecía vacío sin explicación.
~ La lista M3U agregada y los favoritos se perdían al cerrar o actualizar la app.

## [3.1.0] - 2026-12-18

### Añadido
- Actualizador dentro de la app para Android y Android TV: busca la nueva versión en GitHub Releases, muestra el changelog y descarga el APK sin salir de Super TV.
- Instalación del APK con el instalador del sistema desde la propia app (con guía si falta el permiso "Instalar apps desconocidas").
- Ventana de actualización con barra de progreso líquida, tamaño de descarga y estado de verificación SHA-256.
- Aviso "Actualizado a la versión X" con las novedades la primera vez que abres la app después de actualizar.
- Opciones "Más tarde" y "No volver a preguntar" para cada versión.
- `version.json` como fuente única de versión y scripts `scripts/sync-version.mjs` / `scripts/bump-version.mjs`.

### Mejorado
* `versionCode` ahora se calcula automáticamente desde la versión (`mayor*10000 + menor*100 + parche`), así cada APK acepta actualización encima del anterior.
* El APK de release se firma con una clave persistente; antes se generaba una clave nueva en cada compilación y Android obligaba a desinstalar.
* El workflow publica el APK y su `version.json` con hash en el mismo release, con nombre de versión real.

### Corregido
~ El botón "Actualizar" de Ajustes solo abría la página de GitHub; ahora descarga e instala dentro de la app.
~ La versión mostrada en Ajustes ya no está fija en "v3": refleja la versión instalada.

### Eliminado
- La generación de keystore temporal en cada build de CI.

# Revisión local de 3900ac5

Alcance limitado a los informes existentes y el código. No se modifican reglas, exclusiones ni estados de los analizadores.

## Semgrep y DIAL

El único aviso HTTP de DialServer es real. El descubrimiento DIAL publica una URL HTTP local que necesitan los emisores. Se conserva como riesgo residual. Un tercero de la LAN puede observar el tráfico. El emparejamiento de un uso durante dos minutos no cifra el canal. DIAL sigue desactivado inicialmente, con una sola dirección privada o de enlace local y validación de subred. No se habilita tráfico claro global.

SSDP podía unirse al grupo por la ruta predeterminada aunque HTTP escuchara por otra interfaz. Ahora espera al socket HTTP, se une por su interfaz y vuelve a suscribirse cuando cambia el listener. Al validar el emisor busca la dirección enlazada incluso si hay subredes solapadas. Se mantiene una sola LAN. Probar en TV con ambas interfaces, cambio de red y apagado del servicio. Las pruebas JVM no demuestran recepción multicast en Android.

El registro contabiliza 14 omisiones por tamaño sin rutas. El límite de 8 MiB cubre por tamaño los JS y JSON versionados, incluido jsdom_browserify.js de androidTest. No identifica las 14 rutas ni garantiza que entren por lenguaje o filtros. Contrastar omisiones, tiempos y errores en el próximo análisis. Se conservan reglas y presupuesto por regla.

## SonarQube

- S9342, ZipHelper.java, línea 38. La entrada de directorio termina en barra y usa STORED con tamaño, tamaño comprimido y CRC cero. Cerrar sin escribir conserva directorios vacíos. Añadir bytes invalidaría esos metadatos. Mantener el comportamiento probado en el ciclo anterior.
- S2975, FadeAndShortSlide.java de smarttubetv, línea 311. Android clona la transición mediante clone(). La implementación delega al padre y clona también el efecto Fade para evitar estado compartido. Un constructor de copia aislado no sustituye esa llamada del framework. Conservar la implementación.

## MobSF

Cero altos y 21 advertencias. Se agrupan por origen. Las decisiones son locales y no certifican la ausencia de riesgos.

- Manifiesto (14). Diez avisos de exposición explícita. Los puntos de entrada y accesos del lanzador TV requieren invocación externa. Mantener los filtros y tratar los intents como entrada no fiable. Cuatro avisos por permisos definidos fuera de la app. La búsqueda usa GLOBAL_SEARCH y los componentes de WorkManager usan BIND_JOB_SERVICE y DUMP. Son permisos de plataforma, no corresponde redeclararlos. No se amplían permisos.
- Red (1). La política confía en certificados del sistema y deniega tráfico claro. No se añaden autoridades de usuario ni excepciones TLS.
- Código (5). Las coincidencias de direcciones incluyen multicast SSDP, configuración DoH y cadenas de versión. Las constantes de protocolo y nombres de campos no acreditan credenciales. En las rutas propias de aleatoriedad, ServiceHelper recibe SecureRandom de Helpers y RandomStringFromAlphabetGenerator usa SecureRandom aunque la firma acepte Random. No se modifican bibliotecas por coincidencias de tipo.
- Las otras dos categorías de código son temporales y almacenamiento externo. SignatureRuntimeClient y los ZIP temporales usan caché privada. La copia temporal junto al destino permite completar el movimiento en el mismo sistema de archivos. La exportación voluntaria usa almacenamiento compartido y su contenido debe considerarse sensible. ZipHelper2 restringe rutas y tamaños. SecureAccountStorage guarda las cuentas en noBackupFilesDir, fuera de la lista de exportación, que tampoco admite global_prefs. Esto no garantiza que todos los ajustes exportados carezcan de datos personales. Mantener la restauración compatible y el backup automático desactivado.
- Secretos (1). Los 60 candidatos del informe no equivalen a 60 credenciales. Se conservan las clasificaciones previas de las revisiones b54c2fc y a5f8eac, incluida la tabla de Cronet. No hay clave privada confirmada en esta revisión. Sin probar valores ni cerrar alertas externas.

Trivy no registró HIGH/CRITICAL en los locks examinados. Gitleaks no registró fugas en el historial examinado. No se deducen resultados para el siguiente binario.

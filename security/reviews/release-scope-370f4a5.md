# Alcance de los informes de release tras 370f4a5

El artefacto de referencia es el APK universal ststableRelease. Ejecutar antes de firmar desde la raíz con Python 3.9 o posterior.

    python scripts/release-scope.py <apk> <directorio-nuevo-de-lock-runtime>

El control inspecciona definiciones DEX, rutas ZIP y recursos de prueba por nombre y contenido. No prueba la ausencia de código transformado, renombrado o incorporado en bibliotecas nativas. TestVerticalGridView pertenece ahora a androidTest. La lista explícita de recursos de Material se aplica antes de empaquetar. No eliminar abc_vector_test, workmanager_test_configuration ni las acciones para probar el proxy. MockDatabase proporciona columnas al buscador.

## Informes

- Semgrep excluye los tres conjuntos de pruebas y módulos de pruebas dedicados. El aviso noassert y los dos tiempos agotados de jsdom_browserify.js pertenecían a androidTest. Se excluyen del alcance de producción, sin declarar corregida la biblioteca. No se suprimen reglas. Los cuatro binarios j2v8 sobre 8 MiB siguen fuera del análisis de fuentes.
- SonarQube ya limita las fuentes a src/main de cuatro módulos y usa clases de release. Se mantienen las justificaciones de S9342 y S2975 en pendientes-3900ac5.md.
- MobSF recibe el APK firmado. No necesita filtros por nombre. No se ha repetido la revisión por componente.
- Trivy y el SBOM de release usan el lock derivado de ststableReleaseRuntimeClasspath de smarttubetv. Montar runtime-locks en /locks en el worker local. Conservar los 35 locks completos en evidencia. El nuevo recuento no es comparable con el agregado anterior. No cubre por sí solo bibliotecas nativas o JAR locales. El control general de fuentes de CI permanece independiente.
- Gitleaks conserva todo el historial. Una credencial en una prueba también requiere atención aunque no se distribuya.

## DIAL

La [referencia de Netflix](https://github.com/Netflix/dial-reference/blob/master/server/dial_server.c) valida Origin. [Chromium](https://chromium.googlesource.com/chromium/src/+/8e0a7712b6b7f6f6d2e65a36769648c2db895438) valida la IP del receptor y su [cliente](https://github.com/chromium/chromium/blob/main/chrome/browser/media/router/discovery/dial/dial_url_fetcher.cc) envía orígenes de tipo package.

Se comprueba Host contra la IP y el puerto publicados. Se admite HTTP/1.0 sin Host. En POST se permiten orígenes HTTPS concretos de YouTube, identificadores package y emisores nativos antiguos sin Origin. Se rechazan cabeceras duplicadas. Estos controles reducen solicitudes web ajenas, pero un cliente nativo puede imitar las cabeceras. El canal sigue siendo HTTP observable en la LAN y se mantiene la alerta. Probar en TV emisores reales y cambios de interfaz antes de dar por verificada la compatibilidad.

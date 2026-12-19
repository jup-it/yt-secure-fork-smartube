# YT Secure — Roadmap

Objetivo: fork independiente de SmartTube para Android TV, con compilación propia y controles de seguridad verificables. Presupuesto objetivo: USD 0 en herramientas adicionales.

## Hitos

- [x] M0: integrar snapshot upstream, registrar commit, verificar árbol y revisiones de submódulos, preservar licencias. El historial SHA-1 se conserva en el clon upstream separado.
- [ ] M1: inventario de módulos Gradle, dependencias, permisos, componentes exportados, destinos de red y bibliotecas nativas.
- [x] M2: compilación de la variante release y firma independiente de desarrollo verificadas; reproducción pendiente de prueba en Android TV.
- [ ] M3: Gitleaks, Semgrep, Trivy y SBOM ejecutados; lockfiles generados. Verificación criptográfica de dependencias y remediación de hallazgos pendientes.
- [ ] M4: revisar permisos, actualizaciones originales y telemetría.
- [ ] M5: restricciones de red y almacenamiento seguro de tokens; modo sin cuenta por defecto.
- [ ] M6: análisis del APK y pruebas dinámicas en Android TV.
- [ ] M7: publicación manual de APK firmado y documentación de mantenimiento.

## Criterios de aprobación

No distribuir APK con hallazgos críticos o altos sin resolver, secretos expuestos, dependencias sin verificar o bibliotecas nativas sin inventariar. Revisar manualmente los hallazgos y validar reproducción en dispositivo real. Mantener claves de firma fuera del repositorio. No desactivar Play Protect. Los análisis no constituyen garantía de ausencia de malware.

## Upstream

https://github.com/yuliskov/SmartTube — rama master. La licencia declarada actualmente es MIT; verificar la licencia del commit elegido y conservar avisos y licencias de terceros antes de importar. No ejecutar scripts upstream sin revisión previa.

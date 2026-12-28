# Seguridad

## Reportar una vulnerabilidad

No publiques una vulnerabilidad, API key, token, keystore o diagnóstico sensible en un Issue.
Usa **Security › Report a vulnerability** en GitHub, si está disponible. Si no, abre un Issue que diga solo que
quieres reportar un problema de seguridad, sin detalles.

Incluye versión, dispositivo, impacto, pasos mínimos y una prueba sin datos reales. No intentes
acceder a cuentas, contactos, casas o dispositivos de otras personas.

## Alcance

El proyecto protege la API key en reposo con Android Keystore y AES/GCM, deshabilita backups y usa
HTTPS/Wear Data Layer. Esto no protege frente a un dispositivo rooteado, sistema comprometido,
teclado malicioso o alguien con control físico y credenciales del dispositivo.

**El puente con Gemini y Duet usa los permisos de ADB.** Vincularlo da a la app el mismo acceso que una computadora autorizada
por depuración. Lee [qué implica](docs/MANUAL.md#coste-de-seguridad) antes de hacerlo y no vincules una copia de origen dudoso.
Las huellas de las APK publicadas están en [Instalación](docs/INSTALLATION.md#1-descargar).

## Reglas para responsables y colaboradores

- Nunca confirmar `local.properties`, archivos `.jks`/`.keystore`, contraseñas o claves API.
- Mantener la clave release fuera del repositorio, con respaldo cifrado y acceso limitado.
- Rotar de inmediato una credencial expuesta; borrarla de Git no invalida copias existentes.
- Desde la 2.5.0, las APK de Releases llevan la firma del proyecto; su huella está en Instalación. Quien compile la suya debe usar su propia firma y respaldarla.
- Verificar dependencias y permisos antes de cada release.
- No incluir conversaciones, contactos o audio en pruebas y reportes públicos.

## Versiones soportadas

Es un proyecto personal: si hay correcciones, serán sobre la versión más reciente, sin plazos garantizados.

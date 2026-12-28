# Contribuir

Gracias por ayudar a mejorar Multi Asistente para Wear OS.

## Antes de abrir un cambio

- Busca un Issue existente o abre uno explicando el problema y dispositivo.
- No adjuntes API keys, contactos, conversaciones, diagnósticos sin revisar ni datos personales.
- Para vulnerabilidades utiliza el canal privado descrito en `SECURITY.md`.
- Es un proyecto personal: puede que un Issue o un Pull Request tarde en tener respuesta. Adaptarlo en tu propia copia también vale.

## Entorno

Está en el manual: [Compilar tu propia versión](docs/MANUAL.md#4-compilar-tu-propia-versión). Sin el SDK de Google Home, `mobile` no compila.
La guía de estructura y de qué no cambiar sin medir es [AGENTS.md](AGENTS.md), y sirve igual para personas.

## Flujo recomendado

1. Crea una rama pequeña y enfocada.
2. Conserva la ruta rápida: un comando local no debe depender innecesariamente de Gemini.
3. Evita servicios permanentes, wake locks, polling o trabajo en segundo plano sin justificar su
   impacto energético.
4. Añade pruebas para enrutamiento, límites, protocolos y almacenamiento.
5. Actualiza documentación si cambia comportamiento, permisos o datos procesados.
6. Ejecuta pruebas y lint antes del Pull Request.

```powershell
.\gradlew.bat :core:testDebugUnitTest :wear:testDebugUnitTest :mobile:testDebugUnitTest
.\gradlew.bat :wear:lintDebug :mobile:lintDebug
.\gradlew.bat :wear:assembleDebug :mobile:assembleDebug
```

## Criterios de aceptación

- No contiene secretos ni credenciales de prueba.
- No registra voz ni claves, y no añade contenido de conversaciones a ningún registro nuevo.
- Los errores informan sin revelar datos sensibles.
- Los cambios remotos se confirman antes de anunciar éxito.
- Las acciones sensibles respetan permisos y confirmaciones del sistema.
- La app sigue funcionando sin auxiliar cuando la función pertenece al reloj.
- Cada texto nuevo de la interfaz va con `tr("…")` en español y su inglés en `core/.../idioma/Ingles.kt`: `DiccionarioTest` falla si falta.
- El Pull Request explica pruebas realizadas y dispositivos utilizados.

## Estilo de Pull Request

Incluye:

- problema y resultado esperado;
- archivos o módulos afectados;
- impacto en batería, red, privacidad y compatibilidad;
- pruebas automáticas y manuales;
- capturas sólo si no contienen datos personales.

## Licencia

Lo que aportes se publica con la misma [Apache License 2.0](LICENSE) del proyecto.

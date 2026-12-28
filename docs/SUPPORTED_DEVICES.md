# Compatibilidad

## Probado

| Tipo | Modelo | Android | API | Qué se ha usado de verdad |
| --- | --- | ---: | ---: | --- |
| Teléfono | Samsung Galaxy S25 (código SM-S938B), One UI 9 | 17 | 37 | Puente con Gemini y Duet, activación al reiniciar, abrir apps, Poweramp; en Google Home, una luz y encender y apagar una TV |
| Reloj | Mobvoi TicWatch Pro 5 | 13 | 33 | Las tres esferas, voz por Bluetooth, Gboard, manos libres, mosaicos |

Son los equipos del autor, y ese uso diario es de la 2.4.0.

**La 2.5.0 en emulador**, con las mismas APK publicadas: instalación, arranque y recorrido de las pantallas en español y en inglés.

| App | Versiones |
| --- | --- |
| Reloj | Wear OS 4, 5 y 6 |
| Teléfono | Android 16 y 17; en el 17, también vincular el puente con `puente.ps1`, forzar la detención de la app y reiniciar el teléfono |

Un emulador no sustituye a un equipo real: no tiene Gemini Live ni Duet funcionando con voz, y las dos apps no se probaron enlazadas entre sí.

## Requisitos

- Teléfono y reloj: Android 11 (API 30) o posterior para instalar.
- El puente está escrito para Android 14 (API 34) o posterior en el teléfono y usa partes no públicas de Android, que cambian entre versiones y marcas.
- Google Play Services en los dos, para que se comuniquen.
- Gboard, u otro reconocedor de voz del sistema, para el modo rápido de Privado.

## Lo que no se ha probado

- **Cualquier otro teléfono o reloj**, incluidos otros Samsung y los Galaxy Watch.
- El puente en Android anterior al 17 con las apps de verdad.
- El teléfono en un idioma distinto del español. El inglés está previsto en el código, sin comprobar; los demás no.
- La app en inglés con voz real: las pantallas se recorrieron en emulador y las órdenes se comprobaron con pruebas automáticas.
- `tools/puente.ps1` en macOS o Linux.
- Seguir una llamada cuando el teléfono se bloquea a mitad.
- En Google Home, el volumen de una TV (la probada no lo ofrecía) y encender un enchufe por voz: aparece como compatible, sin constancia de haberlo usado.
- Perfil de trabajo, varios usuarios en el teléfono o varios relojes a la vez.
- Un estudio de batería de varios días.

## Fallos conocidos en los equipos probados

- El primer deslizamiento rápido desde el borde, recién abierta la app del reloj, puede no cerrarla. El segundo sí, y la ✕ siempre.
- Privado, en manos libres, puede necesitar varios intentos para detectar la voz. No se conoce la causa.
- En WhatsApp, el icono de altavoz se activaba y la voz seguía en el auricular. No hay indicios de que sea esta app ni causa conocida.

## Contar cómo te fue

Abre un Issue con el modelo y la versión de Android del teléfono y del reloj, el idioma, qué funcionó y qué no. No incluyas claves, conversaciones,
contactos ni diagnósticos sin revisar.

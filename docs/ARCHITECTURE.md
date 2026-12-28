# Arquitectura

## Objetivos

- Dar una respuesta rápida en hardware Wear OS limitado.
- Ejecutar comandos conocidos sin consultar Gemini.
- No mantener servicios, wake locks ni temporizadores permanentes.
- Permitir BYOK sin compilar credenciales en el APK.
- Que Privado funcione sin el teléfono.

Hay dos caminos independientes: el **puente**, que lleva la voz del reloj a Gemini Live y Duet del teléfono ([cómo funciona](PUENTE_ESFERAS.md)), y **Privado**, el asistente
propio que se describe aquí.

## Módulos

### `wear`

Contiene la interfaz, reconocimiento de voz, sesión conversacional, agente, comandos locales, Tile,
complicación y clientes de comunicación con el teléfono.

### `mobile`

Contiene los cuatro apartados (Inicio, Privado, Casa y Registro), almacenamiento independiente de API key, proxy de Gemini,
transcripción compatible, acciones del teléfono, Google Home, el ayudante del puente y exportación de diagnóstico.

### `core`

Comparte el protocolo HTTP de Gemini, cifrado de la API key, contratos de comunicación, el canal de voz del puente (`puente/`) y el dibujo de las
esferas (`dibujo/`, sobre `Canvas` de Android, sin Compose).

## Flujo rápido

1. El reloj abre `RecognizerIntent` y Gboard devuelve texto.
2. `FastCommandRouter` intenta reconocer una acción determinista.
3. Si existe, `WearToolRegistry` la ejecuta sin red ni modelo.
4. Si no existe, `AgentEngine` envía texto y contexto limitado a Gemini.
5. El modelo puede solicitar herramientas relevantes en un máximo acotado de rondas.
6. La respuesta se muestra y opcionalmente se reproduce con TTS.

## Flujo manos libres

1. `VoiceRecorder` captura hasta detectar silencio.
2. El audio se codifica para reducir transferencia.
3. Según configuración, el reloj o el auxiliar procesa la solicitud.
4. La transcripción devuelta sustituye el marcador de audio en el chat.

## Teléfono opcional

Wear Data Layer utiliza mensajes pequeños y canales para cargas grandes. El auxiliar sólo se activa
al recibir una solicitud. La preferencia **Quién consulta a Gemini** es independiente del modo de
voz. Las acciones que nombran explícitamente el teléfono utilizan `PhoneActionClient`.

Los ajustes cambiados en el teléfono viajan como un `DataItem` con solo lo que cambió y un identificador; el
reloj los aplica y contesta con el mismo identificador. Así llegan aunque el reloj esté lejos en ese momento.
La API key nunca va por ahí: usa un mensaje directo.

## Sesión y energía

La conversación se guarda de forma acotada en almacenamiento privado para sobrevivir a una
recreación del proceso. Al salir o apagarse la pantalla se marca la inactividad. Al volver, si han
pasado 30 minutos, se borra. No se programa trabajo en segundo plano para vigilar el plazo.

## Privacidad

- API key: AES/GCM con clave de Android Keystore.
- Conversación: almacenamiento privado, acotado, sin backup y con expiración.
- Diagnóstico: métricas técnicas locales. Con «Registrar conversaciones» activado, también el texto (máximo 48 KB).
- Red: Gemini API. En el teléfono queda código para consultar el clima en Open-Meteo, que ninguna función del reloj usa.

## Google Home

Vive entero en el teléfono (`mobile/.../home`): SDK, autorización y órdenes. El reloj solo envía la petición, con caducidad y protección contra duplicados, y cuenta el resultado: aceptada
no es lo mismo que confirmada. No hay reintentos. La [configuración](GOOGLE_HOME_SETUP.md) depende de la firma de quien compila.

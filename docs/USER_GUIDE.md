# Lo que le puedes pedir a Privado

Cómo se usan las esferas, los modos de voz y los ajustes está en el [manual](MANUAL.md). Aquí están las frases. Son para **Privado**, la esfera del centro: a
Gemini y Duet les hablas como siempre, y lo que pueden hacer depende de sus apps.

## Cómo entiende las órdenes

1. Las frases **sencillas** se reconocen en el reloj, al momento y sin preguntar a Gemini.
2. Las demás (varias órdenes juntas, condiciones, otra forma de decirlo) van al modelo, que puede usar las mismas herramientas.
3. Si dices **«en mi teléfono»** o **«en mi reloj»**, manda eso. Si no, vale la columna «Dónde».

Con la app en inglés las órdenes se dicen en inglés: [ejemplos](ENGLISH.md#what-you-can-ask-private).

El dictado con Gboard y las consultas al modelo pueden necesitar internet, aunque la orden se ejecute en el reloj.

## En el reloj y el teléfono

| Qué | Ejemplos | Dónde |
| --- | --- | --- |
| Alarmas | «Pon una alarma a las 7:30», «Despiértame a las siete y media de la noche», «Muestra mis alarmas» | Reloj |
| Temporizador | «Pon un temporizador de dos minutos y treinta segundos», «Temporizador de una hora y media» | Reloj |
| Hora, fecha y batería | «¿Qué hora es?», «¿Qué día es?», «¿Cuánta batería tengo?» | Reloj |
| Abrir apps | «Abre Keep», «Abre WhatsApp en mi teléfono» | Reloj, si no dices otra cosa |
| Llamar | «Llama a Ana», «Llama a Ana en mi teléfono» | Reloj, si no dices otra cosa |
| Mensajes | «Envía un mensaje a Ana que diga ya llegué» | Reloj, si no dices otra cosa |
| Ajustes | «Abre los ajustes de Wi-Fi», de Bluetooth, de sonido o de batería | Reloj |
| Navegar | «Llévame a la Plaza de Armas», «Navega a la farmacia en mi teléfono» | Reloj, si no dices otra cosa |
| Buscar un lugar | «Busca cafeterías en Maps» | Reloj, si no dices otra cosa |
| Calendario | «Crea un evento mañana a las 5: dentista» | Reloj, si no dices otra cosa |
| Recordatorios | «Recuérdame a las nueve llamar al banco» | Reloj, si no dices otra cosa |

- **Llamar y escribir** abren el marcador o Mensajes ya rellenos: el último toque es tuyo. Por nombre hace falta el permiso de Contactos.
- **Un recordatorio es una alarma con texto**, para la próxima vez que llegue esa hora. Para otro día, pide un evento.
- El **calendario** abre el evento relleno para que lo guardes.
- **No** cambia ni borra alarmas existentes.
- «Llévame a…» propone ir a pie. Si vas en coche, dilo: «navega en coche a…» pasa al modelo, que puede elegirlo.
- Que cada cosa funcione depende de las apps que tenga tu reloj.

## Música

| Qué | Ejemplos | Dónde |
| --- | --- | --- |
| Reproducción | «Pausa», «Reanuda la música», «Siguiente canción», «Canción anterior» | **Teléfono**, si no dices otra cosa |
| Volumen | «Sube el volumen», «Pon el volumen al 40 por ciento en mi teléfono» | **Reloj**, si no dices otra cosa |
| Playlists de Poweramp | «Reproduce la playlist Favoritas», «Muestra mis playlists» | Siempre teléfono |
| Solo Poweramp | «Pausa en Poweramp» | Teléfono |

En las playlists da igual acentos y pequeñas diferencias, pero el nombre exacto gana: «Salsa» no es «Salsa 2». Si varias encajan, no suena ninguna: di el nombre
completo o «reproduce la playlist id 31», con el id que ves en **Casa › Ver playlists**.

## Casa

Solo si [configuraste Google Home](GOOGLE_HOME_SETUP.md), que tiene su lista de frases: «Enciende la luz», «Pon la luz en azul», «Apaga la tele».

«Abre Google Home» solo abre la app en el reloj, si está instalada.

## Conversación

- «Borra la conversación» o «limpia el historial»: empieza de cero.
- «Ciérrate» o «cierra el asistente»: cierra la app.
- Para seguir el tema basta con hablar otra vez: recuerda lo anterior hasta 30 minutos sin uso.

## Lo que no hace

- Clima, ubicación o búsquedas en internet.
- Enviar mensajes o llamar sin que confirmes.
- Entrar en tu cuenta de Gemini, tu correo o tus fotos.
- Activarse por voz: hay que abrir la app.

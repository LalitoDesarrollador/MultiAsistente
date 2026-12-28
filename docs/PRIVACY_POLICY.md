# Política de privacidad — borrador previo a publicación

> Describe lo que hace el código de la versión 2.4.0. Faltan los datos formales del responsable, la fecha de entrada en vigor y una
> dirección de contacto, necesarios si algún día se distribuye en una tienda.

## Resumen

Gemini Assistant para Wear OS es una aplicación comunitaria y no oficial que funciona sin un
servidor operado por el proyecto. La API key pertenece al usuario. No incluye publicidad ni
analítica remota del desarrollador.

## Datos procesados

### API key de Gemini

La clave introducida por el usuario se guarda únicamente en los dispositivos seleccionados,
cifrada con una clave no exportable de Android Keystore. Se excluye de copias de seguridad. La app
debe descifrarla localmente para autenticar solicitudes a Gemini API.

### Instrucciones y respuestas

Con **Privado**, el texto, el contexto reciente y los datos necesarios para responder se envían a Gemini API cuando
la solicitud no se resuelve localmente. En manos libres y Transcribe Live también se envía audio. Google
procesa esos datos según las condiciones y políticas aplicables a Gemini API; este proyecto no
controla su retención.

En modo rápido, el reconocedor de voz/Gboard procesa el dictado conforme a la configuración y
política del proveedor del teclado o servicio de reconocimiento.

### Conversaciones con Gemini y Duet del teléfono

La voz va cifrada del reloj al teléfono y allí la recibe la app oficial de Google o de Anthropic, con la cuenta y las condiciones que el
usuario tiene con ellas. Esta app no guarda ni registra ese audio ni su texto; solo estados, tiempos y niveles de volumen.

### Google Home

Si el usuario compila la app con su propio cliente y concede el permiso, el teléfono consulta sus dispositivos y les envía las órdenes que
pida. La lista no se guarda ni se envía a Gemini, aunque los nombres que el usuario dicte sí forman parte de su instrucción.

### Historial local

El reloj conserva un historial limitado dentro del almacenamiento privado de la app para mantener
el contexto. Se elimina al pulsar la papelera o al regresar después de 30 minutos de inactividad.
Las copias de seguridad de la aplicación están deshabilitadas.

### Contactos

Si el usuario concede `READ_CONTACTS`, la app puede buscar localmente un número por nombre para una
llamada o mensaje solicitado. No carga la agenda completa a un servidor del proyecto. El número y
la acción necesaria pueden transferirse entre el reloj y el teléfono emparejado.

### Audio y estado del dispositivo

`RECORD_AUDIO` se utiliza para instrucciones de voz. La batería, fecha, hora, zona horaria,
aplicaciones instaladas y ajustes se consultan sólo para ejecutar una función solicitada.

### Lugares

Las búsquedas y destinos se entregan a la aplicación compatible elegida por Android. No se solicita la ubicación. En el código del
teléfono hay una consulta del clima a Open-Meteo que ninguna función del reloj usa.

### Diagnósticos

La app mantiene un registro circular local con duración, red, modelo, herramientas, rondas y tipos
de error. No registra API keys ni voz.

**Registrar conversaciones viene activado de fábrica** en la configuración del reloj. Mientras lo esté, el registro del reloj
guarda además el texto de lo que se dice y se responde, hasta 48 KB, y ese texto **forma parte del
diagnóstico exportado**. Desactivarlo deja de añadir texto, pero no borra el que ya hay: para eso está
**Borrar registros**, en la misma pantalla.

Nada de esto sale del dispositivo salvo que el usuario pulse **Exportar diagnóstico** y elija dónde
guardarlo o compartirlo. Conviene revisarlo antes de compartirlo.

## Terceros

Según la función utilizada, pueden intervenir:

- Google Gemini API y Google AI Studio;
- Android, Wear OS, Google Play Services y el reconocedor de voz/Gboard;
- Google Home, si se configura;
- las apps de Google y de Claude, en las esferas Gemini y Duet;
- aplicaciones abiertas por el usuario, como alarmas, calendario, teléfono, mensajes o mapas.

No se venden datos y no existe un servidor del proyecto que reciba conversaciones.

## Retención y controles

El usuario puede borrar la conversación, eliminar la API key de ambos dispositivos, revocar
permisos desde Android o desinstalar la app. La retención de terceros se rige por sus propias
políticas. Revocar una API key debe hacerse desde Google AI Studio.

## Seguridad

Se utiliza HTTPS para las solicitudes externas, Android Keystore para la API key y Wear Data Layer
para la comunicación entre dispositivos emparejados. Ningún cliente móvil puede garantizar la
protección absoluta de una credencial en un dispositivo rooteado o comprometido.

Si el usuario vincula la app para que active sola el puente con Gemini y Duet, la app guarda, cifrada con Android
Keystore, una clave para la depuración (ADB) de ese mismo teléfono. Se crea en él, no se envía a nadie y solo se usa
para arrancar el puente. Se retira con `tools/puente.ps1 -Desvincular` o revocando las autorizaciones de depuración.

## Edad, regiones y condiciones de Gemini

La distribución debe respetar las [Condiciones adicionales de Gemini
API](https://ai.google.dev/gemini-api/terms), incluidas edad, regiones disponibles y requisitos de
servicios de pago donde correspondan. Antes de una publicación general, el responsable debe
definir el público y países admitidos.

## Cambios y contacto

Los cambios se publicarán en el repositorio y en esta página. Hasta que exista un contacto público,
las consultas generales pueden abrirse en Issues y los problemas de seguridad deben utilizar el
canal privado descrito en `SECURITY.md`.

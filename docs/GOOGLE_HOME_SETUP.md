# Configurar Google Home

Permite pedirle a Privado que controle luces, enchufes y televisores de tu casa. Es opcional y lo más laborioso del proyecto.

**No funciona con las APK descargadas de Releases.** Google autoriza a una app por su paquete, su firma y las cuentas de prueba de su proyecto. Las de esas
APK son del autor, así que tienes que [compilar la tuya](MANUAL.md#4-compilar-tu-propia-versión) y registrar tu cliente.

## 1. Compilar con tu firma

Sigue el [apartado del manual](MANUAL.md#4-compilar-tu-propia-versión): hace falta el SDK de Google Home, que se descarga con tu cuenta.

Después saca la huella **SHA-1** de tu firma:

```powershell
.\gradlew.bat :mobile:signingReport
```

Usa la SHA-1 de la variante con la que vayas a instalar, normalmente `debug`. Instala esa misma compilación en el teléfono **y** la del reloj.

## 2. Crear el proyecto en Google Cloud

En la [consola de Google Cloud](https://console.cloud.google.com/), con la cuenta que prefieras. Los nombres de los menús pueden cambiar; la referencia es la
[guía oficial de OAuth para Home APIs](https://developers.home.google.com/apis/android/oauth).

1. Crea un proyecto nuevo.
2. En **APIs y servicios › Credenciales**, configura la **pantalla de consentimiento**. Elige **Externo** si tu cuenta es personal, pon un nombre y un correo de
   contacto, y guarda. No hay que añadir ámbitos (*scopes*).
3. En **Usuarios de prueba** (o **Público**), añade el correo de la cuenta de Google que tiene tu casa en Google Home. Sin esto verás «Access blocked».
4. En **Credenciales**, crea un **ID de cliente de OAuth** de tipo **Android**:
   - Nombre del paquete: `com.oficial.gemini`
   - Huella SHA-1: la del paso 1

El identificador no se copia en ningún archivo y no hay secreto que guardar: Google reconoce la app por su paquete y su firma. Deja el proyecto **en pruebas**;
no hace falta publicarlo ni verificarlo para usarlo tú. Google limita ese modo a [100 usuarios](https://developers.home.google.com/apis/android/permissions).

## 3. Conectar

1. Los dispositivos deben funcionar ya en la app Google Home, con esa misma cuenta.
2. En la app del teléfono: **Casa › Ver dispositivos › Conectar Google Home**.
3. Elige la cuenta de prueba y la casa.

**Se concede la casa entera**, con todos sus dispositivos, no solo las luces. El código únicamente maneja luces, enchufes y televisores, pero el permiso de Google
es más amplio. La lista solo se ve en esa pantalla: no se guarda ni se envía a Gemini.

## 4. Probar

En la misma pantalla, cada luz tiene botones **Encender** y **Apagar**. Si funcionan ahí, prueba desde el reloj con «Enciende la luz».

## Qué se puede pedir

| Qué | Ejemplos |
| --- | --- |
| Encender y apagar | «Enciende la luz», «Apaga la tele», «Prende el enchufe» |
| Brillo | «Pon la luz al 30 por ciento» |
| Color | «Pon la luz en azul»: rojo, verde, azul, amarillo, naranja, morado, violeta, rosa, cian, turquesa |
| Blanco | «Pon la luz en blanco cálido», «blanco neutro» o «blanco frío» |
| Volumen de la TV | «Pon el volumen de la tele al 20 por ciento», **solo si tu TV lo ofrece** a otras apps. La probada no |

- **Una orden cada vez**, y afirmativa. Las compuestas o con condiciones pasan al modelo.
- Con varios del mismo tipo, di el nombre exacto que tiene en Google Home. Si hay duda, pregunta en lugar de adivinar.
- Los porcentajes son el nivel final, no cuánto subir o bajar.
- Para que se resuelvan en el momento, la frase debe nombrar luz, foco, lámpara, tele, TV, televisión, enchufe o contacto.
- «Aceptó la orden» no es lo mismo que comprobar que cambió. Si no llega confirmación, la app **no la repite**: mira el dispositivo antes de insistir.

No controla cerraduras, cámaras, alarmas, termostatos ni automatizaciones.

## Si falla

| Mensaje | Qué revisar |
| --- | --- |
| «Revisa el cliente OAuth y la cuenta de prueba» | Que la SHA-1 sea la de la APK **instalada**, que el paquete sea exacto y que tu cuenta esté en los usuarios de prueba |
| «Access blocked» en la página de Google | Tu cuenta no está en los usuarios de prueba |
| «Google Home no está disponible» | Conexión y Google Play Services |
| «Google Home no ofrece esa función… a nuestra app» | El dispositivo no la comparte, aunque la app de Google Home sí pueda |
| «Permiso revocado» | Vuelve a tocar Conectar Google Home |

Si cambias de computadora o de firma, cambia la SHA-1: añade otro cliente de Android en el mismo proyecto.

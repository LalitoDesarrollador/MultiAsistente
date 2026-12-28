/* Ajustes de ejemplo, comunes al reloj y al teléfono: como en la app, lo que se cambia en uno se ve en el otro. */
const AJ = { vista: 0, auto: false, entrada: 1, porTelefono: false, leer: true, voz: 0, velocidad: 1, volumen: 1, modelo: '', claveReloj: true, claveTelefono: true, registrar: true, idioma: 0, oyentes: [] };
const VOCES = ['es-us-x-esd-local', 'es-us-x-sfb-local', 'es-es-x-eea-local'];
const ajustar = (cambio, quien) => { Object.assign(AJ, cambio); AJ.oyentes.forEach(f => f(quien)); };
const textoVelocidad = v => v.toFixed(2).replace('.', ',') + '×', textoVolumen = v => Math.round(v * 100) + ' %';

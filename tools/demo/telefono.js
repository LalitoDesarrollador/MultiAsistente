/* App del teléfono: 360 x 780 dp. Los textos son los de la app (carpeta mobile/src/main/java/com/oficial/gemini/ui). */
const ESTADO = {
  listo:       { t: 'Todo listo', d: 'En el reloj, desliza hasta Gemini o Duet y habla.', puente: 'Activo' },
  sinvincular: { t: 'Falta activar el puente', d: 'Vincula la app una vez y después se activará sola.', puente: 'Apagado. Falta vincular la app', roto: 1, b: ['Cómo vincularla', 'hoja:puente'], coral: 1 },
  sinpuente:   { t: 'Falta activar el puente', d: 'Se apaga al reiniciar el teléfono o cambiar el modo USB.', puente: 'Apagado', roto: 1, b: ['Activar el puente', 'activar'], coral: 1 },
  activando:   { t: 'Activando el puente…', d: 'Tarda unos segundos. No apagues la Wi-Fi.', puente: 'Activándose…', roto: 1 },
  lejos:       { t: 'No encuentro el reloj', d: 'Acércalo o revisa que tenga el Bluetooth encendido.', puente: 'Activo', lejos: 1, b: ['Buscar otra vez', 'buscar'] },
  comprobando: { t: 'Comprobando…', d: 'Busco el reloj y miro si el puente está activo.', puente: 'Comprobando…', tenue: 1 },
};
const VISTAS = [['vista', 'A la vista', 'La llamada ocupa la pantalla del teléfono.'], ['fondo', 'Al fondo', 'Se abre unos segundos y el teléfono vuelve a lo que tenías. Experimental.'], ['oculto', 'Oculta', 'La app no llega a verse. El teléfono debe estar desbloqueado. Experimental.']];
const MODELOS = [['gemini-3.5-flash-lite', 'Gemini 3.5 Flash-Lite'], ['gemini-3.1-flash-lite', 'Gemini 3.1 Flash-Lite'], ['gemini-3.6-flash', 'Gemini 3.6 Flash'], ['gemini-3.7-flash', 'Gemini 3.7 Flash'], ['gemini-3.8-flash', 'Gemini 3.8 Flash']];
const AUTOMATICO = '3.5 Flash-Lite y, si falla, 3.1', corto = id => MODELOS.find(m => m[0] === id)[1].replace('Gemini ', '');
const PLAYLISTS = [['Favoritas', 143], ['Para correr', 113], ['Viaje a la playa con toda la familia', 83], ['Trabajo', 53]];
const APPS = [['Calculadora', 'com.ejemplo.calculadora'], ['Mensajes', 'com.ejemplo.mensajes'], ['YouTube', 'com.ejemplo.youtube'], ['YouTube', 'com.google.android.youtube'], ['YouTube Music', 'com.google.android.apps.youtube.music']];
const PASOS = ['Conecta el teléfono a la laptop con el cable USB, con la Wi-Fi encendida.', 'En la laptop, ejecuta <b style="white-space:nowrap">puente.ps1 -Vincular</b> o dile a Claude «vincula el puente».', 'En el teléfono aparece «¿Permitir depuración?». Marca <b>Permitir siempre</b> y acepta.', 'Después pregunta por tu red Wi-Fi. Marca otra vez <b>Permitir siempre</b> y acepta.', 'Cuando diga «Listo» ya puedes quitar el cable.'];

/* El hilo que une reloj, teléfono y asistentes. Se corta donde falta el enlace (Hilo.kt). */
function hilo(g, est, t) {
  const W = 328, H = 196; g.clearRect(0, 0, W, H);
  const reloj = [54, 98], tel = [170, 98], ge = [280, 52], du = [280, 144], roto1 = !!est.lejos, roto2 = !!est.roto, tenue = !!est.tenue;
  const tramo = (a, b, col, roto, N = 13, fase = 0) => {
    const d = g.createLinearGradient(a[0], 0, b[0], 0); d.addColorStop(0, roto ? '#5b6670' : col[0]); d.addColorStop(.5, roto ? '#ff8a78' : '#f4fbff'); d.addColorStop(1, roto ? '#5b6670' : col[1]);
    g.strokeStyle = d; g.lineWidth = .8;
    for (let n = 0; n <= N; n++) {
      const h = n / N - .5; g.globalAlpha = (tenue ? .35 : 1) * (roto ? .5 : .3 + .6 * (n / N) ** 2);
      for (const [u0, u1, lado] of roto ? [[0, .36, 0], [.64, 1, 1]] : [[0, 1, 0]]) {
        g.beginPath();
        for (let j = 0; j <= 40; j++) {
          const u = u0 + (u1 - u0) * j / 40, s = u * u * (3 - 2 * u), q = lado ? 1 - u : u, cae = roto ? q * q * (150 * Math.abs(h + .1) + 40 * h) + q * 10 * Math.sin(q * 14 + n + t) * h : 0;
          const y = a[1] + (b[1] - a[1]) * s + Math.sin(Math.PI * u) * (h * (roto ? 6 : 26) + 5 * Math.sin(u * 7 - t * 1.6 + fase + h * 3)) + cae, x = a[0] + (b[0] - a[0]) * u;
          j ? g.lineTo(x, y) : g.moveTo(x, y);
        }
        g.stroke();
      }
    }
    g.globalAlpha = 1;
    if (!roto && !tenue) for (const r of [0, .5]) { const u = (t * .22 + fase + r) % 1, s = u * u * (3 - 2 * u); brillo(g, a[0] + (b[0] - a[0]) * u, a[1] + (b[1] - a[1]) * s, 13, '255,255,255', .5 * Math.sin(Math.PI * u)); }
  };
  tramo(reloj, tel, ['#b7eb73', '#cfeeff'], roto1); tramo(tel, ge, ['#cfeeff', '#75edcd'], roto2, 11, .3); tramo(tel, du, ['#cfeeff', '#ffbc78'], roto2, 11, .7);
  const nodo = (x, y, r, dib, apagado) => { g.save(); g.fillStyle = '#04070b'; g.beginPath(); g.arc(x, y, r, 0, TAU); g.fill(); g.clip(); g.save(); dib(); g.restore(); if (apagado) { g.fillStyle = '#04070bb0'; g.fillRect(x - r, y - r, 2 * r, 2 * r); } g.restore(); g.strokeStyle = '#3a4650'; g.lineWidth = 1.5; g.beginPath(); g.arc(x, y, r, 0, TAU); g.stroke(); };
  const vivo = m => ({ ...MODO.escucha, nivel: .18, t: t * .6 + m });
  nodo(...reloj, 38, () => orbitas(g, vivo(0), 27, reloj[0], reloj[1], 4), roto1 || tenue);
  nodo(...ge, 30, () => anillo(g, vivo(1), 19, ge[0], ge[1], 14), roto2 || tenue);
  nodo(...du, 30, () => { g.translate(du[0] - 30, du[1] - 30); seda(g, vivo(2), 30, 16, 60, .3); }, roto2 || tenue);
  g.fillStyle = '#04070b'; g.strokeStyle = '#aebbc7'; g.lineWidth = 1.8; g.beginPath(); g.roundRect(tel[0] - 15, tel[1] - 29, 30, 58, 7); g.fill(); g.stroke();
  g.fillStyle = tenue ? '#5b6670' : roto2 && !roto1 ? '#ff8a78' : '#d9f6ec'; g.beginPath(); g.arc(tel[0], tel[1], 4, 0, TAU); g.fill();
}

/* Piezas. «data-ac» dice qué hace cada control y sirve para devolverle el foco al volver a pintar. */
const fila = o => `<${o.ac ? 'button type="button"' : 'div'} class="rengl${o.cls ? ' ' + o.cls : ''}"${o.ac ? ` data-ac="${o.ac}"` : ''} ${o.mas || ''}>${o.icono ? `<i class="rico">${ico(o.icono, 22)}</i>` : ''}<span><b>${o.t}</b>${o.d ? `<small>${o.d}</small>` : ''}</span>${o.fin || ''}</${o.ac ? 'button' : 'div'}>`;
const dato = (t, v, d, cls) => fila({ t, d, cls, fin: `<em>${v}</em>` });
const sigue = (icono, t, d, ac) => fila({ icono, t, d, ac, fin: ico('flecha', 20) });
const inter = (t, d, clave) => fila({ t, d, ac: 'cambia:' + clave, mas: `role="switch" aria-checked="${AJ[clave]}"`, cls: AJ[clave] ? 'on' : '', fin: '<i class="palanca"></i>' });
const opcion = (t, d, si, ac, tenue) => fila({ t, d, ac, mas: `role="radio" aria-checked="${!!si}"`, cls: 'rad' + (si ? ' on' : '') + (tenue ? ' tenue' : ''), fin: '<i class="bola"></i>' });
const corredera = (t, clave, min, max, texto) => `<label class="rengl corre"><span><b>${t}</b><em>${texto(AJ[clave])}</em></span><input type="range" data-ac="mide:${clave}" min="${min}" max="${max}" value="${AJ[clave] * 100}" step="25" style="--p:${(AJ[clave] * 100 - min) / (max - min) * 100}%"></label>`;
const boton = (t, ac, cls = '', no) => `<button type="button" class="tono ${cls}" data-ac="${ac}"${no ? ' disabled' : ''}>${t}</button>`;
const lleno = (t, ac, cls = '', no) => `<button type="button" class="lleno ${cls}" data-ac="${ac}"${no ? ' disabled' : ''}>${t}</button>`;
const buscador = t => `<input type="text" class="campo" data-busca placeholder="${t}" aria-label="${t}" autocomplete="off">`;
const textoClave = () => AJ.claveTelefono ? (AJ.claveReloj ? 'Guardada en el teléfono y el reloj' : 'Guardada en el teléfono; falta en el reloj') : AJ.claveReloj ? 'Guardada en el reloj; falta en el teléfono' : 'Sin configurar';

class Telefono {
  constructor(el, o = {}) {
    Object.assign(this, { el, sec: o.sec || 'inicio', est: o.est || 'listo', hoja: null, casa: false, pregunta: null, ocupado: null, manual: false, luces: [true, null], t: 2.2, alCambiar: o.alCambiar || (() => {}) });
    this.pintar(); el.addEventListener('click', e => this.clic(e)); el.addEventListener('input', e => this.mueve(e)); el.addEventListener('change', e => e.target.type === 'range' && this.suelta(e.target));
    el.addEventListener('keydown', e => { if (e.key === 'Escape') { if (this.pregunta) this.hacer('no'); else if (this.hoja) this.hacer('cierra'); } });
    AJ.oyentes.push(quien => this.pintar(true, quien));
  }
  poner(est) { clearTimeout(this.et); this.est = est; this.sec = 'inicio'; this.hoja = this.pregunta = null; this.casa = false; this.pintar(); this.alCambiar(); }
  pagina() {
    const s = ESTADO[this.est];
    if (this.sec === 'inicio') return `<header class="alto"><h1>${s.t}</h1><p>${s.d}</p>${s.b ? lleno(...s.b, s.coral ? 'coral' : '') : ''}</header>
      <figure class="hilo"><canvas width="984" height="588" role="img" aria-label="Reloj, teléfono, Gemini y Duet unidos por un hilo"></canvas><figcaption><span style="left:16.5%;top:73%">Reloj</span><span style="left:51.8%;top:68%">Teléfono</span><span style="left:85.4%;top:42.5%">Gemini</span><span style="left:85.4%;top:89.5%">Duet</span></figcaption></figure>
      <h2>Durante una llamada, la app se queda</h2><div class="vistas" role="radiogroup">${VISTAS.map((v, i) => `<button type="button" role="radio" aria-checked="${i === AJ.vista}" data-ac="pon:vista:${i}">${ico(v[0], 30)}<b>${v[1]}</b></button>`).join('')}</div><p class="nota">${VISTAS[AJ.vista][2]} Siempre verás el punto del micrófono.</p>
      <h2>Asistentes</h2><div class="grupo">${sigue('puente', 'Puente con el reloj', s.puente, 'hoja:puente')}${dato('Gemini', 'Instalada', 'Se abre en Tareas', 'cg')}${dato('Duet', 'Instalada', 'Abre una conversación de voz', 'cd')}</div>
      <h2>Permisos</h2><div class="grupo">${fila({ icono: 'listo', t: 'Micrófono y contactos', d: 'Permitidos' })}</div>
      <h2>Idioma · Language</h2><div class="doble" role="radiogroup">${['Español', 'English'].map((x, i) => `<button type="button" role="radio" aria-checked="${!i}" data-ac="idioma:${i}">${x}</button>`).join('')}</div><p class="nota">Se usa también en el reloj y en lo que le dices a Privado.</p>`;
    if (this.sec === 'privado') return `<header class="alto fila-t"><div><h1>Privado</h1><p>Tu asistente con clave propia</p></div><canvas class="orb" width="240" height="240" aria-hidden="true"></canvas></header>
      <h2>Cómo te escucha</h2><div class="grupo">${inter('Elegir automáticamente', 'Live con buena red y Gboard de respaldo', 'auto')}${[['Gboard', 'La más rápida. Confirmas con ✓'], ['Manos libres', 'Envía cuando guardas silencio'], ['Transcribe Live', 'Texto en directo. Experimental']].map((x, i) => opcion(...x, AJ.entrada === i, 'pon:entrada:' + i, AJ.auto)).join('')}</div>
      ${AJ.auto ? '<p class="nota">Lo que elijas aquí y en «Quién consulta a Gemini» se usará cuando apagues la elección automática.</p>' : ''}
      <h2>Quién consulta a Gemini</h2><div class="doble${AJ.auto ? ' tenue' : ''}" role="radiogroup">${['El reloj', 'El teléfono'].map((x, i) => `<button type="button" role="radio" aria-checked="${AJ.porTelefono === !!i}" data-ac="quien:${i}">${x}</button>`).join('')}</div><p class="nota">Desde el reloj suele ser más rápido.</p>
      <h2>Cómo te responde</h2><div class="grupo">${inter('Leer las respuestas', '', 'leer')}${sigue('altavoz', 'Voz', AJ.voz ? `Voz ${AJ.voz} del reloj` : 'La del sistema', 'hoja:voz')}${corredera('Velocidad', 'velocidad', 50, 200, textoVelocidad)}${corredera('Volumen de la voz', 'volumen', 0, 400, textoVolumen)}</div><div class="par">${boton('Probar en el reloj', 'probar')}${boton('Reloj al máximo', 'maximo')}</div>
      <h2>Modelo y clave</h2><div class="grupo">${sigue('privado', 'Modelo', AJ.modelo ? `Solo ${corto(AJ.modelo)}, aunque falle` : 'Automático: ' + AUTOMATICO, 'hoja:modelo')}${sigue('llave', 'Clave de API', textoClave(), 'hoja:clave')}${sigue('registro', 'Consumo de diciembre', 'Estimado, sin descuentos', 'hoja:consumo')}</div>`;
    if (this.sec === 'casa') return this.casa ? this.googleHome() : `<header class="alto"><h1>Casa y música</h1><p>Lo que puedes pedirle a Privado desde el reloj.</p></header>
      <div class="ficha">${ico('casa', 28)}<h3>Google Home</h3><q>Apaga la luz de la sala</q>${boton('Ver dispositivos', 'casa')}</div>
      <div class="ficha">${ico('musica', 28)}<h3>Playlists de Poweramp</h3><q>Reproduce la playlist Favoritas</q>${boton('Ver playlists', 'hoja:playlists')}</div>
      <div class="ficha">${ico('apps', 28)}<h3>Aplicaciones del teléfono</h3><q>Abre YouTube Music en mi teléfono</q>${boton('Ver aplicaciones', 'hoja:apps')}</div>`;
    return `<header class="alto"><h1>Registro</h1><p>Para averiguar qué pasó cuando algo falla.</p></header><div class="grupo">${sigue('compartir', 'Exportar diagnóstico', this.ocupado === 'exportar' ? 'Pidiendo el informe al reloj…' : 'Tiempos, errores y ajustes, sin audio ni clave', 'exportar')}${sigue('borrar', 'Borrar el registro del teléfono', 'El del reloj se borra en sus ajustes', 'pregunta:registro')}</div>
      <p class="nota">Puede incluir conversaciones: apagar su registro en el reloj no borra las ya guardadas. Revísalo antes de compartirlo.</p><h2>Esta app</h2><div class="grupo">${dato('Versión', '2.5.0')}${fila({ t: 'Puedes cerrarla', d: 'Android la despierta cuando el reloj la necesita.' })}</div>`;
  }
  googleHome() {
    const luz = (i, nombre, apagar) => `<div class="tarjeta"><b>${nombre}</b><small>${this.luces[i] === null ? 'Estado desconocido' : this.luces[i] ? 'Encendida' : 'Apagada'}</small><div>${boton('Encender', `pregunta:luz:${i}:1`)}${boton('Apagar', `pregunta:luz:${i}:0`, '', !apagar)}</div></div>`;
    const otro = (n, d) => `<div class="tarjeta"><b>${n}</b><small>${d}</small><small>Sin botones aquí. Pedirlo por voz depende de lo que Google Home comparta.</small></div>`;
    return `<button type="button" class="atras" aria-label="Volver" data-ac="sin-casa">${ico('atras', 24)}</button><header class="alto"><h1>Google Home</h1><p>Desde el reloj puedes pedir encendido, apagado, brillo o color, según lo que Google Home permita. No hace falta dejar abierta esta pantalla.</p></header>
      <p class="nota">Google puede pedir acceso a la casa completa durante las pruebas. La lista solo se ve aquí: no se guarda ni se envía a Gemini.</p><div class="juntos">${boton('Conectar Google Home', 'nada')}${boton('Actualizar', 'nada')}</div>
      <p class="nota">Google Home comparte 4 dispositivos: 2 luces disponibles. El estado mostrado es el reportado por Google Home.</p>${luz(0, 'Sala', 1)}${luz(1, 'Lámpara del escritorio', 0)}${otro('TV de la recámara', 'Televisión · En línea')}${otro('Bocina de la cocina', 'Bocina · Sin conexión')}`;
  }
  contenido() {
    const p = t => `<p>${t}</p>`, s = ESTADO[this.est];
    switch (this.hoja) {
      case 'puente': {
        const estado = `<h3>Puente con el reloj</h3><div class="grupo">${dato('Estado', s.puente.split('. ')[0], s.puente === 'Activo' ? 'Gemini y Duet te oyen por el reloj' : '')}</div>`, desarrollo = '<button type="button" class="enlace" data-ac="nada">Opciones de desarrollador</button>';
        if (this.est === 'sinvincular') return estado + p('Hazlo una vez. Después se activará solo, también al reiniciar el teléfono.') + `<ol>${PASOS.map(x => `<li>${x}</li>`).join('')}</ol>` + desarrollo + p('Vincularla permite a esta app usar la depuración de este teléfono, igual que la laptop. Su clave se crea aquí y no sale del teléfono.');
        return estado + lleno(this.est === 'activando' ? 'Activando…' : s.puente === 'Activo' ? 'Ya está activo' : 'Activar el puente', 'activar', 'coral corto', this.est !== 'sinpuente')
          + p('Se activa solo al reiniciar el teléfono, en cuanto lo desbloqueas y tiene Wi-Fi. Si no, lo hace cuando llamas desde el reloj. Reiniciar el reloj no lo apaga.')
          + p('Para eso la app enciende unos segundos la depuración inalámbrica y la vuelve a apagar. No quites la depuración USB: sin ella el puente se cierra.')
          + p('<b>La vinculación caduca a los 7 días.</b> Para que no caduque, enciende en las opciones de desarrollador el ajuste que inhabilita el <b>tiempo de espera de autorización de ADB</b>. Vale también para las computadoras que ya autorizaste.') + desarrollo;
      }
      case 'voz': return `<h3>Voz de Privado</h3><div class="grupo">${opcion('La del sistema', '', !AJ.voz, 'pon:voz:0')}${VOCES.map((v, i) => opcion(`Voz ${i + 1} del reloj`, v, AJ.voz === i + 1, 'pon:voz:' + (i + 1))).join('')}</div>` + p('La lista sale de las voces instaladas en el reloj.');
      case 'modelo': return `<h3>Modelo de Gemini</h3><div class="grupo">${opcion('Automático', AUTOMATICO, !this.manual, 'manual:')}${opcion('Elegir uno', 'Se usa solo ese, aunque falle', this.manual, 'manual:1')}</div>`
        + (this.manual ? (AJ.modelo ? '' : p('Toca un modelo para usarlo. Hasta entonces sigue en automático.')) + buscador('Buscar modelo') + `<div class="grupo lista">${MODELOS.map(m => opcion(corto(m[0]), m[0], AJ.modelo === m[0], 'modelo:' + m[0])).join('')}</div>` : p('En automático nunca se usan Flash 3.6, 3.7 ni 3.8.'))
        + boton('Descubrir modelos de Google', 'nada', 'ancho-t') + p('La lista es la sugerida. Descubrir usa la clave guardada en el teléfono.') + p('Se omiten los modelos de imagen, voz y embeddings. Cambiar de modelo puede cambiar el costo y la rapidez.');
      case 'clave': { const hay = AJ.claveTelefono || AJ.claveReloj; return `<h3>Clave de API</h3>` + p(hay ? textoClave().replace('Guardada', 'Guardada y cifrada') + '.' : 'Pega aquí tu clave de Gemini. Se guarda cifrada.') + '<div class="campo quieto">Pegar una clave nueva</div>' + boton('Guardar en ambos', 'nada', 'ancho-t', 1) + (hay ? boton('Borrar de ambos', 'pregunta:clave', 'ancho-t rojo') : ''); }
      case 'consumo': return `<h3>Consumo de diciembre</h3><div class="grupo">${['≈ USD 0.0312', '3.4 min Live', '12,345 tokens', '0 rondas sin tarifa'].map(t => fila({ t })).join('')}</div>` + p('Es una estimación del mes para Live y 3.5 Flash-Lite, sin descuentos.') + p('Es una referencia: no descuenta créditos ni limita la facturación. El presupuesto se configura en Google AI Studio.');
      case 'playlists': return '<h3>Playlists de Poweramp</h3>' + p('Di «reproduce la playlist Favoritas» y sonará en Poweramp, en el teléfono. Los nombres se consultan aquí con cada orden; el catálogo no se envía a Gemini.') + buscador('Buscar playlist') + p(`${PLAYLISTS.length} playlists. Si añadiste archivos, actualiza primero la biblioteca de Poweramp.`) + boton('Actualizar', 'nada', 'arriba') + `<div class="grupo lista">${PLAYLISTS.map((x, i) => fila({ t: x[0], d: `${x[1]} canciones · id ${31 + i}<br>/Music/Playlists/${x[0]}.m3u8` })).join('')}</div>`;
      case 'apps': return '<h3>Aplicaciones del teléfono</h3>' + p('Di «abre [nombre] en mi teléfono». La lista se consulta aquí con cada orden; no se envía a Gemini. Si varias se llaman igual, marca la que quieras que se abra.') + buscador('Buscar aplicación') + p(`${APPS.length} aplicaciones que se pueden abrir.`) + boton('Actualizar', 'nada', 'arriba') + `<div class="grupo lista">${APPS.map((x, i) => x[0] === 'YouTube' ? opcion(...x, (this.preferida ?? 3) === i, 'preferir:' + i) : fila({ t: x[0], d: x[1] })).join('')}</div>`;
    }
  }
  dialogo() {
    const [que, i, si] = this.pregunta.split(':');
    const [t, d, b] = que === 'registro' ? ['¿Borrar el registro del teléfono?', 'Se perderán los tiempos y errores que ayudan a averiguar un fallo.', 'Borrar'] : que === 'clave' ? ['¿Borrar la clave?', 'Se quitará del teléfono y del reloj. Privado dejará de responder hasta que pongas otra.', 'Borrar de ambos']
      : [+si ? '¿Encender esta luz?' : '¿Apagar esta luz?', `${['Sala', 'Lámpara del escritorio'][i]}<br>Se enviará una única orden a este dispositivo.`, +si ? 'Encender' : 'Apagar'];
    return `<div class="dialogo" role="alertdialog" aria-label="${t}"><h3>${t}</h3><p>${d}</p><div><button type="button" data-ac="no">Cancelar</button><button type="button" class="${que === 'luz' ? 'menta' : 'rojo'}" data-ac="si">${b}</button></div></div>`;
  }
  /* [mismo]: conserva la posición y el foco. [quien]: si el cambio viene del reloj, el foco no se toca. */
  pintar(mismo, quien) {
    const q = s => this.el.querySelector(s), y = mismo && q('main')?.scrollTop, yh = mismo && q('.hoja>div')?.scrollTop, act = document.activeElement, foco = mismo && quien !== 'reloj' && this.el.contains(act) && act.dataset.ac;
    const nav = [['inicio', 'puente', 'Inicio'], ['privado', 'privado', 'Privado'], ['casa', 'casa', 'Casa'], ['registro', 'registro', 'Registro']], nueva = this.hoja && !(mismo && q('.hoja')), aviso = q('.aviso');
    this.el.dataset.sec = this.sec;
    this.el.innerHTML = `<div class="barra"><span>8:13</span><span>${ico('bluetooth', 13)} 76 %</span></div><main class="${this.sec}">${this.pagina()}</main><nav aria-label="Pestañas de la app">${nav.map(n => `<button type="button" data-ac="ir:${n[0]}" ${n[0] === this.sec ? 'aria-current="page"' : ''}><i>${ico(n[1], 23)}</i>${n[2]}</button>`).join('')}</nav>
      ${this.hoja ? `<div class="hoja${nueva ? ' sube' : ''}" role="dialog" aria-label="Hoja"><div>${this.contenido()}${lleno('Listo', 'cierra')}</div></div>` : ''}${this.pregunta ? `<div class="hoja centro">${this.dialogo()}</div>` : ''}`;
    if (aviso) this.el.append(aviso); else this.el.insertAdjacentHTML('beforeend', '<div class="aviso" role="status"></div>');
    if (y) q('main').scrollTop = y; if (yh && q('.hoja>div')) q('.hoja>div').scrollTop = yh;
    if (foco) (q(`[data-ac="${foco}"]`) || q('.hoja [data-ac]'))?.focus({ preventScroll: true });
    const c = q('.hilo canvas'), o = q('.orb'); this.g = c && c.getContext('2d'); if (this.g) this.g.setTransform(3, 0, 0, 3, 0, 0); this.og = o && o.getContext('2d'); this.cuadro(0);
  }
  cuadro(dt) { this.t += dt; if (this.g) hilo(this.g, ESTADO[this.est], this.t); if (this.og) { this.og.clearRect(0, 0, 240, 240); orbitas(this.og, { ...MODO.escucha, nivel: .2, t: this.t * .6 }, 92); } }
  di(t, hecho) { const a = this.el.querySelector('.aviso'); a.innerHTML = (hecho ? ico('listo', 18) : '') + t; a.classList.add('ver'); clearTimeout(this.at); this.at = setTimeout(() => a.classList.remove('ver'), 2200); }
  guardado() { this.est === 'lejos' ? this.di('Se guardará cuando vuelva el reloj') : this.di('Guardado en el reloj', 1); }
  mueve(e) {
    const n = e.target;
    if (n.type === 'range') { const clave = n.dataset.ac.split(':')[1]; n.style.setProperty('--p', (n.value - n.min) / (n.max - n.min) * 100 + '%'); n.parentElement.querySelector('em').textContent = clave === 'velocidad' ? textoVelocidad(n.value / 100) : textoVolumen(Math.max(.1, n.value / 100)); return; }
    if ('busca' in n.dataset) { const b = n.value.trim().toLowerCase(); this.el.querySelectorAll('.lista .rengl').forEach(f => f.hidden = !f.textContent.toLowerCase().includes(b)); }
  }
  suelta(n) { ajustar({ [n.dataset.ac.split(':')[1]]: Math.max(.1, n.value / 100) }, 'telefono'); this.guardado(); }
  clic(e) { const n = e.target.closest('[data-ac]'); if (n && n.type !== 'range') this.hacer(n.dataset.ac); else if (e.target.classList.contains('hoja') && !this.pregunta) this.hacer('cierra'); }
  hacer(que) {
    const [ac, a, b] = que.split(':'), foco = s => this.el.querySelector(s)?.focus({ preventScroll: true });
    switch (ac) {
      case 'ir': this.sec = a; this.casa = false; this.pintar(); return foco(`[data-ac="ir:${a}"]`);
      case 'hoja': this.hoja = a; this.de = que; this.manual = !!AJ.modelo; this.pintar(true); return foco('.hoja .lleno:last-child');
      case 'cierra': this.hoja = null; this.pintar(true); return foco(`main [data-ac="${this.de}"]`);
      case 'pregunta': this.pregunta = que.slice(9); this.pintar(true); return foco('[data-ac=no]');
      case 'no': this.pregunta = null; return this.pintar(true);
      case 'si': {
        const [q, i, si] = this.pregunta.split(':'); this.pregunta = null;
        if (q === 'clave') { ajustar({ claveTelefono: false, claveReloj: false }, 'telefono'); return this.di('Clave borrada del teléfono y del reloj', 1); }
        if (q === 'luz') this.luces[i] = !!+si; this.pintar(true); if (q === 'registro') this.di('Registro del teléfono borrado', 1); return;
      }
      case 'activar': this.est = 'activando'; this.pintar(true); this.alCambiar(); this.et = setTimeout(() => { this.est = 'listo'; this.pintar(true); this.alCambiar(); this.di('Puente activo', 1); }, 2600); return;
      case 'buscar': this.est = 'comprobando'; this.pintar(true); this.alCambiar(); this.et = setTimeout(() => { this.est = 'listo'; this.pintar(true); this.alCambiar(); }, 1600); return;
      case 'cambia': ajustar({ [a]: !AJ[a] }, 'telefono'); return this.guardado();
      case 'pon': ajustar({ [a]: +b }, 'telefono'); return this.guardado();
      case 'quien': ajustar({ porTelefono: a === '1' }, 'telefono'); return this.guardado();
      case 'manual': this.manual = !!a; if (!a && AJ.modelo) { ajustar({ modelo: '' }, 'telefono'); return this.guardado(); } return this.pintar(true);
      case 'modelo': ajustar({ modelo: a }, 'telefono'); return this.guardado();
      case 'preferir': this.preferida = +a; this.pintar(true); return this.di('«YouTube» abrirá esta', 1);
      case 'idioma': return +a && this.di('La app cambia a inglés; esta demostración, no');
      case 'probar': return this.di('Suena la voz en el reloj');
      case 'maximo': return this.di('Volumen del reloj al máximo', 1);
      case 'casa': this.casa = true; this.pintar(); return foco('.atras');
      case 'sin-casa': this.casa = false; this.pintar(); return foco('[data-ac=casa]');
      case 'exportar': this.ocupado = 'exportar'; this.pintar(true); setTimeout(() => { this.ocupado = null; this.pintar(true); this.di('Diagnóstico exportado', 1); }, 1500); return;
      default: return this.di('En la demostración no hace nada');
    }
  }
}

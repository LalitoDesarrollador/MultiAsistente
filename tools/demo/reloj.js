/* Reloj de 233 x 233 dp (TicWatch Pro 5: 466 x 466 px). Los textos son los de la app (CaraLlamada.kt, CaraPrivado.kt y SettingsScreen.kt). */
const D = 233, C = D / 2, ORDEN = ['gemini', 'privado', 'duet'], NOMBRE = { gemini: 'Gemini', privado: 'Privado', duet: 'Duet' };
const polar = (r, g) => [C + r * Math.cos(g * Math.PI / 180), C + r * Math.sin(g * Math.PI / 180)];
const arco = (r, a, b) => { const [x, y] = polar(r, a), [X, Y] = polar(r, b); return `M${x} ${y}A${r} ${r} 0 ${Math.abs(b - a) > 180 ? 1 : 0} ${b > a ? 1 : 0} ${X} ${Y}`; };
const LARGA = 'La Nochebuena se celebra el 24 de diciembre, la víspera de Navidad. En México es la noche de la cena en familia: romeritos, bacalao, pavo y ponche. En muchas casas se arrulla al Niño Dios a medianoche y después se abren los regalos. El 25 suele ser día de recalentado.';
const LADO = {
  reposo:      n => ({ modo: 'reposo', t: 'Toca para llamar', p: '' }),
  buscando:    n => ({ modo: 'conectando', t: `Llamando a ${n}`, p: 'Buscando el teléfono', colgar: 1 }),
  activando:   () => ({ modo: 'conectando', t: 'Activando el puente', p: 'Unos segundos', colgar: 1 }),
  bloqueado:   (n, s) => ({ modo: 'espera', t: 'Desbloquea el teléfono', p: s === 1 ? 'Espero 1 segundo' : `Espero ${s} segundos`, colgar: 1 }),
  sigue:       () => ({ modo: 'error', t: 'El teléfono sigue bloqueado', p: 'Desbloquéalo y toca otra vez' }),
  colgando:    () => ({ modo: 'espera', t: 'Colgando', p: 'Un momento' }),
  escucha:     n => ({ modo: 'escucha', t: 'Te escucho', p: 'Toca para pausar', colgar: 1 }),
  responde:    n => ({ modo: 'responde', t: `${n} responde`, p: 'Toca para interrumpir', colgar: 1 }),
  pausa:       n => ({ modo: 'pausa', t: 'Micrófono en pausa', p: 'Toca para hablar', colgar: 1 }),
  reconectando:n => ({ modo: 'reconectando', t: 'Recuperando la conexión', p: 'La llamada sigue', colgar: 1 }),
  terminada:   n => ({ modo: 'reposo', t: 'Llamada terminada', p: 'Toca para llamar otra vez' }),
  error:       n => ({ modo: 'error', t: 'No alcanzo el teléfono', p: 'Acércalo al reloj y toca' }),
  volumen:     n => ({ modo: 'responde', t: `${n} responde`, p: 'Volumen 11 de 15', colgar: 1, volumen: 11 / 15 }),
};
const CENTRO = {
  reposo:   { modo: 'reposo', t: 'Toca para hablar', p: 'Gemini 3.5 Flash-Lite', ajustes: 1 },
  escucha:  { modo: 'escucha', t: '¿Qué necesitas?', p: 'Escuchando', ajustes: 1 },
  dictado:  { modo: 'escucha', t: 'pon un temporizador de diez minutos', p: 'Escuchando' },
  piensa:   { modo: 'piensa', t: '¿Qué se cena en Nochebuena?', p: 'Pensando' },
  respuesta:{ modo: 'reposo', corto: 1, autor: 'Temporizador en el reloj', t: 'Listo, diez minutos. Te aviso al terminar.', charla: 1 },
  larga:    { modo: 'reposo', corto: 1, autor: 'Gemini 3.5 Flash-Lite en el reloj', t: LARGA, charla: 1, historial: 1 },
  musica:   { modo: 'reposo', corto: 1, autor: 'Poweramp en el teléfono', t: 'Suena la lista Favoritas.', musica: 1, charla: 1 },
  error:    { modo: 'error', corto: 1, autor: 'Sin respuesta', t: 'No hay una conexión a internet disponible. Puedo ejecutar comandos locales como temporizadores, alarmas o abrir apps del reloj.', sinLeer: 1 },
};
class Reloj {
  constructor(el, o = {}) {
    Object.assign(this, { el, vivo: !!o.vivo, i: ORDEN.indexOf(o.esfera || 'privado'), k: o.k || 1, alCambiar: o.alCambiar || (() => {}) });
    this.lado = { gemini: 'reposo', duet: 'reposo' }; this.centro = 'reposo'; this.capa = null; this.vista = 0; this.segundos = 30;
    if (o.estado) this.poner(o.estado, true);
    if (o.capa) this.capa = o.capa;
    this.t = o.t ?? 3.1; this.nivel = 0; this.e = null; this.vol = 9; this.hora = o.hora || '8:13';
    this.armar(); this.pintar(); this.cuadro(0, true);
    if (this.vivo) this.eventos();
  }
  get esfera() { return ORDEN[this.i]; }
  info(k = this.esfera) {
    if (k !== 'privado') return LADO[this.lado[k]](NOMBRE[k], this.segundos);
    const f = CENTRO[this.centro], m = (AJ.modelo || 'gemini-3.5-flash-lite').replace('gemini-', 'Gemini ').replace('-flash', ' Flash').replace('-lite', '-Lite');
    return this.centro === 'reposo' ? { ...f, p: m } : this.centro === 'larga' ? { ...f, autor: `${m} en el ${AJ.porTelefono && !AJ.auto ? 'teléfono' : 'reloj'}` } : f;
  }
  poner(estado, callado) { if (this.esfera === 'privado') this.centro = estado; else this.lado[this.esfera] = estado; if (!callado) { this.pintar(); this.alCambiar(); } }
  armar() {
    const id = 'r' + Math.random().toString(36).slice(2, 7); this.id = id;
    const b = this.vivo ? 'button type="button"' : 'span', fb = this.vivo ? 'button' : 'span'; this.b = b; this.fb = fb;
    this.el.classList.add('pantalla'); this.el.style.setProperty('--k', this.k);
    this.el.innerHTML = `<div class="dp">
      <div class="pista">${ORDEN.map(k => `<section class="esfera ${k}" data-k="${k}"><canvas></canvas><div class="cuerpo"></div></section>`).join('')}</div>
      <div class="fijo"><div class="velo"></div>
        <svg class="aros" viewBox="0 0 ${D} ${D}" aria-hidden="true"><path id="${id}n" d="${arco(100.5, 196, 254)}" fill="none"/><path id="${id}h" d="${arco(100.5, 286, 344)}" fill="none"/>
          <text class="nombre"><textPath href="#${id}n" startOffset="100%" text-anchor="end"></textPath></text><text class="hora"><textPath href="#${id}h">${this.hora}</textPath></text>
          <g class="paginas">${ORDEN.map((k, j) => `<path data-j="${j}" stroke="${COLOR[k].acento}"/>`).join('')}</g>
          <g class="volumen"><path d="${arco(110, -38, 38)}" class="riel"/><path class="lleno"/></g></svg>
        <${b} class="cerrar" aria-label="Cerrar la app"><i>${ico('cerrar', 16)}</i></${fb}>
        <${b} class="colgar" aria-label="Colgar"><svg viewBox="0 0 140 42" aria-hidden="true"><path d="M15.500 1H124.500C137.500 1 141.500 9 136.500 16A104 104 0 0 1 3.500 16C-1.500 9 2.500 1 15.500 1Z"/></svg><em>${ico('colgar', 18)}Colgar</em></${fb}>
      </div>
      <div class="capa ajustes"></div><div class="capa mosaico"></div><div class="capa caratula"></div></div>`;
    const q = s => this.el.querySelector(s);
    this.pista = q('.pista'); this.lienzos = Object.fromEntries([...this.el.querySelectorAll('.esfera')].map(s => [s.dataset.k, s]));
    const dpr = Math.min(2, window.devicePixelRatio || 1) * Math.max(1, this.k);
    for (const s of Object.values(this.lienzos)) { const c = s.querySelector('canvas'); c.width = c.height = Math.round(D * dpr); s.g = c.getContext('2d'); s.g.scale(c.width / 240, c.width / 240); }
    q('.capa.mosaico').innerHTML = `<h4>¿Con quién hablas?</h4><div class="capsulas">${ORDEN.map(k => `<${b} class="capsula ${k}" data-abrir="${k}"><canvas width="132" height="150"></canvas><b>${NOMBRE[k]}</b></${fb}>`).join('')}</div>`;
    q('.capa.caratula').innerHTML = `<div class="reloj-hora">8:13</div><p>Carátula del reloj</p><${b} class="comp" data-capa="mosaico">${ico('privado', 26)}</${fb}><small>Toca el icono para volver</small>`;
    q('.capa.ajustes').innerHTML = `<${b} class="cerrar volver" aria-label="Volver" data-capa=""><i>${ico('atras', 16)}</i></${fb}><div class="lista"></div>`;
    this.el.querySelectorAll('.capsula').forEach(c => this.arteCapsula(c));
    const l = q('.lista'); l.addEventListener('scroll', () => this.curvar(l), { passive: true }); this.listar();
    AJ.oyentes.push(() => { this.listar(); if (this.esfera === 'privado' && !this.capa) this.pintar(); });
  }
  curvar(l) { const h = 116.5, y0 = l.scrollTop; for (const n of l.children) { const y = n.offsetTop + n.offsetHeight / 2 - y0, d = Math.max(0, Math.abs(y - h) - 46) / 80; n.style.transform = `scale(${1 - Math.min(1, d) * .2})`; n.style.opacity = 1 - Math.min(1, d) * .55; } }
  arteCapsula(c) {
    const g = c.querySelector('canvas').getContext('2d'), k = c.classList[1], e = { ...MODO.escucha, nivel: .25, t: 3.1 };
    if (k === 'gemini') anillo(g, e, 40, 66, 64, 18); if (k === 'privado') orbitas(g, e, 44, 66, 64, 4); if (k === 'duet') seda(g, e, 66, 26, 132, .62);
  }
  /* Vuelve a escribir la lista conservando el foco y la posición. */
  listar() {
    const l = this.el.querySelector('.lista'), y = l.scrollTop, f = l.contains(document.activeElement) && document.activeElement.dataset.aj;
    l.innerHTML = this.ajustes(); l.scrollTop = y; this.curvar(l); if (f) l.querySelector(`[data-aj="${f}"]`)?.focus({ preventScroll: true });
  }
  ajustes() {
    const no = c => c ? ' disabled' : '';
    const op = (clave, valor, t, d, off) => `<button type="button" class="fila radio${AJ[clave] === valor ? ' on' : ''}" role="radio" aria-checked="${AJ[clave] === valor}" data-aj="${clave}:${valor}"${no(off)}><span><b>${t}</b><small>${d}</small></span><i class="punto"></i></button>`;
    const sw = (clave, t, d, off) => `<button type="button" class="fila sw${AJ[clave] ? ' on' : ''}" role="switch" aria-checked="${AJ[clave]}" data-aj="${clave}"${no(off)}><span><b>${t}</b>${d ? `<small>${d}</small>` : ''}</span><i class="llave"></i></button>`;
    const desl = (clave, t, v, min, max, nota) => `<div class="desl"><b>${t}</b><small>${v}</small><div><button type="button" aria-label="Bajar: ${t}" data-aj="${clave}-"${no(AJ[clave] <= min)}>−</button><i style="--p:${(AJ[clave] - min) / (max - min) * 100}%"></i><button type="button" aria-label="Subir: ${t}" data-aj="${clave}+"${no(AJ[clave] >= max)}>+</button></div>${nota ? `<p>${nota}</p>` : ''}</div>`;
    const ac = (clave, t, d = '') => `<button type="button" class="fila" data-aj="${clave}"><span><b>${t}</b>${d ? `<small>${d}</small>` : ''}</span></button>`;
    const borra = (clave, t, hecho) => { const p = this.paso?.clave === clave ? this.paso.n : 0; return ac(clave, p === 2 ? hecho : t, p === 1 ? 'Toca otra vez para borrar' : ''); };
    return `<h4>Ajustes</h4><h5>Gemini y Duet en el teléfono</h5>${op('vista', 0, 'A la vista', 'Ocupa la pantalla')}${op('vista', 1, 'Al fondo', 'Se abre y se aparta')}${op('vista', 2, 'Ocultos', 'No llega a verse')}
      <h5>Cómo te escucha Privado</h5>${sw('auto', 'Automático', 'Live, y Gboard de respaldo')}${op('entrada', 0, 'Gboard', 'La más rápida', AJ.auto)}${op('entrada', 1, 'Manos libres', 'Envía al hacer silencio', AJ.auto)}${op('entrada', 2, 'Transcribe Live', 'Texto en directo', AJ.auto)}${sw('porTelefono', 'Consultar por el teléfono', 'Más lento que el reloj', AJ.auto)}
      <h5>Voz</h5>${sw('leer', 'Leer respuestas', '')}<div class="fila voz"><button type="button" aria-label="Voz anterior" data-aj="voz-">${ico('atras', 16)}</button><span><b>Voz</b><small>${AJ.voz ? `${AJ.voz} de ${VOCES.length}` : 'La del sistema'}</small></span><button type="button" aria-label="Voz siguiente" data-aj="voz+">${ico('flecha', 16)}</button></div>
      ${desl('velocidad', 'Velocidad', textoVelocidad(AJ.velocidad), .5, 2)}${desl('volumen', 'Volumen de voz', textoVolumen(AJ.volumen), .1, 4, AJ.volumen > 1 ? 'Puede sonar distorsionada' : '')}${ac('probar', 'Probar la voz')}${ac('maximo', 'Reloj al volumen máximo')}
      <h5>Idioma · Language</h5>${op('idioma', 0, 'Español', '')}${op('idioma', 1, 'English', 'La demostración no cambia')}
      <h5>Clave y registros</h5>${AJ.claveReloj ? ac('clave', 'Cambiar la clave', 'Guardada y cifrada en el reloj') + borra('borraClave', 'Borrar la clave del reloj', 'Clave borrada') : ac('clave', 'Guardar una clave', 'Este reloj no tiene ninguna')}${sw('registrar', 'Registrar conversaciones', 'Máximo 48 KB, sin audio')}${borra('borraRegistros', 'Borrar registros', 'Registros borrados')}`;
  }
  ajuste(que) {
    const [clave, valor] = que.split(':'), signo = que.at(-1);
    if (clave === 'idioma') return;
    if (valor !== undefined) return ajustar({ [clave]: +valor }, 'reloj');
    if (que === 'voz-' || que === 'voz+') return ajustar({ voz: (AJ.voz + (signo === '+' ? 1 : VOCES.length)) % (VOCES.length + 1) }, 'reloj');
    if (signo === '+' || signo === '-') { const n = que.slice(0, -1), [min, max] = n === 'velocidad' ? [.5, 2] : [.1, 4]; return ajustar({ [n]: Math.min(max, Math.max(min, AJ[n] + (signo === '+' ? .25 : -.25))) }, 'reloj'); }
    if (clave.startsWith('borra')) {
      clearTimeout(this.pt); const n = this.paso?.clave === clave && this.paso.n === 1 ? 2 : 1; this.paso = { clave, n };
      this.pt = setTimeout(() => { this.paso = null; if (n === 2 && clave === 'borraClave') AJ.claveReloj = false; ajustar({}, 'reloj'); }, n === 2 ? 1400 : 4000); return this.listar();
    }
    if (clave === 'maximo') this.vol = 15;
    if (typeof AJ[clave] === 'boolean') ajustar({ [clave]: !AJ[clave] }, 'reloj');
  }
  pintar() {
    const { b, fb } = this;
    for (const k of ORDEN) {
      const f = this.info(k), c = this.lienzos[k].querySelector('.cuerpo');
      if (k !== 'privado') { c.className = 'cuerpo' + (f.modo === 'error' ? ' mal' : ''); c.innerHTML = `<div class="dicho"><strong>${f.t}</strong>${f.p ? `<span>${f.p}</span>` : ''}</div>`; continue; }
      c.className = 'cuerpo' + (f.corto ? ' corto' : '') + (f.modo === 'error' ? ' mal' : '');
      const boton = (n, t) => `<${b} class="redondo" aria-label="${t}"${n === 'ajustes' ? ' data-capa="ajustes"' : n === 'borrar' ? ' data-borrar' : n === 'altavoz' ? ' data-leer' : ''}>${ico(n, 20)}</${fb}>`;
      c.innerHTML = f.corto ? `<div class="desliza"><div class="hueco"></div><p class="autor">${f.autor}</p><p class="resp${f.t.length > 90 ? ' largo' : ''}">${f.t}</p>
          ${f.musica ? `<div class="medios">${boton('previa', 'Anterior')}<${b} class="redondo grande" aria-label="Pausar">${ico('pausa', 24)}</${fb}>${boton('siguiente', 'Siguiente')}</div>` : ''}
          <div class="acciones">${boton('borrar', 'Borrar conversación')}${f.sinLeer ? '' : boton('altavoz', 'Leer respuesta')}${boton('ajustes', 'Ajustes')}</div>
          ${f.historial ? `<div class="burbuja mia"><small>Tú</small>¿Qué se cena en Nochebuena?</div><div class="burbuja"><small>Temporizador en el reloj</small>Listo, diez minutos. Te aviso al terminar.</div>` : ''}</div>`
        : `<div class="dicho"><strong>${f.t}</strong><span>${f.p}</span></div>${f.ajustes ? `<div class="acciones abajo">${boton('ajustes', 'Ajustes')}</div>` : ''}`;
    }
    this.encajar();
    /* Lo que no se ve tampoco se alcanza con el teclado. */
    for (const x of ORDEN) this.lienzos[x].inert = !!this.capa || x !== this.esfera;
    this.el.querySelector('.fijo').inert = !!this.capa; for (const x of ['ajustes', 'mosaico', 'caratula']) this.el.querySelector('.capa.' + x).inert = this.capa !== x;
    const f = this.info(), k = this.esfera, q = s => this.el.querySelector(s);
    this.el.dataset.esfera = k; this.el.dataset.capa = this.capa || ''; this.el.style.setProperty('--ac', COLOR[k].acento);
    q('.nombre textPath').textContent = NOMBRE[k]; q('.colgar').classList.toggle('ver', !!f.colgar);
    this.el.classList.toggle('desplaza', !!f.corto);
    this.colocar();
    const largo = [8, 8, 8]; largo[this.i] = 15; let a = 90 + (largo[0] + largo[1] + largo[2] + 8) / 2;
    this.el.querySelectorAll('.paginas path').forEach((p, j) => { p.setAttribute('d', arco(112.5, a, a - largo[j])); p.classList.toggle('on', j === this.i); a -= largo[j] + 4; });
    const v = f.volumen || (this.volVisible && this.vol / 15); q('.volumen').classList.toggle('ver', !!v); if (v) q('.volumen .lleno').setAttribute('d', arco(110, 38, 38 - 76 * v));
    if (this.volVisible && k !== 'privado' && f.colgar) this.lienzos[k].querySelector('.dicho span').textContent = `Volumen ${this.vol} de 15`;
  }
  colocar() { this.pista.style.transform = `translateX(${-this.i * D}px)`; }
  /* Como «Dicho» en Piezas.kt: baja la letra de 17 a 11 hasta que el texto quepa sin tocar los botones. */
  encajar() {
    for (const k of ORDEN) {
      const d = this.lienzos[k].querySelector('.dicho'); if (!d) continue; const [t, a] = d.children, alto = k === 'gemini' ? 88 : k === 'duet' ? 74 : this.info(k).ajustes ? 46 : 70;
      for (let n = 17; n >= 11; n--) { t.style.fontSize = n + 'px'; if (a) a.style.fontSize = Math.min(13, Math.max(10, n - 3)) + 'px'; if (d.offsetHeight <= alto) break; }
    }
  }
  cuadro(dt, fijo) {
    this.vista = fijo ? this.i : this.vista + (this.i - this.vista) * Math.min(1, dt * 9);
    ORDEN.forEach((k, j) => {
      if (!fijo && Math.abs(j - this.vista) > 1.02) return;
      const f = this.info(k), m = MODO[k === 'privado' && this.leyendo ? 'responde' : f.modo], s = this.lienzos[k]; s.e = s.e || { ...m, t: this.t + j };
      const e = s.e, q = fijo ? 1 : Math.min(1, dt * 5);
      for (const p of ['tension', 'luz', 'blanco', 'trazo']) e[p] += (m[p] - e[p]) * q;
      e.corte = !!m.corte; e.error = !!m.error;
      const voz = m.nivel ? m.nivel * (fijo ? .62 : .32 + .68 * Math.abs(Math.sin(e.t * 2.3) * Math.sin(e.t * 5.1 + 1) + .3 * Math.sin(e.t * 9))) : 0;
      e.nivel += (voz - e.nivel) * (fijo ? 1 : Math.min(1, dt * (voz > e.nivel ? 14 : 6)));
      e.vel = (e.vel ?? m.vel) + (m.vel - (e.vel ?? m.vel)) * q; e.t += dt * e.vel;
      const g = s.g; g.clearRect(0, 0, 240, 240);
      if (k === 'gemini') anillo(g, e, 71, 120, 115); else if (k === 'duet') seda(g, e, 80, 40, 240, .84);
      else if (f.corto) orbitas(g, e, 27, 120, 72, 4); else orbitas(g, e, 47, 120, 95);
    });
  }
  ir(i) { this.leyendo = false; clearInterval(this.cuenta); this.i = Math.max(0, Math.min(2, i)); if (this.vivo) for (const k of ['gemini', 'duet']) this.lado[k] = 'reposo'; this.capa = null; this.pintar(); this.alCambiar(); this.guion(); }
  /* Igual que la app: quedarse 0,7 s en una esfera lateral llama sola. */
  guion() {
    clearTimeout(this.reloj); const k = this.esfera; if (k === 'privado' || this.capa) return;
    const paso = (ms, e, sig) => this.reloj = setTimeout(() => { if (this.esfera !== k || this.capa) return; this.poner(e); sig && sig(); }, ms);
    paso(700, 'buscando', () => paso(1700, 'escucha', () => paso(4200, 'responde', () => paso(5200, 'escucha'))));
  }
  fijar(estado) {
    clearTimeout(this.reloj); clearInterval(this.cuenta); this.leyendo = false; this.capa = null; this.segundos = 30; this.poner(estado);
    if (estado === 'bloqueado') this.cuenta = setInterval(() => { if (this.lado[this.esfera] !== 'bloqueado') return clearInterval(this.cuenta); this.segundos--; this.segundos ? this.pintar() : this.fijar('sigue'); }, 1000);
  }
  colgar() { clearTimeout(this.reloj); this.poner('colgando'); this.reloj = setTimeout(() => this.poner('terminada'), 700); }
  /* Con «Manos libres»: escucha, escribe lo que entiende y contesta. */
  conversar() { this.poner('escucha'); this.reloj = setTimeout(() => { this.poner('dictado'); this.reloj = setTimeout(() => { this.poner('respuesta'); if (AJ.leer) this.leer(); }, 2200); }, 1700); }
  leer() { clearTimeout(this.lt); this.leyendo = true; this.lt = setTimeout(() => this.leyendo = false, 3200); }
  abrir(capa) { clearTimeout(this.reloj); clearInterval(this.cuenta); for (const k of ['gemini', 'duet']) this.lado[k] = 'reposo'; if (capa === 'caratula') { this.centro = 'reposo'; this.i = 1; } this.leyendo = false; if (['escucha', 'dictado', 'piensa'].includes(this.centro)) this.centro = 'reposo'; this.capa = capa || null; this.pintar(); this.alCambiar(); }
  tocar() {
    const k = this.esfera; clearTimeout(this.reloj);
    if (k === 'privado') { this.leyendo = false; return this.conversar(); }
    const e = this.lado[k];
    if (e === 'responde' || e === 'volumen' || e === 'pausa') this.poner('escucha'); else if (e === 'escucha') this.poner('pausa');
    else if (['reposo', 'terminada', 'error', 'sigue'].includes(e)) { this.poner('buscando'); this.reloj = setTimeout(() => this.poner('escucha'), 1600); }
  }
  girar(d) {
    if (this.capa || (this.esfera === 'privado' && this.centro !== 'musica')) return;
    this.vol = Math.max(0, Math.min(15, this.vol + d)); this.volVisible = true; this.pintar();
    clearTimeout(this.vt); this.vt = setTimeout(() => { this.volVisible = false; this.pintar(); }, 1200);
  }
  /* La corona sube el volumen en las laterales y con música; en Privado y en los ajustes recorre el texto. */
  corona(d) { const l = this.capa === 'ajustes' ? this.el.querySelector('.lista') : !this.capa && this.esfera === 'privado' && this.centro !== 'musica' ? this.el.querySelector('.desliza') : null; l ? l.scrollBy({ top: -d * 46, behavior: 'smooth' }) : this.girar(d); }
  eventos() {
    let x0 = null, y0 = 0, dx = 0, movio = false, borde = false; const el = this.el;
    el.addEventListener('pointerdown', ev => { movio = false; if (this.capa || ev.target.closest('.cerrar,.colgar')) return; x0 = ev.clientX; y0 = ev.clientY; dx = 0; movio = false; borde = (ev.clientX - el.getBoundingClientRect().left) / this.k < 35; });
    window.addEventListener('pointermove', ev => { if (x0 === null) return; dx = (ev.clientX - x0) / this.k; if (Math.abs(dx) > 8 && Math.abs(dx) > Math.abs(ev.clientY - y0) / this.k) { movio = true; this.pista.classList.add('arrastra'); this.pista.style.transform = `translateX(${-this.i * D + dx * ((this.i === 0 && dx > 0) || (this.i === 2 && dx < 0) ? .3 : 1)}px)`; } });
    window.addEventListener('pointerup', () => { if (x0 === null) return; x0 = null; this.pista.classList.remove('arrastra'); if (movio) { if (Math.abs(dx) > 45) { if (dx > 0 && (this.i === 0 || borde)) return this.abrir('caratula'); this.ir(this.i - Math.sign(dx)); } else this.colocar(); } });
    window.addEventListener('pointercancel', () => { if (x0 === null) return; x0 = null; movio = false; this.pista.classList.remove('arrastra'); this.colocar(); });
    el.addEventListener('click', ev => {
      if (movio) { movio = false; return; }
      const q = s => ev.target.closest(s);
      if (q('.capsula')) { this.i = ORDEN.indexOf(q('.capsula').dataset.abrir); return this.ir(this.i); }
      if (q('[data-capa]') && q('[data-capa]') !== el) return this.abrir(q('[data-capa]').dataset.capa);
      if (q('.cerrar')) return this.abrir('caratula');
      if (q('.colgar')) return this.colgar();
      if (q('[data-aj]')) return this.ajuste(q('[data-aj]').dataset.aj);
      if (q('[data-leer]')) return this.leer();
      if (q('[data-borrar]')) { this.leyendo = false; return this.poner('reposo'); }
      if (q('.redondo') || q('.fila') || q('.desl') || this.capa) return;
      this.tocar();
    });
    const cor = el.parentElement.querySelector('.corona'); if (cor) { cor.addEventListener('wheel', ev => { ev.preventDefault(); this.corona(ev.deltaY < 0 ? 1 : -1); }, { passive: false }); cor.addEventListener('click', ev => { const r = cor.getBoundingClientRect(); this.corona(ev.clientY < r.top + r.height / 2 ? 1 : -1); }); }
    el.addEventListener('keydown', ev => { if (ev.key === 'ArrowLeft') this.ir(this.i - 1); else if (ev.key === 'ArrowRight') this.ir(this.i + 1); });
  }
}

const $ = s => document.querySelector(s), quieto = matchMedia('(prefers-reduced-motion:reduce)').matches;
const ESTADOS = {
  lado: [['reposo', 'En espera', 'Al quedarte en la esfera, la llamada empieza sola en menos de un segundo. Aquí también.'], ['buscando', 'Llamando', 'El dibujo se va trazando mientras se enlaza con el teléfono. Puedes colgar desde el primer momento.'], ['activando', 'Activando el puente', 'Pasa si el teléfono se acaba de reiniciar. Lo hace solo, si ya vinculaste la app.'], ['bloqueado', 'Teléfono bloqueado', 'Pide desbloquearlo y cuenta los segundos que va a esperar.'], ['escucha', 'Te escucha', 'Los hilos se abren con tu voz, en el color de la esfera.'], ['responde', 'Responde', 'Los hilos se vuelven blancos y se agitan con la voz del asistente. Un toque lo interrumpe.'], ['pausa', 'En pausa', 'El micrófono está cerrado y todos los hilos se juntan en uno solo.'], ['reconectando', 'Reconectando', 'El hilo se corta en tramos. La llamada sigue abierta.'], ['volumen', 'Volumen', 'Un arco junto a la corona muestra el nivel mientras la giras.'], ['terminada', 'Terminada', 'Colgar te deja en la esfera, lista para otra llamada.'], ['error', 'Sin conexión', 'El dibujo se pone coral y el texto dice cómo resolverlo.']],
  privado: [['reposo', 'En espera', 'Es la esfera con la que se abre la app. Toca para hablar. Los ajustes están abajo.'], ['escucha', 'Te escucha', 'Las barras del centro siguen tu voz.'], ['dictado', 'Dictando', 'Lo que entiende aparece mientras hablas. La demostración usa «Manos libres»; de fábrica viene «Gboard», que abre el dictado del teclado.'], ['piensa', 'Pensando', 'Se ve tu pregunta mientras llega la respuesta.'], ['respuesta', 'Respuesta corta', 'Debajo quedan borrar, leer en voz alta y ajustes.'], ['larga', 'Respuesta larga', 'Se lee completa: desliza hacia arriba o usa la corona. Más abajo está la conversación anterior.'], ['musica', 'Música', 'Controla las playlists de Poweramp que suenan en el teléfono.'], ['error', 'Sin internet', 'Dice qué pasó y qué puedes hacer mientras tanto. Un toque vuelve a escucharte.']],
};
const CAPAS = { ajustes: ['Ajustes', 'Se abren desde Privado. Pruébalos: también cambian en el teléfono de abajo.'], mosaico: ['Mosaico', 'Para tener los tres asistentes a un toque sin abrir la app.'], caratula: ['La app se cerró', 'La ✕ cuelga, suelta el micrófono y te devuelve a la carátula de tu reloj. Toca el icono para volver.'] };
const DE_TEL = { listo: 'Listo', sinvincular: 'Sin vincular', sinpuente: 'Puente apagado', lejos: 'Reloj lejos' };
const DICE = { listo: 'Reloj, teléfono y asistentes están unidos: ya puedes hablar desde el reloj.', sinvincular: 'Así se ve recién instalada. Toca «Cómo vincularla» para ver los pasos, que se hacen una vez con la computadora.', sinpuente: 'Toca «Activar el puente» y mira cómo se une el hilo.', activando: 'La app está activando el puente.', lejos: 'El reloj está fuera de alcance. Lo que cambies se guarda y le llega cuando vuelve.', comprobando: 'La app está buscando el reloj.' };
const chico = () => innerWidth < 860;
const medida = () => chico() ? Math.min(1.42, (document.documentElement.clientWidth - 90) / 259) : 1.78;
let k = medida();
$('#caja').style.setProperty('--k', k);
const reloj = new Reloj($('#reloj'), { vivo: true, k, alCambiar: panel });
function panel() {
  if (typeof reloj === 'undefined') return;
  const e = reloj.esfera, c = CAPAS[reloj.capa]; document.body.dataset.e = e;
  const lista = ESTADOS[e === 'privado' ? 'privado' : 'lado'], act = { sigue: 'bloqueado', colgando: 'terminada' }[reloj.lado[e]] || (e === 'privado' ? reloj.centro : reloj.lado[e]), f = lista.find(x => x[0] === act) || lista[0];
  const foco = document.activeElement?.closest?.('.mandos') && document.activeElement.dataset.b;
  $('#tit').textContent = c ? c[0] : `${NOMBRE[e]}: ${f[1].toLowerCase()}`; $('#des').textContent = c ? c[1] : f[2];
  $('#esferas').innerHTML = ORDEN.map((x, i) => `<button type="button" data-b="i:${i}" aria-pressed="${!c && x === e}">${NOMBRE[x]}</button>`).join('');
  $('#estados').innerHTML = lista.map(x => `<button type="button" data-b="e:${x[0]}" aria-pressed="${!c && x[0] === act}">${x[1]}</button>`).join('') + ['ajustes', 'mosaico'].map(x => `<button type="button" data-b="c:${x}" aria-pressed="${reloj.capa === x}">${CAPAS[x][0]}</button>`).join('');
  if (foco) $(`.mandos [data-b="${foco}"]`)?.focus({ preventScroll: true });
}
$('.mandos').addEventListener('click', ev => { const b = ev.target.closest('[data-b]'); if (!b) return; b.focus(); const [q, x] = b.dataset.b.split(':'); q === 'c' ? reloj.abrir(x) : q === 'i' ? reloj.ir(+x) : reloj.fijar(x); });
let real = false;
const escalar = v => { reloj.k = v; $('#caja').style.setProperty('--k', v); $('#reloj').style.setProperty('--k', v); };
$('#real').addEventListener('click', ev => { real = !real; ev.target.setAttribute('aria-pressed', real); escalar(real ? 137 / 233 : k); ev.target.textContent = real ? 'Volver a verlo grande' : 'Ver en tamaño real'; });
addEventListener('resize', () => { k = medida(); if (!real) escalar(k); });
panel();
const suerte = () => { const f = document.activeElement?.dataset?.s; $('#suerte').innerHTML = Object.entries(DE_TEL).map(([x, t]) => `<button type="button" data-s="${x}" aria-pressed="${movil.est === x}">${t}</button>`).join(''); $('#dest').textContent = DICE[movil.est]; if (f) $(`#suerte [data-s="${f}"]`).focus({ preventScroll: true }); };
const movil = new Telefono($('#movil'), { alCambiar: () => suerte() });
suerte(); $('#suerte').addEventListener('click', ev => { const b = ev.target.closest('button'); if (b) { b.focus(); movil.poner(b.dataset.s); } });
/* Solo se anima lo que está a la vista. */
const ve = new Map([[$('#reloj'), true], [$('#movil'), false]]), ojo = new IntersectionObserver(l => l.forEach(x => ve.set(x.target, x.isIntersecting))); ve.forEach((_, n) => ojo.observe(n));
let antes = 0; const bucle = ahora => { const dt = Math.min(.05, (ahora - antes) / 1000); antes = ahora; if (ve.get($('#reloj'))) reloj.cuadro(dt); if (ve.get($('#movil'))) movil.cuadro(dt); requestAnimationFrame(bucle); };
if (quieto) setInterval(() => { reloj.cuadro(0, true); movil.cuadro(0); }, 300); else requestAnimationFrame(bucle);

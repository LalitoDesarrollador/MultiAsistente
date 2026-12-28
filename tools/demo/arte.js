/* Hilos: las tres esferas de hoy, con las mismas fórmulas de tools/OrbitaArt.java, pero dibujadas en vivo.
   Todo son curvas de línea fina: se puede hacer igual en un Canvas de Compose. Espacio de dibujo: 240 x 240. */
const TAU = Math.PI * 2;
const COLOR = {
  gemini:  { a: '#75edcd', b: '#f0fbff', c: '#657bff', acento: '#91f4dc', velo: ['59,117,237,205', '119,56,71,250'] },
  privado: { a: '#b7eb73', b: '#f6ffe9', c: '#3cadf7', acento: '#b7eb73' },
  duet:    { a: '#ffbc78', b: '#fff6ef', c: '#ef8fa4', acento: '#ffc491' },
};
function brillo(g, x, y, r, rgb, al) {
  const d = g.createRadialGradient(x, y, 0, x, y, r);
  d.addColorStop(0, `rgba(${rgb},${al})`); d.addColorStop(1, `rgba(${rgb},0)`);
  g.fillStyle = d; g.fillRect(x - r, y - r, 2 * r, 2 * r);
}
/* e: { t, nivel 0..1, tension 0..1 (1 = hilos sueltos, 0 = una sola línea), luz 0..1, blanco 0..1, trazo 0..1, corte bool, error bool } */
function degradado(g, k, e, x0, y0, x1, y1) {
  const c = COLOR[k], d = g.createLinearGradient(x0, y0, x1, y1);
  if (e.error) { d.addColorStop(0, '#ff9a8c'); d.addColorStop(.5, '#ffd9d3'); d.addColorStop(1, '#ff7d6b'); return d; }
  const m = Math.max(.02, .47 - .42 * e.blanco), n = Math.min(.98, .47 + .42 * e.blanco);
  d.addColorStop(0, c.a); d.addColorStop(m, c.b); d.addColorStop(n, c.b); d.addColorStop(1, c.c); return d;
}
function anillo(g, e, R = 69, cx = 120, cy = 120, N = 32) {
  const s = R / 69, giro = e.t * .18;
  if (e.luz > .05 && !e.error) {
    brillo(g, cx + 43 * s, cy - 20 * s, 96 * s, '56,71,250', .42 * e.luz);
    brillo(g, cx, cy + 20 * s, 104 * s, '117,237,205', .16 * e.luz);
  }
  g.strokeStyle = degradado(g, 'gemini', e, cx - 80 * s, cy - 46 * s, cx + 80 * s, cy + 41 * s);
  const amp = (9 + 16 * e.nivel) * e.tension, onda = (5 + 4 * e.nivel) * (.25 + .75 * e.tension);
  const ini = e.trazo < 1 ? e.t * 1.7 : 0, fin = ini + TAU * Math.max(.04, e.trazo);
  g.lineWidth = .62; g.setLineDash(e.corte ? [5, 7] : []); g.lineDashOffset = -e.t * 14;
  for (let n = 0; n <= N; n++) {
    const h = n / N; g.globalAlpha = (.13 + .5 * Math.pow(h, 5)) * (.35 + .65 * e.luz);
    g.beginPath();
    for (let j = 0; j <= 132; j++) {
      const a = ini + (fin - ini) * j / 132;
      const r = s * (69 + (h - .5) * (amp + amp * Math.sin(a * 3 + .3 + giro * 2.2)) + onda * Math.cos(a * 2 + n / 32 - giro * 3) + e.nivel * 2.2 * Math.sin(a * 7 + e.t * 5 + h * 2));
      const x = cx + r * Math.cos(a), y = cy + r * Math.sin(a); j ? g.lineTo(x, y) : g.moveTo(x, y);
    }
    g.stroke();
  }
  g.setLineDash([]); g.globalAlpha = 1;
  if (e.luz > .05 && !e.error) {
    const p = giro * 2.2 + 3.95, q = giro * 2.2 + .78;
    brillo(g, cx + 69 * s * Math.cos(p), cy + 69 * s * Math.sin(p), 24 * s, '117,237,205', .55 * e.luz);
    brillo(g, cx + 66 * s * Math.cos(q), cy + 66 * s * Math.sin(q), 22 * s, '137,107,255', .5 * e.luz);
  }
}
function seda(g, e, cy = 121, N = 44, W = 240, esc = 1) {
  if (e.luz > .05 && !e.error) {
    brillo(g, W * .17, cy - 3, 110 * esc, '255,194,131', .2 * e.luz);
    brillo(g, W * .9, cy - 17, 115 * esc, '181,71,95', .4 * e.luz);
  }
  g.strokeStyle = degradado(g, 'duet', e, W * .1, 0, W * .9, 0);
  g.lineWidth = .74; g.setLineDash(e.corte ? [6, 8] : []); g.lineDashOffset = -e.t * 16;
  const v = e.t * .55, ab = e.tension * (1 + .75 * e.nivel), on = .2 + .8 * e.tension, hasta = Math.round(120 * Math.max(.03, e.trazo));
  for (let n = 0; n <= N; n++) {
    const h = n / N; g.globalAlpha = (.12 + .7 * h * h) * (.35 + .65 * e.luz);
    g.beginPath();
    for (let j = 0; j <= hasta; j++) {
      const t = j / 120;
      const y = cy + esc * ((h - .5) * (42 + 35 * Math.sin(6 * t + 2 + v * .7)) * ab + on * (20 * Math.sin(t * 7 + 3 * h * e.tension - 1.3 + v) + 10 * Math.sin(t * 11 - h * 2 * e.tension - v * .8)) + e.nivel * 5 * Math.sin(t * 24 - e.t * 6) * Math.sin(Math.PI * t));
      j ? g.lineTo(t * W, y) : g.moveTo(0, y);
    }
    g.stroke();
  }
  g.setLineDash([]); g.globalAlpha = 1;
}
function orbitas(g, e, R = 62, cx = 120, cy = 120, N = 7) {
  if (e.luz > .05 && !e.error) brillo(g, cx, cy, R * 1.25, '183,235,115', .3 * e.luz);
  g.strokeStyle = degradado(g, 'privado', e, cx - R, cy - R * .5, cx + R, cy + R * .6);
  g.lineWidth = .8; g.setLineDash(e.corte ? [5, 7] : []); g.lineDashOffset = -e.t * 14;
  const paso = e.t * (e.trazo < 1 ? 1.5 : .32);
  for (let i = 0; i < 3; i++) {
    const inc = .45 + i * TAU / 6 + paso, ci = Math.cos(inc), si = Math.sin(inc);
    for (let n = 0; n <= N; n++) {
      const h = n / N; g.globalAlpha = (.2 + .75 * h * h) * (.35 + .65 * e.luz);
      const ex = R * .97, ey = R * (.43 - (1 - h) * .1 * e.tension * (1 + e.nivel)), lim = TAU * Math.max(.05, e.trazo), a0 = e.trazo < 1 ? e.t * 3 + i * 2 : 0;
      g.beginPath();
      for (let j = 0; j <= 72; j++) {
        const a = a0 + lim * j / 72, x = ex * Math.cos(a + (1 - h) * .16 * e.tension), y = (ey + e.nivel * 3 * Math.sin(a * 5 + e.t * 6)) * Math.sin(a);
        const X = cx + x * ci - y * si, Y = cy + x * si + y * ci; j ? g.lineTo(X, Y) : g.moveTo(X, Y);
      }
      g.stroke();
    }
  }
  g.setLineDash([]); g.globalAlpha = 1;
  g.fillStyle = '#071017'; g.beginPath(); g.arc(cx, cy, R * .4, 0, TAU); g.fill();
  g.strokeStyle = e.error ? '#ffb3a7' : '#fff'; g.lineWidth = R * .058; g.lineCap = 'round'; g.globalAlpha = .45 + .55 * e.luz;
  for (let i = 0; i < 5; i++) {
    const x = cx + (i - 2) * R * .108, alto = R * (.07 + e.tension * (2 - Math.abs(i - 2)) * .06 + .17 * e.nivel * Math.abs(Math.sin(e.t * 7 + i * 1.3)));
    g.beginPath(); g.moveTo(x, cy - alto); g.lineTo(x, cy + alto); g.stroke();
  }
  g.lineCap = 'butt'; g.globalAlpha = 1;
}
/* Modos: la forma dice el estado antes que el texto. */
const MODO = {
  reposo:      { tension: .75, luz: .55, blanco: 0,   trazo: 1,   nivel: 0,   vel: .5 },
  conectando:  { tension: .8,  luz: .7,  blanco: 0,   trazo: .42, nivel: 0,   vel: 1.2 },
  espera:      { tension: .25, luz: .55, blanco: 0,   trazo: .7,  nivel: 0,   vel: .5 },
  escucha:     { tension: 1,   luz: 1,   blanco: 0,   trazo: 1,   nivel: .55, vel: 1 },
  piensa:      { tension: .6,  luz: .8,  blanco: .25, trazo: .8,  nivel: .08, vel: 1.8 },
  responde:    { tension: 1,   luz: 1,   blanco: .8,  trazo: 1,   nivel: .85, vel: 1.25 },
  pausa:       { tension: .04, luz: .28, blanco: 0,   trazo: 1,   nivel: 0,   vel: .12 },
  reconectando:{ tension: .5,  luz: .6,  blanco: 0,   trazo: 1,   nivel: 0,   vel: .8, corte: true },
  error:       { tension: .3,  luz: .4,  blanco: 0,   trazo: 1,   nivel: 0,   vel: 0, error: true },
};

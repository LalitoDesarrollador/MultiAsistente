"""Crea las imágenes del README a partir de docs/demo/index.html. Uso: python tools/demo/imagenes.py (necesita Playwright, Pillow)."""
import io
from pathlib import Path
from PIL import Image
from playwright.sync_api import sync_playwright
RAIZ = Path(__file__).resolve().parent.parent.parent; SAL = RAIZ / 'docs/demo'
ESCENA = '''body>header,body>footer,.mandos,.guia,.t,.botones,#dest,.trucos{display:none!important}
body{background:#dee7d6!important;display:grid;place-items:center;height:100vh;overflow:hidden}body>main{display:flex;gap:70px;align-items:center}
body>main>section,body>main .ancho,.mesa,.tel{padding:0!important;margin:0!important;border:0!important;width:auto!important;display:block!important}.sitio{display:block!important}'''
# Segundo en que empieza cada momento: esfera y estado.
GUION = [(0, 1, 'reposo'), (1.4, 1, 'escucha'), (2.8, 1, 'dictado'), (4.6, 1, 'respuesta'), (7.4, 0, 'reposo'), (8.2, 0, 'buscando'), (9.4, 0, 'escucha'), (11.2, 0, 'responde'), (13.4, 2, 'reposo'), (14.2, 2, 'buscando'), (15.2, 2, 'escucha'), (16.8, 2, 'responde')]
FIN, CPS = 18.8, 10
with sync_playwright() as p:
    b = p.chromium.launch(); g = b.new_page(viewport={'width': 900, 'height': 860}, reduced_motion='reduce'); g.goto((SAL / 'index.html').as_uri())
    g.wait_for_function('document.fonts.status === "loaded"'); g.add_style_tag(content=ESCENA)
    # Se quitan los relojes de la página: aquí el tiempo avanza cuadro a cuadro.
    g.evaluate('for (let i = setInterval(() => {}, 9e9); i > 0; i--) clearInterval(i); reloj.k = 1.5; for (const s of ["#caja", "#reloj"]) $(s).style.setProperty("--k", 1.5)')
    toma = lambda: Image.open(io.BytesIO(g.screenshot())).convert('RGB')
    cuadros, paso = [], 0
    for n in range(int(FIN * CPS)):
        while paso < len(GUION) and n / CPS >= GUION[paso][0]:
            g.evaluate('([i, e]) => { reloj.i = i; reloj.poner(e); }', list(GUION[paso][1:])); paso += 1
        g.evaluate('dt => { reloj.vista = reloj.i; reloj.cuadro(dt); movil.cuadro(dt); }', 1 / CPS); cuadros.append(toma().resize((720, 688), Image.LANCZOS))
    cuadros[0].save(SAL / 'demo.webp', save_all=True, append_images=cuadros[1:], duration=1000 // CPS, loop=0, quality=72, method=4)
    lado = []
    for s in ('inicio', 'privado', 'casa', 'registro'):
        g.evaluate('s => { movil.hacer("ir:" + s); movil.cuadro(0); document.activeElement.blur(); }', s); lado.append(Image.open(io.BytesIO(g.locator('#movil').screenshot())).convert('RGB').resize((300, 650), Image.LANCZOS))
    hoja = Image.new('RGB', (4 * 300 + 5 * 24, 698), '#dee7d6')
    for i, x in enumerate(lado): hoja.paste(x, (24 + i * 324, 24))
    hoja.save(SAL / 'telefono.webp', quality=84, method=6); b.close()
for f in ('demo.webp', 'telefono.webp'): print(f, round((SAL / f).stat().st_size / 1e6, 2), 'MB')

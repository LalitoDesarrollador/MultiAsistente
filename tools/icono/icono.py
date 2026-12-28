"""Dibuja el icono de la app. Uso: python tools/icono/icono.py (necesita Playwright y Pillow)."""
import base64, io
from pathlib import Path
from PIL import Image
from playwright.sync_api import sync_playwright
AQUI = Path(__file__).resolve().parent; RES = AQUI.parent.parent / 'core/src/main/res/drawable-nodpi'
CAPAS = {'icono_fondo': dict(capa='fondo', lado=432), 'icono_frente': dict(capa='frente', lado=432), 'icono_mono': dict(capa='mono', lado=432, hilos=5, grueso=.9)}
with sync_playwright() as p:
    b = p.chromium.launch(); g = b.new_page(); g.goto((AQUI / 'icono.html').as_uri()); RES.mkdir(parents=True, exist_ok=True)
    for nombre, o in CAPAS.items():
        Image.open(io.BytesIO(base64.b64decode(g.evaluate('o => pinta(o)', o).split(',')[1]))).save(RES / f'{nombre}.webp', lossless=True, method=6)
    b.close()
# El de los avisos va sin el margen que recorta el lanzador.
mono = Image.open(RES / 'icono_mono.webp').convert('RGBA'); margen = mono.width * 23 // 100
mono.crop((margen, margen, mono.width - margen, mono.height - margen)).resize((96, 96), Image.LANCZOS).save(RES / 'icono_aviso.webp', lossless=True, method=6)

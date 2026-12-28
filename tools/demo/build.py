"""Crea docs/demo/index.html, la demostración de la app en un solo archivo. Uso: python tools/demo/build.py"""
import base64, re
from pathlib import Path
AQUI = Path(__file__).resolve().parent; RAIZ = AQUI.parent.parent
lee = lambda *n: '\n'.join((AQUI / x).read_text(encoding='utf-8') for x in n)
letra = base64.b64encode((RAIZ / 'core/src/main/res/font/roboto_flex.ttf').read_bytes()).decode()
css = f'@font-face{{font-family:"Roboto Flex P";src:url(data:font/ttf;base64,{letra}) format("truetype");font-weight:100 1000;font-stretch:25% 151%}}\n' + lee('pagina.css', 'reloj.css', 'telefono.css')
t = lee('pagina.html').replace('{{CSS}}', css).replace('{{JS}}', lee('arte.js', 'iconos.js', 'ajustes.js', 'reloj.js', 'telefono.js', 'pagina.js'))
assert not re.search(r'\{\{[A-Z]+\}\}', t)
s = RAIZ / 'docs/demo/index.html'; s.parent.mkdir(exist_ok=True); s.write_text(t, encoding='utf-8', newline='\n')
print(f'{s.relative_to(RAIZ)}: {s.stat().st_size / 1e6:.2f} MB')

#!/usr/bin/python3
"""Turns TECHNICAL.md into docs/technical.html. Needs Markdown."""
import os, re
import markdown
os.chdir(os.path.dirname(os.path.abspath(__file__)))
REPO = 'https://github.com/tylerdurden4285/TappyTV'
text = open('TECHNICAL.md', encoding='utf-8').read().replace('[README](README.md)', '[start page](./)')
text = re.sub(r'\]\((LICENSE|licenses/[^)]+)\)', rf']({REPO}/blob/main/\1)', text).replace('](docs/', '](')
html = markdown.markdown(text, extensions=['tables', 'toc', 'sane_lists', 'md_in_html'])
size = {'png': (1280, 687), 'jpg': (1280, 720)}
def picture(m):
    alt, src = m.group(1), m.group(2)
    w, h = size[src.rsplit('.', 1)[1]]
    return f'<figure><a class="zoom" href="{src}"><img class="shot" src="{src}" width="{w}" height="{h}" loading="lazy" alt="{alt}"></a><figcaption>Demo channels</figcaption></figure>'
html, n = re.subn(r'<p><img alt="([^"]*)" src="([^"]*)" ?/?><br ?/?>\s*<sub>Demo channels</sub></p>', picture, html)
assert n == text.count('<sub>Demo channels</sub>')
html = html.replace('<table>', '<div class="wide"><table>').replace('</table>', '</table></div>')
page = open('technical-frame.html', encoding='utf-8').read()
open('docs/technical.html', 'w', encoding='utf-8').write(page.replace('<!-- guide -->', html))

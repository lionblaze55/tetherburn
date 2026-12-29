// Draws the digits and side decals pods wear into core/src/main/resources/decals.gz, which
// gfx/Decals.kt colours in. Only needed after changing a font or a decal. Needs Node and Playwright:
//   node tools/make-decals.js "DelaGothicOne.ttf" "BarlowCondensed-ExtraBold.ttf"
//
// The file holds, one byte per pixel: 4 fonts x 10 digits (112 x 128, outline then fill), then the
// decals in the order Look.DECAL lists them (128 x 128, whole shape then fill). Before the pictures come the
// 40 digit widths as floats.
const { chromium } = require('playwright');
const fs = require('fs');
const zlib = require('zlib');

const draw = () => {
  const FONTS = ['900 88px "Dela"', '900 88px "DejaVu Serif"', 'italic 900 92px "Barlow"', '900 80px "DejaVu Sans Mono"'];
  const DECALS = ['star', 'bolt', 'flame', 'wing', 'eye', 'sun', 'claw', 'crown', 'diamond', 'spiral', 'skull', 'heart'];
  const TAU = Math.PI * 2, out = [], widths = [];
  const canvas = (w, h) => { const c = document.createElement('canvas'); c.width = w; c.height = h; const g = c.getContext('2d'); g.lineJoin = 'round'; return g; };
  const keep = (g, channel) => { const d = g.getImageData(0, 0, g.canvas.width, g.canvas.height).data; for (let i = 0; i < d.length; i += 4) out.push(channel < 0 ? d[i + 3] : d[i + channel] * d[i + 3] / 255 | 0); };
  for (const font of FONTS) for (let n = 0; n < 10; n++) {
    for (const outline of [true, false]) {
      const g = canvas(112, 128); g.font = font; g.textAlign = 'center'; g.textBaseline = 'middle'; g.lineWidth = 14;
      if (outline) { widths.push(g.measureText(n).width); g.strokeText(n, 56, 68); } else g.fillText(n, 56, 68);
      keep(g, -1);
    }
  }
  const shape = (g, kind, r) => {
    const star = (n, inner) => { for (let i = 0; i < n * 2; i++) { const a = i / (n * 2) * TAU - Math.PI / 2, q = i % 2 ? inner : r; g.lineTo(Math.cos(a) * q, Math.sin(a) * q); } g.closePath(); };
    const poly = (...p) => { for (let i = 0; i < p.length; i += 2) i ? g.lineTo(p[i] * r, p[i + 1] * r) : g.moveTo(p[i] * r, p[i + 1] * r); g.closePath(); };
    const curves = (x, y, ...c) => { g.moveTo(x * r, y * r); for (let i = 0; i < c.length; i += 6) g.bezierCurveTo(...c.slice(i, i + 6).map(v => v * r)); };
    const line = w => { g.lineWidth = w; g.strokeStyle = '#f00'; g.stroke(); };
    const dots = f => { g.fill(); g.stroke(); g.beginPath(); g.fillStyle = '#0f0'; f(); };
    switch (kind) {
      case 'star': star(5, r * .42); break;
      case 'sun': star(12, r * .62); break;
      case 'bolt': poly(.2, -1, -.5, .1, 0, .1, -.25, 1, .55, -.15, .05, -.15); break;
      case 'flame': curves(0, 1, -1, .5, -.4, -.2, -.1, -1, 0, -.3, .5, -.5, .25, -.9, 1, -.1, .8, .6, 0, 1); break;
      case 'wing': for (const s of [-1, 1]) poly(0, 0, s, -.7, s * .8, -.2, s * .95, -.1, s * .6, .25, s * .7, .3, s * .3, .5); break;
      case 'eye': g.moveTo(-r, 0); g.quadraticCurveTo(0, -r * 1.1, r, 0); g.quadraticCurveTo(0, r * 1.1, -r, 0); g.closePath(); dots(() => g.arc(0, 0, r * .36, 0, TAU)); break;
      case 'claw': for (let i = -1; i <= 1; i++) { g.moveTo(i * r * .45 - r * .2, -r); g.quadraticCurveTo(i * r * .45 + r * .3, 0, i * r * .45 - r * .1, r); } return line(13);
      case 'crown': poly(-1, .6, -1, -.4, -.5, .05, 0, -.7, .5, .05, 1, -.4, 1, .6); break;
      case 'diamond': poly(0, -1, .7, 0, 0, 1, -.7, 0); break;
      case 'spiral': for (let i = 0; i <= 60; i++) { const a = i * .3, q = r * i / 60; i ? g.lineTo(Math.cos(a) * q, Math.sin(a) * q) : g.moveTo(0, 0); } return line(11);
      case 'skull': g.arc(0, -r * .15, r * .75, 0, TAU); g.rect(-r * .45, r * .3, r * .9, r * .55); dots(() => { g.arc(-r * .3, -r * .15, r * .2, 0, TAU); g.arc(r * .3, -r * .15, r * .2, 0, TAU); }); break;
      case 'heart': curves(0, .9, -1.3, 0, -.6, -1.1, 0, -.35, .6, -1.1, 1.3, 0, 0, .9); break;
    }
    g.stroke(); g.fill();
  };
  for (const kind of DECALS) {
    const g = canvas(128, 128); g.translate(64, 64); g.fillStyle = '#f00'; g.strokeStyle = '#0f0'; g.lineWidth = 7; g.beginPath(); shape(g, kind, 50);
    keep(g, -1); keep(g, 0);
  }
  return { widths, out };
};

(async () => {
  const [dela, barlow] = process.argv.slice(2).map(f => fs.readFileSync(f).toString('base64'));
  const browser = await chromium.launch(), page = await browser.newPage();
  await page.setContent(`<style>@font-face{font-family:Dela;font-weight:900;src:url(data:font/ttf;base64,${dela})}@font-face{font-family:Barlow;font-weight:900;src:url(data:font/ttf;base64,${barlow})}</style><b style="font:900 9px Dela">1</b><b style="font:900 9px Barlow">1</b>`);
  await page.evaluate(() => document.fonts.ready);
  const { widths, out } = await page.evaluate(draw);
  const head = Buffer.alloc(widths.length * 4); widths.forEach((w, i) => head.writeFloatBE(w, i * 4));
  fs.writeFileSync(__dirname + '/../core/src/main/resources/decals.gz', zlib.gzipSync(Buffer.concat([head, Buffer.from(out)]), { level: 9 }));
  await browser.close();
})();

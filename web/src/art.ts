import { logoPath } from './glyphs'

type Rgb = [number, number, number]
const rgb = (hex: string): Rgb => [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16)) as Rgb
const css = ([r, g, b]: Rgb, a = 1) => `rgba(${Math.round(r)},${Math.round(g)},${Math.round(b)},${a})`
const lerp = (a: Rgb, b: Rgb, t: number) => a.map((v, i) => v + (b[i] - v) * t) as Rgb
const white: Rgb = [255, 255, 255]
const black: Rgb = [0, 0, 0]
const night = rgb('#100D24')
export const accents = ['#FF594B', '#6689FF', '#EC4D91', '#47CDC4', '#FFA74F', '#A988FF'].map(rgb)
export const accentPair = (i: number) => `linear-gradient(135deg, ${css(accents[i])}, ${css(lerp(accents[i], black, 0.35))})`

type Pen = CanvasRenderingContext2D
function shade(g: CanvasGradient, colors: string[]) { colors.forEach((c, i) => g.addColorStop(i / (colors.length - 1), c)); return g }
function canvas(side: number): [HTMLCanvasElement, Pen] {
  const el = document.createElement('canvas')
  el.width = el.height = side
  return [el, el.getContext('2d', { willReadFrequently: side < 100 })!]
}
const circle = (p: Pen, x: number, y: number, r: number) => { p.beginPath(); p.arc(x, y, r, 0, 7) }

/** Gotowe grafiki dla utworów bez okładki. Te same wzory co w Artwork.kt, na kwadracie o boku w. */
function paint(p: Pen, w: number, index: number) {
  const c = accents[index % 6]
  const fill = (style: string | CanvasGradient) => { p.fillStyle = style; p.fillRect(0, 0, w, w) }
  switch (Math.floor(index / 6) % 4) {
    case 0:
      fill(shade(p.createLinearGradient(0, 0, 0, w), [css(lerp(night, c, 0.54)), css(c), '#FFDB93', css(night)]))
      p.fillStyle = '#FFF1C0'
      circle(p, w * 0.61, w * 0.43, w * 0.22)
      p.fill()
      for (let i = 0; i < 7; i++) {
        p.beginPath()
        p.moveTo(0, w)
        for (let j = 0; j <= 160; j++) {
          const x = j / 160
          p.lineTo(x * w, (0.49 + 0.078 * i + 0.065 * Math.sin(6 * x + i + index) + 0.03 * Math.cos(17 * x + i) + 0.009 * Math.sin(73 * x + i) + 0.004 * Math.cos(177 * x)) * w)
        }
        p.lineTo(w, w)
        p.fillStyle = css(lerp(c, night, 0.28 + i * 0.12))
        p.fill()
      }
      break
    case 1:
      fill(shade(p.createRadialGradient(0.3 * w, 0.2 * w, 0, 0.3 * w, 0.2 * w, w), [css(c), css(night)]))
      p.lineWidth = w * 0.003
      for (let i = 0; i < 62; i++) {
        p.beginPath()
        p.save()
        p.translate(w / 2, w / 2)
        p.rotate(((i * 2.7 + index * 11) * Math.PI) / 180)
        p.ellipse(0, -0.14 * w, 0.42 * w, 0.18 * w, 0, 0, 7)
        p.restore()
        p.strokeStyle = css(lerp(white, c, i / 62), 0.78)
        p.stroke()
      }
      break
    case 3:
      fill(shade(p.createLinearGradient(0, 0, w, w), [css(lerp(c, night, 0.55)), css(night)]))
      p.lineWidth = w * 0.017
      p.lineCap = 'round'
      for (let i = 0; i < 15; i++) {
        p.beginPath()
        for (let j = 0; j <= 80; j++) {
          const x = j / 80
          p.lineTo(x * w, (0.14 + 0.052 * i + 0.075 * Math.sin(5.2 * x + i * 0.34 + index) * (1 - 0.03 * i)) * w)
        }
        p.strokeStyle = css(lerp(white, c, i / 15), 0.92 - 0.05 * i)
        p.stroke()
      }
      break
    default:
      fill(shade(p.createLinearGradient(0, 0, w, w), [css(night), css(c), '#FFB64A']))
      for (let i = 0; i < 9; i++) {
        const x = (0.25 + 0.065 * i) * w
        p.fillStyle = shade(p.createRadialGradient(x, 0.36 * w, 0, x, 0.36 * w, w * 0.45), ['#fff', css(c), css(night)])
        circle(p, x, (0.42 + 0.18 * Math.sin(i * 0.6 + index)) * w, w * 0.29)
        p.fill()
      }
  }
}

const presets = [['#FD037A', '#3A0636'], ['#7B4DFF', '#150B3B'], ['#FF7A3D', '#4A0D3F'], ['#16C7A7', '#062B3A'], ['#FFC23D', '#B02A1E'], ['#2E8BFF', '#0A1547'], ['#FF5FA8', '#5B2BE0'], ['#FD037A', '#FD037A'], ['#E9E4F5', '#8E84B5']].map(([a, b]) => [rgb(a), rgb(b)])
/** Gotowe okładki playlist, każda z innym motywem. */
function paintPreset(p: Pen, w: number, index: number) {
  const pick = ((index % 9) + 9) % 9
  const [light, dark] = presets[pick]
  p.fillStyle = shade(p.createLinearGradient(0, 0, w, w), [css(light), css(dark)])
  p.fillRect(0, 0, w, w)
  const turn = (degrees: number, draw: () => void) => { p.save(); p.translate(w / 2, w / 2); p.rotate((degrees * Math.PI) / 180); p.translate(-w / 2, -w / 2); draw(); p.restore() }
  switch (pick) {
    case 0:
      for (let i = 0; i < 7; i++) {
        p.beginPath()
        p.moveTo(0, w)
        for (let j = 0; j <= 60; j++) p.lineTo((j / 60) * w, (0.34 + 0.1 * i + 0.07 * Math.sin((6.3 * j) / 60 + i * 0.7)) * w)
        p.lineTo(w, w)
        p.fillStyle = css(lerp(light, dark, 0.15 + i * 0.13), 0.75)
        p.fill()
      }
      break
    case 1:
      p.lineWidth = w * 0.016
      for (let i = 0; i < 9; i++) { circle(p, w / 2, w / 2, w * (0.08 + 0.095 * i)); p.strokeStyle = css(white, 0.85 - 0.085 * i); p.stroke() }
      break
    case 2:
      p.fillStyle = shade(p.createLinearGradient(0, w * 0.2, 0, w * 0.8), ['#FFE27A', '#FF4D8D'])
      circle(p, w / 2, w / 2, w * 0.31)
      p.fill()
      for (let i = 0; i < 6; i++) { p.fillStyle = css(lerp(light, dark, 0.62 + 0.05 * i)); p.fillRect(w * 0.15, w * (0.53 + 0.052 * i), w * 0.7, w * (0.008 + 0.004 * i)) }
      break
    case 3:
      for (let i = 0; i < 5; i++) turn(-24 + i * 7, () => {
        p.fillStyle = shade(p.createLinearGradient(0, -w * 0.2, 0, w * 1.2), ['rgba(182,255,228,0)', 'rgba(182,255,228,.38)', 'rgba(182,255,228,0)'])
        p.beginPath()
        p.ellipse(w * (0.02 + 0.24 * i), w * 0.5, w * 0.12, w * 0.7, 0, 0, 7)
        p.fill()
      })
      break
    case 4:
      p.fillStyle = 'rgba(94,14,20,.9)'
      for (let x = 0; x < 10; x++) for (let y = 0; y < 10; y++) { circle(p, w * (0.05 + 0.1 * x), w * (0.05 + 0.1 * y), w * 0.046 * Math.max(0.06, 1 - Math.hypot(x - 7.2, y - 2.2) / 9) * 1.25); p.fill() }
      break
    case 5:
      for (let i = 0; i < 9; i++) {
        const tall = w * (0.16 + 0.5 * Math.abs(Math.sin(i * 1.27 + 0.6)))
        p.fillStyle = css(white, 0.92 - 0.05 * i)
        p.beginPath()
        p.roundRect(w * (0.115 + 0.088 * i), w / 2 - tall / 2, w * 0.05, tall, w * 0.025)
        p.fill()
      }
      break
    case 6:
      turn(-35, () => { for (let i = 0; i < 6; i++) { p.fillStyle = css(white, 0.1 + 0.1 * i); p.fillRect(-w * 0.4, w * (-0.02 + 0.19 * i), w * 1.8, w * 0.095) } })
      break
    case 7:
      p.save()
      p.scale((w / 1254) * 1.02, (w / 1254) * 1.02)
      p.fillStyle = '#fff'
      p.fill(new Path2D(logoPath))
      p.restore()
      break
    default:
      p.fillStyle = '#FD037A'
      circle(p, w * 0.36, w * 0.42, w * 0.24)
      p.fill()
      p.globalCompositeOperation = 'multiply'
      p.fillStyle = '#2B2350'
      circle(p, w * 0.64, w * 0.58, w * 0.24)
      p.fill()
      p.globalCompositeOperation = 'source-over'
  }
}

/** Narysowane grafiki jako adresy obrazów, żeby powstawały tylko raz. */
const drawn = new Map<string, string>()
function draw(key: string, side: number, run: (p: Pen) => void) {
  let url = drawn.get(key)
  if (!url) {
    const [el, pen] = canvas(side)
    run(pen)
    url = el.toDataURL('image/jpeg', 0.9)
    if (drawn.size > 80) drawn.delete(drawn.keys().next().value!)
    drawn.set(key, url)
  }
  return url
}
export const artwork = (index: number, big = false) => draw(`a${index}${big}`, big ? 900 : 440, (p) => paint(p, big ? 900 : 440, index))
export const preset = (index: number) => draw(`p${index}`, 440, (p) => paintPreset(p, 440, index))

/** Kolory okładki: miękka plama na tło, przygaszony tone i jasny pale na zaznaczone przyciski. shade to siła przyciemnienia. */
export interface Haze { image: string; shade: number; tone: string; pale: string }
export function haze(source: CanvasImageSource): Haze {
  // Kolejne pomniejszenia i powiększenia wygładzają obraz bez efektów rozmycia.
  let image = source
  let pen!: Pen
  let el!: HTMLCanvasElement
  for (const size of [64, 18, 5, 9, 18, 36, 72]) {
    ;[el, pen] = canvas(size)
    pen.imageSmoothingQuality = 'medium'
    pen.drawImage(image, 0, 0, size, size)
    image = el
  }
  const { data } = pen.getImageData(0, 0, 72, 72)
  const light = ([r, g, b]: Rgb) => (0.3 * r + 0.59 * g + 0.11 * b) / 255
  let top = 0
  const mean: Rgb = [0, 0, 0]
  for (let y = 0; y < 72; y += 8) for (let x = 0; x < 72; x += 8) {
    const at = (y * 72 + x) * 4
    const dot: Rgb = [data[at], data[at + 1], data[at + 2]]
    top = Math.max(top, light(dot))
    dot.forEach((v, i) => { mean[i] += v / 81 })
  }
  const clamp = (v: number, low: number, high: number) => Math.min(high, Math.max(low, v))
  // Im jaśniejsza okładka, tym mocniejsze przyciemnienie, żeby biały tekst był czytelny.
  return {
    image: el.toDataURL(),
    shade: clamp(1 - 0.42 / Math.max(0.01, top), 0.16, 0.6),
    tone: css(lerp(mean, black, clamp(1 - 0.27 / Math.max(0.01, light(mean)), 0.08, 0.75))),
    pale: css(lerp(mean, white, 0.78)),
  }
}
export function artHaze(index: number): Haze { const [el, pen] = canvas(96); paint(pen, 96, index); return haze(el) }

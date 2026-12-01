"""Convert selected Lucide SVG icons to Android vector drawables (stroke icons, 24x24)."""
import re, sys, xml.etree.ElementTree as ET

def n(v):
    s = ('%.3f' % float(v)).rstrip('0').rstrip('.')
    return s if s else '0'

_NUM = re.compile(r'[-+]?(?:\d*\.\d+|\d+\.?)(?:[eE][-+]?\d+)?')
_ARITY = {'m': 2, 'l': 2, 'h': 1, 'v': 1, 'c': 6, 's': 4, 'q': 4, 't': 2, 'a': 7, 'z': 0}

def normalize_path(d):
    """Rewrites SVG path data with every number separated by a space.

    SVG allows compact forms such as "a.5.5 0 01.47.66" (arc flags and numbers run together).
    Android's vector drawable parser needs the numbers apart, most of all the two arc flags.
    """
    out, i, n = [], 0, len(d)
    while i < n:
        c = d[i]
        if c.isspace() or c == ',':
            i += 1
            continue
        if c.lower() not in _ARITY:
            raise ValueError('unexpected path character %r in %s' % (c, d))
        i += 1
        args, arity = [], _ARITY[c.lower()]
        while True:
            while i < n and (d[i].isspace() or d[i] == ','):
                i += 1
            if i >= n or d[i].lower() in _ARITY:
                break
            if c.lower() == 'a' and len(args) % 7 in (3, 4):
                if d[i] not in '01':
                    raise ValueError('bad arc flag in ' + d)
                args.append(d[i])
                i += 1
                continue
            m = _NUM.match(d, i)
            if not m:
                raise ValueError('bad number at %d in %s' % (i, d))
            args.append(m.group(0))
            i = m.end()
        if (arity == 0 and args) or (arity and (not args or len(args) % arity)):
            raise ValueError('wrong argument count for %s in %s' % (c, d))
        out.append(c + ' '.join(args))
    return ' '.join(out)

def shape_to_path(tag, a):
    if tag == 'path':
        return normalize_path(a['d'])
    if tag == 'circle':
        cx, cy, r = float(a['cx']), float(a['cy']), float(a['r'])
        return f"M{n(cx-r)},{n(cy)}a{n(r)},{n(r)} 0 1,0 {n(2*r)},0a{n(r)},{n(r)} 0 1,0 {n(-2*r)},0z"
    if tag == 'ellipse':
        cx, cy, rx, ry = (float(a[k]) for k in ('cx', 'cy', 'rx', 'ry'))
        return f"M{n(cx-rx)},{n(cy)}a{n(rx)},{n(ry)} 0 1,0 {n(2*rx)},0a{n(rx)},{n(ry)} 0 1,0 {n(-2*rx)},0z"
    if tag == 'line':
        return f"M{n(a['x1'])},{n(a['y1'])}L{n(a['x2'])},{n(a['y2'])}"
    if tag in ('polyline', 'polygon'):
        pts = a['points'].replace(',', ' ').split()
        pairs = [f"{n(pts[i])},{n(pts[i+1])}" for i in range(0, len(pts), 2)]
        return 'M' + 'L'.join(pairs) + ('z' if tag == 'polygon' else '')
    if tag == 'rect':
        x, y = float(a.get('x', 0)), float(a.get('y', 0))
        w, h = float(a['width']), float(a['height'])
        rx = float(a.get('rx', a.get('ry', 0)))
        ry = float(a.get('ry', a.get('rx', 0)))
        rx, ry = min(rx, w / 2), min(ry, h / 2)
        if rx == 0 and ry == 0:
            return f"M{n(x)},{n(y)}h{n(w)}v{n(h)}h{n(-w)}z"
        return (f"M{n(x+rx)},{n(y)}h{n(w-2*rx)}a{n(rx)},{n(ry)} 0 0,1 {n(rx)},{n(ry)}"
                f"v{n(h-2*ry)}a{n(rx)},{n(ry)} 0 0,1 {n(-rx)},{n(ry)}h{n(-(w-2*rx))}"
                f"a{n(rx)},{n(ry)} 0 0,1 {n(-rx)},{n(-ry)}v{n(-(h-2*ry))}a{n(rx)},{n(ry)} 0 0,1 {n(rx)},{n(-ry)}z")
    raise ValueError('unsupported element: ' + tag)

def paths(svg_file):
    root = ET.parse(svg_file).getroot()
    out = []
    for el in root.iter():
        tag = el.tag.split('}')[-1]
        if tag == 'svg':
            continue
        if any(k in el.attrib for k in ('transform', 'fill', 'opacity')):
            raise ValueError(f'{svg_file}: attribute not supported on <{tag}>')
        out.append(shape_to_path(tag, el.attrib))
    return out

def vector(path_list, size_dp=24, viewport=24, group=None, color='#FF000000'):
    lines = ['<?xml version="1.0" encoding="utf-8"?>',
             '<!-- Generated from Lucide (ISC License, https://lucide.dev). See THIRD_PARTY_NOTICES.md -->',
             '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
             f'    android:width="{size_dp}dp"', f'    android:height="{size_dp}dp"',
             f'    android:viewportWidth="{viewport}"', f'    android:viewportHeight="{viewport}">']
    indent = '    '
    if group:
        lines.append(f'    <group {group}>')
        indent = '        '
    for d in path_list:
        lines += [f'{indent}<path', f'{indent}    android:pathData="{d}"',
                  f'{indent}    android:strokeColor="{color}"', f'{indent}    android:strokeWidth="2"',
                  f'{indent}    android:strokeLineCap="round"', f'{indent}    android:strokeLineJoin="round" />']
    if group:
        lines.append('    </group>')
    lines.append('</vector>')
    return '\n'.join(lines) + '\n'

if __name__ == '__main__':
    src, dst = sys.argv[1], sys.argv[2]
    icons = {'magnet': 'ic_metal', 'circle-dot': 'ic_level', 'sun': 'ic_lux', 'arrow-left-right': 'ic_units',
             'activity': 'ic_vibration', 'mic': 'ic_sound', 'drafting-compass': 'ic_protractor',
             'compass': 'ic_compass', 'map-pin': 'ic_gps', 'gauge': 'ic_speed', 
             'ruler': 'ic_ruler', 'settings': 'ic_settings', 'arrow-left': 'ic_back',
             'signal': 'ic_cell', 'wifi': 'ic_wifi', 'flashlight': 'ic_morse',
             'globe': 'ic_net', 'cpu': 'ic_sensors', 'battery-medium': 'ic_battery',
             'square': 'ic_cat_area', 'beaker': 'ic_cat_volume', 'weight': 'ic_cat_mass',
             'thermometer': 'ic_cat_temperature', 'circle-gauge': 'ic_cat_pressure', 'zap': 'ic_cat_energy',
             'plug-zap': 'ic_cat_power', 'clock': 'ic_cat_time', 'hard-drive': 'ic_cat_data',
             'triangle-right': 'ic_cat_angle',
             'nfc': 'ic_nfc', 'bluetooth': 'ic_bluetooth', 'audio-lines': 'ic_spectrum', 'footprints': 'ic_pedometer'}
    for name, out in icons.items():
        with open(f'{dst}/{out}.xml', 'w', newline='\n') as f:
            f.write(vector(paths(f'{src}/{name}.svg')))
    # Launcher foreground: wrench centred in the 108dp adaptive-icon canvas (48dp glyph inside the 66dp safe zone).
    grp = 'android:translateX="30" android:translateY="30" android:scaleX="2" android:scaleY="2"'
    with open(f'{dst}/ic_launcher_foreground.xml', 'w', newline='\n') as f:
        f.write(vector(paths(f'{src}/wrench.svg'), size_dp=108, viewport=108, group=grp, color='#FFFFFFFF'))
    print('converted', len(icons) + 1)

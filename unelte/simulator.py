# Adaptor ELM327 simulat, numai pentru teste pe calculator: python simulator.py [k|can]
# Tableta se leaga prin: adb reverse tcp:35000 tcp:35000, apoi adaptor Wi-Fi 127.0.0.1:35000
# Comenzi scrise in fisierul simulator.cmd (langa script): contact0 contact1 erori0 erori1 cald rupe mut
import socket, time, sys, os, math, threading
CAN = len(sys.argv) > 1 and sys.argv[1] == 'can'
F = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'simulator.cmd')
st = {'contact': 1, 'erori': 1, 'cald': 0, 'mut': 0, 'motor': 1, 'slab': 0}; t0 = time.time(); vazute = set()
def viteza(t): return max(0, 45 + 40 * math.sin(t / 9))
def pid(p):
    t = time.time() - t0; v = viteza(t); rpm = 850 + 15 * math.sin(t * 3) if v < 1 else 1200 + v * 28
    if not st['motor']: v = rpm = 0
    apa = 118 if st['cald'] else min(90, 20 + t * 0.8)
    b = {0x04: [int((25 + v / 3) * 2.55)], 0x05: [int(apa + 40)], 0x06: [int((1.6 + 100) * 1.28) + int(2 * math.sin(t))], 0x07: [127], 0x0B: [int(35 + v / 2)], 0x0C: divmod(int(rpm * 4), 256),
         0x0D: [int(v)], 0x0E: [int((14 + 64) * 2)], 0x0F: [69], 0x11: [int((12 + v / 5) * 2.55)], 0x14: [int((0.45 + 0.35 * math.sin(t * 4)) * 200), 128], 0x15: [130, 255], 0x1F: divmod(int(t), 256)}
    return list(b[p]) if p in b else None
def hexa(l): return ''.join('%02X' % x for x in l)
def masti():
    m = 0
    for p in [1, 3, 4, 5, 6, 7, 0x0B, 0x0C, 0x0D, 0x0E, 0x0F, 0x11, 0x13, 0x14, 0x15, 0x1C, 0x1F]: m |= 1 << (32 - p)
    return [m >> 24, m >> 16 & 255, m >> 8 & 255, m & 255]
def lung(o):
    if not CAN or len(o) <= 7: return hexa(o)
    s = '%03X\r0:%s' % (len(o), hexa(o[:6])); r = o[6:]; i = 1
    while r: s += '\r%X:%s' % (i % 16, hexa((r[:7] + [0xAA] * 7)[:7])); r = r[7:]; i += 1
    return s
prima = True
def raspunde(c):
    global prima
    vazute.add(c)
    if c == 'ATZ': prima = True; time.sleep(0.6); return '\r\rELM327 v1.5'
    if c == 'ATI': return 'ELM327 v1.5'
    if c == 'ATRV': return '14.1V' if st['contact'] else '11.6V' if st['slab'] else '12.4V'
    if c == 'ATDPN': return 'A6' if CAN else 'A5'
    if c == 'ATDP': return 'AUTO, ISO 15765-4 (CAN 11/500)' if CAN else 'AUTO, ISO 14230-4 (KWP FAST)'
    if c.startswith('AT'): return 'OK'
    time.sleep(0.02 if CAN else 0.09)
    if not st['contact']: time.sleep(1); return 'SEARCHING...\rUNABLE TO CONNECT'
    pre = ''
    if prima: prima = False; time.sleep(1.5); pre = 'SEARCHING...\r' if CAN else 'BUS INIT: ...OK\r'
    e = st['erori']
    if c == '0100': return pre + hexa([0x41, 0] + masti())
    if c == '0101': return hexa([0x41, 1, 0x82 if e else 0, 7, 0x61, 1])
    if c in ('03', '07'):
        l = ([1, 0x71, 4, 0x20] if c == '03' else [3, 0]) if e else []
        m = int(c) + 0x40
        return lung([m, len(l) // 2] + l) if CAN else hexa([m] + (l + [0] * 6)[:6])
    if c == '0A': return 'NO DATA'
    if c == '04': st['erori'] = 0; return '44'
    if c == '020200': return hexa([0x42, 2, 0, 1, 0x71]) if e else hexa([0x42, 2, 0, 0, 0])
    if c.startswith('02'): d = pid(int(c[2:4], 16)); return hexa([0x42, int(c[2:4], 16), 0] + d) if d else 'NO DATA'
    if c.startswith('01'):
        c = c[:len(c) // 2 * 2]
        o = [0x41]
        for i in range(2, len(c), 2):
            d = pid(int(c[i:i + 2], 16))
            if d: o += [int(c[i:i + 2], 16)] + d
        if len(c) > 4 and not CAN: return '?'
        return lung(o) if len(o) > 1 else 'NO DATA'
    return '?'
s = socket.socket(); s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1); s.bind(('127.0.0.1', 35000)); s.listen(1); print('astept', 'CAN' if CAN else 'K', flush=True)
def comenzi():
    if not os.path.exists(F): return None
    x = open(F).read().split(); os.remove(F)
    rupe = None
    for c in x:
        print('---', c, flush=True)
        if c[-1] in '01': st[c[:-1]] = int(c[-1])
        elif c == 'rupe': rupe = 'rupe'
        else: st[c] = 1
    return rupe
while True:
    k, _ = s.accept(); k.settimeout(0.3); print('conectat', flush=True); ecou = True; b = b''
    try:
        while True:
            if comenzi() == 'rupe': break
            try: x = k.recv(100)
            except socket.timeout: continue
            if not x: break
            b += x
            while b'\r' in b:
                c, b = b.split(b'\r', 1); c = c.decode().strip().upper()
                if c not in vazute: print('>', c, flush=True)
                if st['mut']: continue
                r = raspunde(c); k.sendall(((c + '\r' if ecou else '') + r + '\r\r>').encode())
                if c == 'ATE0': ecou = False
                if c == 'ATZ': ecou = True
    except OSError as e: print(e, flush=True)
    k.close(); print('deconectat', flush=True)

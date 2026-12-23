"""Emulator ELM327 v1.5 + Aygo 1.0 (2006) pe linia K (ISO 9141-2), pentru proba aplicatiei Aygo Bord fara masina.
Raspunsurile fixe sunt cele reale din jurnalul tabletei; valorile in mers vin dintr-un model simplu de motor.
Citirile Toyota 21E1 si 21EB sunt DE PROBA (inventate), ca sa se vada daca aplicatia le decodeaza singura:
  21E1 = [apa+40, turatie*4 (2 octeti)]   21EB = [clapeta*255/100, biti: 0x08 = A/C pornit]
Asculta doar pe 127.0.0.1:35000 (tableta ajunge aici prin `adb reverse`)."""
import math, socket, sys, threading, time

PORT = 35000
T0 = time.time()
AC = {"pornit": False}
log = open(sys.argv[1] if len(sys.argv) > 1 else "emulator.log", "a", encoding="utf-8")

FIX = {
    "0100": "4100BE3EB811", "0120": "412080000000", "0101": "410100076100", "011C": "411C06", "0121": "41210000",
    "03": "43000000000000", "07": "47000000000000", "0A": None, "020000": "42000040000000", "020200": "4202000000",
    "0600": "4600FF80000000", "0601": "460105002B0040",
    "050001": "450001C3800001", "050002": "450002C3000000", "050101": "45010159", "050102": "45010278",
    "050201": "45020159", "050202": "45020278", "050701": "450701000150", "050702": "450702000150",
    "050801": "450801B064D1", "050802": "450802A864D1", "050901": "45090105004B",
    "0900": "490001FC000000", "0901": "490105", "0902": None, "0903": "490304",
    "0904": "49040131304830\r49040232323031\r49040300000000\r49040400000000", "0905": "490501", "0906": "49060144647E92",
    # Toyota: oglinda modului 01 si listele reale; 21E1 / 21EB de proba
    "2100": "6100BE3EB811", "2101": "610100076100", "2120": "612080000000",
    "21C0": "61C00000A001", "21D1": "61D101", "21D3": "61D33048303232", "21E0": "61E099A20000",
    "21E4": "61E410", "21E5": "61E510", "21E8": "61E8400001", "21E9": "61E900000000", "21EF": "61EF000202",
}

def motor():
    """Primele 4 minute pe loc la ralanti (pentru invatare), apoi un drum care se repeta."""
    t = time.time() - T0
    apa = min(90.0, 25 + t * 0.15)
    if t < 240:
        v, rpm, cl, mp = 0.0, 850 + 40 * math.sin(t / 3), 10.6, 27 + (8 if AC["pornit"] else 0)
    else:
        f = (t - 240) / 25.0
        v = max(0.0, 45 + 40 * math.sin(f))
        rpm = 850 + v * 32 + 300 * math.sin(f * 3.1)
        cl = 10.6 + max(0.0, 30 * math.sin(f * 1.7))
        mp = 25 + cl * 1.1
    return dict(rpm=rpm, v=v, apa=apa, cl=cl, map=mp, iat=18 + 6 * math.sin(t / 90), load=(mp - 18) * 0.9,
                stft=6 * math.sin(t / 2.3), ltft=0.8, o2=0.45 + 0.4 * math.sin(t * 2), avans=12 + 6 * math.sin(t / 4))

def pid01(p):
    m = motor(); b = lambda x: max(0, min(255, int(round(x))))
    r = {"0C": "%04X" % int(m["rpm"] * 4), "0D": "%02X" % b(m["v"]), "05": "%02X" % b(m["apa"] + 40), "0F": "%02X" % b(m["iat"] + 40),
         "0B": "%02X" % b(m["map"]), "11": "%02X" % b(m["cl"] * 2.55), "04": "%02X" % b(m["load"] * 2.55), "06": "%02X" % b(m["stft"] * 1.28 + 128),
         "07": "%02X" % b(m["ltft"] * 1.28 + 128), "0E": "%02X" % b((m["avans"] + 64) * 2), "14": "%02X%02X" % (b(m["o2"] * 200), 255), "15": "%02X%02X" % (b(m["o2"] * 180), 255)}
    return ("41" + p + r[p]) if p in r else None

def toyota(i):
    m = motor()
    if i == "E1": r = int(m["rpm"] * 4); return "61E1%02X%02X%02X" % (int(m["apa"]) + 40, r >> 8, r & 255)
    if i == "EB": return "61EB%02X%02X" % (int(m["cl"] * 2.55), 0x08 if AC["pornit"] else 0)
    return FIX.get("21" + i)

class Elm:
    def __init__(s): s.reset()
    def reset(s):
        s.ecou, s.antet, s.sp, s.sesiune, s.atst, s.at = True, False, "0", False, 0x32, 1
    def intarziere(s):
        # dus-intors pe linia K: ~250 ms ca la masina; reglajele mai stranse castiga timp, cel mai strans pierde raspunsuri
        base = {2: 0.12, 1: 0.19, 0: s.atst * 0.004}[s.at] + 0.05
        return max(0.06, base)
    def raspunde(s, c):
        c = c.upper().replace(" ", "")
        if c == "": return ""
        if c.startswith("AT"):
            k = c[2:]
            if k in ("Z", "WS"): s.reset(); time.sleep(0.4); return "\r\rELM327 v1.5"
            if k == "I": return "ELM327 v1.5"
            if k == "RV": return "14.1V"
            if k == "DPN": return ("A" if s.sp in ("0", "A3") else "") + "3"
            if k == "DP": return "AUTO, ISO 9141-2" if s.sp in ("0", "A3") else "ISO 9141-2"
            if k == "E0": s.ecou = False
            if k == "E1": s.ecou = True
            if k == "H1": s.antet = True
            if k == "H0": s.antet = False
            if k == "PC": s.sesiune = False
            if k.startswith("SP"): s.sp = k[2:].replace("A", "A") or "0"; s.sesiune = False
            if k.startswith("ST"): s.atst = int(k[2:], 16)
            if k.startswith("AT"): s.at = int(k[2:])
            return "OK"
        if not s.sesiune:
            linia = s.sp.replace("A", "")
            if linia in ("6", "7", "8", "9"): time.sleep(1.0); return "UNABLE TO CONNECT"
            if linia in ("4", "5"): time.sleep(2.0); return "BUS INIT: ...ERROR"
            time.sleep(2.4); s.sesiune = True; pre = "BUS INIT: ...OK\r"
        else: pre = ""
        time.sleep(s.intarziere())
        if s.at == 0 and s.atst < 0x12 and (time.time() * 1000) % 5 < 1: return pre + "NO DATA"   # prea strans: pierde din cand in cand
        cer = c[:-1] if len(c) == 5 and c.startswith("01") else c
        if cer.startswith("01") and len(cer) == 4 and cer not in FIX: r = pid01(cer[2:])
        elif cer.startswith("21") and len(cer) == 4: r = toyota(cer[2:])
        else: r = FIX.get(cer)
        if r is None: return pre + "NO DATA"
        if s.antet: r = "\r".join(cadru(x) for x in r.split("\r"))
        return pre + r

def cadru(x):
    b = bytes.fromhex("486B10" + x); return (b + bytes([sum(b) & 255])).hex().upper()

def asculta(conn, e):
    """ATMA: cadrele unui „Techstream” imaginar, pana soseste orice caracter."""
    conn.setblocking(False); n = 0
    try:
        while True:
            try:
                if conn.recv(64): break
            except BlockingIOError: pass
            i = ["E1", "EB", "01"][n % 3]; n += 1
            q = bytes.fromhex("686AF121" + i); q += bytes([sum(q) & 255])
            r = toyota(i) or "6101"
            conn.sendall((q.hex().upper() + "\r" + cadru(r) + "\r").encode()); time.sleep(0.3)
    finally: conn.setblocking(True)
    conn.sendall(b"STOPPED\r\r>")

def client(conn, adr):
    e = Elm(); buf = b""; log.write(f"{time.strftime('%H:%M:%S')} conectat {adr}\n"); log.flush()
    try:
        while True:
            d = conn.recv(256)
            if not d: break
            buf += d
            while b"\r" in buf:
                linie, buf = buf.split(b"\r", 1); c = linie.decode(errors="replace").strip()
                if c.upper() == "ATMA": asculta(conn, e); continue
                r = e.raspunde(c)
                log.write(f"{time.strftime('%H:%M:%S')} > {c}  < {r!r}\n"); log.flush()
                conn.sendall(((c + "\r" if e.ecou else "") + r + "\r\r>").encode())
    except OSError as x: log.write(f"deconectat: {x}\n"); log.flush()
    finally: conn.close()

def comenzi():
    # A/C pornit cat timp exista fisierul ac.on langa emulator
    import os
    while True: AC["pornit"] = os.path.exists(os.path.join(os.path.dirname(os.path.abspath(__file__)), "ac.on")); time.sleep(0.5)

if __name__ == "__main__":
    s = socket.socket(); s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1); s.bind(("127.0.0.1", PORT)); s.listen(2)
    print("emulator Aygo pe 127.0.0.1:%d" % PORT, flush=True)
    threading.Thread(target=comenzi, daemon=True).start()
    while True:
        c, a = s.accept(); threading.Thread(target=client, args=(c, a), daemon=True).start()

# Cum se foloseste (fara masina):
#   1. python -I unelte/emulator_aygo.py emulator.log
#   2. adb reverse tcp:35000 tcp:35000        (tableta legata prin USB; nu trebuie Wi-Fi)
#   3. in aplicatie: Setari > Adaptor OBD > Wi-Fi... > 127.0.0.1:35000
#   4. la sfarsit: Setari > "Revino la adaptorul ...", "Uita ce a invatat despre masina", sterge din Istoric drumurile de proba,
#      corecteaza Kilometraj si benzina; apoi adb reverse --remove tcp:35000
#   A/C pornit in emulator: creeaza fisierul ac.on langa script.

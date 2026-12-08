# K-tune2 のロゴから、通知アイコン用の二値画像（白黒の2色だけ）を作る
import math, zlib, struct, sys
out = sys.argv[1]

S = 22 / 67              # 元の絵（100 単位）→ 24 単位
TX, TY = 1 - 20 * S, (24 - 63 * S) / 2 - 15 * S
K = [(20,22),(33,22),(33,42),(53,22),(72,22),(44,50),(72,78),(53,78),(33,58),(33,78),(20,78)]
CX, CY = 73, 29
C2 = (73.0, 25.45)       # 「2」の上の弧の中心

def in_poly(x, y, poly):
    inside = False
    for i in range(len(poly)):
        x1, y1 = poly[i]; x2, y2 = poly[i - 1]
        if (y1 > y) != (y2 > y) and x < (x2 - x1) * (y - y1) / (y2 - y1) + x1:
            inside = not inside
    return inside

def seg_dist(px, py, a, b):
    ax, ay = a; bx, by = b
    dx, dy = bx - ax, by - ay
    t = max(0, min(1, ((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy)))
    return math.hypot(px - ax - t * dx, py - ay - t * dy)

A0 = math.atan2(25.5 - C2[1], 67.5 - C2[0])
A1 = math.atan2(29 - C2[1], 77.2 - C2[0]) + 2 * math.pi
def two_dist(x, y):
    ang = math.atan2(y - C2[1], x - C2[0])
    while ang < A0: ang += 2 * math.pi
    d_arc = abs(math.hypot(x - C2[0], y - C2[1]) - 5.5) if ang <= A1 else 1e9
    ends = [(67.5, 25.5), (77.2, 29)]
    d_end = min(math.hypot(x - ex, y - ey) for ex, ey in ends)
    return min(d_arc, d_end, seg_dist(x, y, (77.2, 29), (67, 36.5)), seg_dist(x, y, (67, 36.5), (79, 36.5)))

def ink(x, y):
    r = math.hypot(x - CX, y - CY)
    if r <= 14:                       # 円（中の「2」は抜く）
        return two_dist(x, y) > 1.8
    return r >= 18 and in_poly(x, y, K)   # K（円のまわりは少し空ける）

def render(n, ss=4):
    rows = []
    for py in range(n):
        row = []
        for px in range(n):
            hit = 0
            for sy in range(ss):
                for sx in range(ss):
                    u = (px + (sx + .5) / ss) * 24 / n
                    v = (py + (sy + .5) / ss) * 24 / n
                    hit += ink((u - TX) / S, (v - TY) / S)
            row.append(hit * 2 >= ss * ss)  # 半分以上かかれば塗る → 二値
        rows.append(row)
    return rows

def png(path, rows, fg, bg):
    n, w = len(rows), len(rows[0])
    raw = b"".join(b"\0" + b"".join(bytes(fg if c else bg) for c in r) for r in rows)
    def chunk(t, d): return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d))
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, n, 8, 6, 0, 0, 0))
                + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))

BLACK, WHITE, CLEAR = (0, 0, 0, 255), (255, 255, 255, 255), (0, 0, 0, 0)
big = render(512, ss=3)
png(f"{out}/K-tune2-mono-512.png", big, BLACK, WHITE)            # 見る用：白地に黒
for n, name in [(24, "mdpi"), (36, "hdpi"), (48, "xhdpi"), (72, "xxhdpi"), (96, "xxxhdpi")]:
    png(f"{out}/ic_notification-{name}-{n}px.png", render(n), WHITE, CLEAR)  # 通知用：透明地に白
print("ok")

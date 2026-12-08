"""Salin bagian pita info (berita + bola, cuaca/AQI/sholat, ruas jalan) dari index.html versi web ke assets/info.html.
Pakai: python3 tools/sync_info.py path/ke/index.html"""
import sys
web = open(sys.argv[1], encoding='utf-8').read()
def cut(a, b):
    i = web.index(a); return web[i:web.index(b, i)]
part = cut("const BERITA=", "// ===== CUACA BERGANTIAN") + cut("const KOTA_CUACA=", "// ===== KONDISI RUAS") + cut("// ===== KONDISI RUAS", "// ===== KATA SANDI")
p = 'app/src/main/assets/info.html'
s = open(p, encoding='utf-8').read()
i = s.index("const BERITA="); j = s.index("// ===== AZAN: jadwal sholat Palembang")
open(p, 'w', encoding='utf-8').write(s[:i] + part + s[j:])
print('ok', len(part))

#!/usr/bin/env python3
"""Prepara la actualización de SOLO la lista (sin reinstalar la app).

Uso (desde la raíz del repositorio):
  python generar_lista.py app/src/main/assets/blocklist.txt
  python generar_lista.py app/src/main/assets/blocklist.txt --usuario Aounne --repo ShieldAgent
  python generar_lista.py app/src/main/assets/blocklist.txt --version 5

Crea (o reemplaza) en la carpeta  lista/ :
  lista/blocklist.txt   copia de la lista
  lista/lista.json      listVersion, url, sha256, domains   (lo que lee la app)

Después: git add lista; git commit -m "Lista nueva"; git push   -> la gente toca "Actualizar lista" y listo.
La versión sube sola (+1) si no pasás --version. La huella se calcula sin los \\r de Windows, igual que la app.
"""
import argparse, hashlib, json, os, re, shutil, sys

DOMINIO = re.compile(r"^(?=.{4,253}$)([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,63}$")

ap = argparse.ArgumentParser()
ap.add_argument("lista")
ap.add_argument("--usuario", default="Aounne")
ap.add_argument("--repo", default="ShieldAgent")
ap.add_argument("--rama", default="main")
ap.add_argument("--version", type=int, help="número de versión de la lista (por defecto, la anterior + 1)")
ap.add_argument("--carpeta", default="lista")
a = ap.parse_args()

datos = open(a.lista, "rb").read().replace(b"\r", b"")
dominios = [l.split("#", 1)[0].strip().lower() for l in datos.decode("utf-8").split("\n")]
dominios = [d for d in dominios if d]
validos = sum(1 for d in dominios if DOMINIO.match(d))
if validos < 1000 or validos * 100 < len(dominios) * 95:
    sys.exit(f"La lista no parece válida ({validos} de {len(dominios)} dominios correctos). No se generó nada.")

os.makedirs(a.carpeta, exist_ok=True)
ruta_json = os.path.join(a.carpeta, "lista.json")
anterior = 1  # la lista que viene dentro del APK es la versión 1 (ListUpdater.ASSET_LIST_VERSION)
if os.path.exists(ruta_json):
    anterior = json.load(open(ruta_json, encoding="utf-8")).get("listVersion", 1)
version = a.version if a.version else anterior + 1

# Se guarda con saltos \n (sin \r) para que la huella coincida siempre.
with open(os.path.join(a.carpeta, "blocklist.txt"), "wb") as f:
    f.write(datos)

base = f"https://raw.githubusercontent.com/{a.usuario}/{a.repo}/{a.rama}/{a.carpeta}"
info = {
    "listVersion": version,
    "url": f"{base}/blocklist.txt",
    "sha256": hashlib.sha256(datos).hexdigest(),
    "domains": len(set(dominios)),
}
with open(ruta_json, "w", encoding="utf-8") as f:
    json.dump(info, f, indent=2)
    f.write("\n")
print(json.dumps(info, indent=2))
print("\nListo. Ahora: git add lista  &&  git commit -m \"Lista v%d\"  &&  git push" % version)

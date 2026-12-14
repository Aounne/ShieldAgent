#!/usr/bin/env python3
"""Suma a la lista madre (blocklist.txt) los dominios enviados desde la app.

Uso:
  python fusionar_lista.py respuestas.csv blocklist.txt
  python fusionar_lista.py respuestas.csv blocklist.txt --simular     (solo muestra el resultado, no escribe)
  python fusionar_lista.py respuestas.csv blocklist.txt --excluir no_agregar.txt   (opcional)

Reglas:
  - Entra TODO lo que mandó la gente (YouTube, Google, etc. incluidos): ya fue decidido bloquearlo a mano.
  - Si un dominio llega repetido (en el mismo envío o en varios), se descarta la repetida y queda la ORIGINAL:
    la primera que llegó (el CSV de Google Forms viene ordenado por fecha).
  - Si el dominio (o uno de sus padres) ya está en blocklist.txt, no se vuelve a agregar.
  - Antes de escribir hace una copia blocklist.txt.bak.
"""
import csv
import datetime
import re
import shutil
import sys

DOMINIO = re.compile(r"^(?=.{4,253}$)([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,63}$")


def cargar_lista(ruta):
    s = set()
    with open(ruta, encoding="utf-8") as f:
        for linea in f:
            l = linea.split("#", 1)[0].strip().lower()
            if l:
                s.add(l)
    return s


def cubierto(d, lista):
    """¿El dominio, o alguno de sus padres, ya está en la lista?"""
    while True:
        if d in lista:
            return True
        if "." not in d:
            return False
        d = d.split(".", 1)[1]


def leer_envios(csv_ruta):
    """Devuelve todos los dominios válidos en orden de llegada (con repetidos)."""
    out = []
    with open(csv_ruta, encoding="utf-8-sig", newline="") as f:
        for fila in csv.reader(f):
            for celda in fila:
                for tok in re.split(r"[\s,;]+", celda.lower()):
                    tok = tok.strip().rstrip(".")
                    if DOMINIO.match(tok):
                        out.append(tok)
    return out


def main(args):
    simular = "--simular" in args
    excluir = set()
    if "--excluir" in args:
        i = args.index("--excluir")
        excluir = cargar_lista(args[i + 1])
        del args[i:i + 2]
    args = [a for a in args if a != "--simular"]
    if len(args) != 2:
        print(__doc__)
        return 1
    csv_ruta, lista_ruta = args
    lista = cargar_lista(lista_ruta)
    recibidos = leer_envios(csv_ruta)

    vistos = set()
    nuevos = []
    repetidos = ya_en_lista = excluidos = 0
    for d in recibidos:
        if d in vistos:
            repetidos += 1            # repetido: se descarta, queda el original
            continue
        vistos.add(d)
        if cubierto(d, excluir):
            excluidos += 1
        elif cubierto(d, lista):
            ya_en_lista += 1
        else:
            nuevos.append(d)

    print(f"Dominios recibidos:        {len(recibidos)}")
    print(f"Repetidos descartados:     {repetidos}")
    print(f"Ya estaban en la lista:    {ya_en_lista}")
    if excluidos:
        print(f"Excluidos a mano:          {excluidos}")
    print(f"Nuevos para agregar:       {len(nuevos)}")
    if simular or not nuevos:
        if simular:
            print("(simulación: no se escribió nada)")
        return 0
    shutil.copy(lista_ruta, lista_ruta + ".bak")
    with open(lista_ruta, "a", encoding="utf-8") as f:
        f.write(f"\n# Aportes de la comunidad ({datetime.date.today().isoformat()})\n")
        f.write("\n".join(nuevos) + "\n")
    print(f"Listo: {len(nuevos)} dominios agregados a {lista_ruta} (copia en {lista_ruta}.bak).")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))

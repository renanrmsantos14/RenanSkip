#!/usr/bin/env python3
"""Acha um elemento na árvore do uiautomator pelo texto ou pela descrição e imprime onde tocar.

uso: alvo.py ui.xml "Texto" [--caixa] [--parte]
  sem opção   centro do elemento: "x y"
  --caixa     os cantos: "x1 y1 x2 y2"
  --parte     basta o texto conter o alvo
Sai com 1 se não achar.
"""
import re
import sys
import xml.etree.ElementTree as ET

arquivo, alvo, *opcoes = sys.argv[1:]
for no in ET.parse(arquivo).iter("node"):
    for campo in ("text", "content-desc"):
        valor = no.get(campo, "")
        if valor == alvo or ("--parte" in opcoes and alvo in valor):
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", no.get("bounds")))
            print(f"{x1} {y1} {x2} {y2}" if "--caixa" in opcoes else f"{(x1 + x2) // 2} {(y1 + y2) // 2}")
            sys.exit(0)
sys.exit(1)

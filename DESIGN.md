# Design do RenanSkip

Direção "Console": três abas (Início, Gesto, Registro), fundo quase preto, um único acento lima. A tela é desenhada em código; tudo abaixo mora em `Ui.java`.

## Cor
| Papel | Escuro | Claro |
|---|---|---|
| Fundo / superfície / superfície 2 | `#0B0C0E` / `#15171A` / `#1F2227` | `#F5F4F0` / `#FFFFFF` / `#ECEAE4` |
| Linha | `#2A2D33` | `#E2E0D9` |
| Texto / texto apagado | `#F2F3F5` / `#9BA0A8` | `#17181A` / `#6B6A67` |
| Preenchimento (ligado, botão principal) | lima `#C8FF3D` com texto `#10130A` | tinta `#17181A` com texto lima |
| Acento em texto | `#C8FF3D` | `#3F6B12` |
| Aviso / erro | `#F5B94A` / `#FF7A70` | `#8A5C00` / `#B42318` |

Lima é só para "ligado" e para o que deu certo. Aviso e erro nunca usam lima. No claro, lima não serve de texto (contraste): vira verde escuro.

## Tipo
Fonte do sistema. Título de estado 58sp peso 650, entrelinha justa e letras apertadas (−0,04); título de aba 30sp; corpo 14–16sp; rótulo 12–13sp. Mono só para o nome `renan›skip`, versão e horários.

## Forma e espaço
Margem lateral 22dp. Cantos: controles e selos em pílula; cartões 26dp; leitura 16dp. Superfície com contorno de 1dp, sem sombra (só a barra de abas flutua, com elevação).

## Movimento
- Curvas: `OUT` (.23, 1, .32, 1) para entrar e responder; `IN_OUT` (.77, 0, .175, 1) para o que desliza na tela. Nada de ease-in.
- Toque: escala .96 ao apertar. Troca de estado 200–450 ms; saída mais rápida que entrada.
- Abertura: blocos sobem 12dp com 60 ms entre eles. Nada nasce de escala 0.
- Laços (anel do ponto, brilho do "Deslize para ligar", empurrão dos chevrons) são uma passada curta e um descanso (`Ui.Loop`): parado, nada é redesenhado. Só rodam com a view à vista. Única exceção: o selo de versão pulsa enquanto a atualização baixa.
- "Remover animações" do Android desliga tudo: o estado final aparece direto (`Ui.motion()`).

## Texto
Curto, direto, pt-BR. O título diz o estado ("Ligado."), a linha de baixo diz o efeito. Sem subtítulo que repete o título; no máximo uma linha secundária por bloco. Botão é verbo ("Liberar", "Reiniciar", "Copiar").

Requisito: selo, nome e botão. A nota embaixo do nome só aparece quando diz o que está errado ou o que fazer na tela que o botão abre; em erro, a nota fica vermelha. Requisito em dia não tem nota.

## Registro
Quedas do serviço num quadro no topo da lista, que rola junto com os eventos (âmbar se houve queda em 24 h, neutro se são antigas). Na linha do tempo, a etiqueta diz o que importa: lima "duplo", âmbar "lento", vermelha "queda". O que vem depois do primeiro " · " de um evento desce para uma linha apagada.

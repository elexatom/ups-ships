// Dokumentace semestralni prace KIV/UPS - Lode
// Preklad: typst compile dokumentace.typ   (nebo tinymist compile dokumentace.typ)

#let autor = "Tomas Elexa"
#let nazev = "Lodě – síťová hra pro dva hráče"

#set document(title: nazev, author: autor)
#set page(paper: "a4", margin: (x: 25mm, y: 25mm), numbering: "1")
#set text(lang: "cs", size: 11pt)
#set par(justify: true)
#set heading(numbering: "1.1")
#show heading.where(level: 1): it => {
  pagebreak(weak: true)
  v(4mm)
  it
  v(2mm)
}
#show raw: set text(size: 9pt)
#show raw.where(block: true): block.with(fill: luma(245), inset: 8pt, radius: 3pt, width: 100%, breakable: false)
#show table: set text(size: 9pt)
#show table: set par(justify: false)
#set table(stroke: 0.5pt + luma(170), inset: 5pt)
#show table.cell.where(y: 0): set text(weight: "bold")

// ---------------------------------------------------------------- diagramy
#let ink = luma(40)

#let node(c, body, w: 32mm, h: 10mm, fill: rgb("#e3eef9")) = place(
  dx: c.at(0) - w / 2,
  dy: c.at(1) - h / 2,
  rect(width: w, height: h, radius: 3pt, fill: fill, stroke: 0.8pt + ink, inset: 0pt,
    align(center + horizon, text(size: 8.5pt, weight: "bold", body))),
)

#let label(c, body, w: 50mm) = place(
  dx: c.at(0) - w / 2,
  dy: c.at(1) - 2mm,
  box(width: w, align(center, {
    show raw: set text(size: 7pt)
    text(size: 7.5pt, body)
  })),
)

#let head(p, q, size: 2.4mm) = {
  let dx = (q.at(0) - p.at(0)) / 1mm
  let dy = (q.at(1) - p.at(1)) / 1mm
  let len = calc.sqrt(dx * dx + dy * dy)
  let (ux, uy) = (dx / len, dy / len)
  let s = size / 1mm
  let (bx, by) = (q.at(0) / 1mm - ux * s, q.at(1) / 1mm - uy * s)
  let w = s * 0.4
  place(polygon(fill: ink, stroke: none,
    q,
    ((bx - uy * w) * 1mm, (by + ux * w) * 1mm),
    ((bx + uy * w) * 1mm, (by - ux * w) * 1mm)))
}

#let arrow(p, q, both: false, dash: none) = {
  place(line(start: p, end: q, stroke: (paint: ink, thickness: 0.8pt, dash: dash)))
  head(p, q)
  if both { head(q, p) }
}

#let dot(c, r: 2mm, final: false) = {
  place(dx: c.at(0) - r, dy: c.at(1) - r,
    circle(radius: r, fill: if final { white } else { ink }, stroke: 0.8pt + ink))
  if final {
    let q = r - 0.8mm
    place(dx: c.at(0) - q, dy: c.at(1) - q, circle(radius: q, fill: ink))
  }
}

// ---------------------------------------------------------------- titulni strana
#align(center + horizon)[
  #text(size: 13pt)[KIV/UPS – Úvod do počítačových sítí \ Semestrální práce]
  #v(10mm)
  #text(size: 26pt, weight: "bold")[Lodě]
  #v(2mm)
  #text(size: 14pt)[síťová tahová hra pro dva hráče \ server v C++, klient v Javě (JavaFX)]
  #v(20mm)
  #text(size: 12pt)[#autor]
  #v(2mm)
  #datetime.today().display("[day]. [month]. [year]")
]

#pagebreak()
#outline(indent: auto)

// ================================================================
= Popis hry

Implementována je klasická hra *Lodě* (Battleship) pro dva hráče. Každý hráč má hrací pole
10 × 10 políček, sloupce i řádky jsou číslované 0–9 (souřadnice `x` je sloupec, `y` řádek).

*Flotila* každého hráče má 9 lodí, celkem 20 políček:

#align(center, table(
  columns: 3,
  align: center,
  [Délka lodi], [Počet], [Políček],
  [4], [1], [4],
  [3], [2], [6],
  [2], [4], [8],
  [1], [2], [2],
))

Lodě se pokládají vodorovně (`H`) nebo svisle (`V`), musí ležet celé na hracím poli a nesmí se
navzájem dotýkat, a to ani rohem.

*Průběh hry:*
+ Hráč se přihlásí přezdívkou a dostane se do lobby se seznamem místností.
+ Hráč založí místnost, nebo vstoupí do existující místnosti, ve které čeká jiný hráč. Místnost
  je pro dva hráče; jakmile se zaplní, hra začne.
+ Oba hráči rozmístí a potvrdí flotilu (fáze přípravy). Soupeřovo rozmístění se nedozví.
+ Hráči se střídají ve střelbě (fáze bitvy). Začíná zakladatel místnosti. Při zásahu
  (`HIT`) nebo potopení lodi (`SUNK`) střílí hráč znovu, při minutí (`MISS`) je na tahu soupeř.
  Po potopení lodi se políčka v jejím okolí označí jako „vedle“ (loď tam být nemůže).
+ Vyhrává hráč, který jako první potopí všechny lodě soupeře. Oba hráči se pak vracejí do lobby.

Když hráč během hry vypadne, hra se pozastaví a 60 sekund se čeká na jeho návrat. Vrátí-li se,
hra pokračuje ve stejném stavu; jinak je zrušena a soupeř se vrací do lobby.

// ================================================================
= Protokol

== Formát zpráv

Protokol je *textový nad TCP*, kódování ASCII (UTF-8), bez šifrování. Jedna zpráva je jeden
řádek:

```
LODE <typ> <operace> [parametr ...]\r\n
```

- Každá zpráva v obou směrech začíná *magic* `LODE` a mezerou. Řádek bez magic server
  i klient považují za cizí data a spojení okamžitě ukončí.
- Části zprávy jsou oddělené jednou mezerou, parametry samy mezery neobsahují.
- Zpráva končí `\r\n`. Server přijme i samotné `\n` (koncové `\r` odstraní), sám vždy posílá `\r\n`.
  Prázdné řádky se ignorují.
- Typ zprávy: `CMD` – příkaz klienta (a dvě zprávy serveru při navázání spojení),
  `ACK` – kladná odpověď na příkaz, `EVT` – událost, kterou server posílá sám,
  `ERR` – záporná odpověď.
- Maximální délka zprávy je 2048 bajtů (server) a 4096 bajtů (klient). Delší data bez konce
  řádku vedou k odpojení.
- Na každý příkaz klienta přijde právě jedna odpověď `ACK` nebo `ERR`; může ji doprovázet
  několik událostí `EVT`.
- Když se nic neděje, posílá klient jen `CMD PING` každé 3 sekundy a server odpovídá `ACK PONG`.

== Datové typy a struktury

#table(
  columns: (auto, 1fr),
  [Typ], [Popis],
  [`nick`], [Přezdívka hráče, regulární výraz `[A-Za-z0-9_-]{3,16}`. Hráče jednoznačně identifikuje.],
  [`název`], [Název místnosti, stejná pravidla jako `nick`.],
  [`id`], [Identifikátor místnosti, kladné celé číslo (desítkově).],
  [`x`, `y`], [Souřadnice políčka, celé číslo 0–9 (`x` sloupec, `y` řádek).],
  [`výsledek`], [Výsledek střely: `HIT` (zásah), `MISS` (vedle), `SUNK` (zásah a potopení lodi).],
  [`flotila`], [Rozmístění lodí: 9 záznamů `x,y,délka,orientace` oddělených středníkem. `x,y` je
    levé horní políčko lodi, `orientace` je `H` (vodorovně) nebo `V` (svisle). Příklad:
    `0,0,4,H;0,2,3,H;0,4,3,H;0,6,2,H;0,8,2,H;6,0,2,H;6,2,2,H;6,4,1,H;6,6,1,H`],
  [`místnost`], [Položka seznamu místností `id:název:obsazenost`, obsazenost je `1/2` nebo `2/2`.
    Příklad: `7:Arena1:1/2`],
  [`pole`], [Hrací pole jako 100 znaků po řádcích (index `y·10 + x`):
    `=` voda, `0`–`8` loď (pořadové číslo lodi), `X` zásah, `O` vedle.
    Pole soupeře obsahuje jen znaky `=`, `X`, `O` – jeho lodě se neprozrazují.],
)

== Zprávy klienta

Všechny zprávy klienta mají tvar `LODE CMD <operace> ...`. Sloupec „Stav“ udává stav relace na
serveru (viz @stavy), ve kterém je zpráva povolena.

#table(
  columns: (36mm, 31mm, 1fr),
  [Zpráva], [Stav], [Odpověď serveru],
  [`LOGIN <nick>`], [CONNECTED], [`ACK LOGIN <nick>` – přihlášen do lobby; \
    `ACK RECONNECT` + `EVT SYNC_STATE` (+ `EVT TURN`) – hráč se vrací do rozehrané hry; \
    `ERR NICK_TAKEN`, `ERR INVALID_NICK`],
  [`LIST_ROOMS`], [IN_LOBBY], [`ACK ROOMS <počet> [místnost ...]`],
  [`CREATE_ROOM <název>`], [IN_LOBBY], [`ACK ROOM_JOINED <id>` – místnost založena, hráč v ní čeká; \
    `ERR ROOM_LIMIT_REACHED`, `ERR SYNTAX_INVALID`],
  [`JOIN_ROOM <id>`], [IN_LOBBY], [`ACK ROOM_JOINED <id>` a hned `EVT GAME_START` oběma hráčům; \
    `ERR ROOM_NOT_FOUND`, `ERR ROOM_FULL`, `ERR SYNTAX_INVALID`],
  [`LEAVE_ROOM`], [WAITING_IN_ROOM], [`ACK LEFT` – místnost zrušena, hráč je zpět v lobby],
  [`LOGOUT`], [IN_LOBBY], [`ACK LOGOUT`, server pak spojení zavře],
  [`PLACE_SHIPS <flotila>`], [IN_GAME, příprava], [`ACK SHIPS_OK`; když jsou obě flotily potvrzené,
    následuje `EVT TURN` oběma; \ `ERR INVALID_PLACEMENT`, `ERR INVALID_STATE`],
  [`FIRE <x> <y>`], [IN_GAME, bitva, hráč na tahu], [`ACK FIRE_RES <x> <y> <výsledek>`, soupeř dostane
    `EVT OPP_FIRED`; po minutí `EVT TURN` oběma, po potopení poslední lodi `EVT GAME_OVER` oběma; \
    `ERR OUT_OF_BOUNDS`, `ERR ALREADY_FIRED`, `ERR GAME_PAUSED`, `ERR INVALID_STATE`, `ERR SYNTAX_INVALID`],
  [`PING`], [libovolný], [`ACK PONG`],
)

== Zprávy serveru

#table(
  columns: (62mm, 1fr),
  [Zpráva], [Význam],
  [`CMD ACK CONNECTION`], [Server přijal TCP spojení, klient má poslat `LOGIN`.],
  [`CMD REJECT FULL`], [Server je plný (dosažen limit hráčů); server spojení hned zavře.],
  [`EVT GAME_START <nick>`], [Hra začala, parametr je přezdívka soupeře. Začíná fáze přípravy.],
  [`EVT TURN <nick>`], [Na tahu je hráč `nick`. První `TURN` znamená začátek bitvy.],
  [`EVT OPP_FIRED <x> <y> <výsledek>`], [Soupeř vystřelil na moje pole.],
  [`EVT GAME_OVER <nick>`], [Konec hry, `nick` je vítěz. Oba hráči jsou zpět v lobby.],
  [`EVT OPP_DISCONNECTED`], [Soupeř vypadl, hra je pozastavena (čeká se max. 60 s).],
  [`EVT OPP_RECONNECTED`], [Soupeř se vrátil, hra pokračuje (v bitvě následuje `EVT TURN`).],
  [`EVT GAME_ABORTED`], [Hra byla zrušena (soupeř se nevrátil včas nebo byl vyhozen pro
    nevalidní zprávy). Hráč je zpět v lobby.],
  [`EVT SYNC_STATE <fáze> <soupeř> <na tahu> <moje pole> <pole soupeře>`],
    [Úplný stav hry po návratu hráče. `fáze` je `SETUP` (příprava) nebo `BATTLE` (bitva),
    `na tahu` je přezdívka, ve fázi přípravy `-`. Pokud moje pole obsahuje lodě, moje flotila už
    byla potvrzena.],
)

== Chybové kódy

Chyba má tvar `LODE ERR <kód>`. Chyby označené jako „strike“ se započítávají do počítadla
nevalidních zpráv; po *5* takových chybách server spojení ukončí (ve hře navíc hru zruší).

#table(
  columns: (auto, auto, 1fr),
  [Kód], [Strike], [Kdy vzniká],
  [`SYNTAX_INVALID`], [ano], [Neznámý příkaz, špatný počet parametrů, nečíselné nebo neplatné číslo,
    neplatný název místnosti.],
  [`INVALID_STATE`], [ano], [Příkaz, který v aktuálním stavu není povolen (např. `FIRE`, když hráč
    není na tahu, `LIST_ROOMS` ve hře, druhé `PLACE_SHIPS`).],
  [`INVALID_NICK`], [ano], [Přezdívka nesplňuje formát.],
  [`NICK_TAKEN`], [ne], [Přezdívku používá jiný připojený hráč. Při obnově spojení to znamená, že
    server o výpadku ještě neví – klient má to zkusit znovu.],
  [`ROOM_LIMIT_REACHED`], [ne], [Dosažen limit počtu místností.],
  [`ROOM_NOT_FOUND`], [ne], [Místnost s daným `id` neexistuje (mohla mezitím zaniknout).],
  [`ROOM_FULL`], [ne], [Místnost je už obsazená.],
  [`INVALID_PLACEMENT`], [ano], [Flotila nemá správné složení, loď přesahuje pole nebo se lodě
    dotýkají či překrývají.],
  [`OUT_OF_BOUNDS`], [ano], [Souřadnice střely mimo 0–9.],
  [`ALREADY_FIRED`], [ano], [Na políčko už se střílelo (tah hráči zůstává).],
  [`GAME_PAUSED`], [ne], [Střela v době, kdy je soupeř odpojený.],
)

Spojení server *ukončí bez odpovědi* také tehdy, když přijde řádek bez magic `LODE`, data delší
než 2048 bajtů bez konce řádku nebo když klient 10 sekund nic nepošle.

Klient odpojí server *při první* nevalidní zprávě: chybějící magic, neznámá zpráva, špatný počet
parametrů, hodnota mimo rozsah (souřadnice, výsledek, přezdívka, délka pole), nebo zpráva, která
nepatří do aktuálního stavu (např. `EVT TURN` v lobby, `ACK FIRE_RES` bez vlastní střely).
Hráči pak zobrazí důvod na přihlašovací obrazovce.

== Stavy a návaznost zpráv <stavy>

Server vede pro každé spojení *stav relace*. Na obrázku jsou přechody mezi stavy; v každém stavu je
navíc povoleno `PING` a jakákoli chyba protokolu může vést k odpojení.

#figure(
  kind: image,
  align(center, box(width: 160mm, height: 100mm, {
    dot((5mm, 15mm))
    label((10mm, 8mm), [TCP spojení], w: 20mm)
    arrow((7mm, 15mm), (19mm, 15mm))
    node((35mm, 15mm), [CONNECTED])
    node((35mm, 75mm), [IN_LOBBY])
    node((130mm, 15mm), [IN_GAME])
    node((130mm, 75mm), [WAITING_IN_ROOM], w: 34mm)

    arrow((35mm, 20mm), (35mm, 70mm))
    label((17mm, 45mm), [`LOGIN` \ `ACK LOGIN`], w: 26mm)

    arrow((51mm, 15mm), (114mm, 15mm))
    label((82.5mm, 10mm), [`LOGIN` vracejícího se hráče], w: 60mm)
    label((82.5mm, 20mm), [`ACK RECONNECT`], w: 30mm)

    arrow((51mm, 73mm), (113mm, 73mm))
    label((82mm, 69mm), [`CREATE_ROOM`], w: 30mm)
    arrow((113mm, 78mm), (51mm, 78mm))
    label((82mm, 82mm), [`LEAVE_ROOM`], w: 30mm)

    arrow((130mm, 70mm), (130mm, 20mm))
    label((148mm, 45mm), [soupeř vstoupil \ `EVT GAME_START`], w: 26mm)

    arrow((42mm, 70mm), (116mm, 20mm))
    label((60mm, 43mm), [`JOIN_ROOM` \ `EVT GAME_START`], w: 24mm)
    arrow((124mm, 20mm), (50mm, 70mm))
    label((108mm, 44mm), [`EVT GAME_OVER` / \ `EVT GAME_ABORTED`], w: 24mm)

    arrow((35mm, 80mm), (35mm, 92mm))
    label((25mm, 86mm), [`LOGOUT`], w: 16mm)
    dot((35mm, 94.5mm), r: 2.5mm, final: true)
    label((58mm, 96mm), [spojení ukončeno], w: 30mm)
  })),
  caption: [Stavy relace na serveru],
)

Hra (místnost) má vlastní fáze. Výpadek hráče hru pozastaví v libovolné fázi; během pauzy smí
připojený hráč dál rozmisťovat lodě, střílet ale nemůže.

#figure(
  kind: image,
  align(center, box(width: 160mm, height: 62mm, {
    dot((5mm, 12mm))
    arrow((7mm, 12mm), (13mm, 12mm))
    label((10mm, 3mm), [`GAME_START`], w: 20mm)
    node((29mm, 12mm), [PŘÍPRAVA \ `SETUP`])
    node((84mm, 12mm), [BITVA \ `BATTLE`])
    node((139mm, 12mm), [KONEC])
    node((84mm, 48mm), [PAUZA \ čekání na návrat], w: 40mm, fill: rgb("#fdebd3"))

    arrow((45mm, 12mm), (68mm, 12mm))
    label((56.5mm, 5mm), [obě flotily \ potvrzeny], w: 24mm)
    arrow((100mm, 12mm), (123mm, 12mm))
    label((111.5mm, 5mm), [potopena \ poslední loď], w: 24mm)

    arrow((81mm, 17mm), (81mm, 43mm), dash: "dashed")
    label((72mm, 29mm), [výpadek \ `OPP_DISC…`], w: 18mm)
    arrow((87mm, 43mm), (87mm, 17mm), dash: "dashed")
    label((96mm, 29mm), [návrat \ `OPP_RECON…`], w: 18mm)

    arrow((33mm, 17mm), (64mm, 44mm), both: true, dash: "dashed")
    label((38mm, 33mm), [výpadek / návrat], w: 26mm)

    arrow((104mm, 46mm), (135mm, 17mm), dash: "dashed")
    label((134mm, 35mm), [60 s bez návratu, \ výpadek i druhého hráče \ → `GAME_ABORTED`], w: 38mm)
  })),
  caption: [Fáze hry (plné šipky – běžný průběh, čárkované – výpadek)],
)

Přechod do fáze KONEC nastane také tehdy, když jeden z hráčů pošle 5 nevalidních zpráv, cizí
data nebo příliš dlouhou zprávu – server ho odpojí a soupeři pošle `EVT GAME_ABORTED`. Pokud
v pauze potvrdí flotilu i druhý hráč, hra přejde do bitvy, ale `EVT TURN` se pošle až po návratu
odpojeného hráče.

== Výpadky a obnova spojení

*Detekce výpadku.* Klient posílá `PING` každé 3 s. Klient považuje spojení za ztracené, když
5 s nepřijde žádná zpráva nebo nastane chyba soketu. Server považuje klienta za ztraceného, když
10 s nepřijdou žádná data nebo spojení skončí (EOF, chyba).

*Krátkodobý výpadek ve hře.*
+ Server zjistí výpadek, hru pozastaví a soupeři pošle `EVT OPP_DISCONNECTED`.
+ Klient bez zásahu hráče každé 2 s navazuje nové spojení a po `CMD ACK CONNECTION` pošle
  `LOGIN <nick>`. Dokud server o výpadku neví, odpovídá `ERR NICK_TAKEN` a klient to zkouší znovu.
+ Server hráče vrátí do hry: `ACK RECONNECT`, `EVT SYNC_STATE`, v bitvě `EVT TURN` oběma hráčům.
  Soupeř dostane `EVT OPP_RECONNECTED`.
+ Pokud hra mezitím skončila, server odpoví běžným `ACK LOGIN` a klient ukáže lobby se zprávou.

*Výpadek v lobby.* Server klienta po 10 s ticha odebere (případná čekající místnost zanikne).
Klient se automaticky znovu přihlásí (`ACK LOGIN`) a zůstane v lobby.

*Dlouhodobý výpadek.* Pokud se hráč do 60 s nevrátí, server hru zruší, soupeři pošle
`EVT GAME_ABORTED` a vrátí ho do lobby. Klient po 60 s neúspěšných pokusů přestane, vrátí se na
přihlašovací obrazovku se zprávou „Server je dlouhodobě nedostupný“ a další připojení je na hráči.

*Pád klienta.* Nově spuštěný klient se přihlásí stejnou přezdívkou; server ho podle přezdívky
vrátí do rozehrané hry stejně jako při krátkém výpadku.

== Ukázka komunikace

Začátek hry (`A` = Alice, `B` = Bob, `→` klient posílá, `←` přijímá):

```
A → LODE CMD LOGIN Alice                 A ← LODE ACK LOGIN Alice
A → LODE CMD CREATE_ROOM Arena1          A ← LODE ACK ROOM_JOINED 7
B → LODE CMD LIST_ROOMS                  B ← LODE ACK ROOMS 1 7:Arena1:1/2
B → LODE CMD JOIN_ROOM 7                 B ← LODE ACK ROOM_JOINED 7
                                         A ← LODE EVT GAME_START Bob
                                         B ← LODE EVT GAME_START Alice
A → LODE CMD PLACE_SHIPS 0,0,4,H;...     A ← LODE ACK SHIPS_OK
B → LODE CMD PLACE_SHIPS 0,0,4,H;...     B ← LODE ACK SHIPS_OK
                                         A,B ← LODE EVT TURN Alice
A → LODE CMD FIRE 0 0                    A ← LODE ACK FIRE_RES 0 0 HIT
                                         B ← LODE EVT OPP_FIRED 0 0 HIT
A → LODE CMD FIRE 5 5                    A ← LODE ACK FIRE_RES 5 5 MISS
                                         B ← LODE EVT OPP_FIRED 5 5 MISS
                                         A,B ← LODE EVT TURN Bob
```

Výpadek Boba a jeho návrat:

```
A ← LODE EVT OPP_DISCONNECTED
B → (nové spojení)
B ← LODE CMD ACK CONNECTION
B → LODE CMD LOGIN Bob
B ← LODE ACK RECONNECT
B ← LODE EVT SYNC_STATE BATTLE Alice Bob <moje pole> <pole soupeře>
A ← LODE EVT OPP_RECONNECTED
A ← LODE EVT TURN Bob
B ← LODE EVT TURN Bob
```

// ================================================================
= Implementace serveru

Server je napsán v C++20 nad BSD sokety (Linux), bez dalších knihoven. Kromě standardní knihovny
používá jen `epoll` a POSIX vlákna (přes `std::jthread`).

== Dekompozice do modulů

#table(
  columns: (auto, 1fr),
  [Soubor / třída], [Odpovědnost],
  [`Main.cpp`], [Zpracování parametrů příkazové řádky, vytvoření a spuštění serveru.],
  [`ServerConfig`], [Konfigurace: IP adresa, port, limit hráčů, limit místností, limit chyb.],
  [`Protocol.h`], [Konstanty protokolu (magic, limity, časové limity, velikost pole, složení
    flotily), texty všech zpráv serveru, názvy příkazů, pomocné funkce `parseInt` a `withMagic`.],
  [`TCPServer`], [Naslouchající soket, hlavní smyčka nad `epoll`, přijímání spojení, čtení dat
    klientů v lobby, kontrola nečinných klientů, odebírání klientů.],
  [`ClientContext`], [Stav jednoho spojení: soket, přezdívka, stav relace, místnost, přijímací
    buffer, počítadlo chyb, čas poslední aktivity; odesílání zpráv (`sendReply`).],
  [`ProtocolHandler`], [Společné zpracování dat: dělení bufferu na řádky, rozdělení na tokeny,
    kontrola magic, počítání chyb, kontrola délky zprávy.],
  [`CommandExec`], [Vykonání příkazu podle stavu relace (stavový automat lobby).],
  [`LobbyManager`], [Přihlašování a návrat do hry, přezdívky, seznam místností, zakládání
    a rušení místností, spouštění her, zpracování událostí od herních vláken.],
  [`GameRoom`], [Jedna hra ve vlastním vlákně: příprava, kontrola flotily, střelba, střídání tahů,
    pauza a návrat hráče, časové limity, ukončení hry.],
)

Vrstvy: *síťová* (`TCPServer`, `ClientContext::sendReply`) → *protokolová* (`ProtocolHandler`,
`Protocol.h`) → *aplikační* (`CommandExec`, `LobbyManager`, `GameRoom`).

== Paralelizace

- *Hlavní vlákno* obsluhuje naslouchající soket a všechny klienty mimo hru jedním `epoll`
  (edge-triggered, neblokující sokety). `epoll_wait` má časový limit 1 s, takže se pravidelně
  kontrolují nečinní klienti a události od her.
- *Každá hra* (`GameRoom`) běží ve vlastním vlákně `std::jthread` s vlastním `epoll`. Když se
  místnost zaplní, hlavní vlákno sokety obou hráčů odebere ze svého `epoll` a hra si je přidá do
  svého. Hry se tak navzájem neovlivňují a pomalá hra nebrzdí lobby.
- *Vlastnictví dat:* lobby data (místnosti, přezdívky, seznam her) používá jen hlavní vlákno.
  Kontexty hráčů ve hře používá jen herní vlákno, dokud je hře nevrátí.
- *Komunikace vláken:*
  - Herní vlákno hlásí konec hry, hráče vrácené do lobby a kontexty k odstranění přes callbacky do
    front chráněných mutexem. Hlavní vlákno je zpracuje v každé iteraci (`processGameEvents`).
  - Návrat hráče do hry předává hlavní vlákno herní místnosti metodou `tryReconnect` (chráněno
    mutexem). Herní vlákno nového klienta převezme v nejbližší iteraci své smyčky.

== Zpracování zpráv

Data čtená ze soketu se přidávají do bufferu klienta. Z bufferu se postupně vyjímají celé řádky,
dělí se na tokeny podle mezer a ověří se magic. Příkazy v lobby vykoná `CommandExec` podle stavu
relace, ve hře je zpracuje `GameRoom::executeCmd`. Nevalidní příkaz dostane chybovou odpověď
a zvýší počítadlo chyb. Rozmístění flotily se nejdřív celé ověří (počet a délky lodí, hranice,
dotyky) v lokální kopii pole a uloží se jen při úspěchu.

== Logování

Server vypisuje záznamy na standardní výstup (běžné události) a chybový výstup (varování) s
prefixem podle oblasti: `[SRV]` start serveru, `[CONN]` připojení, odpojení a časové limity,
`[AUTH]` přihlášení a návraty do hry, `[LOBBY]` místnosti, `[R#id]` průběh hry v místnosti
(začátek, rozmístění, výpadky, vítěz) a `[WARN]` nevalidní zprávy s počtem chyb.

// ================================================================
= Implementace klienta

Klient je napsán v Javě s grafickým rozhraním v JavaFX 21. Síťová komunikace používá jen
`java.net.Socket` ze standardní knihovny.

== Dekompozice do tříd

#table(
  columns: (auto, 1fr),
  [Balík / třída], [Odpovědnost],
  [`ShipsApplication`, `Launcher`], [Spuštění aplikace, přepínání obrazovek (`switchScene`,
    `showLogin`, `showLobby`), odpojení při zavření okna.],
  [`controller.LoginController`], [Přihlašovací obrazovka: validace IP, portu a přezdívky,
    zobrazení důvodu odpojení.],
  [`controller.LobbyController`], [Lobby: seznam místností (automaticky obnovovaný každé 3 s),
    založení, vstup a opuštění místnosti, odhlášení, informace o výpadku.],
  [`controller.GameController`], [Herní obrazovka: rozmístění lodí, střelba, zobrazení tahu,
    pauzy, výpadků, synchronizace stavu, konec hry. Hlídá, zda zprávy odpovídají fázi hry.],
  [`network.NetworkManager`], [Jediné spojení se serverem: připojení, čtení, odesílání, `PING`,
    obnova spojení, parsování a validace zpráv, předání událostí aktivnímu listeneru.],
  [`network.listener.*`], [Rozhraní událostí: `SEListener` (společné – chyba, odpojení, obnova
    spojení), `AuthListener`, `LobbyListener`, `GameListener`.],
  [`network.ProtocolException`], [Výjimka pro zprávu porušující protokol; vede k odpojení.],
  [`network.ServerErrors`], [Srozumitelné texty chybových kódů serveru.],
  [`model.GameSession`], [Přezdívka hráče a soupeře, záznam `RoomItem` pro seznam místností.],
  [`model.FleetSetupModel`], [Rozmisťování flotily: výběr lodi, otáčení, kontrola umístění,
    převod na formát protokolu.],
  [`components.BoardGrid`], [Komponenta hracího pole 10 × 10 (režim rozmisťování a režim střelby,
    zobrazení zásahů, potopených lodí, načtení pole ze `SYNC_STATE`).],
)

Vrstvy: *pohled* (FXML soubory `login-view`, `lobby-view`, `game-view`, komponenta `BoardGrid`)
→ *controllery* → *model* a *síťová vrstva* (`NetworkManager`). Controller aktivní obrazovky je
zároveň jediným listenerem síťových událostí.

== Vlákna a síťová vrstva

- *FX vlákno* – veškerý stav klienta i UI se mění jen zde. Žádná síťová operace na něm
  neblokuje.
- *Net-Connector* (jednovláknový `ScheduledExecutorService`) – blokující navázání spojení
  (časový limit 3 s) a pokusy o obnovu spojení s odstupem 2 s. Výsledek předává
  `Platform.runLater`.
- *Net-Reader* – pro každý soket vlastní vlákno, čte řádky (limit 4096 bajtů, časový limit čtení
  5 s) a předává je na FX vlákno. Zprávy a konec spojení starého soketu se ignorují.
- `PING` posílá `Timeline` každé 3 s, opakovaný `LOGIN` při `NICK_TAKEN` `PauseTransition`.

Každá přijatá zpráva se ověří (magic, počet parametrů, rozsahy hodnot, přezdívky hráčů, délka
a znaky pole) a podle typu se předá aktivnímu listeneru. Pokud aktuální obrazovka danou zprávu
neočekává, jde o chybu protokolu. Controllery navíc hlídají stav hry (např. výsledek střely bez
vlastní střely, střela soupeře v mém tahu) a v takovém případě vyhodí `ProtocolException`.

== Uživatelské rozhraní

- *Přihlášení* – IP adresa nebo hostname, port (výchozí 8765) a přezdívka; poslední hodnoty se
  předvyplní. Během připojování jsou pole zablokovaná, UI nezamrzá. Zobrazuje důvod odpojení
  (server nedostupný, plný, neodpovídá, neplatná zpráva, dlouhodobý výpadek).
- *Lobby* – seznam místností s obsazeností, založení místnosti (validace názvu), vstup do vybrané
  místnosti, čekání v místnosti, odhlášení. Při výpadku ukazuje stav obnovování.
- *Hra* – vlastní pole a pole soupeře, přezdívky obou hráčů, ukazatel tahu, stavová zpráva.
  Ve fázi přípravy dok s loděmi (popisek = délka), otáčení (tlačítko nebo pravé tlačítko myši),
  reset a potvrzení. Viditelně informuje o pauze kvůli výpadku soupeře, o vlastním výpadku a
  obnově spojení, o konci a zrušení hry.

== Logování

Klient vypisuje na standardní výstup odeslané příkazy (`[SEND]`), přijaté zprávy (`[RECV]`, bez
`PING`/`PONG`, jen tisknutelné znaky, zkrácené na 200 znaků) a události spojení (`[NET]` – ztráta
spojení, chyba protokolu).

// ================================================================
= Překlad a spuštění

== Požadavky

#table(
  columns: (auto, 1fr, auto),
  [Aplikace], [Požadavky], [Ověřeno],
  [Server], [Linux, kompilátor C++20 (g++ ≥ 11), CMake ≥ 3.28, pthreads],
    [Ubuntu 24.04, g++ 13.3, CMake 4.4],
  [Klient], [JDK ≥ 17, přístup k Maven Central při prvním překladu (Maven Wrapper stáhne
    Maven 3.8.5 a JavaFX 21.0.6). Windows i Linux.], [Temurin JDK 25, Windows 11],
)

== Server

```
cmake -S . -B build -DCMAKE_BUILD_TYPE=Release
cmake --build build
./build/ups_ships_server [ip] [port] [max_hracu] [max_mistnosti]
```

#table(
  columns: (auto, auto, 1fr),
  [Parametr], [Výchozí], [Rozsah],
  [`ip`], [`127.0.0.1`], [IPv4 adresa, na které server naslouchá (`0.0.0.0` = všechna rozhraní)],
  [`port`], [`8765`], [1–65535],
  [`max_hracu`], [`10`], [2–1000, celkový počet připojených klientů (lobby i hry)],
  [`max_mistnosti`], [`5`], [1–500, počet místností (čekajících i hraných)],
)

Parametry se zadávají zleva, vynechané mají výchozí hodnotu (např. `./ups_ships_server 0.0.0.0
10000`). Při neplatném parametru server vypíše nápovědu a skončí s návratovým kódem 1.

== Klient

V adresáři klienta (na Linuxu případně nejdřív `chmod +x mvnw`):

```
./mvnw clean compile javafx:run        # Linux
mvnw.cmd clean compile javafx:run      # Windows
```

Adresa a port serveru se zadávají v přihlašovací obrazovce.

// ================================================================
= Závěr

Výsledkem je funkční síťová hra Lodě pro dva hráče se serverem v C++ a klientem v JavaFX,
komunikující vlastním textovým protokolem nad TCP. Server obsluhuje současně více místností,
každou ve vlastním vlákně, a jeho IP adresa, port, limit hráčů a limit místností se nastavují
parametry. Obě aplikace se zotaví z krátkodobého výpadku sítě i pádu klienta bez zásahu hráče,
dlouhodobý výpadek oznámí a hráče z hry odeberou. Nevalidní zprávy obě strany odhalí a spojení
ukončí, server s tolerancí pěti chyb.

Řešení bylo ověřeno automatickým testem protokolu (nevalidní a náhodná data, chybné flotily,
opakované střely, výpadky v přípravě i v bitvě, tichý výpadek bez ukončení spojení, 60s limit,
uvolňování slotů a přezdívek, limity z parametrů), testem s klienty v GUI, kdy se výpadek sítě
simuloval TCP proxy zahazující pakety, a „zlým“ serverem posílajícím klientovi náhodná
a nesmyslná data.

Omezení: hráč je identifikován pouze přezdívkou (bez hesla), takže kdokoli se stejnou přezdívkou
může převzít hru odpojeného hráče. Server naslouchá jen na IPv4.

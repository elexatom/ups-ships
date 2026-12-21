#let autor = "Tomáš Elexa"
#let nazev = "Lodě | TCP"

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
  #text(size: 13pt)[KIV/UPS \ Semestrální práce]
  #v(10mm)
  #text(size: 26pt, weight: "bold")[Lodě TCP]
  #v(2mm)
  #text(size: 12pt)[#autor]
  #v(2mm)
  #datetime.today().display("[day]. [month]. [year]")
]

#pagebreak()
#outline(indent: auto)

// ================================================================
= Popis hry

Implementována je klasická hra *Lodě* pro dva hráče. Každý hráč má hrací pole
10 x 10 políček, sloupce i řádky jsou číslované 0–9 (souřadnice `x` je sloupec, `y` řádek).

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
  Po potopení lodi se políčka v jejím okolí označí jako "vedle".
+ Vyhrává hráč, který jako první potopí všechny lodě soupeře. Oba hráči se pak vracejí do lobby.

Když hráč během hry vypadne, hra se pozastaví a 60 sekund se čeká na jeho návrat. Vrátí-li se,
hra pokračuje ve stejném stavu; jinak je zrušena a soupeř se vrací do lobby.

// ================================================================
= Protokol

== Formát zpráv

Protokol je *textový nad TCP*, kódování ASCII (UTF-8), bez šifrování.

```
LODE <typ> <operace> [parametr ...]\r\n
```

- Každá zpráva v obou směrech začíná *magic* `LODE` a mezerou. Řádek bez magic server
  i klient považují za cizí data a spojení okamžitě ukončí.
- Části zprávy jsou oddělené jednou mezerou, parametry samy mezery neobsahují.
- Zpráva končí `\r\n`. Prázdné řádky se ignorují.
- Typ zprávy: `CMD` - příkaz klienta (a dvě zprávy serveru při navázání spojení),
  `ACK` - kladná odpověď na příkaz, `EVT` - událost, kterou server posílá sám, `ERR` - záporná odpověď.
- Maximální délka zprávy je 2048 bajtů (server) a 4096 bajtů (klient). Delší data bez konce
  řádku vedou k odpojení.
- Na každý příkaz klienta přijde právě jedna odpověď `ACK` nebo `ERR`; může ji doprovázet
  několik událostí `EVT`.
- Když se nic neděje, posílá klient jen `CMD PING` každé 3 sekundy a server odpovídá `ACK PONG`.

== Datové typy a struktury

#table(
  columns: (auto, 1fr),
  [Typ], [Popis],
  [`nick`], [Přezdívka hráče, regulární výraz `[A-Za-z0-9_-]{3,16}`.],
  [`název`], [Název místnosti, stejná pravidla jako `nick`.],
  [`id`], [Identifikátor místnosti, kladné celé číslo.],
  [`x`, `y`], [Souřadnice políčka, celé číslo 0-9 (`x` sloupec, `y` řádek).],
  [`výsledek`], [Výsledek střely: `HIT` (zásah), `MISS` (vedle), `SUNK` (zásah a potopení lodi).],
  [`flotila`], [Rozmístění lodí: 9 záznamů `x,y,délka,orientace` oddělených středníkem. `x,y` je
    levé horní políčko lodi.],
  [`místnost`], [Položka seznamu místností `id:název:obsazenost`, obsazenost je `1/2` nebo `2/2`.],
  [`pole`], [Hrací pole jako 100 znaků po řádcích (index `y·10 + x`):
    `=` voda, `0`-`8` loď (pořadové číslo lodi), `X` zásah, `O` vedle.
    Pole soupeře obsahuje jen znaky `=`, `X`, `O` - jeho lodě se neprozrazují.],
)

== Zprávy klienta

#table(
  columns: (36mm, 31mm, 1fr),
  [Zpráva], [Stav], [Odpověď serveru],
  [`LOGIN <nick>`], [CONNECTED], [`ACK LOGIN <nick>` - přihlášen do lobby \
    `ACK RECONNECT` + `EVT SYNC_STATE` (+ `EVT TURN`) \
    `ERR NICK_TAKEN`, `ERR INVALID_NICK`],
  [`LIST_ROOMS`], [IN_LOBBY], [`ACK ROOMS <počet> [místnost ...]`],
  [`CREATE_ROOM <název>`], [IN_LOBBY], [`ACK ROOM_JOINED <id>` - místnost založena, hráč v ní čeká \
    `ERR ROOM_LIMIT_REACHED`, `ERR SYNTAX_INVALID`],
  [`JOIN_ROOM <id>`], [IN_LOBBY], [`ACK ROOM_JOINED <id>` a hned `EVT GAME_START` hráčům \
    `ERR ROOM_NOT_FOUND|ROOM_FULL|SYNTAX_INVALID`],
  [`LEAVE_ROOM`], [WAITING_IN_ROOM], [`ACK LEFT` - místnost zrušena, hráč je zpět v lobby],
  [`LOGOUT`], [IN_LOBBY], [`ACK LOGOUT`, server pak spojení zavře],
  [`PLACE_SHIPS <flotila>`], [IN_GAME, příprava], [`ACK SHIPS_OK` \
    `EVT TURN` když jsou obě flotily potvrzené \ `ERR INVALID_PLACEMENT|INVALID_STATE`],
  [`FIRE <x> <y>`], [IN_GAME, bitva, hráč na tahu], [`ACK FIRE_RES <x> <y> <výsledek>` \ soupeř dostane
    `EVT OPP_FIRED`\  po minutí `EVT TURN`\ po potopení poslední lodi `EVT GAME_OVER` \
    `ERR OUT_OF_BOUNDS|ALREADY_FIRED|GAME_PAUSED|INVALID_STATE|SYNTAX_INVALID`],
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
  [`EVT OPP_FIRED <x> <y> <result>`], [Soupeř vystřelil na moje pole.],
  [`EVT GAME_OVER <nick>`], [Konec hry, `nick` je vítěz. Oba hráči jsou zpět v lobby.],
  [`EVT OPP_DISCONNECTED`], [Soupeř vypadl, hra je pozastavena (čeká se max. 60 s).],
  [`EVT OPP_RECONNECTED`], [Soupeř se vrátil, hra pokračuje (v bitvě následuje `EVT TURN`).],
  [`EVT GAME_ABORTED`], [Hra byla zrušena (soupeř se nevrátil včas nebo byl vyhozen pro
    nevalidní zprávy). Hráč je zpět v lobby.],
  [`EVT SYNC_STATE <fáze> <soupeř> <na tahu> <moje pole> <pole soupeře>`],
    [Úplný stav hry po návratu hráče.],
)

== Chybové kódy

Chyba má tvar `LODE ERR <kód>`. Chyby označené jako "strike" se započítávají do počítadla
nevalidních zpráv; po *5* takových chybách server spojení ukončí (ve hře navíc hru zruší).

#table(
  columns: (auto, auto, 1fr),
  [Kód], [Strike], [Kdy vzniká],
  [`SYNTAX_INVALID`], [ano], [Neznámý příkaz, špatný počet parametrů, nečíselné nebo neplatné číslo,
    neplatný název místnosti.],
  [`INVALID_STATE`], [ano], [Příkaz, který v aktuálním stavu není povolen (např. `FIRE`, když hráč
    není na tahu, `LIST_ROOMS` ve hře, druhé `PLACE_SHIPS`).],
  [`INVALID_NICK`], [ano], [Přezdívka nesplňuje formát.],
  [`NICK_TAKEN`], [ne], [Přezdívku používá jiný připojený hráč.],
  [`ROOM_LIMIT_REACHED`], [ne], [Dosažen limit počtu místností.],
  [`ROOM_NOT_FOUND`], [ne], [Místnost s daným `id` neexistuje (mohla mezitím zaniknout).],
  [`ROOM_FULL`], [ne], [Místnost je už obsazená.],
  [`INVALID_PLACEMENT`], [ano], [Flotila nemá validní formát.],
  [`OUT_OF_BOUNDS`], [ano], [Souřadnice střely mimo 0-9.],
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
  caption: [Fáze hry],
)

== Výpadky a obnova spojení

*Detekce výpadku.* Klient posílá `PING` každé 3 s. Klient považuje spojení za ztracené, když
5 s nepřijde žádná zpráva nebo nastane chyba socketu. Server považuje klienta za ztraceného, když
10 s nepřijdou žádná data nebo spojení skončí (EOF, chyba).

*Krátkodobý výpadek ve hře:*
+ Server zjistí výpadek, hru pozastaví a soupeři pošle `EVT OPP_DISCONNECTED`.
+ Klient bez zásahu hráče každé 2 s navazuje nové spojení a po `CMD ACK CONNECTION` pošle
  `LOGIN <nick>`. Dokud server o výpadku neví, odpovídá `ERR NICK_TAKEN` a klient to zkouší znovu.
+ Server hráče vrátí do hry: `ACK RECONNECT`, `EVT SYNC_STATE`, v bitvě `EVT TURN` oběma hráčům.
  Soupeř dostane `EVT OPP_RECONNECTED`.
+ Pokud hra mezitím skončila, server odpoví běžným `ACK LOGIN` a klient ukáže lobby.

*Výpadek v lobby.* Server klienta po 10 s ticha odebere (případná čekající místnost zanikne).
Klient se automaticky znovu přihlásí (`ACK LOGIN`) a zůstane v lobby.

*Dlouhodobý výpadek.* Pokud se hráč do 60 s nevrátí, server hru zruší, soupeři pošle
`EVT GAME_ABORTED` a vrátí ho do lobby. Klient se po 60 s vrátí na
přihlašovací obrazovku.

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

Server je napsán v C++20 nad BSD sockety (Linux), bez dalších knihoven. Kromě standardní knihovny
používá jen `epoll` a POSIX vlákna (přes `std::jthread`).

== Dekompozice do modulů

#table(
  columns: (auto, 1fr),
  [Soubor / třída], [Odpovědnost],
  [`Main.cpp`], [Zpracování parametrů příkazové řádky, vytvoření a spuštění serveru.],
  [`ServerConfig`], [Konfigurace: IP adresa, port, limit hráčů, limit místností, limit chyb.],
  [`Protocol.h`], [Konstanty protokolu (magic, limity, časové limity, velikost pole, složení
    flotily), texty všech zpráv serveru, názvy příkazů, pomocné funkce `parseInt` a `withMagic`.],
  [`TCPServer`], [Naslouchající socket, hlavní smyčka nad `epoll`, přijímání spojení, čtení dat
    klientů v lobby, kontrola nečinných klientů, odebírání klientů.],
  [`ClientContext`], [Stav jednoho spojení: socket, přezdívka, stav relace, místnost, přijímací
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

- *Hlavní vlákno* obsluhuje naslouchající socket a všechny klienty mimo hru jedním `epoll`
  (edge-triggered, neblokující sockety). `epoll_wait` má časový limit 1 s, takže se pravidelně
  kontrolují nečinní klienti a události od her.
- *Každá hra* (`GameRoom`) běží ve vlastním vlákně `std::jthread` s vlastním `epoll`. Když se
  místnost zaplní, hlavní vlákno sockety obou hráčů odebere ze svého `epoll` a hra si je přidá do
  svého. Hry se tak navzájem neovlivňují a pomalá hra nebrzdí lobby.
- *Vlastnictví dat:* lobby data (místnosti, přezdívky, seznam her) používá jen hlavní vlákno.
  Kontexty hráčů ve hře používá jen herní vlákno, dokud je hře nevrátí.
- *Komunikace vláken:*
  - Herní vlákno hlásí konec hry, hráče vrácené do lobby a kontexty k odstranění přes callbacky do
    front chráněných mutexem. Hlavní vlákno je zpracuje v každé iteraci (`processGameEvents`).
  - Návrat hráče do hry předává hlavní vlákno herní místnosti metodou `tryReconnect` (chráněno
    mutexem). Herní vlákno nového klienta převezme v nejbližší iteraci své smyčky.

== Zpracování zpráv

Data čtená ze socketu se přidávají do bufferu klienta. Z bufferu se postupně vyjímají celé řádky,
dělí se na tokeny podle mezer a ověří se magic. Příkazy v lobby vykoná `CommandExec` podle stavu
relace, ve hře je zpracuje `GameRoom::executeCmd`. Nevalidní příkaz dostane chybovou odpověď
a zvýší počítadlo chyb. Rozmístění flotily se nejdřív celé ověří (počet a délky lodí, hranice,
dotyky) v lokální kopii pole a uloží se jen při úspěchu.

// ================================================================
= Implementace klienta

Klient je napsán v Javě s grafickým rozhraním v JavaFX 21. Síťová komunikace používá jen
`java.net.Socket` ze standardní knihovny.

== Dekompozice do tříd

#table(
  columns: (auto, 1fr),
  [Balík / třída], [Odpovědnost],
  [`ShipsApplication`, `Launcher`], [Spuštění aplikace, přepínání obrazovek a odpojení při zavření okna.],
  [`controller.LoginController`], [Přihlašovací obrazovka: validace IP, portu a přezdívky.],
  [`controller.LobbyController`], [Lobby: seznam místností (automaticky obnovovaný každé 3 s),
    založení, vstup a opuštění místnosti, odhlášení, informace o výpadku.],
  [`controller.GameController`], [Herní obrazovka: rozmístění lodí, střelba, zobrazení tahu,
    pauzy, výpadků, synchronizace stavu, konec hry. Hlídá, zda zprávy odpovídají fázi hry.],
  [`network.NetworkManager`], [Jediné spojení se serverem: připojení, čtení, odesílání, ping,
    obnova spojení, parsování a validace zpráv, předání událostí aktivnímu listeneru.],
  [`model.GameSession`], [Přezdívka hráče a soupeře, záznam `RoomItem` pro seznam místností.],
  [`model.FleetSetupModel`], [Rozmisťování flotily: výběr lodi, otáčení, kontrola umístění,
    převod na formát protokolu.],
  [`components.BoardGrid`], [Komponenta hracího pole 10 x 10.],
)

Vrstvy: *pohled* (FXML soubory `login-view`, `lobby-view`, `game-view`, komponenta `BoardGrid`)
→ *controllery* → *model* a *síťová vrstva* (`NetworkManager`). Controller aktivní obrazovky je
zároveň jediným listenerem síťových událostí.

== Vlákna a síťová vrstva

- *FX vlákno* - veškerý stav klienta i UI se mění jen zde. Žádná síťová operace na něm
  neblokuje.
- *Net-Connector* blokující navázání spojení (časový limit 3 s) a pokusy o obnovu spojení.
- *Net-Reader* - pro každý socket vlastní vlákno, čte řádky a předává je na FX vlákno.

== Uživatelské rozhraní

- *Přihlášení* - IP adresa nebo hostname, port a jméno.
- *Lobby* - seznam místností s obsazeností, založení místnosti (validace názvu), ...
- *Hra* - vlastní pole a pole soupeře. Ve fázi přípravy lišta s loděmi, otáčení (tlačítko nebo pravé tlačítko myši),
  reset a potvrzení. Viditelně informuje o pauze kvůli výpadku soupeře, o vlastním výpadku a
  obnově spojení, o konci a zrušení hry.

// ================================================================
= Překlad a spuštění

== Požadavky

#table(
  columns: (auto, 1fr),
  [Aplikace], [Požadavky],
  [Server], [Linux, kompilátor C++20, CMake 3.28],
  [Klient], [Java 21, Maven 3.8.5 a JavaFX 21, Windows i Linux],
)

== Server

```
cmake -S . -B build -DCMAKE_BUILD_TYPE=Release
cmake --build build
./build/ups_ships_server [ip] [port] [max_hracu] [max_mistnosti]
```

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

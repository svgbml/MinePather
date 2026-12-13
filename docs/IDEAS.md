# Ideeën voor MinePather

Een lijst met verbeteringen en nieuwe functies, gebaseerd op de stand van 12 december 2026 (versie 0.3.0). Elk idee heeft een grootte: **klein** (een middag), **middel** (een paar dagen) of **groot** (een week of meer). Binnen elk onderdeel staat het belangrijkste bovenaan.

## 1. De planner: sprongen die nog misgaan

1. **Neo-3 betrouwbaar maken** (middel). In de laatste run van de springbaan haalt `25-neo-3` 26%; alle andere stations halen 100%. Een neo rond een muur van drie blokken vraagt meer dan één draai in de lucht. Laat de neo-zet twee draaimomenten kiezen, of laat de fijnafstemming het draaimoment per tick verschuiven.
2. **Ontbrekende invoertechnieken** (groot, in stappen). Sectie 10 van [PARKOUR_JUMPS.md](PARKOUR_JUMPS.md) noemt wat de planner nog niet kan:
   - aanlopen in stappen van 1 tick in plaats van 4 (headhitters, 1bm 4b, ladderlancering);
   - 45°-strafe voor de langste sprongen;
   - burst: sneak loslaten en meteen springen, voor randsprongen zonder aanloop;
   - sneaken aan het eind van een sprong, voor ladders;
   - springen of W alleen op sommige ticks (jump jam, pessi, fmm);
   - achteruit lopen en dan vooruit springen, voor achterwaarts momentum.

   Begin met de 1-tick-aanloop: die helpt de meeste sprongen.

   *Geprobeerd op 13 december:* 45°-strafe (afzet, aanloop en zweefvlucht) en een aanloopzet van 1 tick, elk als extra zet. Geen station faalt zonder en slaagt met: `25-neo-3` haalde 39 van 40 zonder, 36 van 40 met de 1-tick-aanloop en 38 van 40 met 45°-strafe; de nieuwe proefsprongen backwalled 1bm en 2bm 4+0.5 en 1bm 5-1 bleven 0 van 5, met en zonder. Daarom is geen van beide toegevoegd. Een volgende poging heeft eerst een station nodig dat aantoonbaar alleen met de techniek lukt.
3. **Echte parkourkaarten uitzoeken** (middel). Op 11 december haalde Parkour Limbo 20 van 88 levels en Doomsday Parkour 12 van 23 stages; Ascend haalde in de laatste run 63 van 63. Loop de mislukte stages na, benoem per stage welk sprongtype ontbreekt en bouw van elk type een station in de springbaan. Zo wordt elke mislukking een test.
4. **Geen val zonder uitweg** (middel, *gedaan op 12 december*: een deelplan dat eindigt onder een val waar de zoektocht niet uit kwam, stopt vóór de val en verbiedt die uitweg via DeadEnds; zie `NoWayOutTest`). In de grot van de kaartbatch laat `#goto` de speler drie blokken in een mijnschacht vallen. Daaruit leidt alleen een sprintsprong over lava, langs een strook van 0,4 breed. De zoektocht vindt die sprong niet op tijd en de speler zit vast. Controleer vóór een val dat er vanaf de landingsplek een route verder is, of maak zo'n val in de grove kaart duurder.
5. **Valschade per sprong in de mod** (klein). Het lab kent `--fall-damage N`, de mod alleen `#ignorefall`. [DECISIONS.md](DECISIONS.md) noemt ook 'tot N harten per sprong' en 'nooit onder N harten'. Zet die als schuif in de instellingen, zodat een survivalspeler een korte route met wat schade kan kiezen.
6. **Sneller eerste plan op een nieuwe kaart** (middel). De grove kaart wordt nu bij elke nieuwe kaart, elk nieuw doel of een groter gebied opnieuw gebouwd. Werk alleen de chunks bij die veranderd zijn, of bewaar de grove kaart van een parkourkaart op schijf.

   *Deels gedaan op 12 december:* de standplekken van de gidskaart (`StandCells`) blijven bewaard zolang blokken en gebied gelijk blijven, zodat een nieuw doel, een verbod of een nieuw effect alleen de afstanden opnieuw berekent: 510 → 400 ms voor een nieuw doel en 500 → 400 ms na een verbod in een gebied van 256 blokken (GuideBench reuse). Bij het allereerste plan scheelt het niets: daar wachten de grove kaart (80 tot 160 ms), de standplekken (30 tot 45 ms) en de zoektocht van de gidskaart (115 tot 145 ms) (FirstPlanBench). Een zoektocht die stopt zodra de speler bereikt is, gaf in die gebieden geen winst en is weggelaten. De grove kaart per chunk bijwerken is niet gedaan.
7. **Lag en terugzetten op servers** (middel). Een server kan de speler terugzetten (rubberbanding) of later laten aankomen dan voorspeld. Herken een plotselinge positiesprong, wacht een paar ticks en plan dan opnieuw vanaf de echte positie.
8. **Geleerde heuristiek** (groot). Al genoemd in [DECISIONS.md](DECISIONS.md): een model dat zetten ordent op basis van geëxporteerde kaarten. Pas zinvol als de zetten uit punt 2 er zijn.

   *Klein experiment op 13 december, niet behouden:* een lineaire correctie op de schatting van de gidskaart (snelheid langs en dwars op de route, op de grond, verticale snelheid, en de schatting zelf), geleerd uit 6.711 ticks van gevonden plannen op de springbaan. De fout van de schatting zakte van 20 naar 14 ticks, maar de planner werd slechter: 324 van 333 pogingen gehaald in plaats van 333, en 335 in plaats van 94 ms per poging. Zonder de schatting zelf als kenmerk: 327 van 333, 103 in plaats van 93 ms. Een betere schatting maakt de gewogen A* (gewicht 2) niet sneller.

## 2. De mod: nieuwe functies

1. **Instellingen en checkpoints bewaren** (klein). Moeilijkheid, `ignorefall`, `doors`, zoektijd en checkpoints zijn na een herstart weg. Bewaar ze in `.minecraft/config/minepather.json`, checkpoints per wereld of server.
2. **Moeilijkheid op de lijn tonen** (klein). Kleur elk stuk van de route naar de moeilijkheid van de sprong: blauw voor lopen, geel tot rood voor zware sprongen. Dan ziet de speler meteen waar het lastige stuk zit.
3. **Coachmodus voor de openbare editie** (middel). De openbare editie tekent alleen de route. Toon daarnaast welke toetsen de speler nu moet indrukken ('sprint', 'spring nu', 'draai naar links') en een spookspeler die de sprong voordoet. Zo leert de speler de sprong in plaats van alleen de lijn te volgen.
4. **Splittijden** (klein). Het plan kent de verwachte tijd per checkpoint. Toon bij elke checkpoint het verschil tussen de eigen run en het plan, zoals een speedruntimer.
5. **Meer kaartmechanieken** (middel). Nu worden `tp` en `effect` uit commandoblokken gelezen. Volgende stappen:
   - levitation en slow falling (*gedaan op 13 december*, stations 110 en 111);
   - eenvoudige voorwaarden zoals `@p[distance=..3]` en `@a[dx=..]`, en herhalende commandoblokken die een gebied bewaken (*gedaan op 13 december*, stations 112 tot 114);
   - knoppen die met redstone een deur of brug openen. *Niet gedaan:* een knop houdt de deur 1 tot 1,5 seconde open, dus de natuurkunde en de gidskaart moeten blokken kennen die veranderen terwijl een plan speelt; opnieuw plannen na het drukken duurt te lang. Een hendel (die open blijft) is een haalbare eerste stap.
6. **Triggers op servers met de hand aangeven** (middel). Op een server ziet de client niet wat commandoblokken doen. Laat de speler een knop of drukplaat markeren als 'teleporteert naar x y z' of 'geeft jump boost'.
7. **Waypoints importeren** (klein tot middel). Lees waypoints van Xaero's Minimap of JourneyMap en bied ze aan als doel of checkpoint.
8. **Nederlandse vertaling** (klein). Er is alleen `en_us.json`. Voeg `nl_nl.json` toe voor menu, knoppen en toetsnamen. De chatmeldingen staan nu als vaste tekst in de code; die moeten daarvoor eerst naar vertaalsleutels.
9. **Blokken plaatsen en breken** (groot, optioneel). Een speler kan een gat overbruggen of een blok weghalen. Als aparte instelling (standaard uit) maakt dit routes mogelijk waar nu geen pad is. Op parkourkaarten blijft het uit.

## 3. Minecraft-versies en uitbrengen

1. **Ontbrekende versies** (klein per versie): 1.20.2 en 1.21.2 tot 1.21.3. Vaak volstaan een `gradle.properties` en een paar `//?`-voorwaarden.
2. **1.8.9 via Legacy Fabric of Ornithe** (groot). Veel parkourspelers en de meeste parkourservers zitten nog op 1.8.9. Sectie 9 van [PARKOUR_JUMPS.md](PARKOUR_JUMPS.md) somt de natuurkundige verschillen al op; `MoveRules` kan ze opnemen.
3. **Minecraft 26.x** (middel). Vraagt Java 25 voor het bouwen; zet dat in een aparte bouwstap zodat de rest op JDK 21 blijft.
4. ~~**Uitbrengen op Modrinth en CurseForge**~~ Vervallen: de code is grotendeels met AI geschreven, en Modrinth weigert projecten die vooral uit AI-output bestaan. De jars blijven alleen op GitHub.

## 4. Testen en gereedschap

1. **Automatische tests bij elke push** (klein). Draai de tests van `core` en `course check` in GitHub Actions. `course run --trials 10` kan 's nachts draaien, met een melding als een station onder 100% zakt.
2. **3D-weergave van een plan** (middel). Een HTML-pagina die een geëxporteerde kaart en de geplande route toont, tick voor tick af te spelen. Dat maakt een mislukte sprong in het lab veel sneller te begrijpen dan een tekstspoor.
3. **Lablog opsplitsen** (klein). [LAB_LOG.md](LAB_LOG.md) is ruim 3.000 regels. Bewaar de ruwe tabellen per maand in een eigen bestand of als CSV en houd alleen de totalen in het hoofdbestand.
4. **README-status bijwerken** (klein). De README zegt nog 'milestone 1' en 'de commando's zijn nog niet in een wereld geprobeerd'. Dat klopt niet meer met versie 0.3.0.

## 5. Code

1. **Grote klassen opdelen** (middel). `GuideMap.java` (ruim 1.500 regels) en `Driver.java` (ruim 900 regels) doen elk meerdere dingen. Splits bijvoorbeeld de grove kaart in 'standplekken zoeken' en 'afstanden berekenen', en de driver in 'plan afspelen' en 'opnieuw plannen'.

   *Deels gedaan op 13 december:* `GuideMap` is gesplitst in `StandCells` (standplekken zoeken), `JumpProfile` (sprongprofiel) en `GuideMap` (afstanden, nu ruim 1.200 regels). Uit `Driver` zijn `Keys`, `PlayerState` en `DoorOpener` gehaald (nu ruim 900 regels). De splitsing van de driver in 'plan afspelen' en 'opnieuw plannen' is niet gedaan: die delen bijna alle velden, en zonder test in het spel is het risico op ander gedrag te groot.
2. **Openstaand werk vastleggen** (klein). De lavafix in `GuideMap.java`, `GuideHazardTest` en `MapBatch` staan nog niet in een commit.

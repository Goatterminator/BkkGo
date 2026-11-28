# BKK Menetrend

Natív Android-alkalmazás (Kotlin + Jetpack Compose) Budapest közösségi közlekedéséhez: útvonaltervezés, megállói indulások, közeli megállók, kedvencek, forgalmi hírek — **internet nélkül is**.

> Nem a BKK Zrt. hivatalos alkalmazása. Az adatok a BKK nyílt adatforrásaiból származnak.

## Letöltés (APK)

**[release/BKK-Menetrend-1.4.1.apk](release/BKK-Menetrend-1.4.1.apk)** (~27 MB, Android 8.0+, ARM telefonok)

GitHubon a fájl oldalán a **„View raw”** gombbal tölthető le. Frissítésként telepíthető a korábbi verziók fölé.

Telepítés: töltsd le a telefonra, nyisd meg, és engedélyezd az „Ismeretlen forrásból származó alkalmazások telepítése” opciót a böngésződnek/fájlkezelődnek.

## Képernyők

| Első indítás | Főoldal | Tervezés | Útvonal | Megálló |
|---|---|---|---|---|
| ![](docs/screenshots/01_onboarding.png) | ![](docs/screenshots/10b_home_with_favorites.png) | ![](docs/screenshots/06_planner_results.png) | ![](docs/screenshots/07_journey_detail.png) | ![](docs/screenshots/08_stop_departures.png) |

| Kedvencek | Offline csomag | Megjelenés | Sötét mód | Nagy betű |
|---|---|---|---|---|
| ![](docs/screenshots/09_favorites.png) | ![](docs/screenshots/11_offline_package.png) | ![](docs/screenshots/13_appearance.png) | ![](docs/screenshots/15_home_dark.png) | ![](docs/screenshots/16_home_dark_large_font.png) |

| Játékok | Éjszakai járat (3D) | Vonalkvíz | Megállógyűjtő |
|---|---|---|---|
| ![](docs/screenshots/17_games_hub.png) | ![](docs/screenshots/18b_game_runner_play.png) | ![](docs/screenshots/19_game_quiz.png) | ![](docs/screenshots/20_collection.png) |

(A képernyőképek automatikus tesztből készülnek, ahol a térkép helyén szürke helyőrző látszik.)

## Funkciók

- **Útvonaltervezés teljesen offline**: indulási vagy érkezési időre, átszállásokkal, gyaloglással és várakozással. Az algoritmus (RAPTOR) a telefonon fut, ~50 ms alatt.
- **Megállói indulások**: menetrend szerint mindig; online és API-kulccsal valós idejű előrejelzéssel. Az élő adatot zöld „élő” jelölés, a menetrendit óra ikon jelzi. 2 percnél régebbi előrejelzés és 3 percnél régebbi járműpozíció nem jelenik meg élőként.
- **Közeli megállók** listában és térképen, **kedvenc megállók, vonalak és útvonalak**, gyakori útvonalak a főoldalon.
- **Forgalmi hírek** (csak online), értesítés a kedvenc vonalakat érintő változásokról.
- **Indulás előtti emlékeztető** (2/5/10/15 perc); online állapotban a vonalakat érintő változást is jelzi.
- **Lépcsőmentes szűrő** a GTFS `wheelchair_boarding` és `wheelchair_accessible` adatai alapján.
- **Térkép** (MapLibre + OpenFreeMap): megállók, útvonalak, élő járművek irány-nyíllal; opcionális **3D nézet** döntött kamerával és 3D épületekkel.
- **Személyre szabás**: téma (rendszer/világos/sötét, valódi fekete), 10 kiemelőszín, sarkok, betűméret, kompakt elrendezés, hivatalos vagy egységes vonalszínek, főoldali blokkok ki-be kapcsolása.
- **Játék fül** (offline is):
  - **Éjszakai járat (3D)**: busszal, villamossal vagy trolival száguldasz egy kanyargós városi úton; sávváltás koppintással vagy húzással, autók és útakadályok kerülése, jegygyűjtés, utasfelvétel a valódi BKK megállóneveket viselő megállókban, egyre gyorsuló tempó, 3 élet, rekord.
  - **Vonalkvíz**: 10 kérdés a valódi menetrendből (végállomások, megállók, vonalak).
  - **Megállógyűjtő**: GPS-alapú „pecsét” a megállókban (80 m-en belül), arany jelölés a térképen, vonalankénti haladás, 12 kitüntetés.
  - **Várakozás közben**: a megálló vagy útvonal oldaláról indítva visszaszámlálás fut a járat indulásáig, 1 perccel előtte rezgéses figyelmeztetéssel.
- Egyértelmű **online/offline állapot** és az adatok utolsó frissítése mindenhol.

## Adatforrások

| Adat | Forrás | Kulcs kell? | Offline |
|---|---|---|---|
| Megállók, vonalak, menetrend | BKK GTFS: `https://go.bkk.hu/api/static/v1/public-gtfs/budapest_gtfs.zip` | nem | igen |
| Élő indulások | BKK FUTÁR API (`arrivals-and-departures-for-stop`) | **igen** | nem |
| Járműpozíciók, forgalmi hírek | BKK GTFS-Realtime (`VehiclePositions.pb`, `Alerts.pb`) | **igen** | nem |
| Alaptérkép | OpenFreeMap (© OpenMapTiles, © OpenStreetMap) | nem | csak a megnézett területek gyorsítótára |

## API-kulcsok beállítása

A forráskód **nem tartalmaz kulcsot**.

### BKK (valós idejű adatok): ingyenes

1. Regisztrálj: <https://opendata.bkk.hu> → kérj API-kulcsot.
2. Két lehetőség:
   - **Az appban**: Beállítások → *Valós idejű adatok* → kulcs beírása → *Mentés és ellenőrzés*. A kulcs csak a telefonon tárolódik.
   - **Build-időben**: a projekt gyökerében lévő `local.properties` fájlba (ez nincs verziókezelve):
     ```
     BKK_API_KEY=a_te_kulcsod
     ```
     vagy környezeti változóként: `BKK_API_KEY=... ./gradlew assembleRelease`.

Kulcs nélkül minden menetrendi funkció működik; az élő adatok helyén magyarázó üzenet jelenik meg.

### Térkép

Nem kell kulcs és bankkártya sem. Az OpenFreeMap stílusok (`positron`, sötét módban `dark`) a `app/build.gradle.kts` → `MAP_STYLE_LIGHT` / `MAP_STYLE_DARK` mezőben cserélhetők.

## Offline adatok frissítése

- **A telefonon**: *Offline csomag* → *Offline csomag letöltése*. A hivatalos GTFS-t (~70 MB) tölti le alapból csak Wi-Fi-n, majd a telefonon feldolgozza (1–3 perc). Hiba esetén a régi adat megmarad. Heti automatikus frissítés is bekapcsolható (Wi-Fi + töltés).
- **Az APK-ba épített alapadat frissítése** (fejlesztőknek):
  ```bash
  curl -L -o gtfs-core/build/budapest_gtfs.zip https://go.bkk.hu/api/static/v1/public-gtfs/budapest_gtfs.zip
  ./gradlew :gtfs-core:compileTimetable -Pgtfs=gtfs-core/build/budapest_gtfs.zip
  ```
  Ez felülírja az `app/src/main/assets/timetable.bin` fájlt (~1,8 MB, a teljes menetrend: ~2500 megállócsoport, 407 vonal, 313 ezer járat).

## APK újraépítése

Szükséges: JDK 17+, Android SDK (platform 35, build-tools 35).

```bash
echo "sdk.dir=/path/to/Android/sdk" > local.properties   # ha nincs ANDROID_HOME
./gradlew :app:assembleRelease
# kimenet: app/build/outputs/apk/release/app-release.apk
```

Aláírás: ha létezik `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`), azzal ír alá; különben a gép debug kulcsával. **Fontos**: frissítéskor ugyanazzal a kulccsal kell aláírni, különben a telefonon előbb el kell távolítani a régi verziót. A mellékelt APK egy ideiglenes debug kulccsal készült, ezért saját kulcsra váltáskor egyszer újra kell telepíteni.

Tesztek:
```bash
./gradlew :gtfs-core:test          # CSV, útvonaltervező és indulások valós BKK adaton
./gradlew :app:testDebugUnitTest   # teljes UI végigjárás (Robolectric), képernyőképek: docs/screenshots
```

## Felépítés

```
gtfs-core/   tiszta Kotlin: GTFS fordító, tömör bináris formátum, RAPTOR tervező, indulások, keresés
app/         Android: Compose UI, Room (kedvencek), DataStore (beállítások), WorkManager
             (offline csomag, emlékeztetők, forgalmi figyelés), OkHttp + saját GTFS-RT dekóder, MapLibre
```

## Változások

- **1.4.1**: A térkép felirata egyértelmű: „X jármű a környéken · Y élőben összesen”; a felirat sorai nem csúsznak el.
- **1.4.0**: Becsült járműpozíciók minden járműre (Beállítások → Becsült járműpozíciók, alapból be): API-kulcs nélkül vagy offline a járművek a menetrend alapján, az útvonal valódi geometriája mentén folyamatosan mozognak (közelről ~2×/mp), 3D-ben is. Kulccsal online élő adat, a hiányzó vonalakra (metró) és offline állapotban becslés. Mindig „becslés”-ként jelölve (áttetsző, szaggatott keret, felirat). Vonal- és járatoldalon is.
- **1.3.2**: A BKK élő adataiban nincs pozíció a föld alatti metrókra, ezért a metrók helyzetét a menetrendből becsüljük (megállók közötti interpoláció). Jelölés: áttetsző, szaggatott keretes jelvény és „metrók: menetrend szerinti becslés” felirat; ha egy metróvonalra élő pozíció érkezik, az élvez elsőbbséget. Offline is működik.
- **1.3.1**: Metrók is 3D-ben a térképen: hosszú, tagolt szerelvények a vonal színében, áttetszően (a föld alatt járnak); az M1 rövidebb. Csak ha a BKK valós idejű adata tartalmazza a pozíciójukat.
- **1.3.0**: Részletes 3D járműmodellek a térképen (ablaksor oszlopokkal, ajtók, kerekek, lámpák, viszonylatjelző, csuklók, klíma, villamos-pantográf, troli-rudak); csak közeli, képernyő körüli járművekre a gyorsaságért. Az iránytű lejjebb került, nem takarja az állapotsor.
- **1.2.0**: Térkép: közelről (kb. 16-os nagyítástól) a járművek 3D testként, menetirányba fordítva, a vonal színében; távolról a számos jelvény marad. Éjszakai járat: magasabb kamera, látható tető, finomabb út.
- **1.1.1**: A forgalmi hírek HTML-jelölései helyett formázott szöveg (félkövér, felsorolás), nagybetűs címek, kinyitható leírás, link a bkk.hu-ra; tiszta szöveg az értesítésekben.
- **1.1.0**: Játék fül (3D Éjszakai járat, Vonalkvíz, Megállógyűjtő, visszaszámlálás). Javítva: a valós idejű adatok (forgalmi hírek, járműpozíciók) beolvasása „Csonka protobuf” hibával leállt; a dekódert a Google hivatalos GTFS-Realtime könyvtárával készült tesztüzenetek ellenőrzik.
- **1.0.0**: első kiadás.

## Ismert korlátozások

- **Valós idejű funkciók**: a BKK kulcsot a szerver elfogadta (felhasználói teszt), a GTFS-Realtime dekódolás egységtesztelt. Az élő FUTÁR indulási előrejelzések formátumát a fejlesztői környezetből kulcs nélkül nem lehetett élesben ellenőrizni; eltérés esetén menetrendi adatok jelennek meg magyarázattal.
- **Offline alaptérkép**: az OpenFreeMap tömeges előre letöltést nem kínál, ezért az app csak a megnézett területeket tárolja (max. 200 MB). Internet nélkül a megállók és vonalak a térképen ekkor is látszanak, alaptérkép nélkül. Saját vektoros **MBTiles** fájl importálható (OpenMapTiles séma, pl. Planetilerrel készített Budapest-kivágat); ez kísérleti funkció.
- A **Google Maps** a felhasználó kérésére nem került be (bankkártyás regisztrációt igényel), és az SDK offline térképet sem kínál.
- **Címkeresés** csak online működik (a telefon rendszer-geokódolója); megálló offline is kereshető.
- A gyaloglási idő légvonalból becsült (×1,3 kerülőfaktor), nem utcahálózat alapú.
- Az akadálymentességi szűrő annyira pontos, amennyire a BKK adatai; „nincs adat” jelölésű megállót kizárunk.
- A kiadott APK-t nem próbáltuk ki fizikai telefonon vagy emulátoron (a fejlesztői környezetben nem volt emulátor). A felületet Robolectric-alapú automatikus végigjárás ellenőrizte; a MapLibre natív térkép csak valódi eszközön fut.

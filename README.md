# launcher-androidtv

Una home minimale per Android TV e Google TV, scritta da zero. Niente righe
sponsorizzate, niente anteprime video che partono da sole, niente consigliati.
Solo le app che vuoi, il tuo sfondo e il "Continua a guardare" vero.

Sviluppata e provata su una **TCL 55" con Android TV 11 (API 30, armeabi-v7a)**.

## Caratteristiche

- Righe orizzontali in stile Google TV: Continua a guardare, Sorgenti, Riprendi, Preferite, Tutte le app
- **Sorgenti**: TV, HDMI, AV lette dal TV Input Framework; un clic e la TV passa a quell'ingresso
- **Continua a guardare** letto dal TvProvider di sistema, con i poster originali
- **Riprendi**: le app aperte di recente, registrate dal launcher stesso
- Tile in vetro: semitrasparenti sopra lo sfondo, con bordo colorato sul focus
- Sfondo personale e meteo accanto all'orologio
- Tutta la personalizzazione in un unico `config.json`, senza schermate di impostazioni
- Nessuna libreria esterna: solo le API del framework Android
- APK di circa 25 KB

## Requisiti

- SDK Android (build-tools e una piattaforma qualsiasi) e un JDK
- `adb` raggiungibile
- Debug ADB attivo sulla TV, collegata alla stessa rete

Percorsi e indirizzo si possono sovrascrivere senza toccare i file:

```powershell
$env:ADB_PATH    = "C:\percorso\adb.exe"
$env:TV_ADDR     = "192.168.1.150:5555"
$env:ANDROID_HOME = "C:\percorso\Sdk"
```

## Uso

```powershell
.\build.ps1        # compila e firma l'APK (su Linux/macOS: ./build.sh)
.\install.ps1      # installa sulla TV e carica config e sfondo
.\makedefault.ps1  # rende questa la home di sistema
.\restore.ps1      # rimette la home originale
```

Per lo sfondo, metti un `wallpaper.jpg` nella cartella del progetto: `install.ps1`
lo carica da solo. Non e' versionato, usa una tua immagine.

Dopo aver modificato `config.json`, rilancia `install.ps1` e premi Home: si ricarica
senza riavviare.

## Come e' compilato

Senza Gradle. `build.ps1` chiama direttamente `aapt2`, `javac`, `d8`, `zipalign` e
`apksigner`, cioe' gli strumenti gia' presenti nell'SDK. Niente da scaricare e
nessun conflitto di versioni. Per inserire `classes.dex` nell'APK usa le API zip di
.NET invece di `jar`, che spesso non e' nel PATH.

## Due cose che non sono documentate bene

**Il "Continua a guardare" richiede `READ_TV_LISTINGS`.** Il TvProvider filtra le
righe per pacchetto chiamante: con il solo `READ_EPG_DATA` un'app vede soltanto le
voci che ha scritto lei, quindi la query torna vuota. `ACCESS_ALL_EPG_DATA` e'
riservato alle app di sistema, ma `android.permission.READ_TV_LISTINGS` ha
protectionLevel `dangerous` ed e' quindi richiedibile a runtime. Con quel permesso
si vedono le voci di tutte le app. E' la stessa strada che usano gli altri launcher.

**Per sostituire la home vanno disattivati due pacchetti, non uno.** Spegnendo solo
`com.google.android.apps.tv.launcherx`, il sistema lancia
`com.google.android.tungsten.setupwraith/.RecoveryActivity` come home di ripiego,
decine di volte al secondo, e la TV diventa inutilizzabile con lo schermo che
lampeggia e il telecomando bloccato. Vanno disattivati entrambi.

**Il tasto SORGENTE dipende da `com.tcl.suspension`.** Su TCL il tasto INPUT del
telecomando e' intercettato dal sistema (`TclPhoneWindowManager`), che avvia
`com.tcl.suspension/.DismissService`, il pannello con l'elenco degli ingressi. Se quel
pacchetto e' disattivato il tasto non fa niente, senza errori visibili. Non va
disattivato insieme agli altri pacchetti TCL; `makedefault.ps1` lo riattiva.

Disattivare `setupwraith` significa perdere la procedura guidata di configurazione:
va riattivata prima di un ripristino di fabbrica. `restore.ps1` lo fa.

## config.json

| Chiave | Significato |
|---|---|
| `rows` | Ordine delle righe: `watchnext`, `inputs`, `recent`, `favorites`, `apps` |
| `hiddenInputs` | Sorgenti da non mostrare: etichetta (`"AV"`), tipo (`"hdmi"`, `"tuner"`, `"composite"`) o id completo |
| `inputsTitle` | Titolo della riga Sorgenti |
| `order` | Pacchetti della riga Preferite, nell'ordine voluto |
| `hidden` | Pacchetti da non mostrare mai |
| `names` | Nomi personalizzati, da pacchetto (o id di sorgente) a etichetta |
| `onlyListed` | Mostra solo le app elencate in `order` |
| `accent` | Colore del bordo sul focus |
| `background` | Colore di base sotto lo sfondo |
| `scrimAlpha` | Velo scuro sopra lo sfondo, 0-255: piu' basso, piu' immagine |
| `glassAlpha` | Opacita' del vetro delle tile, 0-220 |
| `cornerRadius` | Raggio degli angoli delle tile |
| `appTileWidth` | Larghezza delle tile app, in dp |
| `watchTileWidth` | Larghezza delle tile dei poster, in dp |
| `maxWatchNext` | Quante voci mostrare in Continua a guardare |
| `maxRecent` | Quante app mostrare in Riprendi |
| `showClock`, `showWeather`, `showLabels`, `showHint`, `showSettingsTile` | Interruttori |
| `weatherLat`, `weatherLon` | Posizione per il meteo |
| `useBanners` | Usa i banner TV delle app invece delle icone |
| `greeting` | Testo in alto a sinistra; vuoto mostra la data |

Il meteo arriva da [Open-Meteo](https://open-meteo.com/), senza chiavi ne' account.

## Vie di fuga

Il launcher e' pensato per non lasciarti mai chiuso fuori:

- Ogni caricamento e' in `try/catch`: un config scritto male non impedisce l'avvio
- C'e' sempre una tile **Impostazioni** in fondo alla griglia
- Il tasto **MENU** del telecomando apre le impostazioni di sistema
- Il tasto **Indietro** non fa uscire dalla home
- `restore.ps1` rimette tutto com'era, da PC, in un comando

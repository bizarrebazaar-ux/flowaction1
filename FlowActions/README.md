# FlowActions (reimplementation)

Ricostruzione "from scratch" ispirata a **FlowActions** (`com.arslan.flowactions` su Google Play):
un drawer ad azioni rapide che si apre con uno swipe dal bordo dello schermo, pensato per
essere **compatibile e ottimizzato per il Galaxy Tab S11** (schmi grandi, landscape, S-Pen/mouse).

> ⚠️ Nota legale: questa è una reimplementazione indipendente basata sulla descrizione pubblica
> del Play Store. Nome/brand "FlowActions" e l'ID pacchetto originale appartengono allo sviluppatore;
> prima di pubblicarla, cambia nome e `applicationId` in `app/build.gradle.kts`.

## Funzionalità implementate
- **Edge gesture drawer**: maniglione sul bordo sx/dx/entrambi, tap o swipe verso l'interno apre il drawer overlay
- **Azioni rapide**: app, siti web e azioni di sistema (Back, Home, Recenti, Notifiche, Quick Settings, Screenshot, Blocca, Scroll, Swipe…)
- **Accessibilità locale**: cronologia appunti (solo sul dispositivo, nessun dato inviato)
- **Personalizzazione**: bordo, posizione/dimensione maniglione, altezza e opacità drawer
- **Privacy-first**: niente account, niente ads, niente analytics; tutto salvato in SharedPreferences locali
- Da aggiungere in roadmap: gesti personalizzati (tracciati), Shizuku, media shortcuts

## Ottimizzazioni per Tab S11
- Layout **a due colonne** su schermi ≥600dp (auto-adattivo telefono/tablet)
- Drawer largo (42% schermo, max 560dp) con griglia 3 colonne comoda per pollice/S-Pen
- `configChanges` + finestra resizeabile per multitasking/DeX/split-screen Samsung
- Target SDK 35, overlay via `TYPE_ACCESSIBILITY_OVERLAY` (sopra le altre app senza toccare la tua app corrente)

## Build
Requisiti: JDK 17 + Android SDK (platform 35). Da Android Studio basta aprire la cartella.
Da terminale:
```bash
./gradlew assembleDebug   # APK in app/build/outputs/apk/debug/
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Setup dopo l'installazione
1. Apri l'app → tocca **Overlay** → concedi "disegna sopra altre app"
2. Tocca **Accessibilità** → abilita "FlowActions Gestures"
3. Premi **Avvia drawer a bordo** → apparirà il maniglione sul bordo destro
4. Trascina dal bordo (o tocca il maniglione) → il drawer si apre sopra qualsiasi app

## Struttura
```
app/src/main/java/com/flowactions/app/
├── Models.kt                  # dati, storage JSON locale (azioni, gesti, config, appunti)
├── FlowAccessibilityService.kt# azioni globali + gesti sintetici + clipboard capture
├── OverlayService.kt          # maniglione edge + drawer overlay
├── MainActivity.kt            # UI adattiva (tablet 2 colonne)
└── Labels.kt                  # localizzazione azioni
```

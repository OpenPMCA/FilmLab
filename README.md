# FilmLab

A film lab on the camera, for Sony cameras with PlayMemories Camera Apps (PMCA). Scroll a shelf of film rolls, load one, shoot with its colours, and look through the prints afterwards. Installs with [Sony Open PMCA](https://github.com/OpenPMCA/Sony-Open-PMCA).

Package `org.openpmca.filmlab` · version 0.2.0 · Android API 10.

![Shelf](docs/shelf.png)

## Films

| Maker | Films |
|---|---|
| Kodak | Portra 160, 400, 800 · Gold 200 · ColorPlus 200 · Ektar 100 · Ektachrome E100 · Tri-X 400 · T-Max 100 |
| Fujifilm | Velvia 50 · Provia 100F · Superia 400 |
| Ilford | HP5 Plus · Delta 3200 |
| CineStill | 50D · 800T |

The looks are hand-tuned impressions, not measurements of the films, and have no grain. Film ISO is a label: the camera's ISO is not changed. A loaded film does turn DRO off, set its own sharpness, and in some cases move exposure compensation by one step (a third of a stop). CineStill also fixes the white balance.

## Rolls

Press up on the shelf to pick the roll's length: 24, 36 or ∞ exposures (the default, as before). On a 24 or 36 roll, as on film, there is no picture review after each shot and no looking at the prints until the roll is finished. The counter shows how many are left; after the last frame the roll rewinds by itself and its prints come up on the contact sheet, out of the dark one by one.

![Developing](docs/developing.png)

## How a look reaches the photo

Each film is a tone curve and a 3x3 colour matrix. A body that accepts both (`isExtendedGammaTableSupported`, `isRGBMatrixSupported`) gets them in live view and in the JPEG. [A6000-LUT](https://github.com/starshine09074-ui/A6000-LUT) reports that this works on an ILCE-6000, firmware 3.21. Other bodies get the nearest Creative Style, contrast, saturation and white balance, which is a much weaker likeness.

The look is in the JPEG only. A camera set to RAW is switched to RAW+JPEG while the app runs. Settings the app changes are put back on exit.

## Install

```bash
./build.py
```

Set the camera to **USB Connection → MTP**, open **Applications** in Sony Open PMCA, choose `build/filmlab-0.2.0.apk` and install. Start **FilmLab** from the camera's Application List.

## Keys

| Key | Shelf | Shooting | Prints |
|---|---|---|---|
| Wheel, left, right | Choose a film | | Move |
| Up | Roll length: 24, 36, ∞ | | |
| Centre | Load it | | Open or close a print |
| Down or Play | Prints | Prints, on an endless roll | |
| Shutter | | Focus, shoot | |
| MENU or Delete | Exit | Rewind | Back |

Photos are ordinary JPEGs on the card, so the camera's own playback shows them too. The Prints screen shows those shot with FilmLab, with their film and frame number.

## Develop

```bash
./test.sh     # host tests
./render.sh   # screens to build/shots, and the launcher icon
```

`build.py` needs a JDK 17 and Android build-tools plus the API 10 `android.jar`. By default it uses the ones in an [Open-PMCA-Tweak-Framework](https://github.com/OpenPMCA/Open-PMCA-Tweak-Framework) checkout next to this folder; set `ANDROID_BUILD_TOOLS` and `ANDROID_PLATFORM_JAR` otherwise. Sony's classes are reached by reflection, so none are needed to build.

## Credits and licence

MIT, see `LICENSE`. How the Sony camera API behaves was learned from [OpenMemories Framework](https://github.com/ma1co/OpenMemories-Framework) and [PMCADemo](https://github.com/ma1co/PMCADemo) by ma1co, [A6000-LUT](https://github.com/starshine09074-ui/A6000-LUT) (MIT), and the notes of [Recipe Lab](https://github.com/voxivoid/recipe-lab-sony-pmca), whose idea this follows with film stocks. No code of theirs is included.

Film names are trademarks of their owners. FilmLab is independent and is not affiliated with or endorsed by Sony, Kodak, Fujifilm, Ilford or CineStill.

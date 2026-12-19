# Modelos y paquetes de autos de LiteDash

Análisis del código original (`feature/car/src/main/java/com/irvingguerra/litedash/feature/car/Catalog.kt`):

- La app **no guarda mallas 3D**. `CatalogEntry` apunta a un ZIP por auto; dentro van `auto.json`, `escena.webp` y `giro/00..23.webp` (más `-pintura`, `-sombra`, `-reflejo`, etc.). Son renders 360 en WebP, no OBJ/FBX/BLEND.
- El catálogo se lee de `BuildConfig.CATALOG_URL`; los archivos se aceptan solo si empiezan por `TRUSTED_FILES` (release `catalogo` de este repo; también las URLs originales por compatibilidad).
- `catalogo.json` lista **28 autos**; la release `catalogo` contiene **185 archivos**, incluidos los paquetes extra que no están en el JSON actual.

## Descargas

- Catálogo JSON: https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/catalogo.json
- Release con todos los archivos: https://github.com/hernan840308/HernandezLauncher/releases/tag/catalogo
- Todo por CLI: `gh release download catalogo -R hernan840308/HernandezLauncher -D litedash-cars`
- Solo ZIP: `gh release download catalogo -R hernan840308/HernandezLauncher -p "*.zip" -D litedash-cars`

## Paquetes base

| Auto o archivo | ZIP | En catálogo |
|---|---|---|
| bmw-s1000-rr | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/bmw-s1000-rr.zip | sí |
| chevrolet-captiva-2024 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/chevrolet-captiva-2024.zip | no (extra) |
| chevrolet-corsa-sedan-2005 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/chevrolet-corsa-sedan-2005.zip | sí |
| chevrolet-spark-gt-2012 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/chevrolet-spark-gt-2012.zip | no (extra) |
| ford-fiesta-sedan-2014 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/ford-fiesta-sedan-2014.zip | sí |
| honda-civic-si-2006 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/honda-civic-si-2006.zip | no (extra) |
| honda-pilot-2005 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/honda-pilot-2005.zip | sí |
| hyundai-tucson-2016 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/hyundai-tucson-2016.zip | sí |
| jeep-patriot-2017 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/jeep-patriot-2017.zip | sí |
| audi-a3-2009 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/audi-a3-2009.zip | sí |
| dodge-journey-2011 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/dodge-journey-2011.zip | sí |
| ford-mustang-2007 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/ford-mustang-2007.zip | sí |
| jeep-wrangler-2018 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/jeep-wrangler-2018.zip | sí |
| karmann-dexter-550 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/karmann-dexter-550.zip | sí |
| kia-picanto-2012 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/kia-picanto-2012.zip | sí |
| mazda-6-2014 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/mazda-6-2014.zip | sí |
| mitsubishi-lancer-es-2013 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/mitsubishi-lancer-es-2013.zip | no (extra) |
| mitsubishi-lancer-evo-2010 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/mitsubishi-lancer-evo-2010.zip | sí |
| mitsubishi-lancer-evo-ix-2006 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/mitsubishi-lancer-evo-ix-2006.zip | sí |
| nissan-march-2017 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/nissan-march-2017.zip | no (extra) |
| nissan-tiida-2010 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/nissan-tiida-2010.zip | sí |
| nissan-x-trail-2023 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/nissan-x-trail-2023.zip | no (extra) |
| peugeot-301-2013 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/peugeot-301-2013.zip | sí |
| seat-leon-2011 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/seat-leon-2011.zip | sí |
| renault-sandero-rs-2019 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/renault-sandero-rs-2019.zip | sí |
| subaru-forester-2019 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/subaru-forester-2019.zip | sí |
| toyota-corolla-e140-2011 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/toyota-corolla-e140-2011.zip | sí |
| toyota-corolla-e180-2014 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/toyota-corolla-e180-2014.zip | sí |
| toyota-rav4-2010 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/toyota-rav4-2010.zip | sí |
| toyota-rav4-2016 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/toyota-rav4-2016.zip | sí |
| toyota-tacoma-2012 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/toyota-tacoma-2012.zip | sí |
| toyota-corolla-2014 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/toyota-corolla-2014.zip | sí |
| volkswagen-gol-2009 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/volkswagen-gol-2009.zip | sí |
| volkswagen-golf-gti-2014 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/volkswagen-golf-gti-2014.zip | no (extra) |
| volkswagen-jetta-2015 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/volkswagen-jetta-2015.zip | sí |
| volkswagen-jetta-2024 | https://github.com/hernan840308/HernandezLauncher/releases/download/catalogo/volkswagen-jetta-2024.zip | no (extra) |

## Fuentes 3D de los 20 autos del catálogo

| Auto | Fuente | Autor / licencia |
|---|---|---|
| Mitsubishi Lancer Evolution X (2015) | https://sketchfab.com/3d-models/2015-mitsubishi-lancer-evolution-x-158f93ab29724a0a88bebdb082565576 | OUTPISTON · CC-BY-NC-SA-4.0 |
| Mitsubishi Lancer Evolution IX (2006) | https://sketchfab.com/3d-models/mitsubishi-lancer-evolution-ix-mr-gsr-ct9a-e0646088011743639370003738d7013c | Mona x Supercars · CC-BY-4.0 |
| BMW S1000 RR (2019) | https://sketchfab.com/3d-models/bmw-s1000-rr-1873aed292d6465694119bd81860a0c2 | VTX · CC-BY-NC-SA-4.0 |
| Chevrolet Corsa Sedán (2005) | https://sketchfab.com/3d-models/chevrolet-corsa-sedan-2010-fidwixgamer-f1b5b562ca874643b98dc81645091ceb | FidwixGamer y BHP3D (llantas) · CC-BY-4.0 |
| Hyundai Tucson (2016) | https://sketchfab.com/3d-models/2016-hyundai-tucson-usdm-e41af49010384cbc82cf8c1c9ba9d895 | franco ✮⋆˙ (billowous) y Ddiaz Design (llantas) · Sketchfab Standard; llantas CC-BY-NC-SA-4.0 |
| Nissan Tiida (2010) | https://www.meshy.ai | Irving Guerra (generado con Meshy AI) · Modelo propio de LiteDash |
| Kia Picanto (2012) | https://sketchfab.com/3d-models/kia-picanto-9360770aa1f44db08c7b026819ccf68a | KOElkast1007 · Sketchfab Standard |
| Toyota RAV4 (2016) | https://sketchfab.com/3d-models/2016-toyota-rav-4-c60b2bf47c4341c59462449e069257a2 | DogeAvalon2006 · Sketchfab Standard |
| Toyota Corolla (2014) | https://sketchfab.com/3d-models/2014-toyota-corolla-e180-eu-with-interior-36f95efb0585464cae43a25a3b3392e8 | Armored Wave · CC-BY-4.0 |
| Toyota RAV4 (2010) | https://sketchfab.com/3d-models/2010-rav4-limited-edition-450e36f0992c4ae09bd6c8d509a51a77 | Teddy168 · CC-BY-4.0 |
| Toyota Corolla (2011) | https://sketchfab.com/3d-models/toyota-corolla-4703efa36e4b4aa9a342db3153ce3edd | mamont nikita · CC-BY-4.0 |
| Peugeot 301 (2013) | https://sketchfab.com/3d-models/peugeot-301-free-53d2c65814524692a618bdad9921c06d | arturalmakaew y Ddiaz Design (llantas) · CC-BY-4.0; llantas CC-BY-NC-SA-4.0 |
| Honda Pilot (2005) | https://hyper3d.ai | Irving Guerra (generado con Rodin de Hyper3D) · Propia de LiteDash |
| Renault Sandero RS (2019) | https://hyper3d.ai | Irving Guerra (generado con Rodin de Hyper3D) · Propia de LiteDash |
| Volkswagen Jetta (2015) | https://sketchfab.com/3d-models/volkswagen-jetta-vi-09eab048845f4915a9dc4fb6c68f87b9 | Nieve5677 · CC-BY-4.0 |
| Subaru Forester (2019) | https://sketchfab.com/3d-models/subaru-forester-2019-31c7af107f8f49b1b1308bd29276965e | Nieve5677 · CC-BY-4.0 |
| Toyota Tacoma (2012) | https://www.meshy.ai | Irving Guerra (generado con Meshy AI) · Modelo propio de LiteDash |
| Ford Fiesta Sedán (2014) | https://www.meshy.ai | Irving Guerra (generado con Meshy AI) · Modelo propio de LiteDash |
| Volkswagen Gol (2009) | https://sketchfab.com/3d-models/vwgolg5-aeb6f3a944184ec78cc0dc1e1bb69107 | vinishows · CC-BY-4.0 |
| Fiat Ducato Camper / Karmann Dexter 550 (2022) | https://www.meshy.ai | Irving Guerra (generado con Meshy AI) · Modelo propio de LiteDash |
| Jeep Patriot (2017) | https://www.meshy.ai | Irving Guerra (generado con Meshy AI) · Modelo propio de LiteDash |

## Extras por auto

En la misma release: `-fluidez1.zip` (cuadros intermedios), `-planta.zip` (vista superior), `-wheels.zip` (ruedas), `-acabado.zip` (brillo/espejo) y `-subida.zip` (calidad alta). No todos los autos tienen todos.

## Licencias

Cada auto tiene su licencia en `catalogo.json`. Hay CC-BY, CC-BY-NC-SA, “Sketchfab Standard” y modelos propios de LiteDash. **CC-BY-NC-SA no permite uso comercial**; “Sketchfab Standard” tiene sus propias condiciones. Atribución obligatoria cuando corresponda.

# RastaClaus Chrome

Navegador para Android TV y Google TV pensado para ver vídeos de páginas web con el mando.

Es una versión modificada de [TV Bro](https://github.com/truefedex/tv-bro), de Fedir Tsapana. No está hecha, respaldada ni mantenida por el proyecto TV Bro.

## Compilar

JDK 21 y el SDK de Android:

```bash
./gradlew assembleGenericGeckoExcludedDebug
```

En GitHub, el flujo **Build APK** (pestaña Actions) genera el APK y lo guarda como artefacto. Nunca publica versiones.

## Firma

El flujo firma la versión final si el repositorio tiene estos secretos (Settings → Secrets and variables → Actions):

| Secreto | Contenido |
|---|---|
| `KEYSTORE_BASE64` | El archivo de la clave en base64 |
| `KEYSTORE_PASSWORD` | Contraseña del archivo |
| `KEY_ALIAS` | Alias de la clave (`rastaclaus`) |
| `KEY_PASSWORD` | Contraseña de la clave (la misma que la del archivo) |

La clave se crea una sola vez, en tu ordenador:

```bash
keytool -genkeypair -keystore rastaclaus.jks -alias rastaclaus -keyalg RSA -keysize 4096 -validity 10000
```

Guarda una copia segura y no la subas al repositorio: sin ella no se puede actualizar la app instalada.

Sin los secretos se genera un APK de depuración, que se instala como una app aparte.

## Licencia

Código bajo la licencia BSD de 3 cláusulas ([LICENSE.md](LICENSE.md)), Copyright (c) 2017-2026 Fedir Tsapana. El nombre y el icono de TV Bro no se usan ([TRADEMARKS.md](TRADEMARKS.md)).

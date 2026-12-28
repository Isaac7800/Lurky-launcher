# Lurky Launcher (para teléfono)

Launcher de Minecraft Java para Android, basado en **MojoLauncher** (open source, LGPL-3).
Al crear una instancia viene con un **pack de mods de optimización** ya puesto, entra con tu **key de Lurky**,
y mete tu **cliente Lurky escondido** (fuera de la carpeta `mods`, como hace Bear Client).

## Qué hace, tal cual lo pediste
- **Login con la key de Lurky** al abrir la app (o vincular desde la web, como en PC).
- **Instancia con optimizaciones preinstaladas**: elige la versión y el launcher baja de Modrinth los mods
  que de verdad funcionan en teléfono con el renderer **LTW** (Sodium, Lithium, FerriteCore, Krypton,
  BadOptimizations, Dynamic FPS, More/Entity Culling, ImmediatelyFast, Fabric API, Mod Menu…).
- **Cliente Lurky camuflado**: no aparece en la carpeta `mods`. Va en una carpeta privada de la app y se
  inyecta con `-Dfabric.addMods`, y se le pasa tu key con `-Daurora.key=` (tu cliente ya lo lee).
- **Gestión de mods/modpacks/shaders/texturas** de Modrinth y CurseForge, elegir versión, etc.: eso ya lo
  trae MojoLauncher. Desde la pantalla de Lurky, el botón **"Administrar mods"** abre esa parte.
- **Lurky va en 1.21.11**. En las demás versiones solo se ponen las optimizaciones que existan para ellas.

## Compilar (el APK no se arma en el chat)
MojoLauncher es LGPL: si repartes tu launcher, el código del launcher tiene que ser público (tu cliente
Lurky sigue cerrado, eso no cambia).

### Opción A — GitHub (recomendada, compila solo)
1. Crea un repo en GitHub y sube **todo el contenido de esta carpeta** (`overlay/`, `aplicar.sh`, `.github/`, este LEEME).
2. Entra a la pestaña **Actions** del repo y deja correr la acción **"APK"** (o pulsa *Run workflow*).
3. Cuando termine, baja el APK desde **Artifacts → LurkyLauncher**. Instálalo en el teléfono.

La acción clona MojoLauncher, le aplica tu overlay y compila. No subes el código de Mojo a tu repo: lo baja ella.

### Opción B — en tu PC
```bash
git clone --recursive https://github.com/MojoLauncher/MojoLauncher mojo
cd mojo && git checkout a7593f3ce1bdd8a2d0c820b59f9c7ee2f2713fc7 && git submodule update --init --recursive && cd ..
bash aplicar.sh ./mojo
cd mojo && ./gradlew :app_mojo:assembleFullDebug
# APK en app_mojo/build/outputs/apk/full/debug/
```
Necesitas JDK 17 y el SDK de Android. La primera compilación baja bastante (Mesa, LTW, runtime de Java).

## Lo que falta conectar (el hueco)
Para que baje tu cliente Lurky con la key, tu panel necesita una ruta que, con key válida, entregue el jar.
Mientras no exista, el launcher instala las optimizaciones y entra igual, pero sin el cliente escondido.

Cuando la tengas, edita **una línea** en `overlay/app_mojo/src/main/java/com/lurky/launcher/LurkyApi.java`,
método `clientJarUrl(...)`:
```java
return BASE + "/api/lurky/client?key=" + key + "&mc=" + mc;
```
(ponla como la sirva tu panel). El panel debe devolver el .jar directamente para esa key y versión.

El panel es el mismo de tu cliente de PC (PocketBase + `/api/lurky/*`). El launcher comprueba la key con
`/api/lurky/verify` y, si tu panel aún no la tiene, cae a `/api/collections/checks/records` (lo viejo).
Si cambias de dominio, la dirección está en `LurkyApi.BASE`.

## Archivos que agregué (todo lo demás es MojoLauncher sin tocar)
- `overlay/.../com/lurky/launcher/LurkyActivity.java` — las pantallas de login y de inicio.
- `LurkyLogin.java` / `LurkyApi.java` — la key y la conexión con el panel.
- `LurkyPack.java` — crea la instancia, baja el pack y esconde el cliente.
- `LurkyMods.java` — la lista de mods de optimización.
- `aplicar.sh` sólo cambia el nombre, el paquete (`com.lurky.launcher`) y la pantalla de arranque.

## Probado y no probado
- **Probado aquí**: que el código Lurky compila contra las clases de MojoLauncher, y que el overlay se
  aplica bien (nombre, paquete, arranque, manifest válido).
- **No probado**: compilar el APK completo y usarlo en un teléfono. Eso hazlo con la acción de GitHub y
  avísame si algo sale en rojo.

## Créditos y licencia
Basado en MojoLauncher (https://github.com/MojoLauncher/MojoLauncher), LGPL-3.0, que a su vez viene de
PojavLauncher. Respeta esas licencias al distribuir: publica el código del launcher y conserva los avisos.

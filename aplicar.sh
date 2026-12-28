#!/usr/bin/env bash
# Aplica la capa Lurky sobre una copia de MojoLauncher.
#   bash aplicar.sh /ruta/a/mojo
# Deja el proyecto listo para compilar (gradle :app_mojo:assembleFullDebug).
set -e
AQUI="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
MOJO="${1:-$HOME/mojo}"
falla() { echo "ERROR: $*"; exit 1; }

[ -d "$MOJO/app_mojo/src/main/java/git/artdeell/mojo" ] || falla "no encuentro MojoLauncher en $MOJO (clona https://github.com/MojoLauncher/MojoLauncher con --recursive)"

echo "1/3  Copiando los archivos de Lurky..."
cp -a "$AQUI/overlay/." "$MOJO/"

echo "2/3  Cambiando nombre, paquete y arranque..."
python3 -I - "$MOJO" <<'PY'
import sys, io, os
mojo = sys.argv[1]
def edit(path, subs, required=True):
    p = os.path.join(mojo, path)
    if not os.path.isfile(p):
        if required: raise SystemExit("falta "+path)
        return
    s = io.open(p, encoding="utf-8").read()
    for a, b, need in subs:
        if a in s:
            s = s.replace(a, b)
        elif need:
            raise SystemExit("no encontre en "+path+": "+a[:60])
    io.open(p, "w", encoding="utf-8").write(s)

R = "app_mojo/src/main/res/values/strings.xml"
edit(R, [('<string name="app_short_name">MJLauncher</string>',
          '<string name="app_short_name">Lurky</string>', True)])

B = "app_mojo/build.gradle"
edit(B, [
    ('applicationId "git.artdeell.mjlaunch"', 'applicationId "com.lurky.launcher"', True),
    ("resValue 'string', 'application_package', 'git.artdeell.mjlaunch.debug'",
     "resValue 'string', 'application_package', 'com.lurky.launcher.debug'", True),
    ("resValue 'string', 'storageProviderAuthorities', 'git.artdeell.mjlaunch.scoped.gamefolder.debug'",
     "resValue 'string', 'storageProviderAuthorities', 'com.lurky.launcher.scoped.gamefolder.debug'", True),
    ("resValue 'string', 'application_package', 'git.artdeell.mjlaunch'",
     "resValue 'string', 'application_package', 'com.lurky.launcher'", True),
    ("resValue 'string', 'storageProviderAuthorities', 'git.artdeell.mjlaunch.scoped.gamefolder'",
     "resValue 'string', 'storageProviderAuthorities', 'com.lurky.launcher.scoped.gamefolder'", True),
])

M = "app_mojo/src/main/AndroidManifest.xml"
p = os.path.join(mojo, M)
s = io.open(p, encoding="utf-8").read()

# 1) Lurky es la pantalla de arranque.
lurky_activity = (
    '        <activity\n'
    '            android:name="com.lurky.launcher.LurkyActivity"\n'
    '            android:exported="true"\n'
    '            android:label="@string/app_short_name"\n'
    '            android:configChanges="keyboard|keyboardHidden|orientation|screenSize|screenLayout|smallestScreenSize|uiMode"\n'
    '            android:launchMode="singleTask"\n'
    '            android:theme="@android:style/Theme.DeviceDefault.NoActionBar"\n'
    '            android:windowSoftInputMode="adjustResize">\n'
    '            <intent-filter>\n'
    '                <action android:name="android.intent.action.MAIN" />\n'
    '                <category android:name="android.intent.category.LAUNCHER" />\n'
    '            </intent-filter>\n'
    '        </activity>\n'
)
anchor = s.find("<activity")
if anchor < 0: raise SystemExit("manifest sin <activity>")
s = s[:anchor] + lurky_activity.lstrip() + s[anchor:]

# 2) TestStorageActivity deja de ser el arranque (ya no muestra MAIN/LAUNCHER), pero sigue exportada.
old_test = (
    '        <activity\n'
    '            android:name=".TestStorageActivity"\n'
    '            android:exported="true"\n'
    '            android:label="@string/app_short_name"\n'
    '            android:launchMode="singleTop">\n'
    '            <intent-filter>\n'
    '                <action android:name="android.intent.action.MAIN" />\n\n'
    '                <category android:name="android.intent.category.LAUNCHER" />\n'
    '            </intent-filter>\n'
    '        </activity>\n'
)
new_test = (
    '        <activity\n'
    '            android:name=".TestStorageActivity"\n'
    '            android:exported="true"\n'
    '            android:label="@string/app_short_name"\n'
    '            android:launchMode="singleTop" />\n'
)
if old_test in s:
    s = s.replace(old_test, new_test)
else:
    # respaldo: quitar solo el intent-filter de MAIN+LAUNCHER (hay uno solo en todo el manifest)
    import re
    m = re.search(r'<intent-filter>\s*<action android:name="android.intent.action.MAIN" />\s*<category android:name="android.intent.category.LAUNCHER" />\s*</intent-filter>', s)
    if not m: raise SystemExit("no pude quitar el arranque viejo del manifest (revisa a mano)")
    s = s[:m.start()] + s[m.end():]

io.open(p, "w", encoding="utf-8").write(s)
print("   manifest, build.gradle y strings listos")
PY

echo "3/3  Listo."
echo
echo "Compila con:  cd \"$MOJO\" && ./gradlew :app_mojo:assembleFullDebug"
echo "o sube este repo a GitHub y usa la accion 'APK'."

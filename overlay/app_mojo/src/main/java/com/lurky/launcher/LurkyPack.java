package com.lurky.launcher;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.UUID;

import git.artdeell.mojo.authenticator.AuthType;
import git.artdeell.mojo.authenticator.accounts.Account;
import git.artdeell.mojo.authenticator.accounts.Accounts;
import git.artdeell.mojo.game.renderer.def.Renderers;
import git.artdeell.mojo.instances.Instance;
import git.artdeell.mojo.instances.Instances;
import git.artdeell.mojo.modding.fabric.FabriclikeUtils;
import git.artdeell.mojo.modding.fabric.FabricVersion;
import git.artdeell.mojo.utils.DownloadUtils;

/**
 * Prepara una instancia de Lurky: Fabric + pack de mods de optimizacion + el cliente Lurky escondido.
 *
 * El cliente NO va en la carpeta mods (ahi se veria). Va en una carpeta privada de la app y se mete
 * al juego con -Dfabric.addMods, igual que hace Bear Client. Ademas se le pasa la key con
 * -Daurora.key=, que tu cliente ya sabe leer.
 */
public final class LurkyPack {

    public interface Step { void at(String text, int pct); }

    private LurkyPack() {}

    /** Carpeta privada donde vive el jar escondido (no se ve desde el gestor de archivos del juego). */
    private static File hiddenDir(Context ctx) {
        return new File(ctx.getApplicationContext().getFilesDir(), "lurky");
    }

    /**
     * Crea (o actualiza) la instancia "Lurky <mc>" y la deja seleccionada para jugar.
     * Corre en un hilo aparte (hace red). Lanza IOException si algo falla.
     */
    public static Instance prepare(Context ctx, String mc, boolean withSodium, Step step) throws IOException {
        ensureAccount(ctx);

        step.at("Preparando Fabric", 2);
        String loader = latestFabricLoader(mc);
        String versionId = FabriclikeUtils.FABRIC_UTILS.install(mc, loader);
        if (versionId == null) throw new IOException("No se pudo instalar Fabric para " + mc);

        Instance instance = findOrCreate(mc);
        instance.versionId = versionId;
        instance.renderer = Renderers.LTW_RENDERER;       // el que deja correr Sodium; Mojo cae a GL4ES si no sirve
        instance.sharedData = false;

        File mods = new File(instance.getGameDirectory(), "mods");
        if (!mods.isDirectory() && !mods.mkdirs()) throw new IOException("No se pudo crear la carpeta mods");

        String[] list = withSodium ? concat(LurkyMods.CORE, LurkyMods.SODIUM) : LurkyMods.CORE;
        for (int i = 0; i < list.length; i++) {
            step.at("Instalando " + list[i], 10 + (i * 70) / Math.max(1, list.length));
            try {
                installMod(mods, list[i], mc);
            } catch (Exception e) {
                // un mod que falle no tumba todo el pack
            }
        }

        step.at("Preparando Lurky", 85);
        String hidden = installHiddenClient(ctx, mc);

        String key = LurkyLogin.key(ctx);
        StringBuilder jvm = new StringBuilder();
        if (!key.isEmpty()) jvm.append("-Daurora.key=").append(key);
        if (hidden != null) {
            if (jvm.length() > 0) jvm.append(' ');
            jvm.append("-Dfabric.addMods=").append(hidden);
        }
        instance.jvmArgs = jvm.toString();
        instance.argsMode = Instance.ARGS_MODE_MERGE_DEFAULT_FIRST;

        instance.write();
        Instances.setSelectedInstance(instance);
        step.at("Listo", 100);
        return instance;
    }

    // ---------------------------------------------------------------- Fabric / cuenta

    private static String latestFabricLoader(String mc) throws IOException {
        FabricVersion[] loaders = FabriclikeUtils.FABRIC_UTILS.downloadLoaderVersions(mc);
        if (loaders == null || loaders.length == 0) throw new IOException("Sin versiones de Fabric para " + mc);
        for (FabricVersion v : loaders) if (v.stable) return v.version;
        return loaders[0].version;
    }

    private static Instance findOrCreate(String mc) throws IOException {
        String wanted = "Lurky " + mc;
        for (Instance i : Instances.loadAllInstances()) {
            if (wanted.equals(i.name)) return i;
        }
        return Instances.createInstance(i -> {
            i.name = wanted;
            i.sharedData = false;
        }, "lurky");
    }

    /** Una cuenta offline para poder jugar sin pedir Microsoft. */
    private static void ensureAccount(Context ctx) {
        try {
            if (Accounts.getCurrent() != null) return;
        } catch (Throwable ignored) {}
        try {
            final String name = sanitizeName(LurkyLogin.name(ctx));
            Account acc = Accounts.create(a -> {
                a.username = name;
                a.authType = AuthType.LOCAL;
                a.isMicrosoft = false;
                a.accessToken = "0";
                a.refreshToken = "0";
                a.profileId = offlineUuid(name);
            });
            Accounts.setCurrent(acc);
        } catch (Throwable ignored) {}
    }

    private static String offlineUuid(String name) {
        UUID u = UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return u.toString();
    }

    private static String sanitizeName(String n) {
        if (n == null) return "Jugador";
        String s = n.replaceAll("[^A-Za-z0-9_]", "");
        if (s.length() < 3) s = "Jugador";
        if (s.length() > 16) s = s.substring(0, 16);
        return s;
    }

    // ---------------------------------------------------------------- mods de optimizacion (Modrinth)

    /** Baja la ultima version Fabric del proyecto para esa version de Minecraft. */
    private static void installMod(File modsDir, String slug, String mc) throws Exception {
        String url = "https://api.modrinth.com/v2/project/" + slug + "/version"
                + "?loaders=%5B%22fabric%22%5D&game_versions=%5B%22" + mc + "%22%5D";
        String body = DownloadUtils.downloadString(url);
        JSONArray versions = new JSONArray(body);
        if (versions.length() == 0) return;                // no hay build para esta version: se salta
        JSONObject chosen = pickRelease(versions);
        JSONArray files = chosen.getJSONArray("files");
        JSONObject file = primaryFile(files);
        String fileUrl = file.getString("url");
        String fileName = file.getString("filename");
        String sha1 = file.getJSONObject("hashes").optString("sha1", null);
        final String furl = fileUrl;
        final File out = new File(modsDir, fileName);
        DownloadUtils.ensureSha1(out, sha1, () -> DownloadUtils.downloadFile(furl, out));
    }

    private static JSONObject pickRelease(JSONArray versions) throws Exception {
        for (int i = 0; i < versions.length(); i++) {
            JSONObject v = versions.getJSONObject(i);
            if ("release".equals(v.optString("version_type"))) return v;
        }
        return versions.getJSONObject(0);
    }

    private static JSONObject primaryFile(JSONArray files) throws Exception {
        for (int i = 0; i < files.length(); i++) {
            JSONObject f = files.getJSONObject(i);
            if (f.optBoolean("primary", false)) return f;
        }
        return files.getJSONObject(0);
    }

    // ---------------------------------------------------------------- cliente Lurky escondido

    /** Baja el jar de Lurky (si el panel ya da la URL) a la carpeta privada. Devuelve su ruta o null. */
    private static String installHiddenClient(Context ctx, String mc) {
        String url = LurkyApi.clientJarUrl(LurkyLogin.key(ctx), mc);
        if (url == null || url.isEmpty()) return null;     // HUECO: todavia no configurado en el panel
        try {
            File dir = hiddenDir(ctx);
            if (!dir.isDirectory() && !dir.mkdirs()) return null;
            final File out = new File(dir, "lurky-" + mc + ".jar");
            final String furl = url;
            // sin sha1 fijo: el panel sirve siempre el ultimo; se baja si no esta
            if (!out.isFile()) DownloadUtils.downloadFile(furl, out);
            return out.getAbsolutePath();
        } catch (Exception e) {
            return null;
        }
    }

    private static String[] concat(String[] a, String[] b) {
        String[] out = new String[a.length + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }
}

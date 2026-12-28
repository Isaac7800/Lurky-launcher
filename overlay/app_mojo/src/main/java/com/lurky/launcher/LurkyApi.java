package com.lurky.launcher;

import android.content.Context;
import android.provider.Settings;
import android.os.Build;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Hablar con el panel de Lurky desde Android (solo HttpURLConnection, nada de PC).
 * El panel es el mismo que usa el cliente de escritorio (PocketBase + /api/lurky/*).
 */
public final class LurkyApi {

    /** Direccion del panel. Si cambias de dominio, editala aqui (o pon config con -D en el futuro). */
    public static final String BASE = "https://5-222-105-15.sslip.io";
    public static final String VERSION = "android-1.0";

    private static volatile String cachedHwid = "";

    private LurkyApi() {}

    public static final class Res {
        public final int code;
        public final String body;
        Res(int code, String body) { this.code = code; this.body = body == null ? "" : body; }
    }

    /** Huella del telefono: estable, sin permisos raros. No usa PowerShell (eso es de PC). */
    public static String hwid(Context ctx) {
        if (!cachedHwid.isEmpty()) return cachedHwid;
        String android = "";
        try { android = Settings.Secure.getString(ctx.getContentResolver(), Settings.Secure.ANDROID_ID); } catch (Throwable ignored) {}
        String raw = "android|" + nz(android) + "|" + nz(Build.MANUFACTURER) + "|" + nz(Build.MODEL)
                + "|" + nz(Build.DEVICE) + "|" + nz(Build.BOARD);
        cachedHwid = sha256(raw);
        return cachedHwid;
    }

    public static String nonce() {
        byte[] b = new byte[24];
        new SecureRandom().nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    /** Comprueba la key contra el panel. 200 = vale. Igual que el cliente de PC. */
    public static Res verify(Context ctx, String key) {
        String body = "{"
                + "\"key\":\"" + esc(key) + "\","
                + "\"hwid\":\"" + esc(hwid(ctx)) + "\","
                + "\"nonce\":\"" + esc(nonce()) + "\","
                + "\"v\":\"" + esc(VERSION) + "\""
                + "}";
        return post("/api/lurky/verify", body);
    }

    /** Camino viejo por si el panel aun no tiene /api/lurky/verify. */
    public static Res check(Context ctx, String key) {
        String body = "{"
                + "\"license\":\"" + esc(key) + "\","
                + "\"claim\":\"" + esc(key) + "\","
                + "\"hwid\":\"" + esc(hwid(ctx)) + "\""
                + "}";
        return post("/api/collections/checks/records", body);
    }

    /** Crea el aviso de vinculacion que la web rellena con la key. Devuelve el id o null. */
    public static String createPair(Context ctx, String id, String code, String name) {
        String body = "{"
                + "\"id\":\"" + esc(id) + "\","
                + "\"hwid\":\"" + esc(hwid(ctx)) + "\","
                + "\"code\":\"" + esc(code) + "\","
                + "\"mc\":\"" + esc(name) + "\","
                + "\"osname\":\"Android " + esc(Build.VERSION.RELEASE) + "\","
                + "\"state\":\"pending\""
                + "}";
        Res r = post("/api/collections/pair/records", body);
        return (r.code == 200 || r.code == 201) ? id : null;
    }

    /** Pregunta al panel si ya vincularon este aviso. Devuelve la key o cadena vacia. */
    public static String pollPair(String id) {
        String b = get("/api/collections/pair/records/" + id);
        if (b == null) return "";
        String lic = field(b, "license");
        return lic == null ? "" : lic;
    }

    /**
     * HUECO: cuando el panel tenga la ruta que entrega el jar de Lurky con la key, devuela aqui su URL.
     * De momento devuelve cadena vacia y el launcher sigue sin el cliente escondido (los mods de
     * optimizacion igual se instalan). Ejemplo de ruta futura:
     *   BASE + "/api/lurky/client?key=" + key + "&mc=" + mc
     */
    public static String clientJarUrl(String key, String mc) {
        return "";   // <-- pega aqui la URL del panel cuando este lista
    }

    // ---------------------------------------------------------------- HTTP

    public static String get(String path) {
        HttpURLConnection con = null;
        try {
            con = (HttpURLConnection) new URL(BASE + path).openConnection();
            con.setRequestMethod("GET");
            con.setRequestProperty("User-Agent", "LurkyLauncher/" + VERSION);
            con.setConnectTimeout(8000);
            con.setReadTimeout(8000);
            if (con.getResponseCode() != 200) return null;
            return readAll(con.getInputStream());
        } catch (Exception e) {
            return null;
        } finally {
            if (con != null) con.disconnect();
        }
    }

    private static Res post(String path, String json) {
        HttpURLConnection con = null;
        try {
            con = (HttpURLConnection) new URL(BASE + path).openConnection();
            con.setRequestMethod("POST");
            con.setRequestProperty("Content-Type", "application/json");
            con.setRequestProperty("User-Agent", "LurkyLauncher/" + VERSION);
            con.setConnectTimeout(10000);
            con.setReadTimeout(10000);
            con.setDoOutput(true);
            try (OutputStream os = con.getOutputStream()) {
                os.write(json.getBytes(StandardCharsets.UTF_8));
            }
            int code = con.getResponseCode();
            String body;
            try (InputStream in = code >= 400 ? con.getErrorStream() : con.getInputStream()) {
                body = readAll(in);
            }
            return new Res(code, body);
        } catch (Exception e) {
            return new Res(-1, "");
        } finally {
            if (con != null) con.disconnect();
        }
    }

    private static String readAll(InputStream in) {
        if (in == null) return "";
        try (BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line; int n = 0;
            while ((line = br.readLine()) != null && n++ < 400) sb.append(line);
            return sb.toString();
        } catch (Exception e) { return ""; }
    }

    private static String field(String json, String name) {
        String needle = "\"" + name + "\"";
        int i = json.indexOf(needle);
        if (i < 0) return null;
        int c = json.indexOf(':', i + needle.length());
        if (c < 0) return null;
        int q1 = json.indexOf('"', c + 1);
        if (q1 < 0) return null;
        int q2 = json.indexOf('"', q1 + 1);
        if (q2 < 0) return null;
        return json.substring(q1 + 1, q2);
    }

    private static String sha256(String raw) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] h = md.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(h.length * 2);
            for (byte b : h) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) { return Integer.toHexString(raw.hashCode()); }
    }

    private static String nz(String s) { return s == null ? "" : s; }
    static String esc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}

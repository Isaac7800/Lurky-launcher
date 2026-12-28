package com.lurky.launcher;

import android.content.Context;
import android.content.SharedPreferences;

/** Guarda la key de Lurky en el telefono y dice si hay sesion. */
public final class LurkyLogin {

    private static final String PREFS = "lurky";
    private static final String K_KEY = "key";
    private static final String K_NAME = "name";

    private LurkyLogin() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String key(Context c) { return prefs(c).getString(K_KEY, ""); }
    public static boolean hasKey(Context c) { return !key(c).isEmpty(); }

    public static String name(Context c) {
        String n = prefs(c).getString(K_NAME, "");
        return n.isEmpty() ? "Jugador" : n;
    }

    public static void save(Context c, String key, String name) {
        String k = key == null ? "" : key.trim();
        prefs(c).edit().putString(K_KEY, k).putString(K_NAME, name == null ? "" : name.trim()).apply();
    }

    public static void saveName(Context c, String name) {
        prefs(c).edit().putString(K_NAME, name == null ? "" : name.trim()).apply();
    }

    public static void clear(Context c) {
        prefs(c).edit().remove(K_KEY).apply();
    }

    /** Comprueba la key contra el panel. true = valida (o el panel no respondio pero ya estaba guardada). */
    public static boolean verify(Context c, String rawKey) {
        String k = rawKey == null ? "" : rawKey.trim();
        if (k.length() < 6) return false;
        LurkyApi.Res r = LurkyApi.verify(c, k);
        if (r.code == 200) return true;
        if (r.code == 404) {            // panel viejo: probar el camino de antes
            LurkyApi.Res old = LurkyApi.check(c, k);
            return old.code == 200;
        }
        return false;
    }
}

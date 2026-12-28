package com.lurky.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import android.widget.Toast;

import git.artdeell.mojo.LauncherActivity;
import git.artdeell.mojo.MissingStorageActivity;
import git.artdeell.mojo.Tools;
import git.artdeell.mojo.prefs.LauncherPreferences;
import git.artdeell.mojo.tasks.AsyncAssetManager;

/**
 * Cara de Lurky: inicio de sesion con la key y, ya dentro, crear la instancia optimizada y jugar.
 * Todo hecho en codigo (sin XML) para no depender de los recursos de Mojo.
 */
public class LurkyActivity extends Activity {

    // Colores del menu de Lurky (oscuro + verde azulado).
    private static final int BG = 0xFF0B0B0C, CARD = 0xFF15181F, ACC = 0xFF1BC5B4, TEXT = 0xFFF2F2F5, DIM = 0xFF9AA0A6;

    // Versiones que ofrece el launcher. Lurky va en 1.21.11; en las demas solo se ponen las optimizaciones.
    private static final String[] VERSIONS = {"1.21.11", "1.21.8", "1.21.4", "1.21.1", "1.20.1", "1.8.9"};

    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean storageReady;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        storageReady = initStorage();
        setContentView(LurkyLogin.hasKey(this) ? home() : login());
    }

    private boolean initStorage() {
        try {
            if (!Tools.checkStorageRoot(this)) {
                startActivity(new Intent(this, MissingStorageActivity.class));
                return false;
            }
            LauncherPreferences.loadPreferences(this);
            AsyncAssetManager.unpackComponents(this);
            AsyncAssetManager.unpackSingleFiles(this);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    // ---------------------------------------------------------------- pantalla de inicio de sesion

    private View login() {
        LinearLayout box = column();
        box.addView(title("Lurky"));
        box.addView(label("Inicia sesion con tu key"));

        final EditText key = input("Tu key de Lurky", false);
        box.addView(card(key));

        final TextView status = label("");
        status.setTextColor(ACC);

        box.addView(button("Entrar", v -> {
            String k = key.getText().toString().trim();
            if (k.length() < 6) { toast("Escribe tu key"); return; }
            status.setText("Comprobando...");
            new Thread(() -> {
                boolean ok = LurkyLogin.verify(this, k);
                main.post(() -> {
                    if (ok) { LurkyLogin.save(this, k, LurkyLogin.name(this)); setContentView(home()); }
                    else { status.setText("Key no valida o sin conexion."); }
                });
            }, "lurky-login").start();
        }));

        box.addView(button("Vincular desde la web", v -> pair(status)));
        box.addView(status);
        box.addView(label("No compartas tu key con nadie."));
        return wrap(box);
    }

    /** Vinculacion: crea un codigo, abre el portal y espera a que la web ponga la key. */
    private void pair(TextView status) {
        final String id = randomId();
        final String code = randomCode();
        status.setText("Creando enlace...");
        new Thread(() -> {
            String ok = LurkyApi.createPair(this, id, code, LurkyLogin.name(this));
            main.post(() -> {
                if (ok == null) { status.setText("No se pudo crear el enlace."); return; }
                status.setText("Codigo: " + code + "\nAbre la web, entra con tu cuenta y pega la key.");
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW,
                            android.net.Uri.parse(LurkyApi.BASE + "/portal/?pc=" + id)));
                } catch (Throwable ignored) {}
                pollLoop(id, status, 0);
            });
        }, "lurky-pair").start();
    }

    private void pollLoop(String id, TextView status, int tries) {
        if (tries > 100) { status.setText("Se acabo el tiempo. Intenta de nuevo."); return; }
        new Thread(() -> {
            String lic = LurkyApi.pollPair(id);
            main.post(() -> {
                if (!lic.isEmpty()) {
                    LurkyLogin.save(this, lic, LurkyLogin.name(this));
                    setContentView(home());
                } else {
                    main.postDelayed(() -> pollLoop(id, status, tries + 1), 3000);
                }
            });
        }, "lurky-poll").start();
    }

    // ---------------------------------------------------------------- pantalla principal

    private View home() {
        LinearLayout box = column();
        box.addView(title("Lurky"));
        box.addView(label("Listo para jugar"));

        final EditText name = input("Tu nombre en el juego", false);
        name.setText(LurkyLogin.name(this));
        box.addView(card(name));

        box.addView(label("Version"));
        final Spinner version = new Spinner(this);
        ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, VERSIONS);
        version.setAdapter(ad);
        box.addView(card(version));

        final CheckBox sodium = new CheckBox(this);
        sodium.setText("  Sodium (mas FPS; quitalo si el juego falla)");
        sodium.setTextColor(TEXT);
        sodium.setChecked(true);
        box.addView(sodium);

        final TextView status = label("");
        status.setTextColor(ACC);

        box.addView(button("Crear y jugar", v -> {
            if (!storageReady) { toast("No hay acceso al almacenamiento."); return; }
            String n = name.getText().toString().trim();
            if (!n.isEmpty()) LurkyLogin.saveName(this, n);
            final String mc = VERSIONS[version.getSelectedItemPosition()];
            final boolean withSodium = sodium.isChecked();
            prepareAndPlay(mc, withSodium, status);
        }));

        box.addView(button("Administrar mods (Modrinth)", v -> {
            if (!storageReady) { toast("No hay acceso al almacenamiento."); return; }
            startActivity(new Intent(this, LauncherActivity.class));
        }));

        box.addView(button("Salir de la cuenta", v -> { LurkyLogin.clear(this); setContentView(login()); }));
        box.addView(status);
        return wrap(box);
    }

    private void prepareAndPlay(String mc, boolean withSodium, TextView status) {
        status.setText("Preparando " + mc + "...");
        new Thread(() -> {
            try {
                LurkyPack.prepare(this, mc, withSodium, (text, pct) ->
                        main.post(() -> status.setText(text + " (" + pct + "%)")));
                main.post(() -> {
                    Toast.makeText(this, "Instancia Lurky " + mc + " lista. Pulsa Jugar.", Toast.LENGTH_LONG).show();
                    startActivity(new Intent(this, LauncherActivity.class));
                });
            } catch (Throwable e) {
                main.post(() -> status.setText("Error: " + e.getMessage()));
            }
        }, "lurky-prepare").start();
    }

    // ---------------------------------------------------------------- piezas de interfaz

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(22), dp(28), dp(22), dp(28));
        return l;
    }

    private View wrap(View content) {
        ScrollView s = new ScrollView(this);
        s.setBackgroundColor(BG);
        s.setFitsSystemWindows(true);
        s.addView(content);
        return s;
    }

    private TextView title(String t) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextColor(ACC);
        tv.setTextSize(34);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(0, 0, 0, dp(4));
        return tv;
    }

    private TextView label(String t) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextColor(DIM);
        tv.setTextSize(14);
        tv.setPadding(dp(2), dp(12), dp(2), dp(6));
        return tv;
    }

    private EditText input(String hint, boolean password) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(DIM);
        e.setTextColor(TEXT);
        e.setSingleLine();
        e.setBackgroundColor(Color.TRANSPARENT);
        e.setPadding(dp(14), dp(12), dp(14), dp(12));
        if (password) e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return e;
    }

    private View card(View inner) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackgroundColor(CARD);
        c.setPadding(dp(6), dp(4), dp(6), dp(4));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        lp.bottomMargin = dp(6);
        c.setLayoutParams(lp);
        c.addView(inner);
        return c;
    }

    private Button button(String t, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(t);
        b.setAllCaps(false);
        b.setTextColor(0xFF06181B);
        b.setBackgroundColor(ACC);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        b.setLayoutParams(lp);
        return b;
    }

    private void toast(String t) { Toast.makeText(this, t, Toast.LENGTH_SHORT).show(); }

    private String randomId() {
        String abc = "abcdefghijklmnopqrstuvwxyz0123456789";
        StringBuilder sb = new StringBuilder(15);
        java.security.SecureRandom r = new java.security.SecureRandom();
        for (int i = 0; i < 15; i++) sb.append(abc.charAt(r.nextInt(abc.length())));
        return sb.toString();
    }

    private String randomCode() {
        String abc = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
        StringBuilder sb = new StringBuilder(6);
        java.security.SecureRandom r = new java.security.SecureRandom();
        for (int i = 0; i < 6; i++) sb.append(abc.charAt(r.nextInt(abc.length())));
        return sb.toString();
    }
}

package com.lurky.launcher;

/**
 * Mods de optimizacion para telefono (Fabric). Son proyectos de Modrinth: el launcher baja, para la
 * version elegida, la ultima version compatible de cada uno. Si alguno no tiene build para esa
 * version de Minecraft, se salta sin romper nada.
 *
 * Elegidos porque funcionan de verdad en Pojav/Mojo/Zalith con el renderer LTW.
 */
public final class LurkyMods {

    private LurkyMods() {}

    /** Siempre: arreglan FPS/RAM y no dependen de Sodium. */
    public static final String[] CORE = {
            "fabric-api",        // base que piden casi todos
            "lithium",           // logica del juego mas rapida
            "ferrite-core",      // menos RAM
            "krypton",           // red mas rapida
            "badoptimizations",  // varios arreglos de rendimiento
            "dynamic-fps",       // baja FPS cuando el juego esta en segundo plano
            "moreculling",       // dibuja menos cosas tapadas
            "entityculling",     // no dibuja entidades que no ves
            "immediatelyfast",   // dibujado de HUD/texto mas rapido
            "modmenu"            // para ver/configurar los mods dentro del juego
    };

    /** Sodium y amigos: gran salto de FPS, pero necesitan el renderer LTW. Si da problemas, se quitan. */
    public static final String[] SODIUM = {
            "sodium",
            "sodium-extra",
            "reeses-sodium-options"
    };
}

# Reglas de R8 para LiteDash.

# SHT Car: los avisos de Log se conservan en release porque el motor de registro del launcher
# (Ajustes → Taller → AI Taller → Registro de errores) los lee de logcat para diagnosticar fallos.
# Antes R8 los quitaba; no quitar esta nota sin cambiar LauncherLog.

# La canción del reproductor de fábrica NWD viene en sus avisos con este nombre de clase: sin ella no se lee ningún extra.
-keepnames class com.acloud.newinterface.MusicBean
-keepclassmembers class com.acloud.newinterface.MusicBean { public static final ** CREATOR; }

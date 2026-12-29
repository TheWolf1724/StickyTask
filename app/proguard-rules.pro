# Sticky Task · Autor: TheWolf1724
# R8 renombra y ofusca en release. El JSON de exportar/importar usa nombres literales (CopiaJson),
# no reflexión; los campos de Task se conservan por precaución, para que copia y clase coincidan siempre.
-keepclassmembers class com.thewolf1724.stickytask.datos.Task {
    <fields>;
}

# org.json va en el sistema Android.
-dontwarn org.json.**

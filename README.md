# Solicitudes de inmersión — Android

## Compilación automática

El repositorio incluye el workflow `.github/workflows/build-apk.yml`. Al subir el proyecto a la rama `main`, GitHub Actions compilará la aplicación. También se puede iniciar manualmente desde la pestaña **Actions** con **Run workflow**.

La compilación utiliza Java 17, Android SDK 35 y Gradle 8.9 instalado en el runner. No depende de `gradlew` ni de archivos del Gradle Wrapper.

Cuando termine correctamente, descarga el artefacto **Solicitudes-de-inmersion-APK** desde la ejecución de Actions. Dentro estará el APK de depuración.

## Subida a GitHub

Extrae el contenido de este ZIP y sube **todo lo que contiene** al nivel raíz del repositorio. Debes ver directamente las carpetas `app`, `gradle` (propiedades del proyecto) y `.github`, además de `build.gradle.kts` y `settings.gradle.kts`. No subas la carpeta contenedora exterior.

# Llama Studio

Chat Android con interfaz oscura, tarjetas de mensajes y modelo GGUF incorporado al APK durante la compilación.

## GitHub

1. En el repositorio, crea una release con etiqueta `model-v1`.
2. Haz una copia de tu GGUF y llama a la copia `model.gguf`. Adjunta esa copia como archivo binario de la release y publícala. El archivo debe ser tu modelo autorizado.
3. Sube los archivos de esta carpeta a la raíz del repositorio. Guarda el workflow en `.github/workflows/build.yml`. Reemplaza los archivos anteriores que tengan los mismos nombres.
4. En Actions, abre Build Android APK y ejecuta Run workflow.
5. Si termina correctamente, descarga el artefacto MiIA-Llama-APK y descomprime el APK.

El APK incluye el modelo. Al abrir la aplicación por primera vez, se copia al almacenamiento interno para que llama.cpp pueda usarlo. Se necesita espacio libre adicional para esa copia.

El modelo se publica como parte de la release. En un repositorio público cualquiera podrá descargarlo. Usa un repositorio privado si quieres restringir el acceso.

Compatible con Android ARM64, desde Android 8. La compilación produce un APK de depuración. El proyecto aún necesita una compilación y prueba en un dispositivo real.

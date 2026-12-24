# Mi IA Llama para Android

Proyecto de chat local para Android ARM64. Usa llama.cpp en CPU y permite importar un archivo GGUF desde el teléfono. El modelo no está incluido en el proyecto ni se envía a un servidor.

## Compilar en GitHub Actions

1. Crea un repositorio en GitHub y sube **el contenido** de esta carpeta, incluida la carpeta oculta `.github`.
2. Abre **Actions**, selecciona **Build Android APK** y pulsa **Run workflow**. También se compila al subir cambios a main o master.
3. Cuando termine correctamente, abre la ejecución y descarga el artefacto **MiIA-Llama-APK**. Descomprime el ZIP para obtener el APK de depuración.
4. Instala el APK en un teléfono Android ARM64 (Android 8 o posterior). Android puede pedir permiso para instalar desde esa fuente.
5. Copia tu GGUF al teléfono. Abre la app y pulsa **Elegir modelo GGUF**. Espera a que termine la copia y carga.

Se necesita espacio libre adicional de al menos el tamaño del modelo para la copia interna. El archivo original permanece intacto. El chat funciona sin conexión después de importar el modelo.

## Detalles

El flujo descarga llama.cpp en la etiqueta b5046 durante la compilación. La app usa el formato de conversación de Llama 3, un contexto de 2048 tokens y generación de hasta 384 tokens por respuesta. Si el historial excede el límite, pulsa **Nuevo chat**. La velocidad depende del dispositivo.

El APK es de depuración y está firmado con la clave temporal del entorno de compilación. Para distribuir actualizaciones con la misma firma se necesita configurar una clave de publicación propia.

Este proyecto aún requiere una ejecución exitosa del flujo de compilación y una prueba en un dispositivo real.

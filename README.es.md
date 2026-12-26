# Metrortem

🌐 **Idioma / Language:** [English](README.md) | **Español**

**Aviso importante: Este proyecto es un fork personal y mejorado de Metro (creado por MuntashirAkon y basado en RetroMusicPlayer).**

## Acerca de este fork

Metrortem nació con un objetivo personal: lograr una reproducción de audio de alta precisión sobre una base de código abierto 100 % libre, sin conexión (offline) y modificable. Todo el mérito de la arquitectura principal, el diseño, las funciones y la configuración base pertenece a Metro y a sus autores originales. Sin su trabajo fundamental este fork no existiría.

## ⚠ Aviso sobre soporte y mantenimiento

Este repositorio se publica estrictamente para compartir el código fuente bajo una licencia libre por si a alguien más le resulta útil o desea desarrollar sobre él. Es un proyecto personal compartido «tal cual» (*as-is*), sin soporte activo ni seguimiento de incidencias (*issues*). Para obtener la versión oficial con soporte, visita el repositorio original de Metro.

## ✨ Diferencias clave respecto a Metro

- **Motor de audio y pipeline de 32-bit Float:** Migrado a Media3 ExoPlayer con ruta de audio PCM de 32 bits en coma flotante (`ENCODING_PCM_FLOAT`) y cadena DSP `DynamicsProcessing` para preservar el rango dinámico y la precisión del procesamiento.

- **Ecualizador gráfico de precisión de 10 bandas:** Bandas de 31 Hz – 16 kHz (rango de ±15,0 dB en pasos de 0,1 dB) con 6 preajustes integrados (*Flat*, *Bass Boost*, *Rock*, *Pop*, *Vocal*, *Treble*) más **2 ranuras de usuario persistentes (*Custom 1* y *Custom 2*)** con toque corto para cargar y pulsación larga para guardar.

- **Pre-Amp automático inteligente y Headroom manual (-12,0 dB a 0,0 dB):** Atenúa automáticamente la ganancia de entrada según los realces máximos y el solapamiento de bandas adyacentes para evitar el bombeo del limitador, con ajuste manual directo.

- **Dynamic Punch activable (MBC de 4 bandas + limitador maestro):** Combina un compresor multibanda de 4 bandas (≤120 Hz, 120–800 Hz, 800–4500 Hz, 4500–20000 Hz) con un limitador anti-clipping True-Peak de -0,8 dB. Incluye un interruptor dedicado para omitir la compresión y trabajar solo con un ecualizador puro.

- **Sonoridad integrada sin distorsión (+0,0 dB a +10,0 dB):** Procesado unificado de `DynamicsProcessing` antes del techo del limitador maestro para aumentar el volumen percibido sin clipping digital.

- **Acceso rápido al ecualizador en Reproduciendo ahora:** Icono directo de ecualizador en la barra inferior de la reproducción activa.

- **Identidad propia:** El identificador de paquete independiente permite mantener instalado Metro junto con Metrortem.

- **Experiencia mejorada en Android Auto:** Integración y facilidad de reproducción optimizadas para Android Auto.

## 📦 Funciones base heredadas

Se mantienen intactas todas las funciones principales de Metro, incluyendo:

- Totalmente libre y sin conexión: sin librerías de Google Play, sin permiso `INTERNET` y con todas las funciones Pro desbloqueadas.

- Temas e interfaz: múltiples temas claro/oscuro/AMOLED, estilos de *Now Playing*, Material You e iconos Monet.

- Reproducción y biblioteca: reproducción sin pausas (*gapless*), exploración por carpetas, Android Auto, letras sincronizadas, editor de etiquetas, listas inteligentes y temporizador de apagado.

## 🗂 Licencia

Metrortem se distribuye bajo la licencia GNU General Public License v3.0 (GPLv3), disponible en `LICENSE.md`.

**Nota: Metrortem es estrictamente un reproductor de música local sin conexión. No admite la descarga de música ni la reproducción en streaming por internet.**

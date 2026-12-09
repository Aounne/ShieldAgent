# 🛡️ ShieldAgent

**Bloqueador de anuncios y rastreadores para Android, hecho con la privacidad primero.**
*Ad & tracker blocker for Android. Privacy first. NO means NO.*

ShieldAgent crea una VPN **local** (nada sale a ningún servidor) que bloquea a nivel DNS los dominios de publicidad
y rastreo de **todas las apps**: las de Play Store, las instaladas por APK y las desconocidas.
Lo activás vos, y al desactivarlo el teléfono queda exactamente como estaba.

> ⚠️ **Versión experimental.** Probada en pocos teléfonos. Si algo falla, abrí un *Issue*.

## Qué hace
- Bloquea ~98.000 dominios de anuncios y rastreo (lista HaGeZi Pro mini, GPL-3.0).
- Registro por app: ves qué app pidió qué dominio, y bloqueás o permitís con un toque.
- Buscador por nombre de app y vista por app con sus dominios.
- Tus bloqueos manuales se guardan en tu lista al desactivar (opcional: compartirlos con la lista comunitaria).
- Tema claro/oscuro y tema navideño en diciembre.
- Sin cuentas, sin publicidad propia, sin telemetría.

## Qué NO hace (todavía)
- Solo bloquea por dominio: no puede quitar un anuncio que viene del mismo dominio que el contenido.
- No cubre IPv6 ni DNS cifrado (DoH) de otras apps.
- Android únicamente.

## Privacidad
- Todo se procesa en el teléfono. La lista, tus bloqueos y el registro nunca salen del dispositivo.
- La app solo usa internet para: (1) reenviar tus consultas DNS al servidor DNS (1.1.1.1), (2) buscar actualizaciones
  si lo activás, y (3) enviar dominios a la lista comunitaria **solo si vos lo elegís al desactivar**
  (se envían únicamente los dominios; el servicio del formulario puede ver tu IP).

## Instalación (APK)
1. Descargá el `.apk` desde **Releases**.
2. Permití instalar apps de esta fuente cuando Android lo pida.
3. Abrí ShieldAgent y tocá *Activar*.

## Compilar
Abrí el proyecto en Android Studio y ejecutá `Build > Build APK(s)`.

## Licencia
GPL-3.0 (por la lista de dominios incluida). Ver `LICENSE`.

## Créditos
Lista de bloqueo: [HaGeZi DNS Blocklists](https://github.com/hagezi/dns-blocklists) (GPL-3.0).
Desarrollado por **NathLabs**.

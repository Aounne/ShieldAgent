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
- **Menú ⋮** con diseño, estadísticas, guía de uso, comentarios y más; la pantalla principal queda limpia.
- **Estadísticas**: anuncios bloqueados hoy, últimos 7 días, ranking de semanas y de meses, y total del año. Solo se guarda un número por día, en tu teléfono; podés borrarlo.
- **Android TV**: aparece en el launcher, se maneja con el control remoto (borde de foco) y no se apaga cuando la TV limpia las apps recientes.
- **DNS cifrado (DoH)**, opcional: tus consultas DNS viajan cifradas hacia Cloudflare (si falla, usa DNS normal).
- **Actualizar lista** sin reinstalar la app: descarga la lista nueva y la verifica con SHA-256.
- Sin cuentas, sin publicidad propia, sin telemetría.

## Qué NO hace (todavía)
- Solo bloquea por dominio: no puede quitar un anuncio que viene del mismo dominio que el contenido.
- No cubre IPv6 ni el DNS cifrado que usen otras apps por su cuenta.
- Android únicamente.

## Privacidad
- Todo se procesa en el teléfono. La lista, tus bloqueos, el registro y las estadísticas nunca salen del dispositivo.
- Entre sesiones solo se conservan tus permisos/bloqueos manuales y **un número por día** (cuántos anuncios se bloquearon): sin dominios, sin apps, sin horas. Se borra con "Borrar historial".
- La app solo usa internet para: (1) reenviar tus consultas DNS al servidor DNS (1.1.1.1), por UDP o cifradas (DoH) si lo activás,
  (2) buscar actualizaciones de la app (solo versión GitHub, si lo activás), (3) descargar la lista nueva cuando tocás
  *Actualizar lista*, y (4) enviar dominios a la lista comunitaria **solo si vos lo elegís al desactivar**
  (se envían únicamente los dominios; el servicio del formulario puede ver tu IP).

## Instalación (APK)
1. Descargá el `.apk` desde **Releases**.
2. Permití instalar apps de esta fuente cuando Android lo pida.
3. Si Play Protect muestra un aviso, tocá **Más detalles → Instalar de todas formas** (ver abajo).
4. Abrí ShieldAgent y tocá *Activar*.

### ⚠️ Aviso de Google Play Protect
![Aviso de Play Protect](docs/play-protect.png)

Android puede decir *"Se bloqueó la app para proteger tu dispositivo"*. No es que la app sea maliciosa: Play Protect
simplemente **no vio antes una app de este desarrollador** (ShieldAgent es independiente y aún no está en Play Store).
Tocá **Más detalles** y después **Instalar de todas formas**. Si el instalador queda en "Instalando…", reiniciá el teléfono.
Podés verificar el archivo comparando su SHA-256 con el publicado en la página de la versión.

## Versiones
- **Experimental (GitHub)**: la de este repositorio; se actualiza desde la app.
- **Play Store** (en preparación): misma app sin actualizador interno ni permiso para instalar apps. Se compila con el sabor `play`.

## Compilar
Abrí el proyecto en Android Studio, elegí la variante en *Build Variants* (`experimentalRelease` o `playRelease`) y ejecutá `Build > Generate Signed App Bundle / APK`.

## Licencia
GPL-3.0 (por la lista de dominios incluida). Ver `LICENSE`.

## Créditos
Lista de bloqueo: [HaGeZi DNS Blocklists](https://github.com/hagezi/dns-blocklists) (GPL-3.0).
Desarrollado por **NathLabs**.

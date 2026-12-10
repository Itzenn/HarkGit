# HarkGit

**Cliente self-hosted para tus repos, directo desde Android.** Elige un repo de GitHub y sírvelo desde tu teléfono: sitios estáticos, apps Node.js y bots o apps Python, con túnel público en un toque y una consola nativa conectada a Termux.

Construida por Hark y Lenoxlkz.

## Qué hace (Fase 1)

| Función | Cómo funciona |
|---|---|
| Sitios estáticos | HarkGit descarga la rama (zipball) y la sirve con su propio servidor HTTP embebido, con fallback SPA y 404 personalizado. No necesita Termux. |
| Node.js / Python | Se clonan y ejecutan en Termux (`~/harkgit/<proyecto>`) mediante `RUN_COMMAND`: `git clone/fetch`, instalación, inicio en segundo plano con `PORT`, PID y logs. |
| Consola nativa | Ejecuta comandos en Termux o en el shell de Android sin salir de la app, conservando el directorio actual e historial. |
| Túnel público | `cloudflared` (Quick Tunnel) desde Termux, devuelve una URL `trycloudflare.com`. |
| Siempre vivo | Servicio en primer plano + wakelock, y `termux-wake-lock` en Termux. |
| Repos privados | Token personal de GitHub guardado cifrado (Android Keystore). |

## Preparar Termux

1. Instala Termux desde F-Droid o GitHub (la de Play Store no sirve).
2. En HarkGit toca **Preparar Termux**: pide el permiso, y la única vez que entras a Termux es para pegar esta línea (Termux no acepta órdenes de otras apps hasta que tú lo activas):

```sh
mkdir -p ~/.termux && echo 'allow-external-apps=true' >> ~/.termux/termux.properties && termux-reload-settings
```

3. Vuelve a HarkGit: hace `pkg upgrade` e instala git, Node.js LTS, Python y cloudflared solo, mostrando cada línea en vivo.

## Tu app debe escuchar en `$PORT`

```js
// Node
app.listen(process.env.PORT || 3000, "0.0.0.0")
```

```python
# Python
port = int(os.environ.get("PORT", 8000))
```

## Releases y actualizaciones

- Cada tag `vX.Y.Z` publica un APK de producción firmado en **Releases**.
- HarkGit revisa la última release al abrirse y ofrece descargarla e instalarla con progreso.
- Las compilaciones de CI (`-dev`) se instalan aparte (`com.itzenn.harkgit.dev`) para no pisar la de producción.
- La clave de firma está en `signing/`; si defines los secrets `HARKGIT_KEYSTORE_B64`, `HARKGIT_KEYSTORE_PASSWORD`, `HARKGIT_KEY_ALIAS` y `HARKGIT_KEY_PASSWORD`, Release usa esos.

## Compilar

CI (GitHub Actions) genera el APK debug en cada push: pestaña **Actions → Android CI → artefacto HarkGit-debug**.

Local: `gradle :app:assembleDebug` con JDK 17 y Android SDK 34.

## Hoja de ruta

- **Fase 1** (esta): estático embebido, Node/Python vía Termux, consola, túnel.
- **Fase 2**: runtime propio empaquetado (sin depender de Termux), deploy automático al hacer push, métricas de CPU/RAM por proceso, terminal PTY interactiva.

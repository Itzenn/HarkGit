## HarkGit 0.2.4

- Nuevo: botón «Forzar cancelación» en el modal en vivo; mata todo el proceso en Termux.
- Arreglado: npm 12 ya no bloquea scripts de instalación (esbuild) ni omite devDependencies (vite: not found).
- Arreglado: si la instalación usa pkg, HarkGit hace pkg upgrade una vez al día para evitar librerías desfasadas (ffmpeg pedía libssl.so.4).

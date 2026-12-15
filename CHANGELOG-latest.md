## HarkGit 0.2.5

- npm ahora muestra solo errores reales (sin cientos de avisos ERESOLVE) y usa legacy-peer-deps para evitar conflictos de dependencias.
- «Copiar últimas líneas» copia las 150 líneas finales, donde está el error.
- Arreglado «vite: not found»: si node_modules quedó a medias de un intento anterior, HarkGit lo borra y reinstala limpio automáticamente.

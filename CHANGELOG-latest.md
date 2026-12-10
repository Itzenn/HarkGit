## HarkGit 0.2.1

- Arreglado: el registro en vivo no mostraba la salida de Termux (Android no deja abrir sockets por /dev/fd).
- La instalación de dependencias ahora se ve línea por línea, y si Termux tiene paquetes a medias se repara solo (dpkg --configure -a + pkg upgrade) y reintenta.
- pkg ya no se queda esperando confirmaciones: HarkGit lo configura en modo no interactivo.
- La barra flotante ya no tapa el final de las pantallas.

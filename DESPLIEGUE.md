# Despliegue del sistema de biblioteca

En producción el sistema tiene tres piezas:

```
Navegador ──► Nginx :80 ──┬── /            → archivos de Angular (SPA estática)
                          └── /api/...     → Spring Boot :8080 (se quita el prefijo /api)
                                                  │
                                                  └──► MySQL :3306 (datos y portadas)
```

- **Front-end:** Angular publicado como SPA estática y servido por Nginx.
- **Back-end:** el JAR de Spring Boot con el perfil `prod`, ya sea con `java -jar` o con Docker.
- **Base de datos:** MySQL, que también guarda las portadas (tabla `portada`).

---

## 1. Requisitos

| Componente | Versión |
|---|---|
| Java (JDK para compilar, JRE para ejecutar) | **21** |
| Node.js (solo para compilar Angular) | 20.19+ o 22.12+ (probado con 24) |
| MySQL / MariaDB | MySQL 8 o MariaDB 10.4+ |
| Nginx | 1.18+ |
| Docker (opcional, para el back-end) | 24+ |

> **Windows:** si `java -version` muestra Java 8, el `java` del PATH no es el correcto. Usa
> `"$env:JAVA_HOME\bin\java"` o pon el JDK 21 primero en el PATH. Maven (`mvnw.cmd`) ya usa `JAVA_HOME`.

### MySQL

1. Crea la base y un usuario propio para la aplicación. No uses `root` sin contraseña:

   ```sql
   CREATE DATABASE biblioteca CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
   CREATE USER 'biblioteca'@'localhost' IDENTIFIED BY 'una-clave-segura';
   GRANT ALL PRIVILEGES ON biblioteca.* TO 'biblioteca'@'localhost';
   ```

   Las tablas las crea la aplicación al arrancar (`ddl-auto=update`).

2. **`max_allowed_packet` debe ser de al menos 16M**, porque las portadas de hasta 5 MB se guardan en la base:
   - **MySQL 8:** ya trae 64M por defecto.
   - **XAMPP/MariaDB:** trae 1M. En `my.ini`, sección `[mysqld]`, cambia a `max_allowed_packet=16M` y reinicia MySQL.

---

## 2. Variables de entorno del back-end

Con `SPRING_PROFILES_ACTIVE=prod` se carga `application-prod.properties`. En ese perfil, las variables marcadas
como obligatorias no tienen valor por defecto: si falta alguna, Spring no arranca e indica cuál
(`Could not resolve placeholder 'DB_URL'`).

| Variable | Obligatoria | Ejemplo | Descripción |
|---|---|---|---|
| `SPRING_PROFILES_ACTIVE` | sí | `prod` | Activa el perfil de producción. El Dockerfile ya la define. |
| `DB_URL` | sí | `jdbc:mysql://localhost:3306/biblioteca` | URL JDBC de MySQL. En MySQL 8 sin SSL agrega `?allowPublicKeyRetrieval=true&useSSL=false`. |
| `DB_USUARIO` | sí | `biblioteca` | Usuario de MySQL. |
| `DB_CLAVE` | sí | `una-clave-segura` | Contraseña de MySQL. |
| `JWT_SECRETO` | sí | (frase aleatoria de 32 o más caracteres) | Firma los tokens de sesión. Genera una propia, por ejemplo con `openssl rand -base64 48`. |
| `JWT_DURACION_MINUTOS` | no | `120` | Duración de la sesión. Por defecto, 120. |
| `ADMIN_EMAIL` | sí | `admin@midominio.com` | Administrador que se crea en el primer arranque si no existe. |
| `ADMIN_CLAVE` | sí | (8 o más caracteres) | Contraseña de ese administrador. Cámbiala después desde "Mi perfil". |
| `CORS_ORIGENES` | sí | `https://biblioteca.midominio.com` | Orígenes permitidos, separados por coma. Detrás de Nginx el front-end y la API comparten origen, así que basta con la URL pública del sitio. |
| `SERVER_PORT` | no | `8080` | Puerto del back-end. Por defecto, 8080. |

**No escribas estos valores en archivos que se suban al repositorio.**

- **Seguridad de las claves:** si `JWT_SECRETO` o `ADMIN_CLAVE` quedan con el valor de demostración, el back-end lo muestra como advertencia en el log al arrancar. En producción no deben tener ese valor.
- **¿Por qué `ddl-auto=update` y no `validate`?** El proyecto no usa una herramienta de migraciones (Flyway o Liquibase): el esquema lo crea Hibernate.
  - Con `validate`, el primer despliegue sobre una base vacía no arrancaría.
  - `update` solo agrega tablas y columnas y nunca borra datos.
  - Si más adelante se adopta Flyway, conviene cambiar a `validate`.

---

## 3. Compilar

```powershell
# Back-end: genera biblioteca\target\biblioteca-0.0.1-SNAPSHOT.jar
cd biblioteca
.\mvnw.cmd clean package -DskipTests

# Front-end: build de producción como SPA estática → front-Biblioteca\dist\front-Biblioteca-spa\browser
cd ..\front-Biblioteca
npm ci
npm run build:spa
```

`npm run build` sigue generando el build de producción con SSR en `dist/front-Biblioteca`.
Para Nginx se usa `npm run build:spa` por estos motivos:
- Todas las rutas del proyecto ya se renderizan en el cliente (`RenderMode.Client` en `app.routes.server.ts`).
- La sesión vive en `sessionStorage`, que el servidor no puede leer.

Por eso un servidor Node no aportaría nada. Además, `build:spa` genera un `index.html` normal, que Nginx entrega para todas
las rutas de Angular.

---

## 4. Publicar sin Docker (java -jar + Nginx)

### 4.1 Back-end

Linux:

```bash
export SPRING_PROFILES_ACTIVE=prod
export DB_URL='jdbc:mysql://localhost:3306/biblioteca'
export DB_USUARIO='biblioteca'
export DB_CLAVE='una-clave-segura'
export JWT_SECRETO='pon-aqui-una-frase-larga-y-aleatoria-de-32-o-mas-caracteres'
export ADMIN_EMAIL='admin@midominio.com'
export ADMIN_CLAVE='OtraClaveSegura2026'
export CORS_ORIGENES='https://biblioteca.midominio.com'
java -jar biblioteca-0.0.1-SNAPSHOT.jar
```

Windows (PowerShell):

```powershell
$env:SPRING_PROFILES_ACTIVE = "prod"
$env:DB_URL = "jdbc:mysql://localhost:3306/biblioteca"
$env:DB_USUARIO = "biblioteca"
$env:DB_CLAVE = "una-clave-segura"
$env:JWT_SECRETO = "pon-aqui-una-frase-larga-y-aleatoria-de-32-o-mas-caracteres"
$env:ADMIN_EMAIL = "admin@midominio.com"
$env:ADMIN_CLAVE = "OtraClaveSegura2026"
$env:CORS_ORIGENES = "http://localhost"
& "$env:JAVA_HOME\bin\java" -jar biblioteca\target\biblioteca-0.0.1-SNAPSHOT.jar
```

En un servidor Linux conviene dejarlo como servicio de systemd, para que se reinicie solo.

Primero, crea el archivo `/etc/biblioteca.env` con las variables anteriores (formato `CLAVE=valor`, una por línea) y protégelo con `chmod 600`.

Después, crea `/etc/systemd/system/biblioteca.service`:

```ini
[Unit]
Description=Biblioteca (Spring Boot)
After=network.target mysql.service

[Service]
User=biblioteca
EnvironmentFile=/etc/biblioteca.env
ExecStart=/usr/bin/java -jar /opt/biblioteca/biblioteca.jar
Restart=on-failure

[Install]
WantedBy=multi-user.target
```

Por último, activa el servicio:

```bash
sudo systemctl daemon-reload && sudo systemctl enable --now biblioteca
```

### 4.2 Back-end con Docker (alternativa)

`biblioteca/Dockerfile` hace dos etapas:

1. Compila el JAR con `maven:3.9-eclipse-temurin-21`.
2. Lo ejecuta con `eclipse-temurin:21-jre`, con un usuario sin privilegios y `SPRING_PROFILES_ACTIVE=prod`.

```bash
cd biblioteca
docker build -t biblioteca-backend .
docker run -d --name biblioteca-backend --restart unless-stopped -p 127.0.0.1:8080:8080 \
  -e DB_URL='jdbc:mysql://host.docker.internal:3306/biblioteca' \
  -e DB_USUARIO=biblioteca -e DB_CLAVE='una-clave-segura' \
  -e JWT_SECRETO='...' -e ADMIN_EMAIL='admin@midominio.com' -e ADMIN_CLAVE='...' \
  -e CORS_ORIGENES='https://biblioteca.midominio.com' \
  biblioteca-backend
```

- **Dentro del contenedor, `localhost` es el propio contenedor.** Para llegar al MySQL de la máquina usa `host.docker.internal` (Docker Desktop). En Linux agrega `--add-host=host.docker.internal:host-gateway`.
- **`-p 127.0.0.1:8080:8080`** deja el back-end accesible solo para el Nginx de la misma máquina.

### 4.3 Front-end y Nginx

1. Copia `front-Biblioteca/dist/front-Biblioteca-spa/browser/*` a `/var/www/biblioteca/`.
2. Copia `deploy/nginx.conf` a `/etc/nginx/conf.d/biblioteca.conf`. En `server_name` pon tu dominio y, si el back-end no está en `127.0.0.1:8080`, cambia el bloque `upstream`.
3. Recarga Nginx: `sudo nginx -t && sudo systemctl reload nginx`.

Qué hace `deploy/nginx.conf`:
- **Archivos de Angular:** los sirve desde `/var/www/biblioteca`.
- **Rutas de Angular:** con `try_files $uri $uri/ /index.html`, entrar directo a `/libros/editar/5` o refrescar con F5 no da 404.
- **API:** reenvía `/api/...` a `http://127.0.0.1:8080/...` y quita el prefijo `/api`, igual que `proxy.conf.json` en desarrollo.
- **Subida de portadas:** `client_max_body_size 6m`.
- **Cabeceras de seguridad:** `X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy` y `Permissions-Policy`, y oculta la versión de Nginx.
- **Caché:** larga para los `.js` y `.css` con hash en el nombre; `index.html` sin caché.

---

## 5. Verificación después de publicar

Reemplaza `https://biblioteca.midominio.com` por tu dirección (o `http://localhost`).

| # | Qué probar | Cómo | Resultado esperado |
|---|---|---|---|
| 1 | La página carga | Abrir la URL en el navegador | Pantalla de inicio de sesión |
| 2 | Rutas directas | Abrir `/catalogo` o `/libros/editar/1` directamente y pulsar F5 | La aplicación carga (sin 404 de Nginx) |
| 3 | El back-end responde | `curl -i https://biblioteca.midominio.com/api/prestamos/reglas` | `401` (la API responde y pide sesión). Un `502` significa que Nginx no llega al back-end. |
| 4 | Login | Entrar con `ADMIN_EMAIL` / `ADMIN_CLAVE` | Se ve el catálogo con las opciones de administrador |
| 5 | Permisos | Registrar un lector, iniciar sesión con él y pedir una ruta de administrador: `curl -i -H "Authorization: Bearer <token del lector>" https://.../api/usuarios` | `403` |
| 6 | Portadas | Como administrador, editar un libro, subir una portada JPG/PNG/WEBP y guardar | La portada se ve en el catálogo; `GET /api/libros/{id}/portada?v=...` responde `200` con `image/...` sin token |
| 7 | Límite de tamaño | Subir una imagen de más de 5 MB | Mensaje "La imagen no debe superar 5 MB" (no un error 413 de Nginx) |

Para obtener el token del lector en la prueba 5:

```bash
curl -s -X POST https://.../api/auth/login -H "Content-Type: application/json" \
  -d '{"email":"lector@correo.com","clave":"..."}'
```

---

## 6. Logs y reinicio

| Servicio | Ver logs | Reiniciar |
|---|---|---|
| Back-end (systemd) | `journalctl -u biblioteca -f` | `sudo systemctl restart biblioteca` |
| Back-end (Docker) | `docker logs -f biblioteca-backend` | `docker restart biblioteca-backend` |
| Back-end (`java -jar` en consola) | Se muestran en la misma consola | `Ctrl+C` y volver a ejecutar |
| Nginx | `/var/log/nginx/access.log` y `/var/log/nginx/error.log` | `sudo nginx -t && sudo systemctl reload nginx` |
| MySQL | `journalctl -u mysql` (Linux) o el panel de XAMPP | `sudo systemctl restart mysql` |

Para publicar una versión nueva:

1. Compila de nuevo (sección 3).
2. Reemplaza el JAR y reinicia el back-end.
3. Copia el nuevo `browser/*` a `/var/www/biblioteca/`. Nginx no necesita reiniciarse.

---

## 7. HTTPS con Let's Encrypt

Con un dominio que apunte al servidor y los puertos 80 y 443 abiertos:

```bash
sudo apt install certbot python3-certbot-nginx
sudo certbot --nginx -d biblioteca.midominio.com
```

Certbot hace tres cosas:
- Obtiene el certificado.
- Agrega a `biblioteca.conf` el bloque `listen 443 ssl` y la redirección de HTTP a HTTPS.
- Programa la renovación automática. Para comprobarla: `sudo certbot renew --dry-run`.

Después de activar HTTPS:
- Pon `CORS_ORIGENES=https://biblioteca.midominio.com` y reinicia el back-end.
- Opcional: agrega en Nginx `add_header Strict-Transport-Security "max-age=31536000" always;`. Hazlo solo cuando HTTPS funcione bien, porque los navegadores recuerdan esta cabecera.

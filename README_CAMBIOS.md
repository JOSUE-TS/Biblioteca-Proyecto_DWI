# Cambios: sistema de biblioteca completo

Este documento resume lo que se agregó para completar el sistema de gestión de biblioteca.

## 1. Reglas de préstamo

Se aplican tanto si el préstamo lo pide el lector desde el catálogo como si lo registra el administrador.

| Regla | Valor por defecto | Propiedad en `application.properties` |
|---|---|---|
| Máximo de préstamos activos por lector | 3 | `biblioteca.prestamo.max-activos` |
| Plazo máximo de devolución | 14 días | `biblioteca.prestamo.plazo-maximo-dias` |
| Multa por día de retraso | S/ 1.00 | `biblioteca.prestamo.multa-por-dia` |
| Días que se guarda un ejemplar reservado | 3 | `biblioteca.reserva.dias-retencion` |
| Máximo de reservas activas por lector | 3 | `biblioteca.reserva.max-activas` |

- Un lector con **préstamos vencidos** o **multas sin pagar** no puede pedir ni reservar libros.
- Un lector no puede tener **dos ejemplares del mismo libro** a la vez.
- La fecha de devolución debe estar entre hoy y hoy + plazo máximo. El administrador puede **renovar** un préstamo hasta el plazo máximo contado desde hoy.
- Todos los mensajes de error explican el motivo exacto (por ejemplo: "Tiene multas pendientes por S/ 5.00…").

## 2. Multas

- Al registrar una devolución tardía se calcula la multa: días de retraso × multa por día.
- El administrador registra el pago con **Cobrar multa** en la pantalla de Préstamos.
- No se puede eliminar un préstamo con multa pendiente.

## 3. Reservas (lista de espera)

1. Si un libro no tiene ejemplares, el lector puede **reservarlo** desde su ficha en el catálogo y queda en la cola con su número de puesto.
2. Cuando se devuelve un ejemplar, no vuelve al estante: se **aparta** para el primero de la cola durante 3 días.
3. Si el lector lo retira, la reserva queda como entregada. Si no lo retira a tiempo, **expira** y el ejemplar pasa al siguiente. Esta revisión se hace cada hora y también cada vez que se consultan las reservas.
4. Si el administrador aumenta los ejemplares de un libro, los nuevos atienden primero la cola.
5. El lector puede cancelar sus reservas, y el administrador puede cancelar cualquiera.

## 4. Pantallas nuevas y mejoradas (frontend)

- **Préstamos (admin):**
  - Búsqueda por libro, lector, código o correo.
  - Filtros: En curso, Vencidos, Devueltos, Con multa.
  - Paginación.
  - Indicadores de activos, vencidos, reservas y multas por cobrar.
  - Acciones de editar o renovar, eliminar y cobrar multa.
  - Pestaña **Reservas** con el botón **Entregar**.
- **Reportes (admin):**
  - Indicadores de la colección y de la circulación.
  - Los 5 libros más prestados.
  - Préstamos vencidos con la multa acumulada.
  - Lectores con multas pendientes.
- **Mi perfil (todos):**
  - Datos de la cuenta y edición de nombre y apellido.
  - Cambio de contraseña, que pide la actual.
  - Para lectores: el estado de su cuenta y el motivo si está bloqueado.
- **Mis préstamos (lector):** sus reservas con su puesto en la cola, los días de retraso, las multas y un aviso si no puede pedir libros.
- **Catálogo:**
  - Paginación en el servidor.
  - Búsqueda por título, autor, categoría o ISBN.
  - Botón **Reservar** cuando no hay ejemplares.
  - El calendario solo deja elegir fechas dentro del plazo.
- **Usuarios:** paginación en el servidor. El administrador no puede cambiar su propio rol ni su correo.

## 5. Seguridad y validaciones

- Antes de eliminar se valida y se explica el motivo:
  - Un libro o un usuario con historial de préstamos no se puede eliminar.
  - Una categoría con libros no se puede eliminar.
  - No se puede eliminar nada que tenga reservas activas.
- Nadie puede eliminarse a sí mismo ni quitarse el rol de administrador, y siempre debe quedar al menos un administrador.
- **Una cuenta por persona (DNI único):** el registro y el formulario de usuarios piden el DNI (8 dígitos) y no aceptan dos cuentas con el mismo DNI. Es obligatorio para los lectores y opcional para los administradores. Un lector antiguo sin DNI puede iniciar sesión, pero no puede pedir ni reservar libros hasta registrarlo en "Mi perfil". Allí solo puede registrarlo una vez; después, solo el administrador puede corregirlo. En Usuarios se puede buscar por DNI, y el DNI aparece al elegir el lector de un préstamo.
- El **código de usuario se genera automáticamente** al crear la cuenta: `LEC-XXXXXXXX` para lectores y `ADM-XXXXXXXX` para administradores. No se pide en el formulario ni se puede editar después.
- Las contraseñas deben tener al menos 8 caracteres: en el registro, al crear o editar usuarios y al cambiarla desde el perfil.
- Un lector que entra a una ruta de administrador ahora recibe **403** en lugar de 401. Antes, el 401 cerraba su sesión.

## 6. Secretos con variables de entorno

`application.properties` ya no obliga a guardar claves en el código. Cada valor puede venir de una variable de entorno; si la variable no existe, se usa el valor de desarrollo:

| Variable | Para qué sirve |
|---|---|
| `DB_URL`, `DB_USUARIO`, `DB_CLAVE` | Conexión a MySQL |
| `JWT_SECRETO` | Secreto para firmar los tokens (mínimo 32 caracteres) |
| `JWT_DURACION_MINUTOS` | Duración de la sesión |
| `ADMIN_EMAIL`, `ADMIN_CLAVE` | Administrador inicial |

Si se usan los valores de demostración, el backend muestra una advertencia al arrancar.

Ejemplo en Windows (PowerShell), antes de `.\mvnw.cmd spring-boot:run`:

```powershell
$env:JWT_SECRETO = "una-frase-larga-y-secreta-de-al-menos-32-caracteres"
$env:ADMIN_CLAVE = "OtraClaveSegura2026"
```

## 7. Paginación (API)

| Endpoint | Parámetros |
|---|---|
| `GET /prestamos/pagina` | `q`, `estado` (TODOS, POR_RECOGER, ACTIVOS, POR_VENCER, VENCIDOS, DEVUELTOS, ANULADOS, MULTAS), `pagina`, `tamano` (máx. 50) |
| `GET /libros/pagina` | `q`, `categoriaId`, `estado` (todos, disponibles, prestados), `pagina`, `tamano` (máx. 50) |
| `GET /usuarios/pagina` | `q`, `pagina`, `tamano` (máx. 50) |
| `GET /lectores/pagina` | `q`, `estado`, `pagina`, `tamano` (máx. 50) |
| `GET /categorias/pagina` | `q` (nombre), `pagina`, `tamano` (máx. 50) |
| `GET /autores/pagina` | `q` (nombre), `pagina`, `tamano` (máx. 50) |
| `GET /reservas/pagina` | `q` (libro, lector o DNI), `estado` (ACTIVAS, TODAS, PENDIENTE, DISPONIBLE, COMPLETADA, CANCELADA, EXPIRADA), `pagina`, `tamano` (máx. 50) |
| `GET /prestamos/mios/historial` | `q` (título), `pagina`, `tamano` (máx. 50). Historial del lector: devueltos, cancelados y expirados |
| `GET /reportes/vencidos` | `q` (libro, lector o DNI), `pagina`, `tamano` (máx. 50) |
| `GET /reportes/deudores` | `q` (libro, lector o DNI), `pagina`, `tamano` (máx. 50) |
| `GET /libros/resumen` | Totales del catálogo |

Los endpoints sin paginar (`GET /libros`, `/prestamos`, `/usuarios`, `/categorias`, `/autores`, `/reservas`) siguen funcionando; `/categorias` y `/autores` se usan en los selectores del formulario de libro.

En Angular todas las tablas usan el componente compartido `app-paginador` (10 filas por página, búsqueda con espera de 300 ms).

## 8. Endpoints nuevos

- `GET /prestamos/reglas`
- `PUT /prestamos/{id}/pagar-multa`
- `GET /reservas` (admin), `GET /reservas/mias`, `POST /reservas`, `PUT /reservas/{id}/cancelar`
- `GET /reportes` (admin)
- `GET /perfil`, `PUT /perfil`, `PUT /perfil/clave`

## 9. Base de datos

Con `spring.jpa.hibernate.ddl-auto=update`, Hibernate crea solo:

- La tabla `reserva`.
- Las columnas `multa`, `multa_pagada` y `fecha_pago_multa` en `prestamo`.
- La columna `dni` (única) en `usuario`. Los usuarios existentes quedan con el DNI vacío.

No hace falta tocar MySQL a mano. Los préstamos antiguos se leen como "sin multa".

## 10. Pruebas

Hay 81 pruebas unitarias en `biblioteca/src/test/java/com/example/biblioteca/servicio/`. Cubren:

- Reglas de préstamo, multas y devoluciones.
- Reservas.
- Protecciones de usuarios.
- Eliminaciones.
- Portadas: guardar, reemplazar, eliminar y rechazar tipo o tamaño inválido.

No necesitan base de datos:

```powershell
cd biblioteca
.\mvnw.cmd test -Dtest="*ServicioTest,EliminacionesTest"
```

La prueba original `BibliotecaApplicationTests` (que arranca toda la aplicación) sigue necesitando MySQL encendido.

## 11. Portadas guardadas en MySQL

Las portadas ya no se guardan como archivos en `uploads/portadas`. Ahora están en la tabla `portada`:

| Columna | Contenido |
|---|---|
| `libro_id` | Libro al que pertenece (único: una portada por libro) |
| `datos` | La imagen (`LONGBLOB`) |
| `tipo_contenido` | `image/jpeg`, `image/png` o `image/webp`, detectado por el contenido del archivo |
| `tamano`, `fecha_subida` | Tamaño en bytes y fecha de la última subida |

`Libro` no apunta a `Portada`, así que el catálogo nunca carga las imágenes. El JSON de cada libro trae:

- `portadaUrl`: `/libros/{id}/portada?v=...`, o `null` si no tiene portada.
- `tienePortada`: `true` o `false`.

El valor `v` cambia cada vez que se reemplaza la portada, para que el navegador no muestre la anterior.

| Endpoint | Acceso | Qué hace |
|---|---|---|
| `POST /libros/{id}/portada` (multipart, campo `archivo`) | ADMIN | Guarda o reemplaza la portada. Máximo 5 MB, solo JPG, PNG o WEBP. |
| `GET /libros/{id}/portada` | Público | Devuelve la imagen. Con `?v=` se guarda en caché un año. Responde 404 si no hay portada. |
| `DELETE /libros/{id}/portada` | ADMIN | Quita la portada. |
| `DELETE /libros/{id}` | ADMIN | Elimina el libro y también su portada. |

**Migración.** Al arrancar, `MigracionPortadas` busca libros cuya `portadaUrl` aún empieza con `/uploads/portadas/`. Copia esas imágenes a la tabla `portada` y cambia la URL. Como la URL cambia, en los siguientes arranques ya no hay nada que migrar. Busca los archivos en `uploads/portadas` de la raíz del proyecto y en `biblioteca/uploads/portadas`, porque la carpeta depende de dónde se arrancó el backend. Los archivos originales no se borran; cuando compruebes que las portadas se ven bien, puedes eliminar esas carpetas.

**Clases eliminadas.** `AlmacenPortadas` y `ConfiguracionRecursosPortadas` se eliminaron, y `/uploads/portadas/**` ya no es una ruta pública.

**Requisito de MySQL.** MySQL rechaza cualquier consulta mayor que `max_allowed_packet`, y XAMPP trae 1 MB. Para guardar portadas de hasta 5 MB:

1. En `C:\xampp\mysql\bin\my.ini`, en la sección `[mysqld]`, cambia `max_allowed_packet=1M` por `max_allowed_packet=16M`.
2. Reinicia MySQL.

Si no lo cambias, el backend lo avisa al arrancar, y al subir una imagen grande responde: "La base de datos no acepta una imagen tan grande".

## 12. Despliegue

La guía completa está en [`DESPLIEGUE.md`](DESPLIEGUE.md). Incluye requisitos, variables de entorno, compilación, publicación con `java -jar` o Docker y Nginx, verificación, logs y HTTPS. Archivos agregados:

| Archivo | Para qué sirve |
|---|---|
| `biblioteca/src/main/resources/application-prod.properties` | Perfil `prod` (detalle abajo). |
| `biblioteca/Dockerfile` | Imagen del back-end en dos etapas (detalle abajo). |
| `biblioteca/.dockerignore` | Deja fuera de la imagen `target/`, `uploads/` y los archivos del IDE. |
| `deploy/nginx.conf` | Sirve Angular y reenvía `/api` al back-end (detalle abajo). |
| `front-Biblioteca/angular.json` (configuración `spa`) y `npm run build:spa` | Build de producción como SPA estática con `index.html`, en `dist/front-Biblioteca-spa/browser`. `npm run build` no cambia. |

**Perfil `prod`.** Lo sensible viene de variables de entorno sin valor por defecto: `DB_URL`, `DB_USUARIO`, `DB_CLAVE`, `JWT_SECRETO`, `ADMIN_EMAIL`, `ADMIN_CLAVE` y `CORS_ORIGENES`. Las opcionales son `JWT_DURACION_MINUTOS` y `SERVER_PORT`. Además:

- `show-sql=false` y logs en nivel `INFO`.
- `ddl-auto=update`, porque el proyecto no usa migraciones (Flyway) y Hibernate crea el esquema.

**`biblioteca/Dockerfile`.**

1. Compila con `maven:3.9-eclipse-temurin-21`.
2. Ejecuta con `eclipse-temurin:21-jre`, con usuario no root, `EXPOSE 8080` y `SPRING_PROFILES_ACTIVE=prod`.

**`deploy/nginx.conf`.**

- Sirve los archivos de Angular.
- Entrega `index.html` para cualquier ruta de Angular (`try_files $uri $uri/ /index.html`).
- Reenvía `/api/` a `http://127.0.0.1:8080/` quitando el prefijo, igual que `proxy.conf.json`.
- Permite subir portadas con `client_max_body_size 6m`.
- Agrega cabeceras básicas de seguridad.

**El front-end se publica como SPA estática con Nginx, no con SSR en Node.** Los motivos:

- Todas las rutas ya usan `RenderMode.Client`.
- La sesión está en `sessionStorage`, que el servidor no puede leer.
- Nginx ya hace falta como proxy de `/api`.

Un servidor Node no aportaría nada y sería un proceso más que mantener.

## 13. Mejoras de la entrega final

Todas las reglas se validan en el back-end (la API decide y responde `{"error": "..."}`); Angular
repite las validaciones simples para avisar antes de enviar y muestra el mensaje de la API si algo se rechaza.

### Reglas nuevas

**Renovaciones controladas.**

- Cada préstamo guarda un contador `renovaciones` (columna nueva; las filas antiguas cuentan 0).
- Máximo `biblioteca.prestamo.max-renovaciones` renovaciones (2 por defecto).
- No se renueva un préstamo devuelto, vencido, ni uno cuyo libro tiene reservas PENDIENTES de otros lectores.
- La nueva fecha debe ser posterior a la actual y no superar el plazo máximo contado desde hoy.
- El lector renueva sus préstamos desde "Mis préstamos"; si el préstamo no es suyo, la API responde 403.
- En la pantalla del administrador hay un botón "Renovar", y **editar** un préstamo extendiendo la fecha
  cuenta como renovación con las mismas reglas. Adelantar la fecha no puede dejarla antes de hoy.

**Ejemplares coherentes al editar un libro.**

- `ejemplaresTotales` no puede quedar por debajo de los prestados (préstamos sin devolver) más los
  apartados para reservas (reservas DISPONIBLE). Se cuentan en la base, no solo con los contadores del libro.
- Se recalculan `ejemplaresDisponibles` (siempre entre 0 y el total) y `disponible`.
- Al devolver un libro, `ejemplaresDisponibles` ya no puede pasar del total.

**Validaciones de libro (back-end y Angular).**

- ISBN opcional; si se envía debe ser ISBN-10 (9 dígitos + dígito o X) o ISBN-13. Se aceptan guiones y espacios.
- Año de publicación entre 1450 y el año actual (calculado, ya no fijo en 2026 en el HTML).

**Avisos de vencimiento.**

- Los préstamos que vencen en los próximos `biblioteca.prestamo.dias-aviso` días (2) se resaltan en
  "Mis préstamos" y en el perfil del lector.
- La pantalla de Préstamos del administrador tiene el filtro "Por vencer" (`estado=POR_VENCER`).
- Cada préstamo incluye en el JSON `diasParaVencer` (calculado; null si ya se devolvió) y `renovaciones`.

**Historial del lector.** "Mis préstamos" separa los préstamos en curso del historial (devueltos) e indica
si la multa de cada uno está pagada o pendiente.

### Correcciones

| Problema | Solución |
| --- | --- |
| El login validaba `minLength(6)` y las contraseñas exigen 8. | El login solo exige que la contraseña no esté vacía: la longitud se valida al crearla o cambiarla, no al entrar. |
| El formulario de libro descargaba todos los libros para editar uno. | Usa `GET /libros/{id}`. |
| Los endpoints paginados aceptaban hasta 100 elementos. | `tamano` se limita a 50 (`Pagina.TAMANO_MAXIMO`) en libros, préstamos y usuarios. |
| El administrador podía poner una fecha estimada pasada (el préstamo quedaba vencido al instante) y extender sin límite préstamos vencidos o con lectores esperando. | La fecha no puede ser anterior a hoy y toda extensión aplica las reglas de renovación. |
| Al devolver un libro, los disponibles podían superar el total. | La consulta `liberar` no deja pasar de `ejemplaresTotales`. |
| Al editar un libro, los ocupados se calculaban solo con los contadores, que podían estar desfasados. | Se usa el mayor entre los contadores y el conteo real de préstamos activos y apartados. |

### Endpoint nuevo

| Método | Ruta | Rol | Descripción |
| --- | --- | --- | --- |
| PUT | `/prestamos/{id}/renovar` | ADMIN o LECTOR (el lector, solo sus préstamos) | Cuerpo opcional `{"fechaEstimada": "yyyy-MM-dd"}`; sin fecha se aplica el plazo máximo desde hoy. |

Cambios en endpoints existentes (compatibles):

- `GET /prestamos/reglas` agrega `maxRenovaciones` y `diasAviso`.
- `GET /prestamos/pagina` acepta `estado=POR_VENCER`.
- `PUT /prestamos/{id}` aplica las reglas de renovación cuando se extiende la fecha.

### Propiedades nuevas (`application.properties`)

```properties
biblioteca.prestamo.max-renovaciones=2
biblioteca.prestamo.dias-aviso=2
```

### Base de datos

Hibernate (`ddl-auto=update`) agrega la columna `renovaciones` a `prestamo`. No hace falta tocar la base a mano.

### Pruebas nuevas

- `RenovacionServicioTest`: límite de renovaciones, préstamo vencido, libro con reservas de otros,
  lector ajeno (403), plazo desde hoy, edición del administrador y fecha pasada.
- `LibroServicioTest`: ejemplares al aumentar y reducir, ocupados reales vs. contadores, disponibles
  dentro de [0, total], ISBN-10/13 válidos e inválidos, año entre 1450 y el actual.

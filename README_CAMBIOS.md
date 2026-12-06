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
| `GET /prestamos/pagina` | `q`, `estado` (TODOS, ACTIVOS, VENCIDOS, DEVUELTOS, MULTAS), `pagina`, `tamano` |
| `GET /libros/pagina` | `q`, `categoriaId`, `estado` (todos, disponibles, prestados), `pagina`, `tamano` |
| `GET /usuarios/pagina` | `q`, `pagina`, `tamano` |
| `GET /libros/resumen` | Totales del catálogo |

Los endpoints anteriores (`GET /libros`, `/prestamos`, `/usuarios`) siguen funcionando.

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

Hay 50 pruebas unitarias nuevas en `biblioteca/src/test/java/com/example/biblioteca/servicio/`. Cubren:

- Reglas de préstamo, multas y devoluciones.
- Reservas.
- Protecciones de usuarios.
- Eliminaciones.

No necesitan base de datos:

```powershell
cd biblioteca
.\mvnw.cmd test -Dtest="*ServicioTest,EliminacionesTest"
```

La prueba original `BibliotecaApplicationTests` (que arranca toda la aplicación) sigue necesitando MySQL encendido.

# Contrato de identidad — User Service (v0.2.0)

Documento para los responsables de **Auth/registro**, del **API Gateway** y de los **demás módulos** (Portfolio, Orders,
etc.). Marcas:

- **[IMPLEMENTADO]**: así funciona hoy el User Service y está cubierto por pruebas.
- **[PROPUESTA]**: el User Service ya lo soporta, pero el equipo no lo ha confirmado.
- **[PENDIENTE]**: dato que el equipo debe acordar. Está como configuración externa, sin valor fijo.

## 1. Resumen para los otros módulos

> Para identificar a un usuario, lean el claim **`user_id`** (UUID) del JWT validado. No usen `sub`, el correo
> ni el nombre como clave. Ese UUID es el mismo `userId` que devuelve `GET /api/v1/users/me`.

## 2. Identificadores

| Concepto | Qué es | Quién lo genera | Estado |
|---|---|---|---|
| `sub` | Identificador del usuario **en el emisor** (puede ser externo, p. ej. `auth\|8f14e45f`) | Emisor de tokens (Auth) | [IMPLEMENTADO] |
| `iss` | URL o nombre del emisor | Emisor | [IMPLEMENTADO] |
| `userId` | UUID **interno** de StockMarket | **User Service**, en el alta (`PUT /internal/v1/users/by-identity`) | [IMPLEMENTADO] |
| Vinculación | `(iss, sub) -> userId`, única, en la tabla `user_identities` | User Service | [IMPLEMENTADO] |
| `user_id` (claim) | Copia de `userId` dentro del JWT, **administrada por el backend** | Lo escribe el emisor con el valor que devolvió el alta | [PROPUESTA] |

Reglas de la vinculación [IMPLEMENTADO]:

- `(iss, sub)` es la clave primaria: una identidad pertenece a un solo usuario.
- Un usuario tiene como máximo una identidad por emisor (`UNIQUE (user_id, issuer)`).
- El mismo `sub` con otro `iss` **no** es el mismo usuario.

### Modo alternativo: `sub` es el UUID interno

Si el equipo acuerda que el emisor usa como `sub` nuestro UUID, se activa `IDENTITY_SUBJECT_IS_USER_ID=true` [PENDIENTE]:

- El alta exige que `subject` sea un UUID y crea el perfil con `userId = subject`.
- En `GET /users/me`, un `sub` que no sea UUID da 401.
- La vinculación se sigue registrando, así que el código y las respuestas no cambian.
- Los tokens de servicio (cuyo `sub` es el client id) no se ven afectados.

## 3. Token de acceso (JWT)

| Elemento | Requisito | Variable | Valor local | Valor de integración |
|---|---|---|---|---|
| Algoritmo / firma | RS256, validado contra el JWKS del emisor | `JWT_JWK_SET_URI` | — (local usa HS256 con `JWT_SECRET`) | **[PENDIENTE]** URL del JWKS |
| `iss` | Coincidencia exacta | `JWT_ISSUER` | `stockmarket-local` | **[PENDIENTE]** |
| `aud` | Debe contener **al menos una** de las audiencias configuradas | `JWT_AUDIENCES` (lista separada por comas) | `stockmarket` | **[PENDIENTE]** (propuesta: `stockmarket`) |
| `exp` / `nbf` | Validados con 60 s de tolerancia | — | — | — |
| `sub` | Obligatorio | — | — | — |
| `user_id` | Opcional. Si viene, debe ser UUID **y** coincidir con la vinculación `(iss, sub)` | `IDENTITY_USER_ID_CLAIM` | `user_id` | **[PROPUESTA]** nombre del claim |
| `scope` / `scp` | Para la ruta interna: debe incluir el scope de aprovisionamiento | `PROVISIONING_SCOPE` | `users:provision` | **[PENDIENTE]** |

[IMPLEMENTADO]:

- Fuera del perfil `local` el servicio **se niega a arrancar** si no hay `JWT_JWK_SET_URI`, `JWT_ISSUER` y `JWT_AUDIENCES`.
- El secreto HS256 se rechaza fuera de `local`.
- Un token HS256 se rechaza en modo JWKS, lo que evita la confusión de algoritmos.

Resultado de `GET /api/v1/users/me` según el token [IMPLEMENTADO]:

| Caso | Respuesta |
|---|---|
| Firma, `iss`, `aud` y `exp` correctos y vinculación existente | 200 con el perfil |
| Lo anterior, más un `user_id` que coincide | 200 |
| `user_id` que no coincide con la vinculación | 401 `IDENTITY_MISMATCH` |
| Sin token, firma no confiable, expirado, otro `iss`, `aud` no aceptada, `user_id` que no es UUID | 401 `UNAUTHENTICATED` |
| Token válido sin vinculación `(iss, sub)` | 404 `USER_PROFILE_NOT_FOUND` |

## 4. Alta del perfil (aprovisionamiento por HTTP)

**Ruta interna:** `PUT /internal/v1/users/by-identity`. El contrato completo está en [`openapi.yaml`](openapi.yaml).

| Aspecto | Acuerdo | Estado |
|---|---|---|
| Quién llama | Solo el componente de alta (Auth/registro) | [PROPUESTA] |
| Autenticación | JWT de servicio del mismo emisor (p. ej. *client credentials*), con el scope `users:provision` | [IMPLEMENTADO]. Mecanismo concreto [PENDIENTE] |
| Usuario final que llama a la ruta | 403 `FORBIDDEN` (`WWW-Authenticate: Bearer error="insufficient_scope"`) | [IMPLEMENTADO] |
| Exposición | **No** publicar `/internal/**` en el gateway público | [PENDIENTE] configurar en el gateway |
| Cuerpo | `{ "issuer", "subject", "displayName" }`. `issuer` debe ser igual a `JWT_ISSUER` | [IMPLEMENTADO] |
| Primera alta | 201 con `userId` | [IMPLEMENTADO] |
| Reintento o alta simultánea | 200 con **el mismo** `userId`. No modifica el perfil (conserva el `displayName` editado) | [IMPLEMENTADO] |
| Concurrencia | Resuelta en PostgreSQL con la PK `(issuer, subject)`, `INSERT ... ON CONFLICT DO NOTHING` y una FK diferida. No crea perfiles duplicados ni huérfanos | [IMPLEMENTADO] y probado con 16 altas simultáneas |
| Eventos | No se usan. Solo se incorporarán si se acuerda un contrato | [PENDIENTE] |

### Qué hace el componente de alta (responsabilidad de Auth/registro)

1. Crea la cuenta en el emisor y obtiene `iss` y `sub`.
2. Llama a `PUT /internal/v1/users/by-identity` con un token de servicio. Si falla por red, **reintenta**: es idempotente.
3. Guarda el `userId` devuelto para completar el registro.
4. **[PROPUESTA]** Configura el emisor para que los tokens de ese usuario incluyan `user_id = userId`. Es un claim
   administrado por el backend: el usuario no puede modificarlo.

El User Service implementa su parte (pasos 2 y 3 del lado servidor). Los pasos 1 y 4 dependen del responsable de Auth.

## 5. Datos que pueden consumir otros servicios

| Campo | Cómo obtenerlo | Notas |
|---|---|---|
| `userId` | Claim `user_id` del JWT (preferido) o `GET /api/v1/users/me` con el token del usuario | Identificador estable |
| `displayName` | `GET /api/v1/users/me` con el token del usuario | Puede cambiar |
| `createdAt`, `updatedAt` | `GET /api/v1/users/me` | Informativos |

**No existe** consulta de perfiles ajenos entre servicios [PENDIENTE]. Si algún módulo la necesita, se propone
`GET /internal/v1/users/{userId}` con un scope de lectura propio.

Mientras el emisor **no** incluya `user_id`, los otros módulos no pueden obtener el UUID solo del token. En ese caso
deben llamar a `GET /api/v1/users/me` reenviando el token del usuario [PROPUESTA transitoria].

## 6. Fuera de alcance de este módulo (sin asignación en el repositorio)

No se implementaron, porque ningún enunciado ni contrato los asigna al User Service:

- Edición de perfil: si se asigna, la propuesta es `PATCH /api/v1/users/me`, donde solo se puede modificar `displayName`.
- Registro público e inicio de sesión: corresponden a Auth.
- Roles y suspensión de cuentas.
- Correo electrónico.

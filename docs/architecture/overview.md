# Arquitectura de GTM API (`GTM-OSS-004`)

- Fecha: 2026-12-15
- Alcance: componentes, modelo de datos y secuencias críticas del backend.
- Fuentes de verdad: código en `src/main`, migraciones Flyway V1..V10,
  `docs/api/v2-contract.md` y los ADR de `docs/adr/`.

## 1. Contexto

GTM se compone de dos repositorios independientes: `gtm-frontend` (Next.js
App Router) y `gtm-api` (Spring Boot). En desarrollo local el frontend usa
`http://localhost:3000` y la API `http://localhost:2828/api/v2` con CORS
restringido a orígenes permitidos. En producción se recomienda publicar ambos
bajo un mismo origen mediante un proxy inverso con TLS, sin exponer MySQL ni
servicios internos a Internet.

```mermaid
flowchart LR
    B[Navegador]
    F[gtm-frontend Next.js]
    P[Proxy inverso TLS en produccion]
    A[gtm-api Spring Boot]
    D[(MySQL 8.4)]
    S[(Volumen privado de adjuntos)]
    M[SMTP Mailpit en desarrollo]
    O[Google y GitHub OAuth opcional]
    T[Cloudflare Turnstile]

    B --> F
    B --> P
    P --> F
    P --> A
    F -->|API v2 cookies y CSRF| A
    A --> D
    A --> S
    A --> M
    A -.-> O
    A -.-> T
```

- Recordatorios internos: se programan y notifican dentro de la API; no envían
  correo (ADR-0004).
- El correo saliente se usa para recuperación de contraseña (Mailpit en
  desarrollo, SMTP real en producción).
- La API v1 (`/api/v1`, Bearer) coexiste temporalmente con v2
  (`/api/v2`, cookies/CSRF) según ADR-0002.

## 2. Componentes internos

```mermaid
flowchart TD
    HTTP[Peticiones HTTP] --> RCF[RequestCorrelationFilter]
    RCF --> RLF[RateLimitFilter]
    RLF --> SEC[Spring Security FilterChain]
    SEC --> CSAF[CookieSessionAuthenticationFilter v2]
    SEC --> JWT[OAuth2 Resource Server v1]
    CSAF --> CTRL[Controllers REST v1 y v2]
    JWT --> CTRL
    CTRL --> SVC[Services y reglas de negocio]
    SVC --> REPO[Repositories JPA y Criteria]
    REPO --> DB[(MySQL 8.4)]
    SVC --> STORE[Almacenamiento privado de adjuntos]
    SVC --> MAIL[Cliente SMTP]
    SVC --> OAUTH[Clientes OAuth Google GitHub]
    SVC --> TURN[Cliente Turnstile]
    SVC --> UTC[Utilidades TiempoUtc y Jackson UTC]
    FLY[Flyway V1..V10] --> DB
```

Responsabilidades:

- **Seguridad:** `SecurityConfig` define CORS con credenciales, CSRF por cookie
  para escrituras v2 (`XSRF-TOKEN`/`X-XSRF-TOKEN`), API v1 stateless con
  Bearer JWT y protección CSRF ignorada solo en `/api/v1/**`. Las cookies de
  sesión v2 las gestiona la API (`gtm_session` y `gtm_refresh`, `HttpOnly`).
- **Controladores:** exponen `/api/v1` y `/api/v2` según el contrato; delegan
  reglas en servicios y transforman con mappers/DTO. `AdminHealthController`
  devuelve un resumen sanitizado del `HealthEndpoint` solo para `ADMIN`.
- **Servicios:** autenticación y sesiones rotativas, tareas con bloqueo
  optimista, etiquetas, subtareas, adjuntos, recordatorios, perfil,
  recuperación/eliminación de cuenta y límites de abuso.
- **Persistencia:** Hibernate valida el esquema; Flyway aplica migraciones
  incrementales. La conexión MySQL fuerza sesión UTC.
- **Observabilidad:** Actuator expone `/actuator/health` público y el resto de
  endpoints bajo `ADMIN`; `X-Request-Id` correlaciona peticiones y logs sin
  datos personales.

## 3. Modelo de datos

Diagrama lógico derivado de las migraciones `V1..V10` (se omiten columnas de
auditoría y restricciones CHECK para legibilidad).

```mermaid
erDiagram
    USUARIOS ||--o{ USUARIOS_ROLES : tiene
    ROLES ||--o{ USUARIOS_ROLES : asigna
    USUARIOS ||--o{ TAREAS : posee
    USUARIOS ||--o{ ETIQUETAS : crea
    USUARIOS ||--o{ REFRESH_TOKENS : renueva
    USUARIOS ||--o{ PASSWORD_RESET_TOKENS : recupera
    USUARIOS ||--o{ IDENTIDADES_OAUTH : vincula
    USUARIOS |o--o{ OAUTH_AUTHORIZATION_STATES : enlaza
    TAREAS ||--o{ SUBTAREAS : contiene
    TAREAS ||--o{ ADJUNTOS : adjunta
    TAREAS ||--o{ RECORDATORIOS : programa
    TAREAS }o--o{ ETIQUETAS : etiqueta

    USUARIOS {
        bigint id PK
        varchar email UK
        varchar password_hash
        varchar nombre_visible
        varchar zona_horaria
        boolean enabled
    }
    ROLES {
        bigint id PK
        varchar name UK
    }
    USUARIOS_ROLES {
        bigint usuario_id FK
        bigint role_id FK
    }
    TAREAS {
        bigint id PK
        bigint usuario_id FK
        varchar titulo
        text descripcion
        enum prioridad
        enum estado
        datetime fecha_vencimiento
        bigint version
    }
    SUBTAREAS {
        bigint id PK
        bigint tarea_id FK
        varchar titulo
        boolean completada
    }
    ETIQUETAS {
        bigint id PK
        bigint usuario_id FK
        varchar nombre
        char color_hex
    }
    TAREA_ETIQUETAS {
        bigint tarea_id FK
        bigint etiqueta_id FK
    }
    ADJUNTOS {
        bigint id PK
        bigint tarea_id FK
        varchar nombre
        varchar mime_type
        bigint size_bytes
        varchar path
    }
    RECORDATORIOS {
        bigint id PK
        bigint tarea_id FK
        datetime programado_para
        varchar estado
        datetime notificado_en
        datetime leido_en
    }
    REFRESH_TOKENS {
        bigint id PK
        bigint usuario_id FK
        varchar token UK
        datetime expires_at
        boolean revoked
    }
    PASSWORD_RESET_TOKENS {
        bigint id PK
        bigint usuario_id FK
        varchar token_hash UK
        datetime expires_at
        datetime used_at
    }
    IDENTIDADES_OAUTH {
        bigint id PK
        bigint usuario_id FK
        varchar provider
        varchar provider_subject
    }
    OAUTH_AUTHORIZATION_STATES {
        bigint id PK
        varchar state_hash UK
        varchar provider
        varchar code_verifier
        varchar redirect_uri
        varchar browser_binding_hash
        bigint link_usuario_id FK
        datetime expires_at
        datetime used_at
    }
```

Notas de integridad:

- Las claves foráneas usan `ON DELETE CASCADE` desde `usuarios` y `tareas`
  según la jerarquía de propiedad; la eliminación de cuenta limpia datos,
  adjuntos y sesiones mediante servicio.
- `version` en `tareas` implementa bloqueo optimista (ADR-0005).
- Los hashes de tokens de recuperación y OAuth usan `VARCHAR(64)` desde V8/V9;
  el valor crudo nunca se persiste.
- `V10` documenta la política UTC en el esquema sin reescribir datos
  históricos ambiguos (ADR-0007).

## 4. Secuencia: inicio de sesión web v2, CSRF y renovación

```mermaid
sequenceDiagram
    participant N as Navegador
    participant F as Frontend
    participant A as API /api/v2
    participant D as MySQL

    F->>A: POST /api/v2/auth/login con credenciales
    A->>D: Verifica usuario y crea refresh token hasheado
    A-->>N: Set-Cookie gtm_session y gtm_refresh HttpOnly + XSRF-TOKEN
    F->>A: GET /api/v2/tareas con cookies
    A-->>F: 200; la cookie CSRF no se rota en lecturas
    F->>A: POST /api/v2/tareas con cookie y X-XSRF-TOKEN
    A->>A: Valida CSRF, rol USER y propiedad
    A-->>F: 201 con recurso creado
    F->>A: POST /api/v2/auth/refresh con cookie y CSRF
    A->>D: Rota refresh token y detecta reutilización
    A-->>N: Nuevas cookies de sesión y refresh
```

- La sesión de acceso vive en cookie `HttpOnly`; el frontend nunca guarda
  tokens en `localStorage`/`sessionStorage`.
- El token CSRF es legible por el SPA (`XSRF-TOKEN`) y se envía como
  `X-XSRF-TOKEN` en métodos no seguros. `NullAuthenticatedSessionStrategy`
  evita que las lecturas autenticadas expiren la cookie CSRF.
- La reutilización de un refresh token revocado invalida las sesiones del
  usuario y devuelve error de autenticación.
- `GET /api/v2/auth/csrf` permite obtener un token nuevo si la cookie expiró.

## 5. Secuencia: adjuntos privados

```mermaid
sequenceDiagram
    participant N as Navegador
    participant A as AdjuntoController
    participant S as AdjuntoService
    participant F as Volumen privado
    participant D as MySQL

    N->>A: POST /api/v2/adjuntos multipart con cookies y CSRF
    A->>S: valida tarea y archivo
    S->>S: Verifica propiedad, tamaño, MIME, extensión y firma binaria
    S->>F: Guarda archivo con nombre/ruta controlados
    S->>D: Persiste metadato del adjunto
    alt Error al persistir metadato
        S->>F: Elimina archivo como compensación
        S-->>N: Error controlado
    else Éxito
        S-->>N: 201 con metadato sanitizado
    end
    N->>A: GET /api/v2/adjuntos/{id}/descarga con cookies
    A->>S: Comprueba autenticación y propiedad de la tarea
    S->>D: Recupera metadato
    S->>F: Lee archivo privado
    S-->>N: Flujo binario autorizado
```

Los adjuntos se almacenan fuera de recursos estáticos públicos; las rutas
internas no se exponen en respuestas web (ADR-0003). Los límites de tamaño y
tipos permitidos se validan tanto en el cliente como en el servidor.

## 6. Despliegue y operación

| Entorno | Frontend | API | MySQL | Correo | Notas |
|---|---|---|---|---|---|
| Local / demo | `http://localhost:3000` | `http://localhost:2828` | `127.0.0.1:3307` | Mailpit local | Puertos ligados a loopback; Compose con volúmenes `db_data` y `uploads` |
| Producción futura | Proxy inverso TLS | Red interna | Red interna | SMTP real | Mismo origen, secretos externos, backups externos, límites de recursos y rotación de logs |

La configuración productiva de referencia (no desplegada) está en
`docs/operations/production-runbook.md`; el respaldo y la restauración se
detallan en `docs/operations/backup-restore.md`. Las migraciones se ejecutan al
arrancar y requieren respaldo previo en entornos con datos reales.

## 7. Decisiones de arquitectura

- [ADR-0001 - Sesión web v2 con cookies HttpOnly y CSRF](../adr/0001-sesion-web-v2-cookies-csrf.md)
- [ADR-0002 - Contrato v2 y coexistencia con v1](../adr/0002-contrato-v2-coexistencia-v1.md)
- [ADR-0003 - Adjuntos privados con validación en servidor](../adr/0003-adjuntos-privados-validacion.md)
- [ADR-0004 - Recordatorios internos con programación UTC](../adr/0004-recordatorios-internos-utc.md)
- [ADR-0005 - Control optimista en edición de tareas](../adr/0005-control-optimista-tareas.md)
- [ADR-0006 - OAuth v2 con state, PKCE e identidades externas](../adr/0006-oauth-v2-state-pkce-identidades.md)
- [ADR-0007 - Política temporal global en UTC](../adr/0007-politica-temporal-global-utc.md)
- [ADR-0008 - Migración a Spring Boot 4.2 y Jackson 3](../adr/0008-migracion-spring-boot-4.md)

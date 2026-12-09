# API de Inventario (Equipo 5)

API REST del módulo de Inventario de la plataforma de automatización de la cadena de suministro de Cutit Saws Ltd. — Desarrollo de Software II, Universidad del Valle (grupo 3743).

Estado: **Sprint 3**. Registra y consulta artículos (materias primas, productos terminados y artículos de terceros), controla sus existencias con ingresos y salidas, avisa a Notificaciones (Equipo 5) cuando un artículo queda en stock bajo o se repone, y se despliega de forma continua en AWS EC2 con monitoreo en Prometheus y Grafana.

## Tecnologías

- Java 21 y Spring Boot 4.1.2
- Spring Data JPA (Hibernate) y PostgreSQL 17
- Flyway (migraciones V1 a V7)
- Gradle (wrapper incluido)
- Pruebas con JUnit 5 y Testcontainers (75 clases y 476 métodos de prueba)
- Cobertura con JaCoCo, estilo con Checkstyle y análisis con SonarCloud
- Docker, Docker Compose, Caddy (HTTPS), Prometheus y Grafana
- CI y CD con GitHub Actions

## Estructura

| Capa (DAS) | Paquete | Contenido |
|---|---|---|
| Vista | `controller`, `dto`, `exception` | 13 controladores, DTO (records) y `GlobalExceptionHandler` |
| Lógica | `service`, `validator`, `command` | Casos de uso, reglas de negocio y datos de entrada |
| Lógica / utilidades | `notificaciones` | Cliente de Notificaciones, envío con reintentos y callback firmado |
| Acceso a datos | `repository`, `model` | Repositorios y entidades (`Articulo`, `Movimiento`, `Consecutivo`, `Notificacion`) |
| Utilidades | `config`, `seguridad` | OpenAPI, tareas programadas y filtro de API Key con límite de peticiones |

Otras carpetas: `despliegue/https` (Caddy) y `despliegue/monitoreo` (Prometheus y Grafana). El esquema lo crea Flyway con las migraciones de `src/main/resources/db/migration` (V1 a V7; la V2 son datos de demostración).

## Endpoints

| Método | Ruta | Historia |
|---|---|---|
| GET | `/inventario/articulos/{codigo}` | Sprint 0 |
| POST | `/inventario/productos-terminados` | HU_CUTIT_01 |
| POST | `/inventario/materias-primas` | HU_CUTIT_11 |
| POST | `/inventario/articulos-terceros` | HU_CUTIT_14 |
| PUT | `/inventario/articulos/{codigo}/umbral` | HU_CUTIT_06 |
| PATCH | `/inventario/articulos/{codigo}` | HU_CUTIT_10 |
| POST | `/inventario/ingresos/fabricacion` | HU_CUTIT_03 |
| POST | `/inventario/ingresos/compras/articulos-terceros` | HU_CUTIT_13 |
| POST | `/inventario/ingresos/compras/materias-primas` | HU_CUTIT_15 |
| POST | `/inventario/salidas/pedidos/productos-terminados` | HU_CUTIT_04 |
| POST | `/inventario/salidas/pedidos/articulos-terceros` | HU_CUTIT_05 |
| POST | `/inventario/salidas/fabricacion` | HU_CUTIT_12 |
| GET | `/inventario/existencias` | HU_CUTIT_02 |
| GET | `/inventario/stock-bajo` | HU_CUTIT_07 |
| GET | `/inventario/materias-primas` | HU_CUTIT_08 |
| GET | `/inventario/articulos-terceros` | HU_CUTIT_09 |
| GET | `/inventario/articulos/{codigo}/movimientos` | HU_CUTIT_16 |
| POST | `/webhooks/notificaciones` | HU_CUTIT_17 (callback de Notificaciones) |

Además: `GET /actuator/health` y `GET /actuator/prometheus`. Las respuestas de cada endpoint están documentadas en Swagger: http://localhost:8080/swagger-ui.html (en producción, `https://16-59-140-107.sslip.io/swagger-ui.html`).

## Seguridad

Si la variable `API_KEYS` tiene valor, toda petición debe llevar la cabecera `X-API-Key` con la llave de un consumidor (`fabricacion`, `materiales`, `inventario-pruebas` y `prometheus`); sin llave o con una inválida responde `401`. Cada consumidor tiene un límite de peticiones por minuto (`LIMITE_PETICIONES_MINUTO`, 60 por defecto) y al superarlo recibe `429`. Son públicos `/actuator/health`, `/swagger-ui`, `/v3/api-docs` y `/webhooks/notificaciones` (este último se autentica con la firma de Notificaciones). El acceso es por API Key por consumidor, sin roles. Con `API_KEYS` vacía la API queda abierta (local y pruebas).

## Ejecutar con Docker

```bash
cp .env.example .env
docker compose up --build
```

En Windows (PowerShell): `Copy-Item .env.example .env`.

Para cambiar el esquema, añada una nueva migración versionada de Flyway (la siguiente es `V8__...sql`). Conserve las migraciones ya aplicadas y el volumen de PostgreSQL para preservar los datos.

## Pruebas y cobertura

Se necesita Docker en ejecución, porque las pruebas usan Testcontainers con PostgreSQL.

```bash
./gradlew checkstyleMain checkstyleTest
./gradlew test
./gradlew integrationTest
./gradlew jacocoTestReport
```

En Windows (PowerShell) use `.\gradlew.bat` en lugar de `./gradlew`.

Reporte de cobertura: `build/reports/jacoco/test/html/index.html`

El CI corre en cada Pull Request hacia `develop` (Checkstyle sin advertencias, pruebas, cobertura de líneas de al menos 80 % y SonarCloud) y publica el reporte de JaCoCo como artefacto durante 7 días.

## Integración con Notificaciones (alertas de stock)

El paquete `co.edu.univalle.inventario.notificaciones` envía a la API de Notificaciones (equipo 5) un aviso cuando un artículo queda en stock bajo y otro cuando vuelve a la normalidad. Hay dos puntos de entrada:

- **Salidas** (`NotificadorSalidaStockBajo`, HU_CUTIT_17): si la salida pasa al artículo de Normal a Stock bajo se guarda una notificación y se envía `DETECTADA`, con reintentos.
- **Ingresos y cambio de umbral** (`NotificadorStock.notificarReposicion`): si el artículo estaba en stock bajo y ya no, se envía `REPUESTO`. Lo llaman los tres ingresos (compra de materias primas, compra de terceros y fabricación) y `ArticuloService.definirUmbral`. Sin `REPUESTO`, Notificaciones sigue viendo la alerta anterior como activa y descarta una nueva `DETECTADA` del mismo artículo.

Quien implemente una HU que aumente las existencias o cambie el umbral solo debe llamar a `notificarReposicion` con el estado de antes:

```java
EstadoExistencias antes = articulo.estadoExistencias();
// ... registrar el movimiento y actualizar las existencias ...
notificadorStock.notificarReposicion(articulo, antes);
```

- `notificarReposicion` solo envía algo si el artículo estaba en stock bajo y ahora está normal; en otro caso no hace nada. El `REPUESTO` no se reintenta: si falla queda un error en el log.
- El envío ocurre después de confirmar la transacción y en otro hilo. Si Notificaciones falla o tarda, el movimiento no se afecta; solo queda un registro en el log.
- Tipos: `PRODUCTO_TERMINADO` se reporta como `STOCK_BAJO_PRODUCTO`; `MATERIA_PRIMA` y `ARTICULO_TERCEROS`, como `STOCK_BAJO_INSUMO`.
- El contrato pide enteros, así que las existencias y el umbral se redondean hacia abajo y el nombre se corta a 100 caracteres.

### Configuración

| Variable | Descripción |
|---|---|
| `NOTIFICACIONES_URL` | URL base de la API de Notificaciones. |
| `NOTIFICACIONES_API_KEY` | Llave del rol `inventario`. Es privada: va solo en el `.env` del servidor y en los secretos de GitHub, nunca en el repositorio, Trello ni documentos. |
| `NOTIFICACIONES_TIMEOUT_SEGUNDOS` | Tiempo máximo de espera (3 por defecto). |

Si falta la URL o la llave, la integración queda desactivada y no se envía nada. Es el comportamiento en local y en las pruebas.

### Recibir notificaciones (callback)

Notificaciones entrega cada notificación del equipo con un `POST` firmado a una URL `https` pública (HU-NOT-17, Sprint 3). El endpoint ya existe: `POST /webhooks/notificaciones`. No pide API Key; se autentica con la firma HMAC SHA-256 de `<X-Timestamp>.<cuerpo>`, rechaza marcas de más de 5 minutos e ignora las repetidas por `X-Notification-Id`.

Para reaccionar a una notificación, cree un `@Component` que implemente `ManejadorNotificacion` (recibe cada notificación; ignore los tipos que no le interesen y evite duplicar efectos, porque un fallo se reintenta). Por defecto solo queda un registro en el log.

| Respuesta | Significado |
|---|---|
| 200 | Recibida, o repetida y ya atendida. |
| 400 / 401 | Cuerpo o id inválidos / firma incorrecta o vencida. |
| 500 | Un manejador falló: Notificaciones reintenta a los 5 minutos, hasta 3 veces. |
| 503 | Falta `NOTIFICACIONES_WEBHOOK_SECRETO`. |

### HTTPS y callback de Notificaciones

Notificaciones solo acepta URLs `https`, y el backend responde por `http://IP:8080`. Se resuelve con Caddy, que obtiene el certificado solo:

1. En el Security Group de la instancia, abra los puertos 80 y 443 (TCP, desde cualquier origen).
2. En EC2, copie la carpeta `despliegue/https` y arranque Caddy una sola vez. El dominio es la IP pública con guiones más `.sslip.io`:
   ```bash
   cd ~/despliegue/https
   DOMINIO=16-59-140-107.sslip.io docker compose up -d
   curl https://16-59-140-107.sslip.io/actuator/health
   ```
3. Registre el callback con la llave del rol `inventario`. La respuesta trae el `secreto` una sola vez:
   ```bash
   curl -X PUT https://3-147-227-180.sslip.io/notificaciones/callbacks \
     -H "X-API-Key: $NOTIFICACIONES_API_KEY" -H "Content-Type: application/json" \
     -d '{"url": "https://16-59-140-107.sslip.io/webhooks/notificaciones"}'
   ```
4. Guarde ese secreto como `NOTIFICACIONES_WEBHOOK_SECRETO` en el `.env` del servidor y reinicie el backend. Si se pierde, repita el paso 3 con `"regenerarSecreto": true`.

Si la IP pública de la instancia cambia (sin IP elástica), cambia el dominio y hay que repetir los pasos 2 y 3.

## Monitoreo con Prometheus y Grafana

La API expone sus métricas en `GET /actuator/prometheus` (peticiones, latencias, JVM, conexiones a la base de datos). Ese endpoint **exige API Key**, igual que el resto. Prometheus las recoge cada 15 segundos y Grafana las muestra en el tablero "API de Inventario" (carpeta Inventario).

Los archivos están en `despliegue/monitoreo/` y son independientes del despliegue del backend. Requieren que el backend ya esté corriendo, porque se unen a su red.

### Puesta en marcha en EC2

1. En el `.env` del backend, agregue un consumidor para Prometheus a `API_KEYS` (por ejemplo `...,prometheus:<llave>`; genere la llave con `openssl rand -hex 24`) y reinicie el backend.
2. Copie `despliegue/monitoreo` a `~/despliegue/monitoreo` y cree la llave y la contraseña de Grafana:
   ```bash
   cd ~/despliegue/monitoreo
   mkdir -p secretos
   printf '%s' '<llave>' > secretos/prometheus_api_key && chmod 644 secretos/prometheus_api_key
   cp .env.example .env   # y escriba GRAFANA_ADMIN_PASSWORD
   docker compose up -d
   ```
3. Grafana escucha en el puerto 3000 del servidor; entre con el usuario `admin` y esa contraseña. En producción se publica por HTTPS en `https://grafana.16-59-140-107.sslip.io` con el mismo Caddy (esa regla del Caddyfile está solo en el servidor). Prometheus queda solo en `127.0.0.1:9090`, sin acceso desde Internet.
4. Verifique en `http://127.0.0.1:9090/targets` (con un túnel SSH o `curl` desde el servidor) que `inventario-api` esté `UP`. Haga algunas peticiones a la API para que el tablero muestre datos.

La llave de Prometheus y la contraseña de Grafana son privadas: no van al repositorio ni a Trello. En local se puede probar igual con `docker compose up` en la raíz y luego el mismo `docker compose up -d` en `despliegue/monitoreo` (si `API_KEYS` está vacía, la llave del archivo se ignora).

Las instancias pequeñas pueden quedarse cortas de memoria: Prometheus y Grafana limitan cada uno a 256 MB, además de los 512 MB del backend y 256 MB de PostgreSQL. Compruebe `free -h` antes de arrancarlos.

## Despliegue continuo en EC2

El workflow `.github/workflows/cd.yml` ("CD — Docker Hub y EC2") se ejecuta **automáticamente con cada push a `main`**, es decir, cada vez que se integra un Pull Request de `develop` hacia `main`, y también se puede ejecutar a mano con `workflow_dispatch`. En un push usa el modo `deploy`; a mano se elige uno de estos modos:

- `build` (predeterminado) usa el entorno `cd-validation`, valida Compose y Bash y construye la imagen en el runner.
- `publish` usa el entorno `dockerhub`, construye la imagen y la publica con el SHA completo del commit como etiqueta.
- `deploy` primero construye y publica como en `publish`. Luego, en el entorno `production`, actualiza solo el backend de EC2 usando el digest SHA-256 publicado.

El CD solo recrea el contenedor del backend: Caddy, Prometheus y Grafana tienen sus propios Compose y no se reinician.

### Entornos de GitHub

- En `dockerhub`, configura `DOCKERHUB_USERNAME` y `DOCKERHUB_TOKEN` como secretos.
- En `production`, configura las variables `AWS_ROLE_ARN`, `EC2_INSTANCE_ID` y `EC2_DEPLOY_ENABLED`. Limita el entorno a `main`. `EC2_DEPLOY_ENABLED` debe ser `true` para que el paso de EC2 se ejecute; con `false` el job falla antes de tocar el servidor. Si el entorno exige aprobación de un revisor, el job espera esa aprobación. El modo `deploy` publica la imagen antes de llegar a ese control.
- El job obtiene credenciales temporales mediante GitHub OIDC y usa Systems Manager (SSM) en `us-east-2`. El rol debe confiar en el contexto OIDC de `production` y permitir `ssm:SendCommand` con `AWS-RunShellScript` sobre la instancia indicada, además de `ssm:GetCommandInvocation` para consultar el resultado.

### Verificaciones antes de desplegar

1. Confirma que la instancia aparece en línea en SSM y que el usuario `ubuntu` puede ejecutar Docker y Docker Compose en `/home/ubuntu/despliegue`. Comprueba también la disponibilidad de `jq`, `curl` y `flock`.
2. Guarda el Compose y la referencia de imagen anteriores. Verifica un respaldo de PostgreSQL y ensaya la compatibilidad de Flyway sobre una restauración aislada.
3. Instala en `/home/ubuntu/despliegue` el `docker-compose.aws.yml` exacto del commit aprobado, conservando el `.env` privado del servidor. El workflow compara el SHA-256 del archivo, verifica el puerto 8080 y exige que PostgreSQL esté saludable antes de actualizar el backend.

Cuando Compose y Actuator confirman que el backend está saludable, el script reemplaza de forma atómica `.inventario-image.env`. Este archivo guarda el último digest confirmado como `DOCKER_IMAGE=<imagen@sha256:digest>`. Después de cada despliegue saludable, consulta el estado del proyecto en EC2 con este comando:

```bash
cd ~/despliegue
env -u DOCKER_IMAGE docker compose --env-file .env --env-file .inventario-image.env -f docker-compose.aws.yml ps
```

`.inventario-image.env` tiene prioridad sobre `.env`. `env -u DOCKER_IMAGE` evita que una variable exportada en la sesión tenga prioridad sobre ambos archivos. Si el intento falla después de recrear el backend, el archivo conserva el digest anterior. La recuperación del contenedor es manual y requiere una versión de Compose y una imagen compatibles con la base de datos.

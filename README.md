\# API de Inventario (Equipo 5)



Arquetipo básico del Sprint 0 — Desarrollo de Software II, Universidad del Valle.



Es una versión inicial que recorre todas las capas con un único caso: \*\*consultar un artículo por su código\*\*.



\## Tecnologías



\- Java 21 y Spring Boot 4.1.2

\- Spring Data JPA (Hibernate) y PostgreSQL 17

\- Flyway (migraciones de la base de datos)

\- Gradle (wrapper incluido)

\- Pruebas con JUnit 5 y Testcontainers

\- Cobertura con JaCoCo, estilo con Checkstyle y análisis con SonarCloud



\## Estructura



| Capa (DAS) | Paquete | Clase |

|---|---|---|

| Vista | `controller` | `ArticuloController` |

| Lógica | `service` | `ArticuloService` |

| Acceso a datos | `repository` | `ArticuloRepository` |

| Modelo | `model` | `Articulo`, `TipoArticulo` |

| Transferencia | `dto` | `ArticuloDto` |

| Configuración | `config` | `OpenApiConfig` |



La tabla `articulo` se crea con la migración `src/main/resources/db/migration/V1\_\_esquema\_inicial.sql`

y los datos de demostración con `V2\_\_datos\_demo.sql`.



\## Endpoint



| Método | Ruta | Respuesta |

|---|---|---|

| GET | `/inventario/articulos/{codigo}` | `200` con el artículo, o `404` si no existe |



Ejemplos: `PT-00001` devuelve 200 y `PT-99999` devuelve 404.



Documentación interactiva (Swagger): http://localhost:8080/swagger-ui.html



\## Ejecutar con Docker



```bash

cp .env.example .env

docker compose up --build

```



En Windows (PowerShell): `Copy-Item .env.example .env`.



Para cambiar el esquema, añade una nueva migración versionada de Flyway (por ejemplo, `V3__cambio_de_esquema.sql`). Conserva las migraciones ya aplicadas y el volumen de PostgreSQL para preservar los datos.



\## Pruebas y cobertura



Se necesita Docker en ejecución, porque las pruebas usan Testcontainers con PostgreSQL.



```bash

./gradlew test

./gradlew integrationTest

./gradlew jacocoTestReport

```



En Windows (PowerShell) use `.\\gradlew.bat` en lugar de `./gradlew`.



Reporte de cobertura: `build/reports/jacoco/test/html/index.html`



El CI exige una cobertura de líneas de al menos 80 %.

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
3. Abra el puerto 3000 (TCP) en el Security Group y entre a `http://<IP>:3000` con el usuario `admin` y esa contraseña. Prometheus queda solo en `127.0.0.1:9090` del servidor, sin acceso desde Internet.
4. Verifique en `http://127.0.0.1:9090/targets` (con un túnel SSH o `curl` desde el servidor) que `inventario-api` esté `UP`. Haga algunas peticiones a la API para que el tablero muestre datos.

La llave de Prometheus y la contraseña de Grafana son privadas: no van al repositorio ni a Trello. En local se puede probar igual con `docker compose up` en la raíz y luego el mismo `docker compose up -d` en `despliegue/monitoreo` (si `API_KEYS` está vacía, la llave del archivo se ignora).

Las instancias pequeñas pueden quedarse cortas de memoria: Prometheus y Grafana limitan cada uno a 256 MB, además de los 512 MB del backend y 256 MB de PostgreSQL. Compruebe `free -h` antes de arrancarlos.

## Despliegue continuo en EC2

El workflow se ejecuta manualmente sobre `main`. Elige uno de estos modos:

- `build` (predeterminado) usa el entorno `cd-validation`, valida Compose y Bash y construye la imagen en el runner.
- `publish` usa el entorno `dockerhub`, construye la imagen y la publica con el SHA completo del commit como etiqueta.
- `deploy` primero construye y publica como en `publish`. Luego, con la aprobación de `production`, actualiza solo el backend de EC2 usando el digest SHA-256 publicado.

### Entornos de GitHub

- En `dockerhub`, configura `DOCKERHUB_USERNAME` y `DOCKERHUB_TOKEN` como secretos.
- En `production`, configura las variables `AWS_ROLE_ARN`, `EC2_INSTANCE_ID` y `EC2_DEPLOY_ENABLED`. Limita el entorno a `main` y exige la aprobación de un revisor. **Mantén `EC2_DEPLOY_ENABLED=false` hasta que el despliegue esté autorizado.** Este control se aplica al paso de EC2. El modo `deploy` puede publicar la imagen antes de llegar a ese control.
- El job obtiene credenciales temporales mediante GitHub OIDC y usa Systems Manager (SSM) en `us-east-2`. El rol debe confiar en el contexto OIDC de `production` y permitir `ssm:SendCommand` con `AWS-RunShellScript` sobre la instancia indicada, además de `ssm:GetCommandInvocation` para consultar el resultado.

### Verificaciones antes de desplegar

1. Confirma que la instancia aparece en línea en SSM y que el usuario `ubuntu` puede ejecutar Docker y Docker Compose en `/home/ubuntu/despliegue`. Comprueba también la disponibilidad de `jq`, `curl` y `flock`.
2. Guarda el Compose y la referencia de imagen anteriores. Verifica un respaldo de PostgreSQL y ensaya la compatibilidad de Flyway sobre una restauración aislada.
3. Instala en `/home/ubuntu/despliegue` el `docker-compose.aws.yml` exacto del commit aprobado, conservando el `.env` privado del servidor. El workflow compara el SHA-256 del archivo, verifica el puerto 8080 y exige que PostgreSQL esté saludable antes de actualizar el backend.

Cuando Compose y Actuator confirman que el backend está saludable, el script reemplaza de forma atómica `.inventario-image.env`. Este archivo guarda el último digest confirmado como `DOCKER_IMAGE=<imagen@sha256:digest>`. Después del primer despliegue saludable, consulta el estado del proyecto en EC2 con este comando:

```bash
cd ~/despliegue
env -u DOCKER_IMAGE docker compose --env-file .env --env-file .inventario-image.env -f docker-compose.aws.yml ps
```

`.inventario-image.env` tiene prioridad sobre `.env`. `env -u DOCKER_IMAGE` evita que una variable exportada en la sesión tenga prioridad sobre ambos archivos. Si el intento falla después de recrear el backend, el archivo conserva el digest anterior. La recuperación del contenedor es manual y requiere una versión de Compose y una imagen compatibles con la base de datos.

### Activación futura desde `main`

1. Tras aprobar el ensayo manual, añade el evento `push` con `branches: [main]` y conserva `workflow_dispatch`.
2. Usa el modo `deploy` para los eventos `push` y `inputs.mode` para las ejecuciones manuales. Aplica ese modo al entorno de construcción, al inicio de sesión en Docker Hub, a la publicación y a la condición del job de despliegue.
3. Mantén la aprobación de `production`, la variable `EC2_DEPLOY_ENABLED` y las comprobaciones de Compose y salud. Hasta automatizar la entrega de Compose, instala en EC2 la versión exacta cada vez que cambie ese archivo, antes de aprobar el job de producción.

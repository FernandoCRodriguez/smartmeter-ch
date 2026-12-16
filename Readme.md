# Smart Meter CH

![CI](https://github.com/FernandoCRodriguez/smartmeter-ch/actions/workflows/ci.yml/badge.svg)

Plataforma de lecturas de contadores inteligentes con tarifas dinámicas, inspirada en el sector eléctrico suizo. Recibe las lecturas de consumo, las guarda y calcula cuánto pagaría cada contador hoy con tres tarifas: fija, por franjas y dinámica.

**Stack:** Java 21 · Spring Boot 4 · Kafka · PostgreSQL + Flyway · React · Docker · Kubernetes · GitHub Actions · JUnit, Mockito y Testcontainers.

## Arquitectura

```mermaid
flowchart LR
    SIM[meter-simulator] -- publica lecturas --> K[(Kafka<br/>lecturas-medidor)]
    K -- consume --> CONS[consumption-service]
    CONS -- guarda y suma por horas --> PG[(PostgreSQL)]
    CONS -- REST: precios del día --> TAR[tariff-service]
    WEB[Panel React] -- REST --> CONS
    WEB -- REST --> TAR
    CONS -. mensajes que fallan .-> DLT[(lecturas-medidor-dlt)]
```

| Servicio | Puerto | Qué hace |
| --- | --- | --- |
| meter-simulator | 8082 | Simula 5 contadores: una lectura cada 5 segundos, con un consumo realista (unos 13 kWh al día por hogar) |
| consumption-service | 8081 | Consume las lecturas, las guarda (de forma idempotente) y calcula el consumo y el coste del día |
| tariff-service | 8083 | Tres tarifas y su precio para cada hora del día |
| frontend | 5173 (desarrollo) / 8080 (Docker) | Panel con las lecturas, el coste de hoy por tarifa y los precios |

## Cómo arrancarlo

Requisitos: Docker Desktop. Para desarrollar, además, Java 21 y Node.js LTS.

### Opción 1: todo en contenedores

```bash
docker compose --profile app up -d --build
```

Panel en http://localhost:8080 y Kafka UI en http://localhost:8090. Para pararlo: `docker compose --profile app down`.

### Opción 2: desarrollo (infraestructura en Docker, servicios en local)

```bash
docker compose up -d                                   # Kafka, PostgreSQL y Kafka UI
cd tariff-service && ./mvnw spring-boot:run            # cada servicio en su terminal
cd consumption-service && ./mvnw spring-boot:run
cd meter-simulator && ./mvnw spring-boot:run
cd frontend && npm install && npm run dev              # http://localhost:5173
```

En Windows, `.\mvnw.cmd` en lugar de `./mvnw`.

### Opción 3: Kubernetes (Docker Desktop)

Con Kubernetes activado en Docker Desktop (*Settings > Kubernetes*):

```bash
docker compose --profile app build      # construye las imágenes smartmeter/*:1.0
kubectl apply -f k8s/
kubectl get pods --watch                # esperar a que todos estén Running y READY
kubectl port-forward service/frontend 8080:80
```

Panel en http://localhost:8080. Para borrarlo todo: `kubectl delete -f k8s/`.

## API

| Método y ruta | Servicio | Respuesta |
| --- | --- | --- |
| `GET /api/lecturas` | consumption-service | Las 20 lecturas más recientes |
| `GET /api/consumo/diario?fecha=AAAA-MM-DD` | consumption-service | Consumo del día y coste con cada tarifa, por contador (hoy si no se indica fecha) |
| `GET /api/tarifas` | tariff-service | Las tarifas disponibles |
| `GET /api/tarifas/{id}/precios?fecha=AAAA-MM-DD` | tariff-service | Los 24 precios del día de una tarifa |
| `GET /actuator/health` | todos | Estado del servicio |

## Decisiones de diseño

- **Kafka entre el simulador y consumption-service:** desacopla los servicios. Si consumption-service cae, las lecturas esperan en Kafka y no se pierde ninguna.
- **El id del contador como clave de Kafka:** mantiene el orden de las lecturas de cada contador y reparte la carga entre particiones.
- **Coste hora a hora:** con la tarifa dinámica el precio cambia cada hora, así que coste = Σ (kWh de cada hora × precio de esa hora). La suma por horas la hace PostgreSQL.
- **Consumidor idempotente:** Kafka garantiza *at-least-once*; una restricción `UNIQUE` y `ON CONFLICT DO NOTHING` descartan las lecturas duplicadas.
- **Dead letter topic:** los mensajes corruptos o inválidos van a `lecturas-medidor-dlt` en vez de bloquear la partición. Los errores pasajeros se reintentan 3 veces.
- **Resiliencia entre servicios:** timeouts, `@Retryable` de Spring Framework 7 solo para errores de red y caché de los precios del día.
- **Flyway:** el esquema de la base de datos está versionado en Git; Hibernate solo lo valida.
- **Java 21:** *sealed interfaces*, *records* y *switch* con patrones para las tarifas; el compilador avisa si una tarifa nueva no se trata en algún sitio.
- **BigDecimal y zona horaria `Europe/Zurich`** para dinero y horarios.
- **Imágenes Docker multi-stage**, con usuario no root y el heap ajustado a la memoria del contenedor.
- **Kubernetes:** configuración en ConfigMap y Secret, y *probes* de arranque, vida y disponibilidad sobre Spring Boot Actuator.

## Tests

```bash
./mvnw test        # dentro de tariff-service o consumption-service
```

- **Unitarios** (JUnit, AssertJ, Mockito): precios de cada tarifa y sus límites horarios, cálculo del coste, validación de lecturas.
- **Integración** (Testcontainers con PostgreSQL y Kafka reales): una lectura duplicada que llega por Kafka se guarda una sola vez, y el consumo se agrupa por hora de Suiza.

GitHub Actions ejecuta todos los tests y construye el frontal en cada *push*.

## Próximos pasos

- *Circuit breaker* entre servicios (por ejemplo con Resilience4j).
- Actualizaciones en tiempo real en el panel con Server-Sent Events.
- Autenticación con OAuth2.
- IA: previsión de consumo para recomendar tarifa y detección de anomalías sobre el mismo flujo de Kafka.

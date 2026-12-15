package com.energia.simulator;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class Simulador {

    private static final Logger log = LoggerFactory.getLogger(Simulador.class);

    private static final ZoneId ZONA_SUIZA = ZoneId.of("Europe/Zurich");

    private static final int SEGUNDOS_ENTRE_LECTURAS = 5;

    private static final List<String> MEDIDORES = List.of(
            "CH-ZH-0001", "CH-ZH-0002", "CH-BE-0003", "CH-GE-0004", "CH-TI-0005");

    // Potencia media de un hogar (kW) a cada hora del día, de 00 a 23 h:
    // poco de noche, picos por la mañana y por la tarde. Unos 13 kWh al día.
    private static final double[] PERFIL_KW = {
            0.25, 0.20, 0.20, 0.20, 0.20, 0.30,
            0.60, 0.90, 0.80, 0.50, 0.40, 0.40,
            0.50, 0.40, 0.40, 0.40, 0.50, 0.80,
            1.20, 1.30, 1.10, 0.80, 0.50, 0.30 };

    private final KafkaTemplate<String, LecturaMedidor> kafkaTemplate;

    public Simulador(KafkaTemplate<String, LecturaMedidor> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    @Scheduled(fixedRate = SEGUNDOS_ENTRE_LECTURAS * 1000)
    public void enviarLecturas() {
        int hora = LocalTime.now(ZONA_SUIZA).getHour();
        for (String medidorId : MEDIDORES) {
            // Cada hogar consume entre un 60 % y un 140 % de la potencia media de esa hora
            double potenciaKw = PERFIL_KW[hora] * ThreadLocalRandom.current().nextDouble(0.6, 1.4);
            // Energía consumida en los últimos 5 segundos: potencia × tiempo
            double kwh = potenciaKw * SEGUNDOS_ENTRE_LECTURAS / 3600.0;
            var lectura = new LecturaMedidor(medidorId, Instant.now(), kwh);

            // La clave es el id del contador: todas sus lecturas van a la
            // misma partición, y Kafka garantiza el orden dentro de ella
            kafkaTemplate.send(KafkaConfig.TOPIC_LECTURAS, medidorId, lectura);
        }
        log.info("Enviadas {} lecturas", MEDIDORES.size());
    }
}

package com.energia.consumption;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;

import com.energia.consumption.kafka.LecturaMedidor;
import com.energia.consumption.lectura.ConsumoHora;
import com.energia.consumption.lectura.LecturaRepository;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class LecturaIntegrationTest {

    @Autowired
    KafkaTemplate<String, Object> kafkaTemplate;

    @Autowired
    LecturaRepository repository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void unaLecturaQueLlegaDosVecesPorKafkaSoloSeGuardaUnaVez() {
        String medidor = "CH-TEST-0001";
        var lectura = new LecturaMedidor(medidor, Instant.parse("2026-11-06T10:00:00.123456Z"), 0.0005);
        var siguiente = new LecturaMedidor(medidor, Instant.parse("2026-11-06T10:00:05.123456Z"), 0.0007);

        kafkaTemplate.send("lecturas-medidor", medidor, lectura);
        kafkaTemplate.send("lecturas-medidor", medidor, lectura);   // duplicado
        kafkaTemplate.send("lecturas-medidor", medidor, siguiente);

        // Los tres mensajes tienen la misma clave: van a la misma partición y se
        // procesan en orden. Cuando "siguiente" está guardada, el duplicado ya
        // se ha procesado. El listener trabaja en otro hilo, así que esperamos.
        await().atMost(Duration.ofSeconds(30)).until(() -> estaGuardada(siguiente));

        assertThat(lecturasDe(medidor)).isEqualTo(2);   // lectura + siguiente; el duplicado se descartó
    }

    @Test
    void elConsumoPorHoraSeAgrupaEnHoraDeSuiza() {
        String medidor = "CH-TEST-0002";
        // 15 de enero de 2026: en invierno Suiza va una hora por delante de UTC
        repository.guardarSiNoExiste(medidor, Instant.parse("2026-01-14T22:30:00Z"), 1.0);   // 23:30 del día 14: fuera
        repository.guardarSiNoExiste(medidor, Instant.parse("2026-01-14T23:10:00Z"), 0.5);   // 00:10 del día 15
        repository.guardarSiNoExiste(medidor, Instant.parse("2026-01-14T23:50:00Z"), 0.25);  // 00:50 del día 15
        repository.guardarSiNoExiste(medidor, Instant.parse("2026-01-15T17:15:00Z"), 2.0);   // 18:15 del día 15

        // El día 15 en Suiza: de las 23:00 UTC del 14 a las 23:00 UTC del 15
        List<ConsumoHora> filas = repository.consumoPorHora(
                        Instant.parse("2026-01-14T23:00:00Z"), Instant.parse("2026-01-15T23:00:00Z"))
                .stream()
                .filter(fila -> fila.getMedidorId().equals(medidor))
                .toList();

        assertThat(filas)
                .extracting(ConsumoHora::getHora, ConsumoHora::getKwh)
                .containsExactly(tuple(0, 0.75), tuple(18, 2.0));
    }

    private int lecturasDe(String medidor) {
        return jdbcTemplate.queryForObject(
                "select count(*) from lectura where medidor_id = ?", Integer.class, medidor);
    }

    private boolean estaGuardada(LecturaMedidor lectura) {
        Integer total = jdbcTemplate.queryForObject(
                "select count(*) from lectura where medidor_id = ? and momento = ?", Integer.class,
                lectura.medidorId(), OffsetDateTime.ofInstant(lectura.momento(), ZoneOffset.UTC));
        return total == 1;
    }
}

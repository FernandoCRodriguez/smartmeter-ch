package com.energia.tariff.tarifa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CalculadoraPrecioTest {

    private final CalculadoraPrecio calculadora = new CalculadoraPrecio();
    private final CatalogoTarifas catalogo = new CatalogoTarifas();

    private Tarifa tarifa(String id) {
        return catalogo.buscar(id).orElseThrow();
    }

    @Test
    void laTarifaFijaCuestaLoMismoACualquierHora() {
        Tarifa fija = tarifa("fija");

        assertThat(calculadora.precioKwh(fija, LocalDateTime.of(2026, 11, 3, 3, 0))).isEqualByComparingTo("0.28");
        assertThat(calculadora.precioKwh(fija, LocalDateTime.of(2026, 11, 3, 19, 0))).isEqualByComparingTo("0.28");
    }

    // El 3 de noviembre de 2026 es martes y el 7, sábado
    @ParameterizedTest(name = "{0} -> {1} CHF/kWh")
    @CsvSource({
            "2026-11-03T06:59, 0.22",   // martes, justo antes de la franja alta
            "2026-11-03T07:00, 0.32",   // empieza la franja alta
            "2026-11-03T19:59, 0.32",   // último minuto de la franja alta
            "2026-11-03T20:00, 0.22",   // a las 20:00 ya es franja baja
            "2026-11-07T12:00, 0.22"    // sábado: todo el día franja baja
    })
    void laTarifaPorFranjasDependeDelDiaYLaHora(LocalDateTime momento, BigDecimal esperado) {
        assertThat(calculadora.precioKwh(tarifa("franjas"), momento)).isEqualByComparingTo(esperado);
    }

    @Test
    void laTarifaDinamicaUsaElPrecioDeCadaHora() {
        Tarifa dinamica = tarifa("dinamica");

        assertThat(calculadora.precioKwh(dinamica, LocalDateTime.of(2026, 11, 3, 13, 30))).isEqualByComparingTo("0.15");
        assertThat(calculadora.precioKwh(dinamica, LocalDateTime.of(2026, 11, 3, 18, 0))).isEqualByComparingTo("0.39");
    }

    @Test
    void unaTarifaDinamicaNecesitaVeinticuatroPrecios() {
        assertThatThrownBy(() -> new TarifaDinamica("x", "Incompleta", List.of(BigDecimal.ONE)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("24");
    }
}

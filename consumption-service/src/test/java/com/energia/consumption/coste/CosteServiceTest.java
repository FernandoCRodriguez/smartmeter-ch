package com.energia.consumption.coste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.function.IntFunction;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.energia.consumption.lectura.ConsumoHora;
import com.energia.consumption.lectura.LecturaRepository;

@ExtendWith(MockitoExtension.class)
class CosteServiceTest {

    private static final LocalDate DIA = LocalDate.of(2026, 11, 5);

    @Mock
    LecturaRepository repository;

    @Mock
    TarifaClient tarifaClient;

    @InjectMocks // crea un CosteService real con los dos mocks
    CosteService costeService;

    // Una fila de consumo de prueba. Un record puede implementar la interfaz ConsumoHora
    record Fila(String getMedidorId, int getHora, double getKwh) implements ConsumoHora {
    }

    @Test
    void elCosteSeCalculaHoraAHoraConElPrecioDeCadaHora() {
        when(repository.consumoPorHora(any(), any())).thenReturn(List.of(
                new Fila("CH-ZH-0001", 0, 0.75),
                new Fila("CH-ZH-0001", 18, 2.0),
                new Fila("CH-ZH-0001", 23, 1.0)));
        when(tarifaClient.tarifas()).thenReturn(List.of(
                new TarifaDto("fija", "Tarifa fija", ""),
                new TarifaDto("dinamica", "Tarifa dinámica", "")));
        when(tarifaClient.precios("fija", DIA)).thenReturn(precios(hora -> "0.28"));
        when(tarifaClient.precios("dinamica", DIA)).thenReturn(precios(hora -> hora == 18 ? "0.39" : "0.20"));

        List<ConsumoDiario> resultado = costeService.consumoDiario(DIA);

        assertThat(resultado).hasSize(1);
        ConsumoDiario zurich = resultado.get(0);
        assertThat(zurich.kwh()).isEqualTo(3.75);
        assertThat(costeDe(zurich, "fija")).isEqualByComparingTo("1.05");      // 3,75 × 0,28
        assertThat(costeDe(zurich, "dinamica")).isEqualByComparingTo("1.13");  // 0,75 × 0,20 + 2 × 0,39 + 1 × 0,20
    }

    @Test
    void elDiaSeCuentaEnHoraDeSuiza() {
        costeService.consumoDiario(DIA);

        // En noviembre Suiza va una hora por delante de UTC: el día 5 empieza el 4 a las 23:00 UTC
        verify(repository).consumoPorHora(
                Instant.parse("2026-11-04T23:00:00Z"),
                Instant.parse("2026-11-05T23:00:00Z"));
    }

    private static List<PrecioHoraDto> precios(IntFunction<String> precioDeLaHora) {
        return IntStream.range(0, 24)
                .mapToObj(hora -> new PrecioHoraDto(hora, new BigDecimal(precioDeLaHora.apply(hora))))
                .toList();
    }

    private static BigDecimal costeDe(ConsumoDiario consumo, String tarifaId) {
        return consumo.costes().stream()
                .filter(coste -> coste.tarifaId().equals(tarifaId))
                .findFirst()
                .orElseThrow()
                .chf();
    }
}

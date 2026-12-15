package com.energia.consumption.kafka;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.energia.consumption.lectura.LecturaRepository;

@ExtendWith(MockitoExtension.class)
class LecturaListenerTest {

    private static final Instant MOMENTO = Instant.parse("2026-11-06T10:00:00Z");

    @Mock
    LecturaRepository repository;

    @InjectMocks
    LecturaListener listener;

    @Test
    void guardaUnaLecturaValida() {
        when(repository.guardarSiNoExiste("CH-ZH-0001", MOMENTO, 0.5)).thenReturn(1);

        listener.recibir(new LecturaMedidor("CH-ZH-0001", MOMENTO, 0.5));

        verify(repository).guardarSiNoExiste("CH-ZH-0001", MOMENTO, 0.5);
    }

    @Test
    void unDuplicadoNoEsUnError() {
        when(repository.guardarSiNoExiste(any(), any(), anyDouble())).thenReturn(0);

        assertThatCode(() -> listener.recibir(new LecturaMedidor("CH-ZH-0001", MOMENTO, 0.5)))
                .doesNotThrowAnyException();
    }

    @Test
    void rechazaUnConsumoNegativoSinTocarLaBaseDeDatos() {
        assertThatThrownBy(() -> listener.recibir(new LecturaMedidor("CH-ZH-0001", MOMENTO, -5)))
                .isInstanceOf(LecturaInvalidaException.class)
                .hasMessageContaining("negativo");

        verifyNoInteractions(repository);
    }
}

package com.example.biblioteca.servicio;

import com.example.biblioteca.modelo.Multa;
import com.example.biblioteca.modelo.Prestamo;
import com.example.biblioteca.repositorio.MultaRepositorio;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MultaServicio {
    private final MultaRepositorio multas;
    private final BigDecimal tarifaDiaria;

    public MultaServicio(MultaRepositorio multas,
                         @Value("${biblioteca.multas.tarifa-diaria:2.00}") BigDecimal tarifaDiaria) {
        this.multas = multas;
        if (tarifaDiaria == null || tarifaDiaria.signum() < 0)
            throw new IllegalArgumentException("La tarifa diaria de multa debe ser cero o mayor");
        this.tarifaDiaria = tarifaDiaria;
    }

    public List<Multa> listar() { return multas.findAll(); }

    public Multa obtener(Long id) {
        return multas.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Multa no encontrada"));
    }

    @Transactional
    public void emitirSiCorresponde(Prestamo prestamo, LocalDate fechaDevolucion) {
        if (!fechaDevolucion.isAfter(prestamo.getFechaEstimada()) || tarifaDiaria.signum() == 0
                || multas.findByPrestamo_Id(prestamo.getId()).isPresent()) return;
        long diasAtraso = ChronoUnit.DAYS.between(prestamo.getFechaEstimada(), fechaDevolucion);
        Multa multa = new Multa();
        multa.setPrestamo(prestamo);
        multa.setMonto(tarifaDiaria.multiply(BigDecimal.valueOf(diasAtraso)).setScale(2, RoundingMode.HALF_UP));
        multa.setFechaEmision(fechaDevolucion);
        multa.setEstado(Multa.Estado.PENDIENTE);
        multas.save(multa);
    }

    @Transactional
    public Multa pagar(Long id) {
        Multa multa = obtener(id);
        if (multa.getEstado() == Multa.Estado.PAGADA)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "La multa ya fue pagada");
        multa.setEstado(Multa.Estado.PAGADA);
        multa.setFechaPago(LocalDate.now());
        return multas.save(multa);
    }
}

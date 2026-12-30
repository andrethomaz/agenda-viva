package com.seuprojeto.agenda.controller;

import com.seuprojeto.agenda.dto.ContatosAtendimentoRequest;
import com.seuprojeto.agenda.dto.EstabelecimentoRequest;
import com.seuprojeto.agenda.dto.GoogleCalendarVinculoRequest;
import com.seuprojeto.agenda.model.Estabelecimento;
import com.seuprojeto.agenda.service.EstabelecimentoService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/estabelecimentos")
public class EstabelecimentoController {

    private final EstabelecimentoService service;

    public EstabelecimentoController(EstabelecimentoService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<Estabelecimento> create(@Valid @RequestBody EstabelecimentoRequest request) {
        return ResponseEntity.ok(service.create(request));
    }

    @GetMapping
    public ResponseEntity<List<Estabelecimento>> list() {
        return ResponseEntity.ok(service.findAll());
    }

    @GetMapping("/{id}")
    public ResponseEntity<Estabelecimento> get(@PathVariable String id) {
        return ResponseEntity.ok(service.findById(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Estabelecimento> update(@PathVariable String id, @Valid @RequestBody EstabelecimentoRequest request) {
        return ResponseEntity.ok(service.update(id, request));
    }

    @PutMapping("/{id}/contatos-atendimento")
    public ResponseEntity<Estabelecimento> atualizarContatosAtendimento(@PathVariable String id,
                                                                         @Valid @RequestBody ContatosAtendimentoRequest request) {
        return ResponseEntity.ok(service.atualizarContatosAtendimento(id, request));
    }

    @PutMapping("/{id}/google-calendar")
    public ResponseEntity<Estabelecimento> vincularGoogleCalendar(@PathVariable String id,
                                                                   @Valid @RequestBody GoogleCalendarVinculoRequest request) {
        return ResponseEntity.ok(service.vincularGoogleCalendar(id, request));
    }

    @DeleteMapping("/{id}/google-calendar")
    public ResponseEntity<Estabelecimento> desvincularGoogleCalendar(@PathVariable String id) {
        return ResponseEntity.ok(service.desvincularGoogleCalendar(id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}

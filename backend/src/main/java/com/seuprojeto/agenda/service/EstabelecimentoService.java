package com.seuprojeto.agenda.service;

import com.seuprojeto.agenda.dto.ContatosAtendimentoRequest;
import com.seuprojeto.agenda.dto.EstabelecimentoRequest;
import com.seuprojeto.agenda.dto.GoogleCalendarVinculoRequest;
import com.seuprojeto.agenda.exception.ResourceNotFoundException;
import com.seuprojeto.agenda.mapper.EstabelecimentoMapper;
import com.seuprojeto.agenda.model.Estabelecimento;
import com.seuprojeto.agenda.repository.EstabelecimentoRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class EstabelecimentoService {

    private final EstabelecimentoRepository repository;
    private final EstabelecimentoMapper mapper;
    private final AuditoriaService auditoriaService;

    public EstabelecimentoService(EstabelecimentoRepository repository, EstabelecimentoMapper mapper, AuditoriaService auditoriaService) {
        this.repository = repository;
        this.mapper = mapper;
        this.auditoriaService = auditoriaService;
    }

    public Estabelecimento create(EstabelecimentoRequest request) {
        Estabelecimento saved = repository.save(mapper.toEntity(request));
        auditoriaService.registrar(saved.getId(), "CRIACAO", "Estabelecimento", saved.getId(), "Estabelecimento criado");
        return saved;
    }

    public List<Estabelecimento> findAll() {
        return repository.findAll();
    }

    public Estabelecimento findById(String id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Estabelecimento não encontrado"));
    }

    public Estabelecimento update(String id, EstabelecimentoRequest request) {
        Estabelecimento existing = findById(id);
        mapper.updateEntity(existing, request);
        Estabelecimento saved = repository.save(existing);
        auditoriaService.registrar(saved.getId(), "ATUALIZACAO", "Estabelecimento", saved.getId(), "Estabelecimento atualizado");
        return saved;
    }

    public Estabelecimento atualizarContatosAtendimento(String id, ContatosAtendimentoRequest request) {
        Estabelecimento existing = findById(id);
        existing.setLinkWhatsappAtendente(linkOuNull(request.getLinkWhatsappAtendente()));
        existing.setLinkTelegramAtendente(linkOuNull(request.getLinkTelegramAtendente()));
        existing.setLinkInstagramAtendente(linkOuNull(request.getLinkInstagramAtendente()));
        existing.setLinkFacebookAtendente(linkOuNull(request.getLinkFacebookAtendente()));
        Estabelecimento saved = repository.save(existing);
        auditoriaService.registrar(saved.getId(), "ATUALIZACAO", "Estabelecimento", saved.getId(), "Contatos de atendimento atualizados");
        return saved;
    }

    private String linkOuNull(String link) {
        return link == null || link.isBlank() ? null : link.trim();
    }

    public Estabelecimento vincularGoogleCalendar(String id, GoogleCalendarVinculoRequest request) {
        Estabelecimento existing = findById(id);
        existing.setGoogleCalendarId(request.getCalendarId().trim());
        existing.setGoogleRefreshToken(request.getRefreshToken().trim());
        existing.setGoogleCalendarSyncAtivo(request.isAtivo());
        Estabelecimento saved = repository.save(existing);
        auditoriaService.registrar(saved.getId(), "ATUALIZACAO", "Estabelecimento", saved.getId(), "Google Calendar vinculado");
        return saved;
    }

    public Estabelecimento desvincularGoogleCalendar(String id) {
        Estabelecimento existing = findById(id);
        existing.setGoogleCalendarSyncAtivo(false);
        existing.setGoogleCalendarId(null);
        existing.setGoogleRefreshToken(null);
        Estabelecimento saved = repository.save(existing);
        auditoriaService.registrar(saved.getId(), "ATUALIZACAO", "Estabelecimento", saved.getId(), "Google Calendar desvinculado");
        return saved;
    }

    public void delete(String id) {
        Estabelecimento existing = findById(id);
        repository.delete(existing);
        auditoriaService.registrar(existing.getId(), "REMOCAO", "Estabelecimento", existing.getId(), "Estabelecimento removido");
    }
}

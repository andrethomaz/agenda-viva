package com.seuprojeto.agenda.repository;

import com.seuprojeto.agenda.model.Estabelecimento;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface EstabelecimentoRepository extends MongoRepository<Estabelecimento, String> {
    List<Estabelecimento> findByGoogleCalendarSyncAtivoTrue();
}

package br.com.condomais.portaria.dto;

import java.util.UUID;

public record RegistroEncomendaDTO(
        UUID apartamentoId,           // nulo = destinatário não identificado
        String codigoIdentificacao,
        String observacao,
        UUID moradorId                // opcional: destinatário escolhido entre os moradores ativos da unidade (nulo = o primeiro, proprietário antes)
) {
}
